package dev.ankiracha.data

import dev.ankiracha.data.db.DayRecord
import dev.ankiracha.data.db.DayUpdate
import dev.ankiracha.domain.DayFact
import dev.ankiracha.domain.Rules
import dev.ankiracha.domain.StreakEvent
import dev.ankiracha.domain.StreakResult
import java.time.LocalDate

/** Resultado de un recálculo. */
data class Recompute(
    val result: StreakResult,
    /** Eventos que no existían antes: los que la pantalla de toque puede celebrar. */
    val newEvents: List<StreakEvent>,
)

/**
 * Lo que la sincronización necesita del historial. [StreakRepository] es la implementación
 * real (Room); las pruebas usan una en memoria con el mismo motor.
 */
interface DayLedger {
    /** Día de Anki con el que deben fecharse las lecturas de ahora mismo. */
    suspend fun currentDay(): LocalDate

    suspend fun day(date: LocalDate): DayRecord?

    suspend fun record(updates: List<DayUpdate>)

    suspend fun recompute(): Recompute

    /** Estado con las reglas vigentes como si fuera [atMs], sin guardar nada. */
    suspend fun snapshot(atMs: Long): StreakResult

    /**
     * Recalcula todo el historial **desde cero** con las reglas vigentes, como si fuera
     * [atMs]: borra las resoluciones y los eventos guardados y los vuelve a escribir.
     *
     * Lo usa un cambio de reglas en Ajustes (tope, días por hito, terminar todo). Con
     * [recompute] los eventos viejos se quedarían (se insertan con "insertar o ignorar") y
     * cada día con otro resultado saldría como "corrección"; aquí el historial queda como si
     * las reglas nuevas hubieran estado siempre.
     */
    suspend fun rebuild(atMs: Long): Recompute

    /** Lo que daría [rebuild] con [rules], sin guardar: Ajustes avisa antes si la racha baja. */
    suspend fun preview(rules: Rules, atMs: Long): StreakResult

    /** Último `streak_events.id` guardado (0 si no hay eventos). */
    suspend fun maxEventId(): Long

    /** "Restablecer datos": borra días y eventos. */
    suspend fun reset()
}

/** Hechos del día sin la resolución guardada: así el motor los cierra como la primera vez. */
fun List<DayFact>.withoutOutcomes(): List<DayFact> = map { it.copy(previousOutcome = null) }
