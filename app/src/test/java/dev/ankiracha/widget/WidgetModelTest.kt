package dev.ankiracha.widget

import dev.ankiracha.domain.DayFact
import dev.ankiracha.domain.FlameState
import dev.ankiracha.domain.Rules
import dev.ankiracha.domain.StreakEngine
import dev.ankiracha.domain.StreakState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class WidgetModelTest {

    private val today = LocalDate.of(2026, 11, 6)

    private fun state(
        flame: FlameState,
        streak: Int = 3,
        freezers: Int = 3,
        cards: Int = 0,
        day: LocalDate = today,
    ) = StreakState(
        today = day,
        streak = streak,
        freezers = freezers,
        longestStreak = streak,
        studiedToday = flame == FlameState.ENCENDIDA || flame == FlameState.COMPLETA,
        completeToday = flame == FlameState.COMPLETA,
        cardsToday = cards,
        frozenYesterday = flame == FlameState.CONGELADA,
        lastClosedDay = day.minusDays(1),
        flame = flame,
    )

    private fun input(
        state: StreakState?,
        pending: Int? = 106,
        cap: Int? = 5,
        earned: Int = 0,
        problem: WidgetProblem? = null,
        rollover: Int = 4,
    ) = WidgetInput(
        state = state,
        currentDay = today,
        pending = pending,
        scopeLabel = "Todos los mazos",
        freezerCap = cap,
        rolloverHour = rollover,
        freezersEarnedToday = earned,
        problem = problem,
    )

    private val L = FreezerSlot.LLENO
    private val N = FreezerSlot.NUEVO
    private val V = FreezerSlot.VACIO

    // --- Los seis estados del diseño -------------------------------------------------

    @Test fun `apagada como en el diseno`() {
        val m = WidgetModels.build(input(state(FlameState.APAGADA, streak = 3, freezers = 3)))
        assertEquals(WidgetVisual.APAGADA, m.visual)
        assertEquals("Todos los mazos", m.headerLeft)
        assertEquals("Todos", m.headerLeftShort)
        assertEquals("106 pend.", m.headerRight)
        assertEquals(3, m.streak)
        assertEquals(listOf(L, L, L, V, V), m.slots)
        assertEquals("¡Te falta tu racha de hoy!", m.headline)
        assertEquals("Termina antes de las 4:00", m.subline)
        assertEquals("3 de 5 congeladores", m.freezersText)
        assertEquals(TapTarget.PANTALLA_TOQUE, m.tap)
        assertTrue(m.visual.animated)
    }

    @Test fun `encendida muestra tarjetas de hoy`() {
        val m = WidgetModels.build(input(state(FlameState.ENCENDIDA, streak = 4, cards = 42), pending = 64))
        assertEquals(WidgetVisual.ENCENDIDA, m.visual)
        assertEquals("64 pend.", m.headerRight)
        assertEquals("¡Racha encendida!\nYa estudiaste hoy.", m.headline)
        assertEquals("≈ 42 tarjetas hechas hoy", m.subline)
    }

    @Test fun `completa dice todo listo en dorado y marca el cubito nuevo`() {
        val m = WidgetModels.build(input(state(FlameState.COMPLETA, streak = 4, freezers = 4), pending = 0, earned = 1))
        assertEquals(WidgetVisual.COMPLETA, m.visual)
        assertEquals("Todo listo", m.headerRight)
        assertTrue(m.headerRightGold)
        assertEquals(listOf(L, L, L, N, V), m.slots)
    }

    @Test fun `congelada`() {
        val m = WidgetModels.build(input(state(FlameState.CONGELADA, freezers = 2), pending = 118))
        assertEquals(WidgetVisual.CONGELADA, m.visual)
        assertEquals(listOf(L, L, V, V, V), m.slots)
        assertEquals("Racha salvada\ncon un congelador", m.headline)
        assertTrue(m.visual.animated)
    }

    @Test fun `sin racha y sin congeladores muestra la invitacion en lugar de cubitos`() {
        val m = WidgetModels.build(input(state(FlameState.SIN_RACHA, streak = 0, freezers = 0)))
        assertEquals(WidgetVisual.SIN_RACHA, m.visual)
        assertEquals(0, m.streak)
        assertTrue(m.slots.isEmpty())
        assertEquals("Repasa hoy para empezar", m.invitation)
        assertFalse(m.visual.animated)
    }

    @Test fun `sin racha con congeladores guardados sigue mostrando los cubitos`() {
        val m = WidgetModels.build(input(state(FlameState.SIN_RACHA, streak = 0, freezers = 2)))
        assertEquals(listOf(L, L, V, V, V), m.slots)
        assertNull(m.invitation)
    }

    @Test fun `error usa el texto de la causa y el toque abre la solucion`() {
        val p = WidgetProblem("Activa la API de AnkiDroid")
        val m = WidgetModels.build(input(state(FlameState.ENCENDIDA), problem = p))
        assertEquals(WidgetVisual.ERROR, m.visual)
        assertEquals("Anki Racha", m.headerLeft)
        assertEquals("sin datos", m.headerRight)
        assertEquals(p, m.problem)
        assertEquals("Toca para arreglarlo", m.problem!!.detail)
        assertEquals(TapTarget.SOLUCION, m.tap)
        assertTrue(m.slots.isEmpty())
        assertFalse(m.visual.animated)
    }

    @Test fun `sin estado guardado es error con invitacion a configurar`() {
        val m = WidgetModels.build(input(state = null))
        assertEquals(WidgetVisual.ERROR, m.visual)
        assertEquals("Abre Anki Racha", m.problem!!.title)
        assertEquals(TapTarget.SOLUCION, m.tap)
    }

    // --- Estado de un día anterior ---------------------------------------------------

    @Test fun `estado de ayer encendido se muestra apagado con la misma racha`() {
        val old = state(FlameState.ENCENDIDA, streak = 4, cards = 42, day = today.minusDays(1))
        val m = WidgetModels.build(input(old, earned = 1))
        assertEquals(WidgetVisual.APAGADA, m.visual)
        assertEquals(4, m.streak)
        assertTrue(m.stale)
        assertEquals("¡Te falta tu racha de hoy!", m.headline)
        assertFalse(m.slots.contains(N))
    }

    @Test fun `estado de ayer con racha 0 se muestra sin racha`() {
        val old = state(FlameState.SIN_RACHA, streak = 0, freezers = 0, day = today.minusDays(2))
        val m = WidgetModels.build(input(old))
        assertEquals(WidgetVisual.SIN_RACHA, m.visual)
        assertTrue(m.stale)
    }

    // --- Cubitos y textos -------------------------------------------------------------

    @Test fun `tope menor que cinco dibuja solo esos huecos`() {
        val (slots, overflow) = WidgetModels.slots(freezers = 1, cap = 3, earnedToday = 0)
        assertEquals(listOf(L, V, V), slots)
        assertNull(overflow)
    }

    @Test fun `tope mayor que cinco agrega el total`() {
        val (slots, overflow) = WidgetModels.slots(freezers = 7, cap = 10, earnedToday = 2)
        assertEquals(listOf(L, L, L, N, N), slots)
        assertEquals("×7", overflow)
    }

    @Test fun `sin tope solo agrega el total cuando no cabe`() {
        val (slots, overflow) = WidgetModels.slots(freezers = 2, cap = null, earnedToday = 0)
        assertEquals(listOf(L, L, V, V, V), slots)
        assertNull(overflow)
        assertEquals("×8", WidgetModels.slots(freezers = 8, cap = null, earnedToday = 0).second)
        assertEquals("2 congeladores", WidgetModels.freezersText(2, null))
        assertEquals("1 congelador", WidgetModels.freezersText(1, null))
    }

    @Test fun `ganados hoy nunca rebasan los llenos`() {
        val (slots, _) = WidgetModels.slots(freezers = 1, cap = 5, earnedToday = 3)
        assertEquals(listOf(N, V, V, V, V), slots)
    }

    @Test fun `hora de corte en la frase`() {
        assertEquals("Termina antes de las 4:00", WidgetModels.deadline(4))
        assertEquals("Termina antes de medianoche", WidgetModels.deadline(0))
        assertEquals("Termina antes de la 1:00", WidgetModels.deadline(1))
        assertEquals("Termina antes de las 23:00", WidgetModels.deadline(23))
    }

    @Test fun `pendientes desconocidos`() {
        val m = WidgetModels.build(input(state(FlameState.APAGADA), pending = null))
        assertEquals("—", m.headerRight)
    }

    @Test fun `singular de dia y tarjeta`() {
        val m = WidgetModels.build(input(state(FlameState.ENCENDIDA, streak = 1, cards = 1)))
        assertEquals("DÍA", m.streakLabelShort)
        assertEquals("≈ 1 tarjeta hecha hoy", m.subline)
    }

    // --- Tamaños ----------------------------------------------------------------------

    @Test fun `tamano segun celdas`() {
        // Tamaños que reporta One UI en el S25 Ultra (6 nov 2026).
        assertEquals(WidgetSize.COMPACTO, WidgetSize.from(170f, 103f))  // 2×1
        assertEquals(WidgetSize.NORMAL, WidgetSize.from(170f, 196f))    // 2×2
        assertEquals(WidgetSize.NORMAL, WidgetSize.from(240f, 196f))    // 3×2: el amplio no cabe
        assertEquals(WidgetSize.AMPLIO, WidgetSize.from(378f, 196f))    // 4×2
        assertEquals(WidgetSize.COMPACTO, WidgetSize.from(378f, 103f))  // 4×1
        assertEquals(WidgetSize.AMPLIO, WidgetSize.from(378f, 400f))    // 4×4
    }

    // --- De punta a punta con el motor -----------------------------------------------

    @Test fun `el modelo sigue al motor`() {
        val zone = ZoneId.of("America/Mexico_City")
        val days = (1..3L).map { DayFact(today.minusDays(it), studied = true, cardsDone = 30) }
        val now = today.atTime(20, 58).atZone(zone).toInstant()

        val before = StreakEngine.compute(days, Rules(), now, zone).state
        assertEquals(WidgetVisual.APAGADA, WidgetModels.build(input(before)).visual)
        assertEquals(3, WidgetModels.build(input(before)).streak)

        val after = StreakEngine.compute(days + DayFact(today, studied = true, cardsDone = 1), Rules(), now, zone).state
        val m = WidgetModels.build(input(after))
        assertEquals(WidgetVisual.ENCENDIDA, m.visual)
        assertEquals(4, m.streak)
        assertEquals("≈ 1 tarjeta hecha hoy", m.subline)
    }

    @Test fun `encabezado corto del 2x2`() {
        assertEquals("Todos", WidgetModels.shortScope("Todos los mazos"))
        assertEquals("Kanji", WidgetModels.shortScope("Kanji"))
        assertEquals("3 mazos", WidgetModels.shortScope("3 mazos"))
        val error = WidgetModels.build(input(null))
        assertEquals("Anki Racha", error.headerLeftShort)
    }
}
