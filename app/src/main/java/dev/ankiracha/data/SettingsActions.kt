package dev.ankiracha.data

import dev.ankiracha.data.anki.DeckInfo
import dev.ankiracha.data.anki.Decks
import dev.ankiracha.domain.StreakState

/** Lo que un cambio de ajustes necesita de Android (tareas de fondo y widget). */
interface SettingsEffects {
    /** La hora de corte o el aviso cambiaron: reprograma el cierre del día y el aviso. */
    suspend fun reschedule(settings: Settings)

    /** "Restablecer datos": cancela las tareas de fondo y quita el aviso si está a la vista. */
    suspend fun cancelAll()

    suspend fun refreshWidget()
}

/** Cómo cambia la racha con reglas nuevas. */
data class RulesImpact(
    /** Estado con las reglas de ahora; `null` si todavía no hay historial. */
    val before: StreakState?,
    /** Estado con las reglas nuevas, recalculado desde cero. */
    val after: StreakState?,
) {
    val streakDrops: Boolean get() = before != null && after != null && after.streak < before.streak
    val freezersDelta: Int get() = (after?.freezers ?: 0) - (before?.freezers ?: 0)
}

sealed interface RulesChange {
    /** Las reglas quedaron igual (por ejemplo, un valor fuera de rango que se ajustó). */
    data object Unchanged : RulesChange

    /** La racha bajaría: Ajustes pregunta antes de guardar. No se guardó nada. */
    data class NeedsConfirm(val impact: RulesImpact) : RulesChange

    data class Applied(val impact: RulesImpact) : RulesChange
}

/**
 * Acciones de la pantalla de Ajustes (Fase 6). Kotlin puro: Android entra por [effects], así
 * que se prueba con las fuentes falsas de siempre.
 *
 * Los recálculos usan la hora de la **última sincronización correcta**, igual que el widget:
 * recalcular con la hora actual cerraría días que todavía no se han leído de AnkiDroid.
 */
class SettingsActions(
    private val ledger: DayLedger,
    private val settings: SettingsRepo,
    private val sync: AnkiSync,
    private val effects: SettingsEffects,
    private val nowMs: () -> Long,
) {
    private suspend fun at(): Long = settings.current().lastSyncAtMs ?: nowMs()

    /**
     * Tope, días por hito o congelador por terminar todo. Las reglas se aplican a todo el
     * historial ([DayLedger.rebuild]). Si con ellas la racha actual bajaría y no viene
     * [confirmed], no guarda y devuelve [RulesChange.NeedsConfirm].
     */
    suspend fun changeRules(confirmed: Boolean = false, transform: (Settings) -> Settings): RulesChange {
        val current = settings.current()
        val next = transform(current)
        if (next.toRules() == current.toRules()) {
            settings.update(transform)
            return RulesChange.Unchanged
        }
        if (!current.onboarded) {
            settings.update(transform)
            return RulesChange.Applied(RulesImpact(null, null))
        }
        val at = at()
        val before = ledger.snapshot(at).state
        val after = ledger.preview(next.toRules(), at).state
        val impact = RulesImpact(before, after)
        if (impact.streakDrops && !confirmed) return RulesChange.NeedsConfirm(impact)

        settings.update(transform)
        val rebuilt = ledger.rebuild(at)
        markEventsSeen()
        effects.refreshWidget()
        return RulesChange.Applied(impact.copy(after = rebuilt.result.state))
    }

    /**
     * Hora de corte. Los días ya guardados conservan su fecha; cambia desde cuándo cuenta
     * "hoy" y la hora del cierre del día. Nunca reabre un día cerrado (motor, Fase 1).
     */
    suspend fun setRollover(hour: Int) {
        require(hour in 0..23) { "Hora de corte fuera de rango: $hour" }
        if (settings.current().rolloverHour == hour) return
        settings.update { it.copy(rolloverHour = hour) }
        val s = settings.current()
        if (s.onboarded) {
            effects.reschedule(s)
            sync.sync(AnkiSync.Trigger.AJUSTES, forceRecheck = true)
        }
        effects.refreshWidget()
    }

    /**
     * Mazos incluidos. `null` = todos. Guarda también los mazos que existen ahora, para que
     * los que aparezcan después entren solos. Los días ya registrados no cambian (la fusión
     * nunca quita estudio); los pendientes y "terminar todo" de hoy se leen con la selección nueva.
     */
    suspend fun setDecks(selected: Set<Long>?, decks: List<DeckInfo>) {
        require(selected == null || selected.isNotEmpty()) { "Elige al menos un mazo" }
        val kept = selected?.let { sel -> Decks.roots(decks, sel).mapTo(LinkedHashSet()) { it.id } }
        settings.update {
            it.copy(
                includedDecks = kept,
                knownDecks = if (kept == null) null else decks.mapTo(LinkedHashSet()) { d -> d.id },
                includedDecksLabel = if (kept == null) null else Decks.label(decks, kept),
            )
        }
        if (settings.current().onboarded) sync.sync(AnkiSync.Trigger.AJUSTES)
        effects.refreshWidget()
    }

    /** Señal manual "Marcar hoy como estudiado". Solo si está activada en Ajustes. */
    suspend fun markToday(): AnkiSync.SyncResult {
        check(settings.current().manualSignal) { "La señal manual está desactivada" }
        return sync.markToday().also { effects.refreshWidget() }
    }

    suspend fun setReminder(enabled: Boolean, hour: Int, minute: Int) {
        require(hour in 0..23 && minute in 0..59) { "Hora del aviso fuera de rango: $hour:$minute" }
        settings.update { it.copy(reminderEnabled = enabled, reminderHour = hour, reminderMinute = minute) }
        val s = settings.current()
        // Sin onboarding no hay tareas: el onboarding las programa al terminar (con el aviso).
        if (s.onboarded) effects.reschedule(s)
    }

    suspend fun setTapDuration(ms: Int) {
        settings.update { it.copy(tapDurationMs = ms.coerceIn(0, 3000)) }
    }

    suspend fun setManualSignal(enabled: Boolean) {
        settings.update { it.copy(manualSignal = enabled) }
    }

    /**
     * "Restablecer datos": borra días y eventos y el estado aprendido; conserva las
     * preferencias. La app vuelve al onboarding.
     */
    suspend fun reset() {
        effects.cancelAll()
        ledger.reset()
        settings.update { it.resetState() }
        sync.clearLatest()
        effects.refreshWidget()
    }

    /**
     * Tras un recálculo desde cero los eventos se vuelven a escribir con ids nuevos: se marcan
     * como vistos para que la pantalla de toque no repita el historial (como tras importar).
     */
    private suspend fun markEventsSeen() {
        val max = ledger.maxEventId()
        settings.update { s -> if (s.tapSeenEventId != null) s.copy(tapSeenEventId = max) else s }
    }
}
