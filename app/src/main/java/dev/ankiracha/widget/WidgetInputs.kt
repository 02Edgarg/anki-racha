package dev.ankiracha.widget

import dev.ankiracha.data.Settings
import dev.ankiracha.data.anki.AnkiStatus
import dev.ankiracha.domain.EventType
import dev.ankiracha.domain.StreakResult
import dev.ankiracha.ui.StatusText
import java.time.LocalDate

/**
 * Arma el [WidgetInput] con lo que la sincronización dejó guardado (Kotlin puro).
 *
 * Todo sale de [Settings] (`lastStatus`, `lastPending`, `lastSyncAtMs`) y de un recálculo en
 * solo lectura a la hora de la última sincronización, así que el widget se dibuja igual
 * desde un worker, desde el proveedor tras reiniciar el proceso o desde la app.
 */
object WidgetInputs {

    fun from(
        settings: Settings,
        /** `StreakRepository.snapshot(lastSyncAtMs)`; `null` si nunca hubo una sincronización correcta. */
        snapshot: StreakResult?,
        /** Día de Anki actual según el reloj (`StreakRepository.currentDay()`). */
        currentDay: LocalDate,
    ): WidgetInput {
        val state = snapshot?.state
        val problem = when {
            !settings.onboarded -> WidgetProblem("Abre Anki Racha", "Toca para configurarla")
            // "No respondió" es transitorio (AnkiDroid cerrado): si hay datos, se muestran.
            settings.lastStatus == AnkiStatus.UNAVAILABLE && state != null -> null
            settings.lastStatus != null && settings.lastStatus != AnkiStatus.OK ->
                StatusText.problem(settings.lastStatus)?.let { WidgetProblem(it.title) }
            state == null -> WidgetProblem("Sin datos todavía", "Toca para sincronizar")
            else -> null
        }
        val earnedToday = snapshot?.events?.count {
            it.type == EventType.CONGELADOR_GANADO && it.date == state?.today
        } ?: 0
        return WidgetInput(
            state = state,
            currentDay = currentDay,
            pending = settings.lastPending,
            scopeLabel = scopeLabel(settings.includedDecks),
            freezerCap = settings.toRules().freezerCap,
            rolloverHour = settings.toRules().rolloverHour,
            freezersEarnedToday = earnedToday,
            problem = problem,
        )
    }

    /**
     * "Todos los mazos" o cuántos mazos se eligieron. El nombre del mazo llegará con la
     * pantalla de ajustes (Fase 6), que lo guardará junto con la selección.
     */
    internal fun scopeLabel(included: Set<Long>?): String = when {
        included == null -> "Todos los mazos"
        included.size == 1 -> "1 mazo"
        else -> "${included.size} mazos"
    }
}
