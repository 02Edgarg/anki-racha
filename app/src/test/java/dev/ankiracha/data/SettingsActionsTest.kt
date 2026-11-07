package dev.ankiracha.data

import dev.ankiracha.data.AnkiSync.Trigger
import dev.ankiracha.data.anki.AnkiStatus
import dev.ankiracha.data.anki.DeckInfo
import dev.ankiracha.data.anki.DetectionMethod
import dev.ankiracha.data.db.DaySource
import dev.ankiracha.domain.DayOutcome
import dev.ankiracha.domain.EventType
import dev.ankiracha.domain.FlameState
import dev.ankiracha.domain.Motivo
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

/** Acciones de Ajustes con AnkiDroid falso, historial en memoria y el motor real. */
class SettingsActionsTest {

    private val zone = ZoneId.of("America/Mexico_City")
    private val dayOne = LocalDate.of(2026, 10, 1)
    private fun day(n: Int): LocalDate = dayOne.plusDays(n - 1L)
    private fun at(n: Int, hour: Int = 12) = day(n).atTime(hour, 0).atZone(zone).toInstant()

    private val clock = FakeClock(at(1), zone)
    private val anki = FakeAnkiSource(clock)
    private val settings = MemorySettings(Settings(onboarded = true, method = DetectionMethod.API))
    private val ledger = MemoryLedger(clock, settings)
    private val sync = AnkiSync(anki, ledger, settings) { clock.now.toEpochMilli() }

    private class RecordingEffects : SettingsEffects {
        val rescheduled = ArrayList<Settings>()
        var cancelled = 0
        var widget = 0
        override suspend fun reschedule(settings: Settings) { rescheduled += settings }
        override suspend fun cancelAll() { cancelled++ }
        override suspend fun refreshWidget() { widget++ }
    }

    private val effects = RecordingEffects()
    private val actions = SettingsActions(ledger, settings, sync, effects) { clock.now.toEpochMilli() }

    private fun goTo(n: Int, hour: Int = 12) {
        clock.now = at(n, hour)
    }

    /** Estudia los días indicados (y solo esos) desde el 1 hasta [last], sincronizando cada día. */
    private suspend fun history(last: Int, skip: Set<Int> = emptySet()): AnkiSync.SyncResult {
        var r: AnkiSync.SyncResult? = null
        for (n in 1..last) {
            goTo(n)
            if (n !in skip) anki.study(0)
            r = sync.sync(Trigger.PERIODICO)
        }
        return r!!
    }

    private fun AnkiSync.SyncResult.state() = recompute!!.result.state

    // ---------- Reglas ----------

    /** 1–6 estudiados (hito del 5 → 1 congelador), 7 sin estudio (congelado), 8 estudiado: racha 7. */
    private suspend fun frozenHistory() {
        val r = history(8, skip = setOf(7))
        assertEquals(7, r.state().streak)
        assertEquals(DayOutcome.CONGELADO, ledger.days[day(7)]!!.outcome)
    }

    @Test fun reglasQueBajanLaRachaPidenConfirmarYNoGuardan() = runTest {
        frozenHistory()
        val change = actions.changeRules { it.copy(milestoneDays = 10) }
        assertTrue(change is RulesChange.NeedsConfirm)
        val impact = (change as RulesChange.NeedsConfirm).impact
        assertEquals(7, impact.before!!.streak)
        assertEquals(1, impact.after!!.streak)
        assertEquals(5, settings.current().milestoneDays)
        assertEquals(DayOutcome.CONGELADO, ledger.days[day(7)]!!.outcome)
        assertEquals(0, effects.widget)
    }

    @Test fun reglasConfirmadasRecalculanDesdeCeroSinEventosViejos() = runTest {
        frozenHistory()
        val change = actions.changeRules(confirmed = true) { it.copy(milestoneDays = 10) }
        assertTrue(change is RulesChange.Applied)
        assertEquals(1, (change as RulesChange.Applied).impact.after!!.streak)
        assertEquals(10, settings.current().milestoneDays)
        assertEquals(DayOutcome.SIN_ESTUDIO, ledger.days[day(7)]!!.outcome)
        // Sin el hito del día 5 ni el congelador gastado del 7, y sin "correcciones".
        assertTrue(ledger.events.none { it.type == EventType.CONGELADOR_GANADO })
        assertTrue(ledger.events.none { it.type == EventType.CONGELADOR_GASTADO })
        assertTrue(ledger.events.none { it.type == EventType.CORRECCION })
        assertEquals(1, ledger.events.count { it.type == EventType.RACHA_ROTA && it.date == day(7) })
        assertEquals(1, effects.widget)
    }

