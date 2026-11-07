package dev.ankiracha.data

import dev.ankiracha.data.db.DayRecord
import dev.ankiracha.data.db.DayUpdate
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
}
