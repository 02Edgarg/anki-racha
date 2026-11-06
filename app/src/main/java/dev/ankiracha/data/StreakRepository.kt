package dev.ankiracha.data

import dev.ankiracha.data.db.DayUpdate
import dev.ankiracha.data.db.StreakDao
import dev.ankiracha.domain.Rules
import dev.ankiracha.domain.StreakEngine
import dev.ankiracha.domain.StreakEvent
import dev.ankiracha.domain.StreakResult
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Clock
import java.time.LocalDate

/**
 * Une Room con el motor. Flujo (sección 11): lectura → [record] → [recompute] → widget.
 *
 * Un [Mutex] evita que dos recálculos simultáneos (pantalla de toque y WorkManager) se pisen.
 */
class StreakRepository(
    private val dao: StreakDao,
    /** Se pide en cada uso para respetar cambios de zona horaria (TIMEZONE_CHANGED). */
    private val clock: () -> Clock,
    private val rules: suspend () -> Rules,
) {
    private val mutex = Mutex()

    data class Recompute(
        val result: StreakResult,
        /** Eventos que no existían antes: los que la pantalla de toque puede celebrar. */
        val newEvents: List<StreakEvent>,
    )

    /** Día de Anki con el que deben fecharse las lecturas de ahora mismo. */
    suspend fun currentDay(): LocalDate {
        val c = clock()
        return StreakEngine.effectiveToday(c.instant(), c.zone, rules(), dao.lastClosedDay())
    }

    /** Guarda lecturas nuevas (de la API, el muestreo, el importador o la señal manual). */
    suspend fun record(updates: List<DayUpdate>) = mutex.withLock {
        dao.mergeDays(updates, clock().millis())
    }

    /** Recalcula la racha desde el historial completo y guarda resoluciones y eventos. */
    suspend fun recompute(): Recompute = mutex.withLock {
        val c = clock()
        val currentRules = rules()
        val days = dao.allDays().map { it.toFact() }
        val result = StreakEngine.compute(
            days = days,
            rules = currentRules,
            now = c.instant(),
            zone = c.zone,
            lastClosedDay = dao.lastClosedDay(),
        )
        val newEvents = dao.saveResult(result.resolutions, result.events, c.millis())
        Recompute(result, newEvents)
    }

    /** "Restablecer datos" en Ajustes. */
    suspend fun reset() = mutex.withLock { dao.clearAll() }
}