    @Test fun reglasQueNoBajanLaRachaSeAplicanSinPreguntar() = runTest {
        frozenHistory()
        // Tope 1 no cambia nada aquí: nunca hubo más de 1 congelador.
        val change = actions.changeRules { it.copy(freezerCap = 1) }
        assertTrue(change is RulesChange.Applied)
        assertEquals(1, settings.current().freezerCap)
        // Hito cada 3: congeladores en 3 y 6, se gasta 1 el 7 → queda 1; racha igual.
        val more = actions.changeRules { it.copy(freezerCap = null, milestoneDays = 3) } as RulesChange.Applied
        assertEquals(7, more.impact.after!!.streak)
        assertEquals(1, more.impact.after.freezers)
        assertEquals(2, ledger.events.count { it.type == EventType.CONGELADOR_GANADO && it.motivo == Motivo.HITO })
    }

    @Test fun cambiarDosVecesYVolverDejaElMismoHistorial() = runTest {
        frozenHistory()
        val keysBefore = ledger.events.map { it.key }.sorted()
        actions.changeRules(confirmed = true) { it.copy(milestoneDays = 10) }
        actions.changeRules(confirmed = true) { it.copy(milestoneDays = 5) }
        assertEquals(keysBefore, ledger.events.map { it.key }.sorted())
        assertEquals(DayOutcome.CONGELADO, ledger.days[day(7)]!!.outcome)
    }

    @Test fun reglasIgualesNoRecalculan() = runTest {
        frozenHistory()
        val events = ledger.events.toList()
        assertEquals(RulesChange.Unchanged, actions.changeRules { it.copy(freezerCap = 5) })
        assertEquals(events, ledger.events)
        assertEquals(0, effects.widget)
    }

    @Test fun sinOnboardingSoloGuarda() = runTest {
        settings.update { Settings() }
        val change = actions.changeRules { it.copy(freezerCap = 3) }
        assertTrue(change is RulesChange.Applied)
        assertEquals(3, settings.current().freezerCap)
        assertTrue(ledger.events.isEmpty())
    }

    @Test fun recalcularMarcaLosEventosComoVistosSoloSiYaSeTocoElWidget() = runTest {
        frozenHistory()
        actions.changeRules(confirmed = true) { it.copy(milestoneDays = 10) }
        assertNull(settings.current().tapSeenEventId)

        settings.update { it.copy(tapSeenEventId = 1) }
        actions.changeRules(confirmed = true) { it.copy(milestoneDays = 5) }
        assertEquals(ledger.maxEventId(), settings.current().tapSeenEventId)
    }

    @Test fun recalculaConLaHoraDeLaUltimaSincronizacion() = runTest {
        history(3)
        // Pasan dos días sin abrir nada: el recálculo no debe cerrar el 4 y el 5 sin leerlos.
        goTo(6)
        actions.changeRules { it.copy(milestoneDays = 2) }
        assertNull(ledger.days[day(4)]?.outcome)
        assertNull(ledger.days[day(5)]?.outcome)
    }

    // ---------- Hora de corte ----------

    @Test fun horaDeCorteReprogramaYSincroniza() = runTest {
        history(2)
        val queries = anki.queries.size
        actions.setRollover(3)
        assertEquals(3, settings.current().rolloverHour)
        assertEquals(3, effects.rescheduled.single().rolloverHour)
        assertTrue(anki.queries.size > queries)
        assertEquals(1, effects.widget)
    }

    @Test fun mismaHoraDeCorteNoHaceNada() = runTest {
        actions.setRollover(4)
        assertTrue(effects.rescheduled.isEmpty())
        assertEquals(0, effects.widget)
    }

    @Test fun horaDeCorteNoReabreDiasCerrados() = runTest {
        // 1:00 del día 3 con corte a las 0:00 → ya es el día 3. Al pasar el corte a las 4:00,
        // la 1:00 sería del día 2, que ya está cerrado: "hoy" sigue siendo el 3.
        settings.update { it.copy(rolloverHour = 0) }
        goTo(1); anki.study(0); sync.sync(Trigger.PERIODICO)
        goTo(2); anki.study(0); sync.sync(Trigger.PERIODICO)
        goTo(3, hour = 1); sync.sync(Trigger.PERIODICO)
        assertEquals(day(2), ledger.days.values.filter { it.outcome != null }.maxOf { it.date })
        actions.setRollover(4)
        assertEquals(day(3), ledger.currentDay())
    }

    // ---------- Mazos ----------

    private val tree = listOf(
        DeckInfo(1, "Japonés", learn = 0, review = 30, new = 10),
        DeckInfo(2, "Japonés::Kanji", learn = 0, review = 20, new = 5),
        DeckInfo(3, "Inglés", learn = 0, review = 7, new = 0),
    )

    @Test fun elegirMazosGuardaRaicesConocidosYNombre() = runTest {
        anki.decks = tree
        actions.setDecks(setOf(1L, 2L), tree)
        val s = settings.current()
        assertEquals(setOf(1L), s.includedDecks)
        assertEquals(setOf(1L, 2L, 3L), s.knownDecks)
        assertEquals("Japonés", s.includedDecksLabel)
        assertEquals(40, sync.latest.value!!.pending)
    }

