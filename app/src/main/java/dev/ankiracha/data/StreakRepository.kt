package dev.ankiracha.data

import dev.ankiracha.data.db.DayRecord
import dev.ankiracha.data.db.DayUpdate
import dev.ankiracha.data.db.StreakDao
import dev.ankiracha.domain.Rules
import dev.ankiracha.domain.StreakEngine
import dev.ankiracha.domain.StreakEvent
import dev.ankiracha.domain.StreakResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Clock
import java.time.Instant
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
) : DayLedger {
    private val mutex = Mutex()

    /** Día de Anki con el que deben fecharse las lecturas de ahora mismo. */
    override suspend fun currentDay(): LocalDate {
        val c = clock()
        return StreakEngine.effectiveToday(c.instant(), c.zone, rules(), dao.lastClosedDay())
    }

    override suspend fun day(date: LocalDate): DayRecord? = dao.day(date)

    /** Guarda lecturas nuevas (de la API, el muestreo, el importador o la señal manual). */
    override suspend fun record(updates: List<DayUpdate>) = mutex.withLock {
        dao.mergeDays(updates, clock().millis())
    }

    /** Recalcula la racha desde el historial completo y guarda resoluciones y eventos. */
    override suspend fun recompute(): Recompute = mutex.withLock {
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

    /**
     * Estado en solo lectura, calculado como si fuera [atMs] (normalmente la última
     * sincronización correcta). No guarda nada.
     *
     * Lo usa el widget: recalcular con la hora actual cerraría días que todavía no se han
     * leído de AnkiDroid (gastaría congeladores en pantalla sin datos). Con la hora de la
     * última lectura, el widget muestra exactamente lo que se sabe y detecta que el estado
     * es de un día anterior.
     */
    override suspend fun snapshot(atMs: Long): StreakResult = mutex.withLock {
        StreakEngine.compute(
            days = dao.allDays().map { it.toFact() },
            rules = rules(),
            now = Instant.ofEpochMilli(atMs),
            zone = clock().zone,
            lastClosedDay = dao.lastClosedDay(),
        )
    }

    /**
     * Eventos que la pantalla de toque todavía no muestra y el id hasta donde llegan.
     * Con [afterId] `null` (primer toque) no repite el historial: devuelve solo los de [today].
     */
    suspend fun unseenEvents(afterId: Long?, today: LocalDate): UnseenEvents {
        val rows = dao.eventsAfter(afterId ?: 0)
        val lastId = rows.maxOfOrNull { it.id } ?: afterId ?: dao.maxEventId()
        val events = rows
            .filter { afterId != null || it.date == today }
            .map { it.toDomain() }
        return UnseenEvents(events, lastId)
    }

    override suspend fun rebuild(atMs: Long): Recompute = mutex.withLock {
        val currentRules = rules()
        val result = StreakEngine.compute(
            days = dao.allDays().map { it.toFact() }.withoutOutcomes(),
            rules = currentRules,
            now = Instant.ofEpochMilli(atMs),
            zone = clock().zone,
            lastClosedDay = dao.lastClosedDay(),
        )
        val newEvents = dao.replaceResult(result.resolutions, result.events, clock().millis())
        Recompute(result, newEvents)
    }

    override suspend fun preview(rules: Rules, atMs: Long): StreakResult = mutex.withLock {
        StreakEngine.compute(
            days = dao.allDays().map { it.toFact() }.withoutOutcomes(),
            rules = rules,
            now = Instant.ofEpochMilli(atMs),
            zone = clock().zone,
            lastClosedDay = dao.lastClosedDay(),
        )
    }

    /** Historial de eventos para Ajustes, del más reciente al más viejo. */
    fun recentEvents(limit: Int): Flow<List<StreakEvent>> =
        dao.observeRecentEvents(limit).map { rows -> rows.map { it.toDomain() } }

    /** Último `streak_events.id` guardado (0 si no hay eventos). */
    override suspend fun maxEventId(): Long = dao.maxEventId()

    /** "Restablecer datos" en Ajustes. */
    override suspend fun reset() = mutex.withLock { dao.clearAll() }
}

/** Eventos sin mostrar en la pantalla de toque y el último id leído (para marcarlos como vistos). */
data class UnseenEvents(val events: List<StreakEvent>, val lastId: Long)
