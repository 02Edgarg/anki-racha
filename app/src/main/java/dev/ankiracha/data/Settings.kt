package dev.ankiracha.data

import dev.ankiracha.data.anki.AnkiStatus
import dev.ankiracha.data.anki.DetectionMethod
import dev.ankiracha.domain.Rules
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

/**
 * Ajustes (sección 10) y estado de la conexión. Se guardan en DataStore ([SettingsStore]) y
 * se editan en la pantalla de Ajustes (Fase 6).
 *
 * Hay dos clases de campos: **preferencias** (lo que el usuario eligió) y **estado** (lo que
 * la app fue aprendiendo). "Restablecer datos" borra el estado y conserva las preferencias
 * ([resetState]).
 */
data class Settings(
    // ---- Reglas de racha (preferencias) ----
    val rolloverHour: Int = 4,
    /** `null` = sin tope. */
    val freezerCap: Int? = 5,
    val milestoneDays: Int = 5,
    val completeBonus: Boolean = true,

    // ---- Pantalla de toque y señales (preferencias) ----
    val tapDurationMs: Int = 1200,
    val manualSignal: Boolean = false,
    /** Aviso si a [reminderHour]:[reminderMinute] la flama sigue apagada (Fase 6). */
    val reminderEnabled: Boolean = false,
    val reminderHour: Int = 21,
    val reminderMinute: Int = 0,

    // ---- Fuente (preferencias) ----
    /** `null` = "Todos" (los mazos nuevos entran solos). */
    val includedDecks: Set<Long>? = null,
    /**
     * Todos los mazos que existían al elegir [includedDecks]. Un mazo que aparezca después
     * no está aquí: la sincronización lo agrega a la selección (sección 12: "los mazos nuevos
     * entran incluidos").
     */
    val knownDecks: Set<Long>? = null,
    /** Nombre corto para el widget ("Japonés", "3 mazos"); `null` = "Todos los mazos". */
    val includedDecksLabel: String? = null,

    // ---- Estado ----
    /** Desde qué día se otorgan congeladores: el día del onboarding o de la primera importación. */
    val freezerAwardsStart: LocalDate? = null,
    /** Método activo; `null` hasta la consulta de prueba del onboarding. */
    val method: DetectionMethod? = null,
    val onboarded: Boolean = false,
    val historyImported: Boolean = false,
    /** Cuándo terminó la última importación (Fase 5); Ajustes lo muestra. */
    val lastImportAtMs: Long? = null,
    /** Hora de corte que traía el último respaldo importado: Ajustes la sugiere si no coincide. */
    val ankiRolloverHint: Int? = null,
    /** Día de Anki de la última sincronización correcta: sirve para detectar el cierre del día. */
    val lastSyncDay: LocalDate? = null,
    val lastStatus: AnkiStatus? = null,
    val lastSyncAtMs: Long? = null,
    val lastPending: Int? = null,
    /** Día de Anki del último aviso de "flama apagada" (uno por día como máximo). */
    val reminderLastDay: LocalDate? = null,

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

    /**
     * "Restablecer datos": conserva las preferencias y borra todo lo aprendido (onboarding,
     * método, importación, congeladores desde, sincronización, avisos y lo visto en la
     * pantalla de toque). Al guardar, la app vuelve al onboarding.
     */
    fun resetState() = Settings(
        rolloverHour = rolloverHour,
        freezerCap = freezerCap,
        milestoneDays = milestoneDays,
        completeBonus = completeBonus,
        tapDurationMs = tapDurationMs,
        manualSignal = manualSignal,
        reminderEnabled = reminderEnabled,
        reminderHour = reminderHour,
        reminderMinute = reminderMinute,
        includedDecks = includedDecks,
        knownDecks = knownDecks,
        includedDecksLabel = includedDecksLabel,
    )
}

/** Acceso a los ajustes; [SettingsStore] lo implementa con DataStore. */
interface SettingsRepo {
    val settings: Flow<Settings>
    suspend fun current(): Settings
    suspend fun update(transform: (Settings) -> Settings)
}
