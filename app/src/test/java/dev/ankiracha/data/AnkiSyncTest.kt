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
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

/** Sincronización con AnkiDroid falso, historial en memoria y el motor real. */
class AnkiSyncTest {

    private val zone = ZoneId.of("America/Mexico_City")
    private val dayOne = LocalDate.of(2026, 10, 1)
    private fun day(n: Int): LocalDate = dayOne.plusDays(n - 1L)
    private fun at(n: Int, hour: Int = 12) = day(n).atTime(hour, 0).atZone(zone).toInstant()

    private val clock = FakeClock(at(1), zone)
    private val anki = FakeAnkiSource(clock)
    private val settings = MemorySettings(Settings(onboarded = true, method = DetectionMethod.API))
    private val ledger = MemoryLedger(clock, settings)
    private val sync = AnkiSync(anki, ledger, settings) { clock.now.toEpochMilli() }

    private fun goTo(n: Int, hour: Int = 12) {
        clock.now = at(n, hour)
    }

    /** Estudia en AnkiDroid hoy (día [n]) y sincroniza. */
    private suspend fun studyAndSync(n: Int, cards: Int = 20): AnkiSync.SyncResult {
        goTo(n)
        anki.study(0, cards)
        return sync.sync(Trigger.PERIODICO)
    }

    private fun AnkiSync.SyncResult.state() = recompute!!.result.state

    // ---------- Señal principal ----------

    @Test fun apiRegistraHoyConTarjetasYPendientes() = runTest {
        anki.setPending(64)
        val r = studyAndSync(1, cards = 42)
        assertTrue(r.ok)
        assertEquals(FlameState.ENCENDIDA, r.state().flame)
        assertEquals(1, r.state().streak)
        assertEquals(42, r.state().cardsToday)
        val rec = ledger.days[day(1)]!!
        assertEquals(DaySource.API, rec.sources)
        assertEquals(64, rec.pendingLast)
        assertEquals(64, r.pending)
    }

    @Test fun sinEstudioHoyLaFlamaQuedaApagadaYNoSeRompeNada() = runTest {
        studyAndSync(1)
        goTo(2)
        val r = sync.sync(Trigger.PERIODICO)
        assertEquals(FlameState.APAGADA, r.state().flame)
        assertEquals(1, r.state().streak)
        assertFalse(ledger.days[day(2)]!!.studied)
    }

    @Test fun completoSoloConEstudioYCeroPendientes() = runTest {
        anki.setPending(0)
        goTo(1)
        assertEquals(FlameState.SIN_RACHA, sync.sync(Trigger.PERIODICO).state().flame)
        anki.study(0)
        val r = sync.sync(Trigger.PERIODICO)
        assertEquals(FlameState.COMPLETA, r.state().flame)
        assertTrue(ledger.days[day(1)]!!.complete)
    }

    // ---------- Cierre de día y revisión de días cerrados ----------

    @Test fun primeraSincronizacionRevisaLosUltimosDosDias() = runTest {
        goTo(5)
        val r = sync.sync(Trigger.APP)
        assertEquals(listOf(0, 1, 2), anki.queries.map { it.first })
        assertEquals(listOf(day(4), day(3)), r.recheckedDays)
    }

    @Test fun mismoDiaNoVuelveARevisar() = runTest {
        goTo(5)
        sync.sync(Trigger.APP)
        anki.queries.clear()
        goTo(5, hour = 18)
        val r = sync.sync(Trigger.PERIODICO)
        assertEquals(listOf(0), anki.queries.map { it.first })
        assertTrue(r.recheckedDays.isEmpty())
    }

    @Test fun diaNuevoRevisaMenosUnoYMenosDos() = runTest {
        studyAndSync(1)
        anki.queries.clear()
        goTo(2, hour = 4) // justo después de la hora de corte
        clock.now = clock.now.plusSeconds(120)
        val r = sync.sync(Trigger.CORTE)
        assertEquals(listOf(0, 1, 2), anki.queries.map { it.first })
        assertEquals(listOf(day(1), day(0)), r.recheckedDays)
    }

    @Test fun antesDeLaHoraDeCorteSigueSiendoElDiaAnterior() = runTest {
        studyAndSync(1)
        anki.queries.clear()
        goTo(2, hour = 2) // 2:00 del día 2 = día de Anki 1
        val r = sync.sync(Trigger.PERIODICO)
        assertEquals(listOf(0), anki.queries.map { it.first })
        assertEquals(day(1), r.state().today)
    }

