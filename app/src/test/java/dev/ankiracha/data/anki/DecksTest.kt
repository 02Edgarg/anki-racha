package dev.ankiracha.data.anki

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DecksTest {

    private val decks = listOf(
        DeckInfo(1, "Japonés", learn = 6, review = 60, new = 20),      // 86, incluye a Kanji y Vocab
        DeckInfo(2, "Japonés::Kanji", learn = 2, review = 20, new = 5),
        DeckInfo(3, "Japonés::Kanji::N5", learn = 0, review = 4, new = 0),
        DeckInfo(4, "Japonés::Vocab", learn = 1, review = 10, new = 0),
        DeckInfo(5, "Inglés", learn = 0, review = 15, new = 5),         // 20
        DeckInfo(6, "Default", learn = 0, review = 0, new = 0),
    )

    @Test fun leeConteos() {
        assertEquals(Triple(3, 70, 20), Decks.parseCounts("[3, 70, 20]"))
        assertEquals(Triple(0, 0, 0), Decks.parseCounts("[0,0,0]"))
        assertNull(Decks.parseCounts(null))
        assertNull(Decks.parseCounts("[1,2]"))
        assertNull(Decks.parseCounts("[a,b,c]"))
    }

    @Test fun todosSumaSoloPrimerNivel() {
        assertEquals(106, Decks.pendingTotal(decks, null))
    }

    @Test fun padreIncluidoNoSeSumaConSusHijos() {
        assertEquals(86, Decks.pendingTotal(decks, setOf(1L, 2L, 3L, 4L)))
        assertEquals(106, Decks.pendingTotal(decks, setOf(1L, 2L, 5L)))
    }

    @Test fun soloSubmazos() {
        assertEquals(27 + 11, Decks.pendingTotal(decks, setOf(2L, 3L, 4L)))
        assertEquals(4, Decks.pendingTotal(decks, setOf(3L)))
        assertEquals(0, Decks.pendingTotal(decks, emptySet()))
    }

    @Test fun nombreParecidoNoEsSubmazo() {
        val d = listOf(DeckInfo(1, "Japonés", 0, 1, 0), DeckInfo(2, "Japonés 2", 0, 2, 0))
        assertEquals(3, Decks.pendingTotal(d, setOf(1L, 2L)))
        assertEquals(setOf(1L), Decks.withDescendants(d, setOf(1L)))
    }

    @Test fun agregaSubmazosParaLaBusqueda() {
        assertNull(Decks.withDescendants(decks, null))
        assertEquals(setOf(1L, 2L, 3L, 4L), Decks.withDescendants(decks, setOf(1L)))
        assertEquals(setOf(2L, 3L, 5L), Decks.withDescendants(decks, setOf(2L, 5L)))
        // Un mazo borrado en AnkiDroid deja de contar (la búsqueda queda en did:0).
        assertEquals(emptySet<Long>(), Decks.withDescendants(decks, setOf(99L)))
    }

    @Test fun armaLaBusqueda() {
        assertEquals("prop:rated=0", Decks.ratedQuery(0, null))
        assertEquals("prop:rated=-1", Decks.ratedQuery(1, null))
        assertEquals("prop:rated=-30 did:1,2,10", Decks.ratedQuery(30, setOf(10L, 2L, 1L)))
        assertEquals("prop:rated=-2 did:0", Decks.ratedQuery(2, emptySet()))
    }

    @Test(expected = IllegalArgumentException::class)
    fun diasNegativosFallan() {
        Decks.ratedQuery(-1, null)
    }
}
