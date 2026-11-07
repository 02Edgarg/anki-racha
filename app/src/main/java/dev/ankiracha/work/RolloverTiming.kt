package dev.ankiracha.work

import dev.ankiracha.domain.AnkiDayCalendar
import java.time.Duration
import java.time.Instant
import java.time.ZoneId

/** Cálculo puro de cuándo correr el cierre del día. */
object RolloverTiming {

    /** Margen después de la hora de corte, para que Anki ya haya cambiado de día. */
    val MARGIN: Duration = Duration.ofMinutes(2)

    /** Próximo instante de cierre: inicio del siguiente día de Anki + [MARGIN]. */
    fun nextClose(now: Instant, zone: ZoneId, rolloverHour: Int): Instant {
        val cal = AnkiDayCalendar(zone, rolloverHour)
        return cal.endOf(cal.dayOf(now)).plus(MARGIN)
    }

    fun delayUntilNextClose(now: Instant, zone: ZoneId, rolloverHour: Int): Duration =
        Duration.between(now, nextClose(now, zone, rolloverHour)).coerceAtLeast(Duration.ZERO)

    private fun Duration.coerceAtLeast(min: Duration) = if (this < min) min else this
}
