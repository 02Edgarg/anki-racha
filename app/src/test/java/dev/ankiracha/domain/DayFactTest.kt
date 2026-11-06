package dev.ankiracha.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DayFactTest {

    @Test fun `estudiado gana si cualquier fuente lo dice`() {
        val a = DayFact(day(1), studied = false, cardsDone = 0)
        val b = DayFact(day(1), studied = true, cardsDone = 8)
        assertTrue(a.mergedWith(b).studied)
        assertTrue(b.mergedWith(a).studied)
        assertEquals(8, a.mergedWith(b).cardsDone)
    }

    @Test fun `la fusion nunca quita estudio ni completo`() {
        val a = DayFact(day(1), studied = true, complete = true, cardsDone = 30)
        val b = DayFact(day(1), studied = false, complete = false, cardsDone = 5)
        val m = a.mergedWith(b)
        assertTrue(m.studied)
        assertTrue(m.complete)
        assertEquals(30, m.cardsDone)
    }

    @Test fun `conserva el resultado previo`() {
        val guardado = DayFact(day(1), studied = false, previousOutcome = DayOutcome.CONGELADO)
        val nuevo = DayFact(day(1), studied = true)
        assertEquals(DayOutcome.CONGELADO, nuevo.mergedWith(guardado).previousOutcome)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `no fusiona dias distintos`() {
        DayFact(day(1), true).mergedWith(DayFact(day(2), true))
    }

    @Test fun `reglas fuera de rango se rechazan`() {
        assertFalse(runCatching { Rules(freezerCap = 0) }.isSuccess)
        assertFalse(runCatching { Rules(freezerCap = 21) }.isSuccess)
        assertFalse(runCatching { Rules(milestoneDays = 31) }.isSuccess)
        assertFalse(runCatching { Rules(rolloverHour = 24) }.isSuccess)
        assertTrue(runCatching { Rules(freezerCap = null) }.isSuccess)
    }
}
