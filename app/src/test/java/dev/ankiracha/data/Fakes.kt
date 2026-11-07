package dev.ankiracha.data

import dev.ankiracha.data.anki.AnkiSource
import dev.ankiracha.data.anki.AnkiStatus
import dev.ankiracha.data.anki.AnkiUnavailableException
import dev.ankiracha.data.anki.DeckInfo
import dev.ankiracha.data.anki.Decks
import dev.ankiracha.data.anki.SearchRejectedException
import dev.ankiracha.data.db.DayRecord
import dev.ankiracha.data.db.DayUpdate
import dev.ankiracha.domain.AnkiDayCalendar
import dev.ankiracha.domain.Rules
import dev.ankiracha.domain.StreakEngine
import dev.ankiracha.domain.StreakEvent
import dev.ankiracha.domain.StreakResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.TreeMap

/** Reloj compartido por las fuentes falsas. */
class FakeClock(var now: Instant, val zone: ZoneId)

/**
 * AnkiDroid falso: un `revlog` como mapa día de Anki → tarjetas respondidas. Calcula
 * `prop:rated=-k` igual que Anki: relativo al día de Anki de "ahora" con la hora de corte.
 */
class FakeAnkiSource(private val clock: FakeClock, private val rolloverHour: Int = 4) : AnkiSource {
    var status: AnkiStatus = AnkiStatus.OK
    var decks: List<DeckInfo> = listOf(DeckInfo(1, "Japonés", learn = 6, review = 60, new = 40))
    val revlog = HashMap<LocalDate, Int>()
    var rejectSearch = false
    var failDecksWith: AnkiStatus? = null

    /** Consultas hechas: (daysAgo, deckIds). */
    val queries = ArrayList<Pair<Int, Set<Long>?>>()

    fun ankiToday(): LocalDate = AnkiDayCalendar(clock.zone, rolloverHour).dayOf(clock.now)
    fun study(daysAgo: Int, cards: Int = 20) {
        revlog[ankiToday().minusDays(daysAgo.toLong())] = cards
    }

    override fun status() = status

    override suspend fun cardsAnsweredOn(daysAgo: Int, deckIds: Set<Long>?): Int {
        if (status != AnkiStatus.OK) throw AnkiUnavailableException(status)
        if (rejectSearch) throw SearchRejectedException(Decks.ratedQuery(daysAgo, deckIds))
        queries += daysAgo to deckIds
        return revlog[ankiToday().minusDays(daysAgo.toLong())] ?: 0
    }

    override suspend fun decks(): List<DeckInfo> {
        failDecksWith?.let { throw AnkiUnavailableException(it) }
        if (status != AnkiStatus.OK) throw AnkiUnavailableException(status)
        return decks
    }

    override fun ankiDroidVersion() = "2.26.0-falso"

    fun setPending(total: Int) {
        decks = listOf(DeckInfo(1, "Japonés", learn = 0, review = total, new = 0))
    }
}

/** Ajustes en memoria. */
class MemorySettings(initial: Settings = Settings()) : SettingsRepo {
    private val state = MutableStateFlow(initial)
    override val settings: Flow<Settings> = state
    override suspend fun current() = state.value
    override suspend fun update(transform: (Settings) -> Settings) {
        state.value = transform(state.value)
    }
}

/** Historial en memoria con la misma lógica que StreakRepository + StreakDao. */
class MemoryLedger(private val clock: FakeClock, private val settings: SettingsRepo) : DayLedger {
    val days = TreeMap<LocalDate, DayRecord>()
    private val eventKeys = HashSet<String>()

    private fun lastClosed(): LocalDate? = days.values.filter { it.outcome != null }.maxOfOrNull { it.date }

    override suspend fun currentDay(): LocalDate =
        StreakEngine.effectiveToday(clock.now, clock.zone, settings.current().toRules(), lastClosed())

    override suspend fun day(date: LocalDate) = days[date]

    override suspend fun record(updates: List<DayUpdate>) {
        val ms = clock.now.toEpochMilli()
        for (u in updates) days[u.date] = u.applyTo(days[u.date], ms)
    }

    override suspend fun recompute(): Recompute {
        val ms = clock.now.toEpochMilli()
        val result = StreakEngine.compute(
            days = days.values.map { it.toFact() },
            rules = settings.current().toRules(),
            now = clock.now,
            zone = clock.zone,
            lastClosedDay = lastClosed(),
        )
        for (r in result.resolutions) {
            days[r.date] = (days[r.date] ?: DayRecord(date = r.date)).withResolution(r, ms)
        }
        val newEvents = result.events.filter { eventKeys.add(it.key) }
        events += newEvents
        return Recompute(result, newEvents)
    }

    /** Eventos guardados, en orden de inserción (como los ids de `streak_events`). */
    val events = ArrayList<StreakEvent>()

    private fun compute(rules: Rules, atMs: Long, fresh: Boolean) = StreakEngine.compute(
        days = days.values.map { it.toFact() }.let { if (fresh) it.withoutOutcomes() else it },
        rules = rules,
        now = Instant.ofEpochMilli(atMs),
        zone = clock.zone,
        lastClosedDay = lastClosed(),
    )

    override suspend fun snapshot(atMs: Long): StreakResult = compute(settings.current().toRules(), atMs, fresh = false)

    override suspend fun rebuild(atMs: Long): Recompute {
        val result = compute(settings.current().toRules(), atMs, fresh = true)
        val ms = clock.now.toEpochMilli()
        for (d in days.keys.toList()) {
            days[d] = days.getValue(d).copy(outcome = null, streakAfter = null, freezersAfter = null)
        }
        for (r in result.resolutions) {
            days[r.date] = (days[r.date] ?: DayRecord(date = r.date)).withResolution(r, ms)
        }
        eventKeys.clear()
        events.clear()
        val newEvents = result.events.filter { eventKeys.add(it.key) }
        events += newEvents
        return Recompute(result, newEvents)
    }

    override suspend fun preview(rules: Rules, atMs: Long): StreakResult = compute(rules, atMs, fresh = true)

    override suspend fun maxEventId(): Long = events.size.toLong()

    override suspend fun reset() {
        days.clear()
        eventKeys.clear()
        events.clear()
    }
}
