package dev.ankiracha.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Reglas de la sección 5 y estados de la flama de la sección 6. */
class StreakEngineRulesTest {

    // ---------- Tabla de ejemplos de la sección 5 ----------

    @Test fun `racha llega a 5 sin terminar todo da 1 congelador`() {
        val r = run(studied(1..5), today = 6)
        assertEquals(5, r.state.streak)
        assertEquals(1, r.state.freezers)
        assertEquals(1, r.events(EventType.CONGELADOR_GANADO, Motivo.HITO).size)
    }

    @Test fun `racha llega a 5 y ese dia termino todo da 2 congeladores`() {
        val r = run(studied(1..4) + complete(5), today = 6)
        assertEquals(5, r.state.streak)
        assertEquals(2, r.state.freezers)
    }

    @Test fun `dos dias terminando todo con racha en 3 da 2 congeladores`() {
        val r = run(complete(1, 2) + studied(3), today = 4)
        assertEquals(3, r.state.streak)
        assertEquals(2, r.state.freezers)
        assertEquals(2, r.events(EventType.CONGELADOR_GANADO, Motivo.TERMINAR_TODO).size)
    }

    @Test fun `racha en 10 sin terminar todo nunca da 2 congeladores`() {
        val r = run(studied(1..10), today = 11)
        assertEquals(10, r.state.streak)
        assertEquals(2, r.state.freezers)
        assertEquals(listOf(day(5), day(10)), r.events(EventType.CONGELADOR_GANADO, Motivo.HITO).map { it.date })
    }

    @Test fun `racha en 10 terminando todo en 3 dias da 5 congeladores`() {
        val r = run(studied(1, 2, 4, 5, 7, 8, 9) + complete(3, 6, 10), today = 11)
        assertEquals(10, r.state.streak)
        assertEquals(5, r.state.freezers)
    }

    @Test fun `dia congelado no cuenta para hitos ni para completo`() {
        // Días 1–5: hito (1 congelador). Día 6 congelado. Días 7–10: racha 9, aún sin hito.
        val r = run(studied(1..5) + studied(7..10), today = 11)
        assertEquals(DayOutcome.CONGELADO, r.outcomeOf(6))
        assertEquals(9, r.state.streak)
        assertEquals(0, r.state.freezers)
        assertEquals(1, r.events(EventType.CONGELADOR_GANADO).size)

        // El día 11 la racha llega a 10: ahora sí hay hito.
        val r2 = run(studied(1..5) + studied(7..11), today = 12)
        assertEquals(10, r2.state.streak)
        assertEquals(1, r2.state.freezers)
    }

    // ---------- Días sin estudio ----------

    @Test fun `dia sin estudio con congelador conserva la racha`() {
        val r = run(studied(1..5), today = 7)
        assertEquals(DayOutcome.CONGELADO, r.outcomeOf(6))
        assertEquals(5, r.state.streak)
        assertEquals(0, r.state.freezers)
        assertEquals(1, r.events(EventType.CONGELADOR_GASTADO).size)
    }

    @Test fun `dia sin estudio sin congeladores reinicia la racha`() {
        val r = run(studied(1..3), today = 5)
        assertEquals(DayOutcome.SIN_ESTUDIO, r.outcomeOf(4))
        assertEquals(0, r.state.streak)
        assertEquals(FlameState.SIN_RACHA, r.state.flame)
        val broken = r.events(EventType.RACHA_ROTA).single()
        assertEquals(day(4), broken.date)
    }

    @Test fun `varios dias sin estudio gastan un congelador por dia y luego rompen`() {
        // Hito + completo el día 5 → 2 congeladores.
        val facts = studied(1..4) + complete(5)
        val dosDias = run(facts, today = 8)
        assertEquals(listOf(DayOutcome.CONGELADO, DayOutcome.CONGELADO), listOf(dosDias.outcomeOf(6), dosDias.outcomeOf(7)))
        assertEquals(5, dosDias.state.streak)
        assertEquals(0, dosDias.state.freezers)

        val tresDias = run(facts, today = 9)
        assertEquals(DayOutcome.SIN_ESTUDIO, tresDias.outcomeOf(8))
        assertEquals(0, tresDias.state.streak)
        assertEquals(2, tresDias.events(EventType.CONGELADOR_GASTADO).size)
        assertEquals(1, tresDias.events(EventType.RACHA_ROTA).size)
    }

    @Test fun `con racha en 0 no se gastan congeladores`() {
        // 1 congelador: se gasta el día 6 y el día 7 rompe la racha.
        // Después, los días sin estudio con racha 0 no deben gastar nada.
        val r = run(studied(1..5), today = 12)
        assertEquals(DayOutcome.CONGELADO, r.outcomeOf(6))
        assertEquals(DayOutcome.SIN_ESTUDIO, r.outcomeOf(7))
        (8..11).forEach { assertEquals(DayOutcome.SIN_ESTUDIO, r.outcomeOf(it)) }
        assertEquals(1, r.events(EventType.CONGELADOR_GASTADO).size)
        assertEquals(1, r.events(EventType.RACHA_ROTA).size)
    }

    @Test fun `racha rota y vuelta a hitos otorga el hito de nuevo`() {
        // Racha 1–5 (hito), 6 congelado, 7 rompe. Nueva racha 8–12 llega otra vez a 5.
        val r = run(studied(1..5) + studied(8..12), today = 13)
        assertEquals(5, r.state.streak)
        assertEquals(1, r.state.freezers)
        assertEquals(listOf(day(5), day(12)), r.events(EventType.CONGELADOR_GANADO, Motivo.HITO).map { it.date })
        assertEquals(5, r.state.longestStreak)
    }

