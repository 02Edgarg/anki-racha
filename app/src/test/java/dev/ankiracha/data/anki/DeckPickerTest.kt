package dev.ankiracha.data.anki

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Selector de mazos de Ajustes y mazos nuevos (Fase 6). */
class DeckPickerTest {

    private val decks = listOf(
        DeckInfo(10, "Japonés::Kanji", learn = 1, review = 2, new = 3),
        DeckInfo(1, "Japonés", learn = 0, review = 30, new = 10),
        DeckInfo(3, "Inglés", learn = 0, review = 7, new = 0),
        DeckInfo(11, "Japonés::Kanji::N5", learn = 0, review = 1, new = 0),
        DeckInfo(2, "Japonés 2", learn = 0, review = 4, new = 0),
    )

    @Test fun `nombre de la seleccion`() {
        assertEquals("Todos los mazos", Decks.label(decks, null))
        assertEquals("Kanji", Decks.label(decks, setOf(10)))
        assertEquals("Japonés", Decks.label(decks, setOf(1, 10, 11)))
        assertEquals("2 mazos", Decks.label(decks, setOf(1, 3)))
        assertEquals("Ningún mazo", Decks.label(decks, emptySet()))
    }

    @Test fun `raices quitan submazos ya incluidos`() {
        assertEquals(listOf(1L), Decks.roots(decks, setOf(1, 10, 11)).map { it.id })
        // "Japonés 2" no es submazo de "Japonés".
        assertEquals(setOf(1L, 2L), Decks.roots(decks, setOf(1, 2)).map { it.id }.toSet())
    }

    @Test fun `filas en orden de arbol con profundidad e incluidos por el padre`() {
        val rows = Decks.pickerRows(decks, setOf(10))
        assertEquals(listOf("Inglés", "Japonés", "Kanji", "N5", "Japonés 2"), rows.map { it.shortName })
        assertEquals(listOf(0, 0, 1, 2, 0), rows.map { it.depth })
        val n5 = rows.first { it.id == 11L }
        assertTrue(n5.checked)
        assertTrue(n5.implied)
        val kanji = rows.first { it.id == 10L }
        assertTrue(kanji.checked)
        assertFalse(kanji.implied)
        assertFalse(rows.first { it.id == 1L }.checked)
    }

    @Test fun `elegir un padre quita a sus submazos de la lista`() {
        assertEquals(setOf(1L), Decks.toggle(decks, setOf(10, 11), 1))
    }

    @Test fun `un submazo incluido por su padre no cambia`() {
        assertEquals(setOf(1L), Decks.toggle(decks, setOf(1), 10))
    }

    @Test fun `quitar y poner un mazo`() {
        assertEquals(setOf(3L), Decks.toggle(decks, setOf(1, 3), 1))
        assertEquals(setOf(1L, 3L), Decks.toggle(decks, setOf(3), 1))
    }

    @Test fun `todos no adopta nada`() {
        assertNull(Decks.adoptNew(decks, null, null))
    }

    @Test fun `sin cambios no adopta nada`() {
        val all = decks.map { it.id }.toSet()
        assertNull(Decks.adoptNew(decks, setOf(3), all))
    }

    @Test fun `mazo nuevo entra y borrado sale`() {
        val known = setOf(1L, 3L, 10L, 11L) // el 2 es nuevo
        val a = Decks.adoptNew(decks, setOf(3, 99), known)!!
        assertEquals(setOf(3L, 2L), a.included)
        assertEquals(setOf(2L), a.added)
        assertEquals(decks.map { it.id }.toSet(), a.known)
    }

    @Test fun `seleccion sin conocidos toma los mazos actuales como base`() {
        val a = Decks.adoptNew(decks, setOf(3), null)!!
        assertEquals(setOf(3L), a.included)
        assertTrue(a.added.isEmpty())
        assertEquals(5, a.known.size)
    }

    @Test fun `sin mazos leidos no cambia la seleccion`() {
        assertNull(Decks.adoptNew(emptyList(), setOf(3), setOf(3)))
    }
}
