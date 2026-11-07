package dev.ankiracha.importer

import dev.ankiracha.data.AnkiSync
import dev.ankiracha.data.FakeAnkiSource
import dev.ankiracha.data.FakeClock
import dev.ankiracha.data.MemoryLedger
import dev.ankiracha.data.MemorySettings
import dev.ankiracha.data.Settings
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.fail
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.time.LocalDate

/**
 * Importación de punta a punta con los respaldos de `test/resources/importer` (sección 13:
 * "un .colpkg de muestra pequeño con racha conocida"). Los valores esperados están
 * documentados en `tools/gen_sample_backup.py`.
 *
 * Abstracta para correr las mismas revisiones con distintos lectores de SQLite:
 * [SampleBackupRobolectricTest] usa el SQLite de Android.
 */
abstract class SampleBackupChecks {

    /** Lector de la colección extraída. */
    protected abstract fun reader(file: File): RevlogReader

    private val today = LocalDate.of(2026, 10, 20)
    private val clock = FakeClock(today.atTime(12, 0).atZone(MX_ZONE).toInstant(), MX_ZONE)
    private val anki = FakeAnkiSource(clock)
    private val settings = MemorySettings(Settings())
    private val ledger = MemoryLedger(clock, settings)
    private val sync = AnkiSync(anki, ledger, settings) { clock.now.toEpochMilli() }

    private fun importer() = BackupImporter(
        ledger = ledger,
        settings = settings,
        workDir = Files.createTempDirectory("importacion").toFile(),
        zone = { MX_ZONE },
        openReader = ::reader,
        syncAfter = { days -> sync.sync(AnkiSync.Trigger.IMPORTACION, forceRecheck = true, minRecheckDays = days).recompute },
        resolveDecks = { it },
        markEventsSeen = {},
        nowMs = { clock.now.toEpochMilli() },
    )

    private suspend fun import(name: String) = importer().import(TestResources.input("importer/$name"))

    @Test fun `colpkg actual con todos los mazos`() = runTest {
        val s = import("muestra.colpkg")
        assertEquals(CollectionFormat.ANKI21B, s.format)
        assertEquals(22, s.daysImported)
        assertEquals(59L, s.reviews)
        assertEquals(LocalDate.of(2026, 9, 1), s.firstDay)
        assertEquals(LocalDate.of(2026, 10, 19), s.lastDay)
        assertEquals(10, s.currentStreak)
        assertEquals(12, s.longestStreak)
        assertEquals(1, s.futureDaysIgnored)
        assertEquals(4, s.ankiRollover)
        // El 14 solo tiene un repaso a las 2:30 del 15; el 12, una tarjeta borrada.
        assertEquals(true, ledger.days[LocalDate.of(2026, 10, 14)]?.studied)
        assertEquals(true, ledger.days[LocalDate.of(2026, 10, 12)]?.studied)
        // "Establecer fecha" (ease 0) no cuenta.
        assertEquals(false, ledger.days[LocalDate.of(2026, 10, 9)]?.studied ?: false)
        // 1 sep: 4 repasos de 3 tarjetas.
        assertEquals(3, ledger.days[LocalDate.of(2026, 9, 1)]?.cardsDone)
    }

    @Test fun `colpkg actual solo con un mazo y su mazo filtrado`() = runTest {
        settings.update { it.copy(includedDecks = setOf(100L)) }
        val s = import("muestra.colpkg")
        assertEquals(20, s.daysImported)
        assertEquals(6, s.currentStreak)
        assertEquals(12, s.longestStreak)
    }

    @Test fun `apkg viejo da la misma racha`() = runTest {
        val s = import("muestra-legacy.apkg")
        assertEquals(CollectionFormat.ANKI21, s.format)
        assertEquals(22, s.daysImported)
        assertEquals(10, s.currentStreak)
        assertEquals(12, s.longestStreak)
        assertEquals(4, s.ankiRollover) // de col.conf
    }

    @Test fun `respaldo sin programacion avisa`() = runTest {
        try {
            import("sin-programacion.colpkg")
            fail("Se esperaba SIN_REPASOS")
        } catch (e: ImportException) {
            assertEquals(ImportError.SIN_REPASOS, e.error)
        }
    }
}