    @Test fun todosLosMazosBorraLaLista() = runTest {
        anki.decks = tree
        actions.setDecks(setOf(3L), tree)
        actions.setDecks(null, tree)
        val s = settings.current()
        assertNull(s.includedDecks)
        assertNull(s.knownDecks)
        assertNull(s.includedDecksLabel)
    }

    @Test fun mazoNuevoEntraSoloAlSincronizar() = runTest {
        anki.decks = tree
        actions.setDecks(setOf(3L), tree)
        anki.decks = tree + DeckInfo(4, "Alemán", learn = 0, review = 9, new = 0)
        val r = sync.sync(Trigger.PERIODICO)
        val s = settings.current()
        assertEquals(setOf(3L, 4L), s.includedDecks)
        assertEquals(setOf(1L, 2L, 3L, 4L), s.knownDecks)
        assertEquals("2 mazos", s.includedDecksLabel)
        assertEquals(16, r.pending)
        // La búsqueda ya incluye el mazo nuevo.
        assertEquals(setOf(3L, 4L), anki.queries.last().second)
    }

    @Test fun mazoBorradoSaleDeLaSeleccion() = runTest {
        anki.decks = tree
        actions.setDecks(setOf(1L, 3L), tree)
        anki.decks = tree.filter { it.id != 3L }
        sync.sync(Trigger.PERIODICO)
        assertEquals(setOf(1L), settings.current().includedDecks)
        assertEquals("Japonés", settings.current().includedDecksLabel)
    }

    @Test fun sinMazosElegidosNoSePuedeGuardar() = runTest {
        try {
            actions.setDecks(emptySet(), tree)
            fail("Debió fallar")
        } catch (_: IllegalArgumentException) {
        }
    }

    // ---------- Marcar hoy ----------

    @Test fun marcarHoyApagadoNoHaceNada() = runTest {
        history(2)
        try {
            actions.markToday()
            fail("Debió fallar")
        } catch (_: IllegalStateException) {
        }
        assertEquals(0, (ledger.days[day(2)]?.sources ?: 0) and DaySource.MANUAL)
    }

    @Test fun marcarHoyCuentaComoEstudiado() = runTest {
        history(3)
        settings.update { it.copy(manualSignal = true) }
        goTo(4)
        val r = actions.markToday()
        assertTrue(r.ok)
        assertEquals(4, r.state().streak)
        assertEquals(FlameState.ENCENDIDA, r.state().flame)
        assertEquals(DaySource.MANUAL, ledger.days[day(4)]!!.sources and DaySource.MANUAL)
        assertEquals(1, effects.widget)
    }

    @Test fun marcarHoySinAnkiDroidSeGuardaYCuentaDespues() = runTest {
        history(3)
        settings.update { it.copy(manualSignal = true) }
        goTo(4)
        anki.status = AnkiStatus.API_DISABLED
        val r = actions.markToday()
        assertFalse(r.ok)
        assertTrue(ledger.days[day(4)]!!.studied)
        anki.status = AnkiStatus.OK
        assertEquals(4, sync.sync(Trigger.APP).state().streak)
    }

    // ---------- Aviso, toque, restablecer ----------

    @Test fun avisoReprogramaConLaHoraNueva() = runTest {
        actions.setReminder(true, 20, 30)
        val s = effects.rescheduled.single()
        assertTrue(s.reminderEnabled)
        assertEquals(20, s.reminderHour)
        assertEquals(30, s.reminderMinute)
    }

    @Test fun duracionDelToqueSeLimitaA3Segundos() = runTest {
        actions.setTapDuration(5000)
        assertEquals(3000, settings.current().tapDurationMs)
        actions.setTapDuration(-1)
        assertEquals(0, settings.current().tapDurationMs)
    }

    @Test fun restablecerBorraHistorialYEstadoPeroNoPreferencias() = runTest {
        anki.decks = tree
        actions.setDecks(setOf(3L), tree)
        settings.update {
            it.copy(
                freezerCap = 3, manualSignal = true, reminderEnabled = true, tapSeenEventId = 9,
                historyImported = true, lastImportAtMs = 1, freezerAwardsStart = day(1), ankiRolloverHint = 0,
            )
        }
        history(3)
        actions.reset()

        assertTrue(ledger.days.isEmpty())
        assertTrue(ledger.events.isEmpty())
        assertNull(sync.latest.value)
        assertEquals(1, effects.cancelled)
        val s = settings.current()
        assertFalse(s.onboarded)
        assertFalse(s.historyImported)
        assertNull(s.lastImportAtMs)
        assertNull(s.freezerAwardsStart)
        assertNull(s.tapSeenEventId)
        assertNull(s.method)
        assertNull(s.lastSyncAtMs)
        assertNull(s.ankiRolloverHint)
        // Preferencias
        assertEquals(3, s.freezerCap)
        assertTrue(s.manualSignal)
        assertTrue(s.reminderEnabled)
        assertEquals(setOf(3L), s.includedDecks)
        assertEquals("Inglés", s.includedDecksLabel)
    }
}
