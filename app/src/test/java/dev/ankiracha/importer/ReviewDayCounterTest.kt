package dev.ankiracha.importer

import dev.ankiracha.domain.AnkiDayCalendar
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class ReviewDayCounterTest {

    private val oct14: LocalDate = LocalDate.of(2026, 10, 14)
    private val oct15: LocalDate = LocalDate.of(2026, 10, 15)

    private fun counter(rollover: Int = 4, zone: ZoneId = MX_ZONE) = ReviewDayCounter(AnkiDayCalendar(zone, rollover))

    @Test fun `antes de la hora de corte cuenta para el dia anterior`() {
        val c = counter()
        c.add(localMs(oct15, 3, 59), 1)
        c.add(localMs(oct15, 4, 0), 2)
        assertEquals(
            listOf(ImportedDay(oct14, 1, 1), ImportedDay(oct15, 1, 1)),
            c.result(),
        )
    }

    @Test fun `con corte a medianoche el mismo repaso cuenta para su fecha`() {
        val c = counter(rollover = 0)
        c.add(localMs(oct15, 3, 59), 1)
        assertEquals(listOf(ImportedDay(oct15, 1, 1)), c.result())
    }

    @Test fun `cuenta repasos y tarjetas distintas`() {
        val c = counter()
        listOf(1L, 2L, 1L, 3L, 1L).forEachIndexed { i, card -> c.add(localMs(oct15, 10) + i * 1000, card) }
        assertEquals(listOf(ImportedDay(oct15, reviews = 5, cards = 3)), c.result())
        assertEquals(5, c.total)
    }

    @Test fun `un dia que reaparece fuera de orden suma sus conteos`() {
        val c = counter()
        c.add(localMs(oct14), 1)
        c.add(localMs(oct15), 2)
        c.add(localMs(oct14, 13), 3)
        assertEquals(listOf(ImportedDay(oct14, 2, 2), ImportedDay(oct15, 1, 1)), c.result())
    }

    @Test fun `el dia del cambio de horario no se duplica ni se salta`() {
        // Nueva York regresa al horario de invierno el 1 nov 2026: ese día dura 25 h.
        val ny = ZoneId.of("America/New_York")
        val nov1 = LocalDate.of(2026, 11, 1)
        val c = counter(zone = ny)
        c.add(localMs(nov1, 5, zone = ny), 1)
        c.add(localMs(nov1, 23, 30, zone = ny), 2)
        c.add(localMs(nov1.plusDays(1), 3, 30, zone = ny), 3)
        c.add(localMs(nov1.plusDays(1), 4, 30, zone = ny), 4)
        assertEquals(
            listOf(ImportedDay(nov1, 3, 3), ImportedDay(nov1.plusDays(1), 1, 1)),
            c.result(),
        )
    }

    @Test fun `sin repasos no hay dias`() {
        assertEquals(emptyList<ImportedDay>(), counter().result())
    }
}
