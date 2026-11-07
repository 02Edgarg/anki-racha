package dev.ankiracha.importer

import dev.ankiracha.data.AnkiSync
import dev.ankiracha.data.FakeAnkiSource
import dev.ankiracha.data.FakeClock
import dev.ankiracha.data.MemoryLedger
import dev.ankiracha.data.MemorySettings
import dev.ankiracha.data.Settings
import dev.ankiracha.data.anki.AnkiStatus
import dev.ankiracha.data.anki.DetectionMethod
import dev.ankiracha.data.db.DayRecord
import dev.ankiracha.data.db.DaySource
import dev.ankiracha.domain.DayOutcome
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.time.LocalDate

/**
 * Importador con AnkiDroid falso, historial en memoria y el motor real. El archivo de entrada
 * es el `.apkg` de muestra (sin zstd); el `revlog` lo da [FakeRevlogReader].
 */
class BackupImporterTest {

    private val today: LocalDate = LocalDate.of(2026, 10, 20)
    private fun d(month: Int, day: Int): LocalDate = LocalDate.of(2026, month, day)

    private val clock = FakeClock(today.atTime(12, 0).atZone(MX_ZONE).toInstant(), MX_ZONE)
    private val anki = FakeAnkiSource(clock)
    private val settings = MemorySettings(Settings())
    private val ledger = MemoryLedger(clock, settings)
    private val sync = AnkiSync(anki, ledger, settings) { clock.now.toEpochMilli() }
    private val workDir: File = Files.createTempDirectory("importacion").toFile().resolve("trabajo")
    private var seenMarks = 0
    private var resolvedDecks: (Set<Long>?) -> Set<Long>? = { it }

    private fun importer(reader: RevlogReader) = BackupImporter(
        ledger = ledger,
        settings = settings,
        workDir = workDir,
        zone = { MX_ZONE },
        openReader = { reader },
        unpackZstd = { _, _ -> fail("el .apkg de muestra no usa zstd") },
        syncAfter = { days -> sync.sync(AnkiSync.Trigger.IMPORTACION, forceRecheck = true, minRecheckDays = days).recompute },
        resolveDecks = { resolvedDecks(it) },
        markEventsSeen = { seenMarks++ },
        nowMs = { clock.now.toEpochMilli() },
    )

    private val input get() = TestResources.input("importer/muestra-legacy.apkg")

    /** 1–12 sep (racha de 12) y 10–19 oct (racha actual de 10). */
    private fun history() = FakeRevlogReader.studyOn(dates(d(9, 1), d(9, 12)) + dates(d(10, 10), d(10, 19)))

    private suspend fun expectError(error: ImportError, reader: RevlogReader) {
        try {
            importer(reader).import(input)
            fail("Se esperaba $error")
        } catch (e: ImportException) {
            assertEquals(error, e.error)
        }
    }

    @Test fun `primera importacion arma la racha real y arranca sin congeladores`() = runTest {
        val steps = ArrayList<ImportStep>()
        val s = importer(history()).import(input) { if (steps.lastOrNull() != it.step) steps += it.step }

        assertEquals(ImportStep.entries.toList(), steps)
        assertEquals(22, s.daysImported)
        assertEquals(22, s.newDays)
        assertEquals(22L, s.reviews)
        assertEquals(d(9, 1), s.firstDay)
        assertEquals(d(10, 19), s.lastDay)
        assertEquals(10, s.currentStreak)
        assertEquals(12, s.longestStreak)
        assertEquals(0, s.freezers)
        assertEquals(CollectionFormat.ANKI21, s.format)
        assertTrue(s.checkedWithAnkiDroid)
        assertFalse(s.rolloverMismatch)

        val after = settings.current()
        assertTrue(after.historyImported)
        assertEquals(today, after.freezerAwardsStart)
        assertEquals(clock.now.toEpochMilli(), after.lastImportAtMs)
        val oct15 = ledger.days.getValue(d(10, 15))
        assertTrue(oct15.studied)
        assertTrue(oct15.sources and DaySource.IMPORTACION != 0)
        assertEquals(1, oct15.cardsDone)
        assertEquals(DayOutcome.SIN_ESTUDIO, ledger.days.getValue(d(9, 13)).outcome)
        assertEquals(1, seenMarks)
        assertFalse("borra los temporales", workDir.exists())
    }

    @Test fun `durante el onboarding adopta la hora de corte de Anki`() = runTest {
        // Con corte a las 5, un repaso a las 4:30 del 15 es del día 14.
        val reader = FakeRevlogReader(listOf(localMs(d(10, 15), 4, 30) to 1L), rollover = 5)
        val s = importer(reader).import(input)
        assertEquals(5, settings.current().rolloverHour)
        assertTrue(s.rolloverAdopted)
        assertFalse(s.rolloverMismatch)
        assertEquals(d(10, 14), s.firstDay)
    }

    @Test fun `despues del onboarding no cambia la hora de corte y avisa`() = runTest {
        settings.update { it.copy(onboarded = true, method = DetectionMethod.API, freezerAwardsStart = d(10, 1)) }
        val reader = FakeRevlogReader(listOf(localMs(d(10, 15), 3, 30) to 1L), rollover = 3)
        val s = importer(reader).import(input)
        assertEquals(4, settings.current().rolloverHour)
        assertFalse(s.rolloverAdopted)
        assertTrue(s.rolloverMismatch)
        assertEquals(3, s.ankiRollover)
        // Fase 6: Ajustes la sugiere.
        assertEquals(3, settings.current().ankiRolloverHint)
        assertEquals(d(10, 14), s.firstDay) // agrupado con el corte de la app (4:00)
        assertEquals(d(10, 1), settings.current().freezerAwardsStart) // no se mueve
    }

