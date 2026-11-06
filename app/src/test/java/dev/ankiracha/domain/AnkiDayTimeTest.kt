package dev.ankiracha.domain

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset

/** Hora de corte, horario de verano y reloj movido hacia atrás. */
class AnkiDayTimeTest {

    private val ny: ZoneId = ZoneId.of("America/New_York")

    private fun at(zone: ZoneId, y: Int, m: Int, d: Int, h: Int, min: Int = 0) =
        LocalDateTime.of(y, m, d, h, min).atZone(zone).toInstant()

    // ---------- Hora de corte ----------

    @Test fun `estudiar entre 0 y 4 cuenta para el dia anterior`() {
        val cal = AnkiDayCalendar(MX, 4)
        assertEquals(LocalDate.of(2026, 11, 5), cal.dayOf(at(MX, 2026, 11, 6, 0, 30)))
        assertEquals(LocalDate.of(2026, 11, 5), cal.dayOf(at(MX, 2026, 11, 6, 3, 59)))
        assertEquals(LocalDate.of(2026, 11, 6), cal.dayOf(at(MX, 2026, 11, 6, 4, 0)))
        assertEquals(LocalDate.of(2026, 11, 6), cal.dayOf(at(MX, 2026, 11, 6, 23, 59)))
    }

    @Test fun `hora de corte en 0 usa el dia calendario`() {
        val cal = AnkiDayCalendar(MX, 0)
        assertEquals(LocalDate.of(2026, 11, 6), cal.dayOf(at(MX, 2026, 11, 6, 0, 0)))
    }

    @Test fun `el motor cierra el dia anterior solo despues de la hora de corte`() {
        val facts = studied(1..3)
        // Día 4 a las 3:00: todavía es el día 3 de Anki → el día 3 cuenta como hoy (encendida).
        val madrugada = StreakEngine.compute(facts, Rules(), at(MX, 2026, 10, 4, 3), MX)
        assertEquals(day(3), madrugada.state.today)
        assertEquals(FlameState.ENCENDIDA, madrugada.state.flame)
        // Día 4 a las 4:00: ya es el día 4 de Anki.
        val corte = StreakEngine.compute(facts, Rules(), at(MX, 2026, 10, 4, 4), MX)
        assertEquals(day(4), corte.state.today)
        assertEquals(FlameState.APAGADA, corte.state.flame)
    }

    @Test fun `mexico city no tiene horario de verano`() {
        val cal = AnkiDayCalendar(MX, 4)
        val d = LocalDate.of(2026, 4, 5)
        assertEquals(Duration.ofHours(24), Duration.between(cal.startOf(d), cal.endOf(d)))
        assertEquals(ZoneOffset.ofHours(-6), MX.rules.getOffset(cal.startOf(d)))
    }

    // ---------- Horario de verano (zona con DST) ----------

    @Test fun `dia de inicio de horario de verano dura 23 horas`() {
        val cal = AnkiDayCalendar(ny, 4)
        val d = LocalDate.of(2026, 3, 7) // el salto 2:00 → 3:00 es el 8 de marzo, dentro de este día de Anki
        assertEquals(Duration.ofHours(23), Duration.between(cal.startOf(d), cal.endOf(d)))
        assertEquals(d, cal.dayOf(at(ny, 2026, 3, 8, 3, 30)))
    }

    @Test fun `dia de fin de horario de verano dura 25 horas y la 1_30 repetida es del mismo dia`() {
        val cal = AnkiDayCalendar(ny, 4)
        val d = LocalDate.of(2026, 10, 31) // el regreso 2:00 → 1:00 es el 1 de noviembre
        assertEquals(Duration.ofHours(25), Duration.between(cal.startOf(d), cal.endOf(d)))
        val local = LocalDateTime.of(2026, 11, 1, 1, 30)
        val primera = local.atZone(ny).withEarlierOffsetAtOverlap().toInstant()
        val segunda = local.atZone(ny).withLaterOffsetAtOverlap().toInstant()
        assertEquals(Duration.ofHours(1), Duration.between(primera, segunda))
        assertEquals(d, cal.dayOf(primera))
        assertEquals(d, cal.dayOf(segunda))
    }

    @Test fun `la racha no se duplica ni se salta en los cambios de horario`() {
        val cal = AnkiDayCalendar(ny, 4)
        // Un repaso cada día a las 3:30 locales (antes del corte) del 6 al 11 de marzo.
        val repasos = (6..11).map { cal.dayOf(at(ny, 2026, 3, it, 3, 30)) }
        assertEquals((5..10).map { LocalDate.of(2026, 3, it) }, repasos)
        val facts = repasos.map { DayFact(it, studied = true) }
        val r = StreakEngine.compute(facts, Rules(), at(ny, 2026, 3, 11, 12), ny)
        assertEquals(LocalDate.of(2026, 3, 11), r.state.today)
        assertEquals(6, r.state.streak)
        assertEquals(6, r.resolutions.size)

        // Lo mismo alrededor del fin de horario de verano.
        val otono = (29..31).map { LocalDate.of(2026, 10, it) } + (1..2).map { LocalDate.of(2026, 11, it) }
        val r2 = StreakEngine.compute(otono.map { DayFact(it, true) }, Rules(), at(ny, 2026, 11, 2, 12), ny)
        assertEquals(5, r2.state.streak)
    }

    @Test fun `cambio de zona horaria usa la zona actual sin duplicar dias`() {
        val facts = studied(1..3)
        // Mismo instante visto desde Tijuana (−7) y desde Mexico City (−6).
        val instante = at(MX, 2026, 10, 4, 4, 30) // 4:30 en CDMX = 3:30 en Tijuana
        val tijuana = ZoneId.of("America/Tijuana")
        assertEquals(day(4), StreakEngine.compute(facts, Rules(), instante, MX).state.today)
        assertEquals(day(3), StreakEngine.compute(facts, Rules(), instante, tijuana).state.today)
    }

    // ---------- Reloj movido hacia atrás ----------

    @Test fun `mover la hora atras no reabre dias cerrados`() {
        val facts = studied(1..10)
        val r = run(facts, today = 8, lastClosed = day(10))
        assertEquals(day(11), r.state.today)
        assertEquals(10, r.state.streak)
        assertEquals(10, r.resolutions.size)
    }

    @Test fun `los datos con fecha futura se ignoran`() {
        val r = run(studied(1..3) + studied(9), today = 4)
        assertEquals(3, r.state.streak)
        assertEquals(3, r.resolutions.size)
    }

    @Test fun `telefono apagado varios dias se resuelve en la primera lectura`() {
        // Última lectura el día 5; la siguiente es el día 9: los días 6–8 se cierran juntos.
        val r = run(studied(1..4) + complete(5), today = 9)
        assertEquals(DayOutcome.CONGELADO, r.outcomeOf(6))
        assertEquals(DayOutcome.CONGELADO, r.outcomeOf(7))
        assertEquals(DayOutcome.SIN_ESTUDIO, r.outcomeOf(8))
        assertEquals(0, r.state.streak)
    }
}
