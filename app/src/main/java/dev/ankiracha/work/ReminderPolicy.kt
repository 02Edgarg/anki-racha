package dev.ankiracha.work

import dev.ankiracha.data.Settings
import dev.ankiracha.data.anki.AnkiStatus
import dev.ankiracha.domain.AnkiDayCalendar
import dev.ankiracha.domain.StreakState
import dev.ankiracha.text.Plurals
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/**
 * Aviso "la flama sigue apagada" (sección 10). Kotlin puro.
 *
 * El aviso pertenece a un **día de Anki**: con corte a las 4:00, un aviso a las 21:00 es del
 * mismo día; uno a la 1:00 cae en la madrugada siguiente, que todavía es el mismo día de Anki.
 *
 * Solo se manda dentro de una ventana de [WINDOW] después de la hora elegida (y antes del
 * cierre del día): si el teléfono estuvo dormido y la revisión llega tarde, ya no avisa a la
 * madrugada.
 */
object ReminderPolicy {

    val WINDOW: Duration = Duration.ofHours(2)

    /** Instante del aviso dentro del día de Anki [day]. */
    fun reminderAt(day: LocalDate, zone: ZoneId, rolloverHour: Int, hour: Int, minute: Int): Instant {
        val time = LocalTime.of(hour, minute)
        // Antes de la hora de corte = madrugada del día de calendario siguiente.
        val date = if (hour < rolloverHour) day.plusDays(1) else day
        return date.atTime(time).atZone(zone).toInstant()
    }

    /** Próximo aviso a partir de [now]: el de hoy si no ha pasado, si no el de mañana. */
    fun nextAt(now: Instant, zone: ZoneId, rolloverHour: Int, hour: Int, minute: Int): Instant {
        val today = AnkiDayCalendar(zone, rolloverHour).dayOf(now)
        val todayAt = reminderAt(today, zone, rolloverHour, hour, minute)
        return if (todayAt.isAfter(now)) todayAt else reminderAt(today.plusDays(1), zone, rolloverHour, hour, minute)
    }

    fun delayUntilNext(now: Instant, zone: ZoneId, rolloverHour: Int, hour: Int, minute: Int): Duration =
        Duration.between(now, nextAt(now, zone, rolloverHour, hour, minute))

    /** Texto del aviso. */
    data class Reminder(val day: LocalDate, val title: String, val text: String)

    /**
     * ¿Hay que avisar ahora? Sí, si el aviso está activado, la lectura de AnkiDroid fue
     * correcta, hay racha que perder (> 0), hoy no se ha estudiado, no se avisó ya hoy y
     * [now] está dentro de la ventana del aviso.
     */
    fun decide(settings: Settings, status: AnkiStatus?, state: StreakState?, now: Instant, zone: ZoneId): Reminder? {
        if (!settings.reminderEnabled || !settings.onboarded) return null
        if (status != AnkiStatus.OK || state == null) return null
        if (state.studiedToday || state.streak == 0) return null
        if (settings.reminderLastDay == state.today) return null

        val rules = settings.toRules()
        val cal = AnkiDayCalendar(zone, rules.rolloverHour)
        val start = reminderAt(state.today, zone, rules.rolloverHour, settings.reminderHour, settings.reminderMinute)
        val end = minOf(start.plus(WINDOW), cal.endOf(state.today))
        if (now.isBefore(start) || !now.isBefore(end)) return null

        return Reminder(state.today, TITLE, text(state, rules.rolloverHour))
    }

    const val TITLE = "¡Te falta tu racha de hoy!"

    fun text(state: StreakState, rolloverHour: Int): String {
        val days = Plurals.days(state.streak)
        val limit = "Repasa antes de las $rolloverHour:00"
        return when (state.freezers) {
            0 -> "$limit para no perder tu racha de $days."
            1 -> "$limit o se gastará tu último congelador (racha de $days)."
            else -> "$limit o se gastará 1 de tus ${state.freezers} congeladores (racha de $days)."
        }
    }
}