    @Test fun `importar dos veces el mismo respaldo da el mismo resultado`() = runTest {
        val first = importer(history()).import(input)
        val daysAfterFirst = ledger.days.mapValues { it.value.copy(updatedAtMs = 0) }
        val second = importer(history()).import(input)

        assertEquals(daysAfterFirst, ledger.days.mapValues { it.value.copy(updatedAtMs = 0) })
        assertEquals(first.currentStreak, second.currentStreak)
        assertEquals(first.longestStreak, second.longestStreak)
        assertEquals(0, second.newDays)
        assertEquals(0, second.corrections)
    }

    @Test fun `fusiona con lo registrado y respeta los dias congelados`() = runTest {
        settings.update { it.copy(onboarded = true, method = DetectionMethod.API, freezerAwardsStart = d(9, 1)) }
        // Lo que ya sabía la app: el 5 se congeló (fuera de la ventana de corrección) y el 18
        // se cerró sin estudio. La API ya había visto el 19.
        ledger.days[d(10, 5)] = DayRecord(d(10, 5), outcome = DayOutcome.CONGELADO, streakAfter = 4, freezersAfter = 0)
        ledger.days[d(10, 18)] = DayRecord(d(10, 18), outcome = DayOutcome.SIN_ESTUDIO, streakAfter = 0, freezersAfter = 0)
        ledger.days[d(10, 19)] = DayRecord(d(10, 19), studied = true, cardsDone = 40, sources = DaySource.API)

        val s = importer(FakeRevlogReader.studyOn(dates(d(10, 1), d(10, 19)))).import(input)

        assertEquals(DayOutcome.CONGELADO, ledger.days.getValue(d(10, 5)).outcome)
        assertEquals(DayOutcome.ESTUDIADO, ledger.days.getValue(d(10, 18)).outcome)
        // 1–4 + congelado + 6–19: 18 días.
        assertEquals(18, s.currentStreak)
        assertTrue(s.corrections >= 1)
        val oct19 = ledger.days.getValue(d(10, 19))
        assertEquals(40, oct19.cardsDone) // máximo de las dos fuentes
        assertEquals(DaySource.API or DaySource.IMPORTACION, oct19.sources and (DaySource.API or DaySource.IMPORTACION))
        assertEquals(18, s.newDays) // todos menos el 19
    }

    @Test fun `lee de AnkiDroid los dias entre el respaldo y hoy`() = runTest {
        // Respaldo exportado el 15; del 16 al 19 se estudió en AnkiDroid.
        for (k in 1..4) anki.study(daysAgo = k)
        val s = importer(FakeRevlogReader.studyOn(dates(d(10, 1), d(10, 15)))).import(input)
        assertTrue(s.checkedWithAnkiDroid)
        assertEquals(19, s.currentStreak)
        assertTrue(ledger.days.getValue(d(10, 16)).studied)
    }

    @Test fun `sin AnkiDroid solo recalcula con lo importado`() = runTest {
        anki.status = AnkiStatus.API_DISABLED
        val s = importer(history()).import(input)
        assertFalse(s.checkedWithAnkiDroid)
        assertEquals(10, s.currentStreak)
        assertTrue(settings.current().historyImported)
    }

    @Test fun `respaldo sin repasos no toca nada`() = runTest {
        expectError(ImportError.SIN_REPASOS, FakeRevlogReader(emptyList()))
        assertTrue(ledger.days.isEmpty())
        assertFalse(settings.current().historyImported)
        assertFalse(workDir.exists())
    }

    @Test fun `solo repasos con fecha futura cuenta como sin repasos`() = runTest {
        expectError(ImportError.SIN_REPASOS, FakeRevlogReader(listOf(localMs(d(10, 25)) to 1L)))
        assertTrue(ledger.days.isEmpty())
    }

    @Test fun `ignora repasos con fecha futura`() = runTest {
        val reader = FakeRevlogReader(
            listOf(localMs(d(10, 19)) to 1L, localMs(d(10, 21)) to 2L, localMs(d(10, 22)) to 3L),
        )
        val s = importer(reader).import(input)
        assertEquals(1, s.daysImported)
        assertEquals(2, s.futureDaysIgnored)
        assertNull(ledger.days[d(10, 21)])
    }

    @Test fun `pide los mazos incluidos con sus submazos`() = runTest {
        settings.update { it.copy(includedDecks = setOf(100L)) }
        resolvedDecks = { selected -> selected?.plus(101L) }
        val reader = history()
        importer(reader).import(input)
        assertEquals(setOf(100L, 101L), reader.requestedDecks)
        assertTrue(reader.closed)
    }

    @Test fun `todos los mazos no filtra`() = runTest {
        val reader = history()
        importer(reader).import(input)
        assertNull(reader.requestedDecks)
    }

    @Test fun `cancelar a la mitad no guarda nada y borra los temporales`() = runTest {
        var job: Job? = null
        val rows = (0 until 20_000).map { i -> localMs(d(10, 1).plusDays((i / 1000).toLong())) + i to i.toLong() }
        val reader = FakeRevlogReader(rows, onRow = { if (it == 5_000) job!!.cancel() })
        val deferred = async {
            job = currentCoroutineContext()[Job]
            importer(reader).import(input)
        }
        try {
            deferred.await()
            fail("Se esperaba la cancelación")
        } catch (_: CancellationException) {
        }
        assertTrue(ledger.days.isEmpty())
        assertFalse(settings.current().historyImported)
        assertFalse(workDir.exists())
        assertTrue(reader.closed)
    }
}
