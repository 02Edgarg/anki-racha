package dev.ankiracha.text

import org.junit.Assert.assertEquals
import org.junit.Test

class PluralsTest {

    @Test
    fun singularSoloParaUno() {
        assertEquals("0 días", Plurals.days(0))
        assertEquals("1 día", Plurals.days(1))
        assertEquals("2 días", Plurals.days(2))
    }

    @Test
    fun congeladoresYTarjetas() {
        assertEquals("1 congelador", Plurals.freezers(1))
        assertEquals("3 congeladores", Plurals.freezers(3))
        assertEquals("1 tarjeta", Plurals.cards(1))
        assertEquals("0 tarjetas", Plurals.cards(0))
    }

    @Test
    fun palabraSola() {
        assertEquals("DÍA", Plurals.of(1, "DÍA", "DÍAS"))
        assertEquals("DÍAS", Plurals.of(5, "DÍA", "DÍAS"))
        assertEquals("2 mazos", Plurals.count(2, "mazo", "mazos"))
    }
}
