package dev.ankiracha.domain

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Calendario de "días de Anki".
 *
 * Un día de Anki empieza a la hora de corte ([rolloverHour], 4:00 por defecto) en la zona
 * del teléfono. Estudiar entre 0:00 y la hora de corte cuenta para el día anterior.
 *
 * Se trabaja con la hora local de reloj (no con múltiplos de 24 h), así que los cambios de
 * horario de verano no duplican ni saltan días: un día puede durar 23 o 25 horas.
 */
class AnkiDayCalendar(val zone: ZoneId, val rolloverHour: Int) {

    init {
        require(rolloverHour in 0..23) { "La hora de corte debe estar entre 0 y 23" }
    }

    /** Día de Anki al que pertenece [instant]. */
    fun dayOf(instant: Instant): LocalDate {
        val local = instant.atZone(zone).toLocalDateTime()
        val date = local.toLocalDate()
        return if (local.hour < rolloverHour) date.minusDays(1) else date
    }

    /** Instante en que empieza [day]. Si la hora de corte cae en un hueco de DST, se recorre hacia adelante. */
    fun startOf(day: LocalDate): Instant = day.atTime(rolloverHour, 0).atZone(zone).toInstant()

    /** Instante en que termina [day] (exclusivo) = inicio del día siguiente. */
    fun endOf(day: LocalDate): Instant = startOf(day.plusDays(1))
}
