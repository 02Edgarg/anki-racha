package dev.ankiracha.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import app.cash.turbine.test
import dev.ankiracha.data.db.AppDatabase
import dev.ankiracha.data.db.DaySource
import dev.ankiracha.data.db.DayUpdate
import dev.ankiracha.data.db.StreakDao
import dev.ankiracha.domain.DayOutcome
import dev.ankiracha.domain.EventType
import dev.ankiracha.domain.FlameState
import dev.ankiracha.domain.Motivo
import dev.ankiracha.domain.Rules
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Room + motor de punta a punta, con base en memoria y reloj falso. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class StreakRepositoryTest {

    private val zone: ZoneId = ZoneId.of("America/Mexico_City")
    private val dayOne: LocalDate = LocalDate.of(2026, 10, 1)
    private fun day(n: Int): LocalDate = dayOne.plusDays(n - 1L)

    /** Reloj que se puede mover entre llamadas. */
    private var now: Instant = noon(1)
    private fun noon(n: Int): Instant = day(n).atTime(12, 0).atZone(zone).toInstant()

    private var rules = Rules()
    private lateinit var db: AppDatabase
    private lateinit var dao: StreakDao
    private lateinit var repo: StreakRepository

    @Before fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        dao = db.streakDao()
        repo = StreakRepository(dao, { Clock.fixed(now, zone) }, { rules })
    }

    @After fun tearDown() = db.close()

    private suspend fun studyOn(vararg days: Int, complete: Boolean = false, source: Int = DaySource.API) =
        repo.record(days.map { DayUpdate(day(it), source, studied = true, complete = complete, cardsDone = 20) })

    @Test fun fusionNuncaQuitaEstudio() = runTest {
        repo.record(listOf(DayUpdate(day(1), DaySource.API, studied = true, cardsDone = 30, pending = 106)))
        repo.record(listOf(DayUpdate(day(1), DaySource.MUESTREO, studied = false, cardsDone = 5, pending = 64)))
        val r = dao.day(day(1))!!
        assertTrue(r.studied)
        assertEquals(30, r.cardsDone)
        assertEquals(DaySource.API or DaySource.MUESTREO, r.sources)
        assertEquals(106, r.pendingMax)
        assertEquals(64, r.pendingMin)
        assertEquals(64, r.pendingLast)
    }

    @Test fun recalculoGuardaDiasCerradosIncluidosLosQueNoTenianRegistro() = runTest {
        studyOn(1, 2, 3, 4, 5)
        now = noon(8)
        val out = repo.recompute()
        assertEquals(FlameState.SIN_RACHA, out.result.state.flame)
        assertEquals(DayOutcome.CONGELADO, dao.day(day(6))!!.outcome)
        assertEquals(DayOutcome.SIN_ESTUDIO, dao.day(day(7))!!.outcome)
        assertEquals(day(7), dao.lastClosedDay())
        assertNull(dao.day(day(8)))
    }

    @Test fun recalcularDosVecesNoDuplicaEventos() = runTest {
        studyOn(1, 2, 3, 4, 5)
        now = noon(7)
        val first = repo.recompute()
        assertTrue(first.newEvents.isNotEmpty())
        val countAfterFirst = dao.allEvents().size

        val second = repo.recompute()
        assertTrue(second.newEvents.isEmpty())
        assertEquals(countAfterFirst, dao.allEvents().size)
        assertEquals(first.result.state, second.result.state)
    }

    @Test fun correccionDeDiaCongeladoDevuelveElCongelador() = runTest {
        studyOn(1, 2, 3, 4, 5)
        now = noon(7)
        val before = repo.recompute()
        assertEquals(0, before.result.state.freezers)
        assertEquals(FlameState.CONGELADA, before.result.state.flame)

        // Llega la sincronización: el día 6 sí se estudió.
        studyOn(6)
        val after = repo.recompute()
        assertEquals(6, after.result.state.streak)
        assertEquals(1, after.result.state.freezers)
        assertEquals(DayOutcome.ESTUDIADO, dao.day(day(6))!!.outcome)
        val correction = after.newEvents.single { it.type == EventType.CORRECCION }
        assertEquals(Motivo.CORRECCION_SYNC, correction.motivo)

        // Y es idempotente: otro recálculo no vuelve a corregir.
        assertTrue(repo.recompute().newEvents.isEmpty())
    }

    @Test fun relojHaciaAtrasNoReabreDias() = runTest {
        studyOn(1, 2, 3)
        now = noon(5)
        repo.recompute()
        assertEquals(day(4), dao.lastClosedDay())

        now = noon(2) // alguien movió la fecha del teléfono
        assertEquals(day(5), repo.currentDay())
        val r = repo.recompute()
        assertEquals(day(5), r.result.state.today)
        assertEquals(DayOutcome.SIN_ESTUDIO, dao.day(day(4))!!.outcome)
    }

    @Test fun importacionArrancaSinCongeladores() = runTest {
        rules = Rules(freezerAwardsStart = day(13))
        studyOn(*(1..12).toList().toIntArray(), source = DaySource.IMPORTACION)
        now = noon(13)
        val r = repo.recompute()
        assertEquals(12, r.result.state.streak)
        assertEquals(0, r.result.state.freezers)
    }

    @Test fun restablecerBorraTodo() = runTest {
        studyOn(1, 2, 3, 4, 5)
        now = noon(7)
        repo.recompute()
        repo.reset()
        assertTrue(dao.allDays().isEmpty())
        assertTrue(dao.allEvents().isEmpty())
    }

    @Test fun observarDiasEmiteCambios() = runTest {
        dao.observeDays().test {
            assertTrue(awaitItem().isEmpty())
            studyOn(1)
            assertEquals(listOf(day(1)), awaitItem().map { it.date })
            cancelAndIgnoreRemainingEvents()
        }
    }

    // ---------- Pantalla de toque (Fase 4) ----------

    @Test fun eventosSinVerPrimerToqueSoloHoyYLuegoSoloLosNuevos() = runTest {
        studyOn(1, 2, 3, 4, 5)          // hito del día 5
        now = noon(10)
        studyOn(10)                     // días 6–9 sin estudio: congelado y racha rota
        repo.recompute()

        val first = repo.unseenEvents(afterId = null, today = day(10))
        assertTrue(first.events.isEmpty())       // nada es de hoy: no se repite el historial
        assertEquals(dao.maxEventId(), first.lastId)

        studyOn(10, complete = true)             // terminar todo hoy → congelador
        repo.recompute()
        val next = repo.unseenEvents(afterId = first.lastId, today = day(10))
        assertEquals(listOf(EventType.CONGELADOR_GANADO), next.events.map { it.type })
        assertEquals(Motivo.TERMINAR_TODO, next.events.single().motivo)
        assertEquals(dao.maxEventId(), next.lastId)

        val none = repo.unseenEvents(afterId = next.lastId, today = day(10))
        assertTrue(none.events.isEmpty())
        assertEquals(next.lastId, none.lastId)
    }

    // ---------- Cambio de reglas (Fase 6) ----------

    @Test fun recalcularDesdeCeroReemplazaResolucionesYEventos() = runTest {
        studyOn(1, 2, 3, 4, 5, 6, 8)    // hito del 5 → 1 congelador; el 7 queda congelado
        now = noon(8)
        repo.recompute()
        assertEquals(DayOutcome.CONGELADO, dao.day(day(7))!!.outcome)
        val oldMax = dao.maxEventId()

        rules = Rules(milestoneDays = 10)
        val preview = repo.preview(rules, now.toEpochMilli())
        assertEquals(1, preview.state.streak)
        assertEquals(DayOutcome.CONGELADO, dao.day(day(7))!!.outcome) // la vista previa no guarda

        val out = repo.rebuild(now.toEpochMilli())
        assertEquals(1, out.result.state.streak)
        assertEquals(DayOutcome.SIN_ESTUDIO, dao.day(day(7))!!.outcome)
        val events = dao.allEvents().map { it.toDomain() }
        assertTrue(events.none { it.type == EventType.CONGELADOR_GANADO || it.type == EventType.CORRECCION })
        assertEquals(listOf(EventType.RACHA_ROTA), events.map { it.type })
        assertTrue(dao.eventsAfter(0).all { it.id > oldMax })
        assertEquals(day(7), dao.lastClosedDay())
    }

    @Test fun recentEventsDelMasNuevoAlMasViejo() = runTest {
        studyOn(1, 2, 3, 4, 5)
        now = noon(10)
        repo.recompute()
        repo.recentEvents(10).test {
            val list = awaitItem()
            assertEquals(list.map { it.date }.sortedDescending(), list.map { it.date })
            assertTrue(list.isNotEmpty())
            cancelAndIgnoreRemainingEvents()
        }
    }
}
