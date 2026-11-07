package dev.ankiracha.widget

import dev.ankiracha.data.Settings
import dev.ankiracha.data.anki.AnkiStatus
import dev.ankiracha.domain.DayFact
import dev.ankiracha.domain.StreakEngine
import dev.ankiracha.domain.StreakResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class WidgetInputsTest {

    private val zone = ZoneId.of("America/Mexico_City")
    private val today = LocalDate.of(2026, 11, 6)
    private val ok = Settings(onboarded = true, lastStatus = AnkiStatus.OK, lastPending = 106, lastSyncAtMs = 1L)

    /** Racha de 3 (días −3…−1) y, si [studiedToday], hoy también. Calculado a las 20:58. */
    private fun snapshot(studiedToday: Boolean = false, completeToday: Boolean = false, at: LocalDate = today): StreakResult {
        val days = (1..3L).map { DayFact(at.minusDays(it), studied = true, cardsDone = 30) } +
            listOfNotNull(if (studiedToday) DayFact(at, studied = true, complete = completeToday, cardsDone = 62) else null)
        return StreakEngine.compute(days, ok.toRules(), at.atTime(20, 58).atZone(zone).toInstant(), zone)
    }

    @Test fun `estado normal sin problema`() {
        val input = WidgetInputs.from(ok, snapshot(), today)
        assertNull(input.problem)
        assertEquals(3, input.state!!.streak)
        assertEquals(106, input.pending)
        assertEquals("Todos los mazos", input.scopeLabel)
        assertEquals(5, input.freezerCap)
        assertEquals(4, input.rolloverHour)
        assertEquals(WidgetVisual.APAGADA, WidgetModels.build(input).visual)
    }

    @Test fun `sin onboarding pide abrir la app`() {
        val input = WidgetInputs.from(Settings(), null, today)
        assertEquals("Abre Anki Racha", input.problem!!.title)
    }

    @Test fun `ultimo estado con API apagada usa el texto de StatusText`() {
        val s = ok.copy(lastStatus = AnkiStatus.API_DISABLED)
        val m = WidgetModels.build(WidgetInputs.from(s, snapshot(), today))
        assertEquals(WidgetVisual.ERROR, m.visual)
        assertEquals("Activa la API de AnkiDroid", m.problem!!.title)
        assertEquals("Toca para arreglarlo", m.problem!!.detail)
    }

    @Test fun `cada causa tiene su texto`() {
        mapOf(
            AnkiStatus.NOT_INSTALLED to "Instala AnkiDroid",
            AnkiStatus.NO_PERMISSION to "Permite leer tus mazos",
        ).forEach { (status, title) ->
            val input = WidgetInputs.from(ok.copy(lastStatus = status), snapshot(), today)
            assertEquals(title, input.problem!!.title)
        }
    }

    @Test fun `AnkiDroid sin responder con datos guardados muestra la racha`() {
        val input = WidgetInputs.from(ok.copy(lastStatus = AnkiStatus.UNAVAILABLE), snapshot(), today)
        assertNull(input.problem)
        assertEquals(snapshot().state, input.state)
    }

    @Test fun `AnkiDroid sin responder y sin datos es error`() {
        val input = WidgetInputs.from(ok.copy(lastStatus = AnkiStatus.UNAVAILABLE, lastSyncAtMs = null), null, today)
        assertEquals("AnkiDroid no respondió", input.problem!!.title)
    }

    @Test fun `onboarding hecho pero sin sincronizacion correcta`() {
        val input = WidgetInputs.from(ok.copy(lastSyncAtMs = null), null, today)
        assertEquals("Sin datos todavía", input.problem!!.title)
    }

    @Test fun `congelador ganado hoy se marca con borde dorado`() {
        // Racha 3 → hoy 4 y completo: +1 por terminar todo (el hito de 5 no llega).
        val s = ok.copy(lastPending = 0, freezerAwardsStart = null)
        val m = WidgetModels.build(WidgetInputs.from(s, snapshot(studiedToday = true, completeToday = true), today))
        assertEquals(WidgetVisual.COMPLETA, m.visual)
        assertEquals("Todo listo", m.headerRight)
        assertEquals(listOf(FreezerSlot.NUEVO, FreezerSlot.VACIO, FreezerSlot.VACIO, FreezerSlot.VACIO, FreezerSlot.VACIO), m.slots)
    }

    @Test fun `snapshot de ayer se ve como estado viejo`() {
        val old = snapshot(studiedToday = true, at = today.minusDays(1))
        val m = WidgetModels.build(WidgetInputs.from(ok, old, today))
        assertTrue(m.stale)
        assertEquals(WidgetVisual.APAGADA, m.visual)
        assertEquals(4, m.streak)
    }

    @Test fun `alcance segun mazos incluidos`() {
        assertEquals("Todos los mazos", WidgetInputs.scopeLabel(null))
        assertEquals("1 mazo", WidgetInputs.scopeLabel(setOf(1L)))
        assertEquals("2 mazos", WidgetInputs.scopeLabel(setOf(1L, 2L)))
    }

    @Test fun `tope y hora de corte salen de los ajustes`() {
        val s = ok.copy(freezerCap = null, rolloverHour = 0)
        val m = WidgetModels.build(WidgetInputs.from(s, snapshot(), today))
        assertEquals("Termina antes de medianoche", m.subline)
        assertNull(m.slotsOverflow)
        assertEquals("0 congeladores", m.freezersText)
    }

    @Test fun `nombre guardado de la seleccion de mazos`() {
        assertEquals("Kanji", WidgetInputs.scopeLabel(setOf(10L), "Kanji"))
        assertEquals("Todos los mazos", WidgetInputs.scopeLabel(null, "Kanji"))
        assertEquals("2 mazos", WidgetInputs.scopeLabel(setOf(1L, 2L), null))
    }
}
