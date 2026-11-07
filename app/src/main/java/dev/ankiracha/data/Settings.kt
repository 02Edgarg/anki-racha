package dev.ankiracha.data

import dev.ankiracha.data.anki.AnkiStatus
import dev.ankiracha.data.anki.DetectionMethod
import dev.ankiracha.domain.Rules
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

/**
 * Ajustes (sección 10) y estado de la conexión. Se guardan en DataStore ([SettingsStore]).
 * La pantalla de ajustes llega en la Fase 6; por ahora valen los valores por defecto.
 */
data class Settings(
    // ---- Reglas de racha ----
    val rolloverHour: Int = 4,
    /** `null` = sin tope. */
    val freezerCap: Int? = 5,
    val milestoneDays: Int = 5,
    val completeBonus: Boolean = true,
    /** Desde qué día se otorgan congeladores: el día del onboarding o de la primera importación. */
    val freezerAwardsStart: LocalDate? = null,

    // ---- Pantalla de toque y señales (Fases 4 y 6) ----
    val tapDurationMs: Int = 1200,
    val manualSignal: Boolean = false,

    // ---- Fuente ----
    /** `null` = "Todos" (los mazos nuevos entran solos). */
    val includedDecks: Set<Long>? = null,
    /** Método activo; `null` hasta la consulta de prueba del onboarding. */
    val method: DetectionMethod? = null,

    // ---- Estado ----
    val onboarded: Boolean = false,
    val historyImported: Boolean = false,
    /** Cuándo terminó la última importación (Fase 5); Ajustes lo muestra en la Fase 6. */
    val lastImportAtMs: Long? = null,
    /** Día de Anki de la última sincronización correcta: sirve para detectar el cierre del día. */
    val lastSyncDay: LocalDate? = null,
    val lastStatus: AnkiStatus? = null,
    val lastSyncAtMs: Long? = null,
    val lastPending: Int? = null,

    // ---- Pantalla de toque (Fase 4): lo último que ya celebró ----
    /** Día de Anki del último toque con datos. */
    val tapSeenDay: LocalDate? = null,
    val tapSeenStudied: Boolean = false,
    val tapSeenComplete: Boolean = false,
    /** Último `streak_events.id` mostrado; `null` = nunca se ha tocado el widget. */
    val tapSeenEventId: Long? = null,
) {
    /** Reglas para el motor. Los valores fuera de rango (datos dañados) se ajustan en vez de fallar. */
    fun toRules() = Rules(
        rolloverHour = rolloverHour.coerceIn(0, 23),
        freezerCap = freezerCap?.coerceIn(1, 20),
        milestoneDays = milestoneDays.coerceIn(1, 30),
        completeBonus = completeBonus,
        freezerAwardsStart = freezerAwardsStart,
    )
}

/** Acceso a los ajustes; [SettingsStore] lo implementa con DataStore. */
interface SettingsRepo {
    val settings: Flow<Settings>
    suspend fun current(): Settings
    suspend fun update(transform: (Settings) -> Settings)
}
