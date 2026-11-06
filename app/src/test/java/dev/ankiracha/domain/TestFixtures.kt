package dev.ankiracha.domain

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

internal val MX: ZoneId = ZoneId.of("America/Mexico_City")

/** Día 1 = 1 oct 2026. Los números de día hacen que las pruebas se lean como la especificación. */
internal val DAY_ONE: LocalDate = LocalDate.of(2026, 10, 1)

internal fun day(n: Int): LocalDate = DAY_ONE.plusDays(n - 1L)

internal fun noon(date: LocalDate, zone: ZoneId = MX): Instant =
    date.atTime(12, 0).atZone(zone).toInstant()

internal fun studied(vararg n: Int): List<DayFact> = n.map { DayFact(day(it), studied = true, cardsDone = 20) }

internal fun studied(range: IntRange): List<DayFact> = studied(*range.toList().toIntArray())

internal fun complete(vararg n: Int): List<DayFact> =
    n.map { DayFact(day(it), studied = true, complete = true, cardsDone = 50) }

/** Corre el motor con "hoy" = día [today] a mediodía en Mexico City. */
internal fun run(
    days: List<DayFact>,
    today: Int,
    rules: Rules = Rules(),
    lastClosed: LocalDate? = null,
): StreakResult = StreakEngine.compute(days, rules, noon(day(today)), MX, lastClosed)

/**
 * Simula lo que hace el repositorio: guarda la resolución de cada día cerrado como
 * `previousOutcome` para el siguiente recálculo.
 */
internal fun persisted(facts: List<DayFact>, result: StreakResult): List<DayFact> {
    val byDate = facts.groupBy { it.date }.mapValues { (_, l) -> l.reduce(DayFact::mergedWith) }.toMutableMap()
    for (r in result.resolutions) {
        val base = byDate[r.date] ?: DayFact(r.date, studied = false)
        byDate[r.date] = base.copy(previousOutcome = r.outcome)
    }
    return byDate.values.sortedBy { it.date }
}

internal fun StreakResult.events(type: EventType, motivo: Motivo? = null) =
    events.filter { it.type == type && (motivo == null || it.motivo == motivo) }

internal fun StreakResult.outcomeOf(n: Int): DayOutcome? = resolutions.firstOrNull { it.date == day(n) }?.outcome