    @Test fun variosDiasSinSincronizarRevisaTodosLosIntermedios() = runTest {
        studyAndSync(1)
        // El teléfono no sincroniza en los días 2–5, pero en AnkiDroid sí se estudió.
        anki.queries.clear()
        goTo(6)
        for (k in 1..5) anki.study(k)
        val r = sync.sync(Trigger.APP)
        assertEquals(listOf(0, 1, 2, 3, 4, 5), anki.queries.map { it.first })
        assertEquals(5, r.state().streak)
        assertEquals(0, r.recompute!!.result.events.count { it.type == EventType.CONGELADOR_GASTADO })
    }

    /**
     * Fase 0, decisión 3: el día 6 se estudió solo en escritorio y el teléfono sincronizó
     * tarde. El día 6 se cerró congelado; al cerrar el día 8 se revisa −2, aparece
     * estudiado, se devuelve el congelador y la racha sube.
     */
    @Test fun diaCongeladoSeCorrigeAlSincronizarTarde() = runTest {
        for (n in 1..5) studyAndSync(n) // racha 5 → 1 congelador por hito
        goTo(6)
        sync.sync(Trigger.PERIODICO) // día 6 sin estudio visible

        goTo(7)
        val closed = sync.sync(Trigger.CORTE)
        assertEquals(DayOutcome.CONGELADO, ledger.days[day(6)]!!.outcome)
        assertEquals(0, closed.state().freezers)
        assertEquals(FlameState.CONGELADA, closed.state().flame)

        // AnkiDroid sincroniza con AnkiWeb el día 7: llega el repaso de escritorio del día 6.
        anki.study(1, cards = 15)
        anki.study(0) // y el día 7 también se estudia en el teléfono
        goTo(8)
        val r = sync.sync(Trigger.CORTE)

        assertTrue(day(6) in r.recheckedDays)
        assertEquals(DayOutcome.ESTUDIADO, ledger.days[day(6)]!!.outcome)
        assertEquals(1, r.state().freezers) // devuelto
        assertEquals(7, r.state().streak)   // días 1–7
        val correction = r.recompute!!.newEvents.single { it.type == EventType.CORRECCION }
        assertEquals(day(6), correction.date)
        assertEquals(Motivo.CORRECCION_SYNC, correction.motivo)
        assertEquals(1, correction.freezersDelta)
    }

    @Test fun rachaRotaSeReconstruyeConLaRevision() = runTest {
        for (n in 1..3) studyAndSync(n) // sin congeladores
        goTo(4)
        sync.sync(Trigger.PERIODICO)
        goTo(5)
        val broken = sync.sync(Trigger.CORTE)
        assertEquals(0, broken.state().streak)
        assertEquals(DayOutcome.SIN_ESTUDIO, ledger.days[day(4)]!!.outcome)

        // Llega tarde el estudio del día 4 (escritorio) y el día 5 también se estudió.
        anki.study(1)
        anki.study(0)
        goTo(6)
        val r = sync.sync(Trigger.CORTE)
        assertEquals(DayOutcome.ESTUDIADO, ledger.days[day(4)]!!.outcome)
        assertTrue(r.recompute!!.newEvents.any { it.type == EventType.CORRECCION && it.date == day(4) })
        assertEquals(5, r.state().streak) // días 1–5 reconstruidos
        assertEquals(1, r.state().freezers) // y el hito de 5 se otorga
    }

    @Test fun sincronizarDosVecesEsIdempotente() = runTest {
        for (n in 1..6) studyAndSync(n)
        val a = sync.sync(Trigger.PERIODICO)
        val b = sync.sync(Trigger.PERIODICO)
        assertEquals(a.state(), b.state())
        assertTrue(b.recompute!!.newEvents.isEmpty())
    }

    // ---------- Errores ----------

    @Test fun conErrorNoRegistraNiRecalcula() = runTest {
        anki.status = AnkiStatus.API_DISABLED
        goTo(3)
        val r = sync.sync(Trigger.PERIODICO)
        assertFalse(r.ok)
        assertEquals(AnkiStatus.API_DISABLED, r.status)
        assertNull(r.recompute)
        assertTrue(ledger.days.isEmpty())
        assertEquals(AnkiStatus.API_DISABLED, settings.current().lastStatus)
        assertEquals(r, sync.latest.value)
    }

