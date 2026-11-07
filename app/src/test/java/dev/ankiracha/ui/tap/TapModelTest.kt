package dev.ankiracha.ui.tap

import dev.ankiracha.data.anki.AnkiStatus
import dev.ankiracha.domain.DayFact
import dev.ankiracha.domain.DayOutcome
import dev.ankiracha.domain.EventType
import dev.ankiracha.domain.FlameState
import dev.ankiracha.domain.Motivo
import dev.ankiracha.domain.Rules
import dev.ankiracha.domain.StreakEvent
import dev.ankiracha.domain.StreakResult
import dev.ankiracha.domain.complete
import dev.ankiracha.domain.day
import dev.ankiracha.domain.persisted
import dev.ankiracha.domain.run
import dev.ankiracha.domain.studied
import dev.ankiracha.widget.FreezerSlot as Slot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TapModelTest {

    /** Eventos que aparecieron entre dos recálculos, como hace Room con "insertar o ignorar". */
    private fun newBetween(before: StreakResult?, after: StreakResult): List<StreakEvent> {
        val seenKeys = before?.events?.map { it.key }?.toSet() ?: emptySet()
        return after.events.filter { it.key !in seenKeys }
    }

    private fun input(
        result: StreakResult,
        newEvents: List<StreakEvent> = emptyList(),
        seen: TapSeen? = null,
        status: AnkiStatus? = AnkiStatus.OK,
        cap: Int? = 5,
        duration: Int = 1200,
        rollover: Int = 4,
        onboarded: Boolean = true,
    ) = TapInput(
        onboarded = onboarded,
        status = status,
        state = result.state,
        newEvents = newEvents,
        seen = seen,
        freezersEarnedToday = result.events.count {
            it.type == EventType.CONGELADOR_GANADO && it.date == result.state.today
        },
        freezerCap = cap,
        rolloverHour = rollover,
        durationMs = duration,
    )

    private fun seenOf(r: StreakResult) = TapSeen(r.state.today, r.state.studiedToday, r.state.completeToday)

    // ------------------------------------------------------------ Estado sin novedades

    @Test
    fun apagadaSinNovedadesMuestraElEstadoYAbreAnkiDroid() {
        val r = run(studied(1..3), today = 4)
        val m = TapModels.build(input(r, seen = TapSeen(day(3), true, false)))
        val s = m.scenes.single()
        assertEquals(SceneKind.STATE, s.kind)
        assertEquals(TapAnim.FLAME_OUT, s.anim)
        assertEquals(3, s.number)
        assertEquals("¡Te falta tu racha de hoy!", s.headline)
        assertEquals("Termina antes de las 4:00", s.body)
        assertEquals(1200, s.durationMs)
        assertEquals(TapExit.OpenAnkiDroid, m.exit)
    }

    @Test
    fun encendidaYaVistaNoRepiteLaCelebracion() {
        val r = run(studied(1..4), today = 4)
        val m = TapModels.build(input(r, seen = TapSeen(day(4), true, false)))
        val s = m.scenes.single()
        assertEquals(SceneKind.STATE, s.kind)
        assertEquals(TapAnim.FLAME_LIT, s.anim)
        assertEquals("¡Racha encendida!", s.headline)
    }

    @Test
    fun cincoEstadosTienenSuAnimacion() {
        val expected = mapOf(
            FlameState.APAGADA to TapAnim.FLAME_OUT,
            FlameState.ENCENDIDA to TapAnim.FLAME_LIT,
            FlameState.COMPLETA to TapAnim.FLAME_COMPLETE,
            FlameState.CONGELADA to TapAnim.FLAME_FROZEN,
            FlameState.SIN_RACHA to TapAnim.FLAME_NONE,
        )
        val base = run(studied(1..3), today = 4).state
        for ((flame, anim) in expected) {
            assertEquals(flame.name, anim, TapModels.stateScene(base.copy(flame = flame), 4).anim)
        }
    }

    @Test
    fun congeladaExplicaQueLaRachaSeSalvo() {
        // Racha 5 → 1 congelador por hito; día 6 sin estudio lo gasta; hoy es el 7.
        val r = run(studied(1..5), today = 7)
        assertEquals(FlameState.CONGELADA, r.state.flame)
        val m = TapModels.build(input(r, seen = TapSeen(day(7), false, false)))
        val s = m.scenes.single()
        assertEquals(TapAnim.FLAME_FROZEN, s.anim)
        assertEquals("Racha salvada con un congelador", s.headline)
        assertTrue(s.body!!.contains("Termina antes de las 4:00"))
    }

    @Test
    fun sinRachaInvitaAEmpezar() {
        val r = run(emptyList(), today = 4)
        val m = TapModels.build(input(r))
        assertEquals(TapAnim.FLAME_NONE, m.scenes.single().anim)
        assertEquals("Repasa hoy para empezar", m.scenes.single().headline)
        assertEquals(0, m.scenes.single().number)
    }

    @Test
    fun horaDeCorteEnTextos() {
        assertEquals("Termina antes de medianoche", TapModels.endsBefore(0))
        assertEquals("Termina antes de la 1:00", TapModels.endsBefore(1))
        assertEquals("Termina antes de la 13:00", TapModels.endsBefore(13))
        assertEquals("Termina antes de las 4:00", TapModels.endsBefore(4))
    }

    // ------------------------------------------------------------ Apagada → encendida

    @Test
    fun estudioNuevoMuestraLaTransicionDeEncender() {
        val before = run(studied(1..3), today = 4)
        val after = run(studied(1..4), today = 4)
        val m = TapModels.build(input(after, newBetween(before, after), seen = seenOf(before)))
        val s = m.scenes.single()
        assertEquals(SceneKind.LIT, s.kind)
        assertEquals(TapAnim.IGNITE, s.anim)
        assertEquals("+1 día de racha", s.chip!!.text)
        assertEquals(4, s.number)
        assertEquals("¡Encendiste la flama de hoy!", s.headline)
        assertEquals(TapSeen(day(4), true, false), m.nextSeen)
    }

    @Test
    fun primerToqueDelDiaTrasEstudiarTambienCelebra() {
        // Lo último visto fue ayer: aunque la sincronización periódica ya registró el estudio, se celebra.
        val r = run(studied(1..4), today = 4)
        val m = TapModels.build(input(r, seen = TapSeen(day(3), true, false)))
        assertEquals(SceneKind.LIT, m.scenes.single().kind)
    }

    @Test
    fun rachaNuevaDeUnDiaCambiaLaFrase() {
        val r = run(studied(4), today = 4)
        val m = TapModels.build(input(r, seen = TapSeen(day(3), false, false)))
        assertEquals("¡Empezaste una racha nueva!", m.scenes.single().headline)
    }

    // ------------------------------------------------------------ Congeladores ganados

    @Test
    fun terminarTodoMuestraCongeladorGanadoConBordeDorado() {
        val before = run(studied(1..3) + studied(4), today = 4)
        val after = run(studied(1..3) + complete(4), today = 4)
        val m = TapModels.build(input(after, newBetween(before, after), seen = seenOf(before)))
        val s = m.scenes.single()
        assertEquals(SceneKind.COMPLETE, s.kind)
        assertEquals(TapAnim.FREEZER_EARNED, s.anim)
        assertEquals("Congelador ganado", s.chip!!.text)
        assertEquals("¡Terminaste todo!", s.headline)
        assertEquals("Racha de 4 días · día completo", s.footer)
        assertEquals(listOf(Slot.NUEVO, Slot.VACIO, Slot.VACIO, Slot.VACIO, Slot.VACIO), m.stats!!.slots)
        assertEquals("1 de 5 congeladores", m.stats!!.freezerText)
    }

    @Test
    fun estudiarYTerminarTodoEnUnToqueDaDosEscenasEnOrden() {
        val before = run(studied(1..3), today = 4)
        val after = run(studied(1..3) + complete(4), today = 4)
        val m = TapModels.build(input(after, newBetween(before, after), seen = seenOf(before)))
        assertEquals(listOf(SceneKind.LIT, SceneKind.COMPLETE), m.scenes.map { it.kind })
        assertEquals(2400, m.totalMs)
    }

    @Test
    fun hitoYTerminarTodoElMismoDiaSonDosCongeladores() {
        // Ejemplo de la sección 5: racha llega a 5 y ese día terminó todo → 2 congeladores.
        val before = run(studied(1..4), today = 5)
        val after = run(studied(1..4) + complete(5), today = 5)
        val m = TapModels.build(input(after, newBetween(before, after), seen = seenOf(before)))
        assertEquals(listOf(SceneKind.LIT, SceneKind.MILESTONE, SceneKind.COMPLETE), m.scenes.map { it.kind })
        val hito = m.scenes[1]
        assertEquals("¡5 días de racha!", hito.headline)
        assertEquals(TapAnim.FREEZER_EARNED, hito.anim)
        assertEquals(listOf(Slot.NUEVO, Slot.NUEVO, Slot.VACIO, Slot.VACIO, Slot.VACIO), m.stats!!.slots)
    }

    @Test
    fun congeladorPerdidoPorTopeSeAvisa() {
        // Tope 1: el hito del día 5 da uno; terminar todo el día 6 ya no cabe.
        val rules = Rules(freezerCap = 1)
        val before = run(studied(1..5), today = 6, rules = rules)
        val after = run(studied(1..5) + complete(6), today = 6, rules = rules)
        val events = newBetween(before, after)
        assertTrue(events.any { it.type == EventType.CONGELADOR_PERDIDO })
        val m = TapModels.build(input(after, events, seen = seenOf(before), cap = 1))
        val s = m.scenes.last()
        assertEquals(SceneKind.COMPLETE, s.kind)
        assertEquals(TapAnim.FREEZER_LOST, s.anim)
        assertEquals("Tope lleno", s.chip!!.text)
        assertTrue(s.body!!.contains("se perdió"))
    }

    @Test
    fun completoSinBonoActivadoSigueCelebrandoSinChip() {
        val rules = Rules(completeBonus = false)
        val before = run(studied(1..4), today = 4, rules = rules)
        val after = run(studied(1..3) + complete(4), today = 4, rules = rules)
        val m = TapModels.build(input(after, newBetween(before, after), seen = seenOf(before)))
        val s = m.scenes.single()
        assertEquals(SceneKind.COMPLETE, s.kind)
        assertEquals(TapAnim.FLAME_COMPLETE, s.anim)
        assertNull(s.chip)
    }

    // ------------------------------------------------------------ Gastado, roto, corrección

    @Test
    fun congeladorGastadoAyerSeMuestraAlPrimerToque() {
        val before = run(studied(1..5), today = 6)   // visto el día 6, aún sin cerrar
        val after = run(studied(1..5), today = 7)    // el día 6 cerró congelado
        val m = TapModels.build(input(after, newBetween(before, after), seen = seenOf(before)))
        val s = m.scenes.single()
        assertEquals(SceneKind.FREEZER_SPENT, s.kind)
        assertEquals(TapAnim.FREEZER_SPENT, s.anim)
        assertEquals("−1 congelador", s.chip!!.text)
        assertEquals("Racha salvada", s.headline)
        assertTrue(s.body!!.contains("ayer"))
        assertEquals(5, s.number)
    }

    @Test
    fun variosDiasCongeladosSeAgrupanEnUnaEscena() {
        // Racha 10 → 2 congeladores; días 11 y 12 sin estudio; hoy 13.
        val before = run(studied(1..10), today = 11)
        val after = run(studied(1..10), today = 13)
        val m = TapModels.build(input(after, newBetween(before, after), seen = seenOf(before)))
        val s = m.scenes.single()
        assertEquals("−2 congeladores", s.chip!!.text)
        assertTrue(s.body!!.contains("2 días sin estudio"))
    }

    @Test
    fun rachaRotaDiceCuantosDiasSePerdieron() {
        val before = run(studied(1..3), today = 4)
        val after = run(studied(1..3), today = 5)
        val m = TapModels.build(input(after, newBetween(before, after), seen = seenOf(before)))
        val s = m.scenes.single()
        assertEquals(SceneKind.STREAK_BROKEN, s.kind)
        assertEquals("Se apagó tu racha de 3 días", s.headline)
        assertEquals(0, s.number)
    }

    @Test
    fun rachaRotaYEstudioNuevoCuentanLaHistoriaEnOrden() {
        val before = run(studied(1..3), today = 4)
        val after = run(studied(1..3) + studied(5), today = 5)
        val m = TapModels.build(input(after, newBetween(before, after), seen = seenOf(before)))
        assertEquals(listOf(SceneKind.STREAK_BROKEN, SceneKind.LIT), m.scenes.map { it.kind })
    }

    @Test
    fun correccionReemplazaAlCongeladorGastadoDelMismoDia() {
        // Día 6 se cerró congelado; antes de tocar el widget llegaron repasos del día 6.
        val facts = studied(1..5)
        val closed = run(facts, today = 7)
        val seenBefore = TapSeen(day(6), false, false)
        val corrected = run(persisted(facts, closed) + studied(6), today = 7)
        val events = newBetween(null, closed).filter { it.date == day(6) } + newBetween(closed, corrected)
        val m = TapModels.build(input(corrected, events, seen = seenBefore))
        val kinds = m.scenes.map { it.kind }
        assertEquals(listOf(SceneKind.CORRECTION), kinds)
        val s = m.scenes.single()
        assertEquals(TapAnim.STREAK_RESTORED, s.anim)
        assertEquals("Llegaron repasos del 6 oct", s.headline)
        assertTrue(s.body!!.contains("se devolvió el congelador"))
        assertEquals(6, s.number)
    }

    @Test
    fun correccionDeRachaRotaDiceQueSeReconstruyo() {
        val facts = studied(1..3)
        val closed = run(facts, today = 5)
        assertEquals(DayOutcome.SIN_ESTUDIO, closed.resolutions.first { it.date == day(4) }.outcome)
        val corrected = run(persisted(facts, closed) + studied(4), today = 5)
        val m = TapModels.build(input(corrected, newBetween(closed, corrected), seen = seenOf(closed)))
        val s = m.scenes.single()
        assertEquals(SceneKind.CORRECTION, s.kind)
        assertTrue(s.body!!.contains("se reconstruyó"))
    }

    @Test
    fun maximoTresEscenasPorPrioridad() {
        val ev = { type: EventType, motivo: Motivo, d: Int ->
            StreakEvent(day(d), type, motivo, 0, 1, 1, if (type == EventType.RACHA_ROTA) "Racha de 2 días" else null)
        }
        val r = run(studied(1..9) + complete(10), today = 10)
        val events = listOf(
            ev(EventType.CONGELADOR_GASTADO, Motivo.DIA_SIN_ESTUDIO, 7),
            ev(EventType.RACHA_ROTA, Motivo.DIA_SIN_ESTUDIO, 8),
            ev(EventType.CONGELADOR_GANADO, Motivo.HITO, 10),
            ev(EventType.CONGELADOR_GANADO, Motivo.TERMINAR_TODO, 10),
        )
        val m = TapModels.build(input(r, events, seen = TapSeen(day(6), true, false)))
        // Se descartan la racha rota y el gastado; queda la historia de hoy.
        assertEquals(listOf(SceneKind.LIT, SceneKind.MILESTONE, SceneKind.COMPLETE), m.scenes.map { it.kind })
    }

    @Test
    fun primerToqueSinNadaVistoIgnoraEventosViejos() {
        val r = run(studied(1..10), today = 10)
        val m = TapModels.build(input(r, r.events, seen = null))
        // El hito del día 5 no se celebra; el del día 10 (hoy) sí.
        val kinds = m.scenes.map { it.kind }
        assertEquals(listOf(SceneKind.LIT, SceneKind.MILESTONE), kinds)
        assertEquals("¡10 días de racha!", m.scenes[1].headline)
    }

    @Test
    fun eventosViejosDeUnaImportacionNoSeCelebran() {
        // Hoy es el día 30; la importación trajo un congelador gastado del día 6.
        val r = run(studied(1..30), today = 30)
        val old = StreakEvent(day(6), EventType.CONGELADOR_GASTADO, Motivo.DIA_SIN_ESTUDIO, -1, 5, 0)
        val m = TapModels.build(input(r, listOf(old), seen = TapSeen(day(29), true, false)))
        assertEquals(listOf(SceneKind.LIT), m.scenes.map { it.kind })
        assertTrue(m.consumeEvents)
    }

    // ------------------------------------------------------------ Tiempos

    @Test
    fun duracionCeroAbreAnkiDroidSinPantallaYConsumeEventos() {
        val before = run(studied(1..3), today = 4)
        val after = run(studied(1..4), today = 4)
        val m = TapModels.build(input(after, newBetween(before, after), seen = seenOf(before), duration = 0))
        assertTrue(m.scenes.isEmpty())
        assertEquals(TapExit.OpenAnkiDroid, m.exit)
        assertTrue(m.consumeEvents)
        assertEquals(TapSeen(day(4), true, false), m.nextSeen)
    }

    @Test
    fun escenasEspecialesTienenDuracionMinima() {
        val before = run(studied(1..3), today = 4)
        val after = run(studied(1..4), today = 4)
        val m = TapModels.build(input(after, newBetween(before, after), seen = seenOf(before), duration = 300))
        assertEquals(TapModels.MIN_SPECIAL_MS, m.scenes.single().durationMs)
        val plain = TapModels.build(input(after, seen = seenOf(after), duration = 300))
        assertEquals(300, plain.scenes.single().durationMs)
    }

    @Test
    fun porDefectoUnToqueSinNovedadesTardaMenosDeDosSegundos() {
        val r = run(studied(1..4), today = 4)
        assertTrue(TapModels.build(input(r, seen = seenOf(r))).totalMs < 2000)
    }

    // ------------------------------------------------------------ Error

    @Test
    fun apiApagadaMuestraLaSolucionYNoAbreAnkiDroid() {
        val r = run(studied(1..3), today = 4)
        val events = r.events
        val m = TapModels.build(input(r, events, status = AnkiStatus.API_DISABLED))
        val s = m.scenes.single()
        assertEquals(SceneKind.ERROR, s.kind)
        assertEquals("Activa la API de AnkiDroid", s.headline)
        assertNull(s.durationMs)
        assertEquals(TapExit.Fix(AnkiStatus.API_DISABLED, "Abrir AnkiDroid"), m.exit)
        assertFalse(m.consumeEvents)
        assertNull(m.nextSeen)
    }

    @Test
    fun cadaCausaDeErrorTieneSuAccion() {
        val r = run(studied(1..3), today = 4)
        val actions = AnkiStatus.entries.filter { it != AnkiStatus.OK && it != AnkiStatus.UNAVAILABLE }.associateWith {
            (TapModels.build(input(r, status = it)).exit as TapExit.Fix).action
        }
        assertEquals("Abrir Play Store", actions[AnkiStatus.NOT_INSTALLED])
        assertEquals("Conceder permiso", actions[AnkiStatus.NO_PERMISSION])
        assertEquals("Abrir AnkiDroid", actions[AnkiStatus.API_DISABLED])
    }

    @Test
    fun ankiDroidSinResponderConDatosMuestraLaRachaYAbreAnkiDroid() {
        // AnkiDroid cerrado: la consulta no respondió a tiempo, pero hay estado guardado.
        val r = run(studied(1..4), today = 4)
        val m = TapModels.build(input(r, seen = seenOf(r), status = AnkiStatus.UNAVAILABLE))
        assertEquals(SceneKind.STATE, m.scenes.single().kind)
        assertEquals(TapExit.OpenAnkiDroid, m.exit)
        assertTrue(m.consumeEvents)
    }

    @Test
    fun ankiDroidSinResponderSinDatosEsError() {
        val m = TapModels.build(
            TapInput(true, AnkiStatus.UNAVAILABLE, null, emptyList(), null, 0, 5, 4, 1200),
        )
        assertEquals("AnkiDroid no respondió", m.scenes.single().headline)
        assertEquals(TapExit.Fix(AnkiStatus.UNAVAILABLE, "Abrir AnkiDroid"), m.exit)
    }

    @Test
    fun sinOnboardingLlevaALaApp() {
        val r = run(emptyList(), today = 4)
        val m = TapModels.build(input(r, onboarded = false))
        assertEquals(TapExit.Fix(null, "Abrir Anki Racha"), m.exit)
        assertEquals("Termina de configurar Anki Racha", m.scenes.single().headline)
    }

    @Test
    fun sinDatosGuardadosNoCrashea() {
        val m = TapModels.build(
            TapInput(true, null, null, emptyList(), null, 0, 5, 4, 1200),
        )
        assertEquals(SceneKind.ERROR, m.scenes.single().kind)
        assertEquals("Aún no hay datos", m.scenes.single().headline)
    }

    // ------------------------------------------------------------ Estadísticas

    @Test
    fun cubitosRespetanTopeYSinTope() {
        val st = run(studied(1..15), today = 15).state // 3 congeladores (hitos 5, 10, 15)
        assertEquals(3, st.freezers)
        val tope3 = TapModels.stats(st, 0, 3)
        assertEquals(listOf(Slot.LLENO, Slot.LLENO, Slot.LLENO), tope3.slots)
        assertEquals("3 de 3 congeladores", tope3.freezerText)
        val sinTope = TapModels.stats(st.copy(freezers = 7), 0, null)
        assertEquals(5, sinTope.slots.size)
        assertEquals("×7", sinTope.overflow)
        assertEquals("7 congeladores", sinTope.freezerText)
        assertEquals("1 congelador", TapModels.stats(st.copy(freezers = 1), 0, null).freezerText)
    }

    @Test
    fun tarjetasDeHoySoloSiSeEstudio() {
        val apagada = run(studied(1..3), today = 4).state
        assertNull(TapModels.stats(apagada, 0, 5).cardsValue)
        val hoy = run(studied(1..3) + listOf(DayFact(day(4), studied = true, cardsDone = 1)), today = 4).state
        val s = TapModels.stats(hoy, 0, 5)
        assertEquals("≈ 1", s.cardsValue)
        assertEquals("tarjeta hoy", s.cardsLabel)
    }

    @Test
    fun fechasCortasEnEspanol() {
        assertEquals("6 nov", TapModels.shortDate(java.time.LocalDate.of(2026, 11, 6)))
        assertEquals("ayer", TapModels.dayName(day(3), day(4)))
        assertEquals("anteayer", TapModels.dayName(day(2), day(4)))
        assertEquals("el 1 oct", TapModels.dayName(day(1), day(4)))
    }
}