    // ---------- Tope ----------

    @Test fun `ganar con el tope lleno pierde el congelador y lo registra`() {
        val r = run(studied(1..10), today = 11, rules = Rules(freezerCap = 1))
        assertEquals(1, r.state.freezers)
        val lost = r.events(EventType.CONGELADOR_PERDIDO).single()
        assertEquals(day(10), lost.date)
        assertEquals(Motivo.HITO, lost.motivo)
    }

    @Test fun `tope por defecto es 5`() {
        val r = run(complete(*(1..8).toList().toIntArray()), today = 9)
        // 8 completos + hito en 5 = 9 ganados; solo caben 5.
        assertEquals(5, r.state.freezers)
        assertEquals(4, r.events(EventType.CONGELADOR_PERDIDO).size)
    }

    @Test fun `sin tope acumula todo`() {
        val r = run(complete(*(1..8).toList().toIntArray()), today = 9, rules = Rules(freezerCap = null))
        assertEquals(9, r.state.freezers)
        assertTrue(r.events(EventType.CONGELADOR_PERDIDO).isEmpty())
    }

    // ---------- Ajustes ----------

    @Test fun `dias por hito configurables`() {
        val r = run(studied(1..9), today = 10, rules = Rules(milestoneDays = 3))
        assertEquals(3, r.state.freezers)
    }

    @Test fun `congelador por terminar todo se puede apagar`() {
        val r = run(complete(1, 2, 3), today = 4, rules = Rules(completeBonus = false))
        assertEquals(0, r.state.freezers)
    }

    @Test fun `completo sin estudio no da congelador`() {
        val r = run(studied(1) + DayFact(day(2), studied = false, complete = true), today = 3)
        assertEquals(0, r.state.freezers)
        assertEquals(DayOutcome.SIN_ESTUDIO, r.outcomeOf(2))
    }

    @Test fun `importacion arranca con 0 congeladores`() {
        val rules = Rules(freezerAwardsStart = day(13))
        val imported = run(studied(1..12), today = 13, rules = rules)
        assertEquals(12, imported.state.streak)
        assertEquals(0, imported.state.freezers)
        assertTrue(imported.events(EventType.CONGELADOR_GANADO).isEmpty())

        // Desde la fecha de inicio sí se otorgan: día 15 = racha 15 = hito.
        val later = run(studied(1..15), today = 16, rules = rules)
        assertEquals(1, later.state.freezers)
        assertEquals(day(15), later.events(EventType.CONGELADOR_GANADO).single().date)
    }

    // ---------- Hoy y estados de la flama ----------

    @Test fun `sin historial la flama esta sin racha`() {
        val r = run(emptyList(), today = 1)
        assertEquals(0, r.state.streak)
        assertEquals(0, r.state.freezers)
        assertEquals(FlameState.SIN_RACHA, r.state.flame)
        assertTrue(r.resolutions.isEmpty())
        assertEquals(null, r.state.lastClosedDay)
    }

    @Test fun `hoy sin estudio muestra la racha de ayer apagada`() {
        val r = run(studied(1..3), today = 4)
        assertEquals(3, r.state.streak)
        assertFalse(r.state.studiedToday)
        assertEquals(FlameState.APAGADA, r.state.flame)
        assertEquals(day(3), r.state.lastClosedDay)
    }

    @Test fun `estudiar hoy enciende la flama y suma 1`() {
        val r = run(studied(1..4), today = 4)
        assertEquals(4, r.state.streak)
        assertTrue(r.state.studiedToday)
        assertEquals(20, r.state.cardsToday)
        assertEquals(FlameState.ENCENDIDA, r.state.flame)
        // Hoy no se guarda como día cerrado.
        assertEquals(3, r.resolutions.size)
    }

    @Test fun `terminar todo hoy da flama completa y congelador inmediato`() {
        val r = run(studied(1..3) + complete(4), today = 4)
        assertEquals(FlameState.COMPLETA, r.state.flame)
        assertEquals(1, r.state.freezers)
        assertEquals(day(4), r.eventsSince(day(4)).single().date)
    }

    @Test fun `ayer congelado y hoy sin estudio muestra flama congelada`() {
        val r = run(studied(1..5), today = 7)
        assertTrue(r.state.frozenYesterday)
        assertEquals(FlameState.CONGELADA, r.state.flame)

        // Si hoy estudia, la flama se enciende y la racha sube a 6.
        val r2 = run(studied(1..5) + studied(7), today = 7)
        assertEquals(FlameState.ENCENDIDA, r2.state.flame)
        assertEquals(6, r2.state.streak)
    }

    @Test fun `hoy sin estudio no gasta congelador ni rompe la racha`() {
        val r = run(studied(1..5), today = 6)
        assertEquals(1, r.state.freezers)
        assertEquals(5, r.state.streak)
        assertTrue(r.events(EventType.CONGELADOR_GASTADO).isEmpty())
    }

    @Test fun `racha mas larga se conserva tras romperse`() {
        val r = run(studied(1..7) + studied(12..13), today = 14, rules = Rules(freezerCap = 1))
        assertEquals(2, r.state.streak)
        assertEquals(7, r.state.longestStreak)
    }
}