    /** Si la API estuvo apagada varios días, no se gastan congeladores por error. */
    @Test fun diasConApiApagadaSeRecuperanAlVolver() = runTest {
        for (n in 1..5) studyAndSync(n)
        anki.status = AnkiStatus.API_DISABLED
        for (n in 6..8) {
            goTo(n)
            anki.study(0)
            assertFalse(sync.sync(Trigger.PERIODICO).ok)
        }
        anki.status = AnkiStatus.OK
        val r = studyAndSync(9)
        assertEquals(9, r.state().streak)
        assertEquals(1, r.state().freezers)
        assertTrue(r.recompute!!.result.events.none { it.type == EventType.CONGELADOR_GASTADO })
    }

    @Test fun fallaAMitadDeLecturaDaEstadoNoDisponible() = runTest {
        anki.failDecksWith = AnkiStatus.UNAVAILABLE
        val r = sync.sync(Trigger.TOQUE)
        assertEquals(AnkiStatus.UNAVAILABLE, r.status)
        assertTrue(ledger.days.isEmpty())
    }

    // ---------- Respaldo: método de conteos ----------

    @Test fun pruebaRechazadaEligeConteos() = runTest {
        settings.update { it.copy(method = null) }
        anki.rejectSearch = true
        assertEquals(DetectionMethod.COUNTS, sync.detectMethod())
        assertEquals(DetectionMethod.COUNTS, settings.current().method)
    }

    @Test fun pruebaAceptadaEligeApi() = runTest {
        settings.update { it.copy(method = null) }
        assertEquals(DetectionMethod.API, sync.detectMethod())
    }

    @Test fun conteosDetectanEstudioYCompleto() = runTest {
        settings.update { it.copy(method = DetectionMethod.COUNTS) }
        goTo(1, hour = 8)
        anki.setPending(100)
        assertEquals(FlameState.SIN_RACHA, sync.sync(Trigger.PERIODICO).state().flame)

        goTo(1, hour = 10)
        anki.setPending(80)
        val studied = sync.sync(Trigger.PERIODICO)
        assertEquals(FlameState.ENCENDIDA, studied.state().flame)
        assertEquals(20, studied.state().cardsToday)
        assertEquals(DaySource.MUESTREO, ledger.days[day(1)]!!.sources)

        goTo(1, hour = 12)
        anki.setPending(0)
        val done = sync.sync(Trigger.PERIODICO)
        assertEquals(FlameState.COMPLETA, done.state().flame)
        assertEquals(100, done.state().cardsToday)
        assertTrue(anki.queries.isEmpty()) // nunca usa prop:rated
    }

    @Test fun conteosConCeroDesdeElInicioNoCuentanComoEstudio() = runTest {
        settings.update { it.copy(method = DetectionMethod.COUNTS) }
        anki.setPending(0)
        goTo(1, hour = 8)
        sync.sync(Trigger.PERIODICO)
        goTo(1, hour = 20)
        val r = sync.sync(Trigger.PERIODICO)
        assertEquals(FlameState.SIN_RACHA, r.state().flame)
        assertFalse(ledger.days[day(1)]!!.complete)
    }

    @Test fun siAnkiDroidRechazaDespuesCambiaAConteos() = runTest {
        studyAndSync(1)
        anki.rejectSearch = true
        goTo(2)
        val r = sync.sync(Trigger.PERIODICO)
        assertTrue(r.ok)
        assertTrue(r.switchedToCounts)
        assertEquals(DetectionMethod.COUNTS, r.method)
        assertEquals(DetectionMethod.COUNTS, settings.current().method)
        assertTrue(r.recheckedDays.isEmpty())
    }

    // ---------- Mazos incluidos ----------

    @Test fun mazosIncluidosFiltranLaBusquedaYNoCuentanDoble() = runTest {
        anki.decks = listOf(
            DeckInfo(1, "Japonés", 2, 30, 10),        // incluye a Kanji
            DeckInfo(2, "Japonés::Kanji", 1, 10, 5),
            DeckInfo(3, "Inglés", 0, 50, 20),
        )
        settings.update { it.copy(includedDecks = setOf(1L)) }
        val r = sync.sync(Trigger.APP)
        assertEquals(42, r.pending)
        assertTrue(anki.queries.all { it.second == setOf(1L, 2L) })
    }

