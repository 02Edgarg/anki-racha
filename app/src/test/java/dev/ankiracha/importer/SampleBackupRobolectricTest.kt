package dev.ankiracha.importer

import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/** Respaldos de muestra leídos con el SQLite de Android ([AndroidRevlogReader]). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SampleBackupRobolectricTest : SampleBackupChecks() {
    override fun reader(file: File): RevlogReader = AndroidRevlogReader(file)
}
