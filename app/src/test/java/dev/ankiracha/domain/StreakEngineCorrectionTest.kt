package dev.ankiracha.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Corrección de días cerrados (Fase 0, decisión 3) e idempotencia del motor. */
class StreakEngineCorrectionTest {

    @Test fun `dia congelado corregido devuelve el congelador y sube la racha`() {
        // Días 1–5 estudiados (hito), día 6 sin datos, hoy = 7.
        val antes = studied(1..5)
        val primero = run(antes, today = 7)
        assertEquals(DayOutcome.CONGELADO, primero.outcomeOf(6))
        assertEquals(0, primero.state.freezers)
        assertEquals(5, primero.state.streak)

        // AnkiDroid sincroniza: el día 6 sí se estudió en escritorio.
        val despues = persisted(antes, primero) + studied(6)
        val segundo = run(despues, today = 7)

        assertEquals(DayOutcome.ESTUDIADO, segundo.outcomeOf(6))
        assertEquals(6, segundo.state.streak)
        assertEquals(1, segundo.state.freezers)
        val correccion = segundo.events(EventType.CORRECCION, Motivo.CORRECCION_SYNC).single()
        assertEquals(day(6), correccion.date)
        assertEquals(1, correccion.freezersDelta)
        assertEquals("CONGELADO→ESTUDIADO", correccion.detail)
    }

    @Test fun `racha rota se reconstruye al corregir`() {
        val antes = studied(1..3)
        val primero = run(antes, today = 5)
        assertEquals(DayOutcome.SIN_ESTUDIO, primero.outcomeOf(4))
        assertEquals(0, primero.state.streak)

        val segundo = run(persisted(antes, primero) + studied(4), today = 5)
        assertEquals(DayOutcome.ESTUDIADO, segundo.outcomeOf(4))
        assertEquals(4, segundo.state.streak)
        assertEquals(FlameState.APAGADA, segundo.state.flame)
        assertEquals("SIN_ESTUDIO→ESTUDIADO", segundo.events(EventType.CORRECCION).single().detail)
    }

    @Test fun `correccion con tope lleno pierde el congelador devuelto`() {
        val rules = Rules(freezerCap = 1)
        // 1–5: hito → 1 (tope). 6: congelado → 0. 7: completo → 1. Hoy = 8.
        val antes = studied(1..5) + complete(7)
        val primero = run(antes, today = 8, rules = rules)
        assertEquals(DayOutcome.CONGELADO, primero.outcomeOf(6))
        assertEquals(1, primero.state.freezers)
        assertEquals(6, primero.state.streak)

        // El día 6 sí se estudió: el congelador no se gastó, así que el del día 7 ya no cabe.
        val segundo = run(persisted(antes, primero) + studied(6), today = 8, rules = rules)
        assertEquals(1, segundo.state.freezers)
        assertEquals(7, segundo.state.streak)
        val perdido = segundo.events(EventType.CONGELADOR_PERDIDO).single()
        assertEquals(day(7), perdido.date)
        assertEquals(Motivo.TERMINAR_TODO, perdido.motivo)
        assertEquals(1, segundo.events(EventType.CORRECCION).size)
    }

    @Test fun `dia congelado fuera de la ventana de correccion se respeta`() {
        // Día 6 congelado. Hoy = 9: la ventana cubre 7 y 8; el 6 ya quedó fijo.
        val antes = studied(1..5) + studied(7, 8)
        val primero = run(antes, today = 9)
        assertEquals(DayOutcome.CONGELADO, primero.outcomeOf(6))

        val segundo = run(persisted(antes, primero) + studied(6), today = 9)
        assertEquals(DayOutcome.CONGELADO, segundo.outcomeOf(6))
        assertEquals(primero.state, segundo.state)
        assertTrue(segundo.events(EventType.CORRECCION).isEmpty())
    }

    @Test fun `dia congelado dentro de la ventana se corrige hasta 2 dias despues`() {
        // Día 6 congelado; hoy = 8 → la ventana cubre 6 y 7.
        val antes = studied(1..5) + studied(7)
        val primero = run(antes, today = 8)
        val segundo = run(persisted(antes, primero) + studied(6), today = 8)
        assertEquals(DayOutcome.ESTUDIADO, segundo.outcomeOf(6))
        assertEquals(7, segundo.state.streak)
    }

    @Test fun `dia sin estudio antiguo se repara al importar`() {
        // La regla de fusión dice que un día es estudiado si cualquier fuente lo dice;
        // solo los congelados quedan fijos fuera de la ventana.
        val antes = studied(1..3) + studied(5..8)
        val primero = run(antes, today = 9)
        assertEquals(DayOutcome.SIN_ESTUDIO, primero.outcomeOf(4))
        assertEquals(4, primero.state.streak)

        val segundo = run(persisted(antes, primero) + studied(4), today = 9)
        assertEquals(8, segundo.state.streak)
        assertEquals(1, segundo.state.freezers) // hito en el día 5 de la racha reconstruida
    }

    // ---------- Idempotencia ----------

    @Test fun `correr dos veces con los mismos datos da el mismo resultado`() {
        val facts = studied(1..4) + complete(5) + studied(8..12)
        val a = run(facts, today = 13)
        val b = run(facts, today = 13)
        assertEquals(a, b)
    }

    @Test fun `guardar el resultado y recalcular no cambia nada ni genera correcciones`() {
        val facts = studied(1..4) + complete(5) + studied(8..12) + complete(13)
        val primero = run(facts, today = 13)
        var actuales = persisted(facts, primero)
        repeat(3) {
            val otra = run(actuales, today = 13)
            assertEquals(primero.state, otra.state)
            assertEquals(primero.resolutions, otra.resolutions)
            assertEquals(primero.events.map { it.key }, otra.events.map { it.key })
            assertTrue(otra.events(EventType.CORRECCION).isEmpty())
            actuales = persisted(actuales, otra)
        }
    }

    @Test fun `las claves de eventos son unicas`() {
        val facts = studied(1..4) + complete(5) + complete(6) + studied(9..20)
        val r = run(facts, today = 25, rules = Rules(freezerCap = 2))
        val keys = r.events.map { it.key }
        assertEquals(keys.size, keys.toSet().size)
    }

    @Test fun `dias duplicados de varias fuentes se fusionan`() {
        val muestreo = DayFact(day(1), studied = false, cardsDone = 0)
        val api = DayFact(day(1), studied = true, cardsDone = 12)
        val r = run(listOf(muestreo, api), today = 1)
        assertEquals(1, r.state.streak)
        assertEquals(12, r.state.cardsToday)
    }
}