    @Test fun todosLosMazosSumaSoloPrimerNivel() = runTest {
        anki.decks = listOf(
            DeckInfo(1, "Japonés", 2, 30, 10),
            DeckInfo(2, "Japonés::Kanji", 1, 10, 5),
            DeckInfo(3, "Inglés", 0, 50, 20),
        )
        val r = sync.sync(Trigger.APP)
        assertEquals(112, r.pending)
        assertTrue(anki.queries.all { it.second == null })
    }

    // ---------- Onboarding e historial hacia atrás ----------

    @Test fun historialHaciaAtrasSeDetieneEnElPrimerHueco() = runTest {
        goTo(10)
        for (k in 1..3) anki.study(k)
        anki.study(5) // después del hueco del −4: no se lee
        assertEquals(3, sync.backfillFromApi())
        assertEquals(setOf(day(9), day(8), day(7)), ledger.days.keys)
    }

    /** "Arranca con 0": la racha previa al onboarding cuenta, pero no da congeladores. */
    @Test fun onboardingArmaLaRachaYArrancaSinCongeladores() = runTest {
        settings.update { Settings() } // sin onboarding ni método
        goTo(10)
        for (k in 0..6) anki.study(k) // hoy + 6 días antes = racha 7 (cruza el hito 5)
        val r = sync.finishOnboarding()
        assertTrue(r.ok)
        assertEquals(7, r.state().streak)
        assertEquals(0, r.state().freezers)
        val s = settings.current()
        assertTrue(s.onboarded)
        assertEquals(DetectionMethod.API, s.method)
        assertEquals(day(10), s.freezerAwardsStart)
        assertEquals(day(10), s.lastSyncDay)
    }

    @Test fun onboardingConErrorNoSeMarcaTerminado() = runTest {
        settings.update { Settings() }
        anki.failDecksWith = AnkiStatus.UNAVAILABLE
        runCatching { sync.finishOnboarding() }
        assertFalse(settings.current().onboarded)
    }

    // ---------- Cuántos días revisar ----------

    @Test fun diasARevisar() {
        val today = day(10)
        assertEquals(2, AnkiSync.daysToRecheck(null, today, force = false))
        assertEquals(0, AnkiSync.daysToRecheck(today, today, force = false))
        assertEquals(2, AnkiSync.daysToRecheck(today, today, force = true))
        assertEquals(2, AnkiSync.daysToRecheck(day(9), today, force = false))
        assertEquals(5, AnkiSync.daysToRecheck(day(5), today, force = false))
        assertEquals(40, AnkiSync.daysToRecheck(today.minusDays(40), today, force = false))
        assertEquals(365, AnkiSync.daysToRecheck(today.minusDays(400), today, force = false))
        // Reloj hacia atrás: el último día sincronizado queda "en el futuro".
        assertEquals(0, AnkiSync.daysToRecheck(day(11), today, force = false))
    }

    @Test fun diasARevisarTrasImportar() {
        val today = day(10)
        // Respaldo de hace 6 días: se revisan los 6 aunque ya se sincronizó hoy.
        assertEquals(6, AnkiSync.daysToRecheck(today, today, force = true, minDays = 6))
        // Respaldo de hoy: la ventana normal.
        assertEquals(2, AnkiSync.daysToRecheck(today, today, force = true, minDays = 0))
        // Respaldo de hace 3 meses: se revisan todos.
        assertEquals(90, AnkiSync.daysToRecheck(today, today, force = true, minDays = 90))
        // Nunca más del tope.
        assertEquals(365, AnkiSync.daysToRecheck(today, today, force = true, minDays = 500))
    }

    @Test fun importacionRevisaLosDiasDesdeElRespaldo() = runTest {
        goTo(10)
        sync.sync(Trigger.APP)
        for (k in 1..6) anki.study(daysAgo = k)
        val r = sync.sync(Trigger.IMPORTACION, forceRecheck = true, minRecheckDays = 6)
        assertEquals((1..6).map { day(10 - it) }, r.recheckedDays)
        assertTrue((4..9).all { ledger.days[day(it)]?.studied == true })
    }
}
