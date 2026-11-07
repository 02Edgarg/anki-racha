package dev.ankiracha.work

import dev.ankiracha.data.Settings
import dev.ankiracha.data.anki.AnkiStatus
import dev.ankiracha.domain.FlameState
import dev.ankiracha.domain.StreakState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Aviso de "flama apagada" (Fase 6). */
class ReminderPolicyTest {

    private val zone = ZoneId.of("America/Mexico_City")
    private val today = LocalDate.of(2026, 11, 6)
    private fun local(date: LocalDate, h: Int, m: Int = 0): Instant = date.atTime(h, m).atZone(zone).toInstant()

    private val settings = Settings(onboarded = true, reminderEnabled = true, reminderHour = 21, reminderMinute = 0)

    private fun state(
        streak: Int = 5,
        freezers: Int = 2,
        studied: Boolean = false,
        day: LocalDate = today,
    ) = StreakState(
        today = day, streak = streak, freezers = freezers, longestStreak = 104,
        studiedToday = studied, completeToday = false, cardsToday = 0, frozenYesterday = false,
        lastClosedDay = day.minusDays(1), flame = if (studied) FlameState.ENCENDIDA else FlameState.APAGADA,
    )

    private fun decide(now: Instant, s: Settings = settings, st: StreakState? = state(), status: AnkiStatus? = AnkiStatus.OK) =
        ReminderPolicy.decide(s, status, st, now, zone)

    // ---------- Horario ----------

    @Test fun `aviso de noche es del mismo dia de Anki`() {
        assertEquals(local(today, 21), ReminderPolicy.reminderAt(today, zone, 4, 21, 0))
    }

    @Test fun `aviso antes del corte cae en la madrugada siguiente`() {
        assertEquals(local(today.plusDays(1), 1, 30), ReminderPolicy.reminderAt(today, zone, 4, 1, 30))
    }

    @Test fun `proximo aviso hoy si no ha pasado y si no manana`() {
        assertEquals(local(today, 21), ReminderPolicy.nextAt(local(today, 18), zone, 4, 21, 0))
        assertEquals(local(today.plusDays(1), 21), ReminderPolicy.nextAt(local(today, 21, 5), zone, 4, 21, 0))
        // A las 2:00 del 7 todavía es el día 6 de Anki; su aviso de las 21:00 ya pasó.
        assertEquals(local(today.plusDays(1), 21), ReminderPolicy.nextAt(local(today.plusDays(1), 2), zone, 4, 21, 0))
    }

    @Test fun `espera hasta el proximo aviso`() {
        assertEquals(Duration.ofHours(3), ReminderPolicy.delayUntilNext(local(today, 18), zone, 4, 21, 0))
    }

    @Test fun `cambio de horario en Nueva York no salta el aviso`() {
        val ny = ZoneId.of("America/New_York")
        val sunday = LocalDate.of(2026, 11, 1) // fin del horario de verano a las 2:00
        val next = ReminderPolicy.nextAt(sunday.atTime(10, 0).atZone(ny).toInstant(), ny, 4, 21, 0)
        assertEquals(sunday.atTime(21, 0).atZone(ny).toInstant(), next)
    }

    // ---------- Cuándo avisar ----------

    @Test fun `avisa dentro de la ventana`() {
        val r = decide(local(today, 21, 10))
        assertNotNull(r)
        assertEquals(today, r!!.day)
        assertEquals(ReminderPolicy.TITLE, r.title)
    }

    @Test fun `antes de la hora no avisa`() {
        assertNull(decide(local(today, 20, 59)))
    }

    @Test fun `despues de la ventana ya no avisa`() {
        assertNull(decide(local(today, 23, 0)))
        assertNotNull(decide(local(today, 22, 59)))
    }

    @Test fun `la ventana termina con el dia de Anki`() {
        val s = settings.copy(reminderHour = 3, reminderMinute = 0) // 3:00 del 7; el día cierra a las 4:00
        assertNotNull(decide(local(today.plusDays(1), 3, 30), s))
        assertNull(decide(local(today.plusDays(1), 4, 30), s, state(day = today)))
    }

    @Test fun `no avisa si ya estudio, sin racha, ya aviso, apagado, error o sin onboarding`() {
        val now = local(today, 21, 30)
        assertNull(decide(now, st = state(studied = true)))
        assertNull(decide(now, st = state(streak = 0)))
        assertNull(decide(now, s = settings.copy(reminderLastDay = today)))
        assertNull(decide(now, s = settings.copy(reminderEnabled = false)))
        assertNull(decide(now, s = settings.copy(onboarded = false)))
        assertNull(decide(now, status = AnkiStatus.API_DISABLED))
        assertNull(decide(now, st = null))
    }

    @Test fun `el aviso de ayer no impide el de hoy`() {
        assertNotNull(decide(local(today, 21, 30), s = settings.copy(reminderLastDay = today.minusDays(1))))
    }

    @Test fun `texto segun congeladores`() {
        assertEquals(
            "Repasa antes de las 4:00 para no perder tu racha de 5 días.",
            ReminderPolicy.text(state(freezers = 0), 4),
        )
        assertTrue(ReminderPolicy.text(state(freezers = 1), 4).contains("tu último congelador"))
        assertTrue(ReminderPolicy.text(state(freezers = 3), 4).contains("1 de tus 3 congeladores"))
        assertTrue(ReminderPolicy.text(state(streak = 1, freezers = 0), 0).contains("racha de 1 día."))
    }
}
