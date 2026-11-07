package dev.ankiracha.importer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

/** Lectura del ZIP y descompresión zstd (zstd-jni en la JVM). */
class BackupArchiveTest {

    private fun dest() = File.createTempFile("coleccion", ".db").also { it.deleteOnExit() }

    private fun header(file: File): Pair<Int, Int> = RandomAccessFile(file, "r").use {
        it.seek(18)
        it.read() to it.read()
    }

    private fun expectError(error: ImportError, block: () -> Unit) {
        try {
            block()
            fail("Se esperaba $error")
        } catch (e: ImportException) {
            assertEquals(error, e.error)
        }
    }

    @Test fun `colpkg actual usa anki21b, descomprime y quita el modo WAL`() {
        val out = dest()
        var progress = 0f
        val format = BackupArchive.extractCollection(
            TestResources.file("importer/muestra.colpkg"), out, ZstdUnpacker::unpack,
        ) { progress = it }
        assertEquals(CollectionFormat.ANKI21B, format)
        assertEquals("SQLite format 3", out.readBytes().copyOfRange(0, 15).toString(Charsets.US_ASCII))
        assertEquals(1 to 1, header(out))
        assertTrue(progress >= 0f)
    }

    @Test fun `apkg viejo usa anki21 sin comprimir`() {
        val out = dest()
        val format = BackupArchive.extractCollection(
            TestResources.file("importer/muestra-legacy.apkg"), out, { _, _ -> fail("no debe usar zstd") },
        )
        assertEquals(CollectionFormat.ANKI21, format)
        assertEquals(1 to 1, header(out))
    }

    @Test fun `zip sin coleccion no es respaldo`() = expectError(ImportError.NO_ES_RESPALDO) {
        BackupArchive.extractCollection(TestResources.file("importer/no-es-respaldo.zip"), dest(), ZstdUnpacker::unpack)
    }

    @Test fun `archivo que no es zip no es respaldo`() = expectError(ImportError.NO_ES_RESPALDO) {
        val txt = File.createTempFile("notas", ".colpkg").apply { writeText("esto no es un zip"); deleteOnExit() }
        BackupArchive.extractCollection(txt, dest(), ZstdUnpacker::unpack)
    }

    @Test fun `anki21b cortado es respaldo danado`() = expectError(ImportError.DANADO) {
        val source = TestResources.file("importer/muestra.colpkg")
        val bytes = ZipFile(source).use { z -> z.getInputStream(z.getEntry("collection.anki21b")).readBytes() }
        val broken = File.createTempFile("cortado", ".colpkg").apply { deleteOnExit() }
        ZipOutputStream(broken.outputStream()).use { zip ->
            zip.putNextEntry(ZipEntry("collection.anki21b"))
            zip.write(bytes, 0, bytes.size / 3)
            zip.closeEntry()
        }
        BackupArchive.extractCollection(broken, dest(), ZstdUnpacker::unpack)
    }

    @Test fun `contenido que no es SQLite es respaldo danado`() = expectError(ImportError.DANADO) {
        val fake = File.createTempFile("falso", ".apkg").apply { deleteOnExit() }
        ZipOutputStream(fake.outputStream()).use { zip ->
            zip.putNextEntry(ZipEntry("collection.anki21"))
            zip.write(ByteArray(4096) { 7 })
            zip.closeEntry()
        }
        BackupArchive.extractCollection(fake, dest(), ZstdUnpacker::unpack)
    }

    @Test fun `copia reporta progreso y termina en 1`() {
        val data = ByteArray(3 * 1024 * 1024) { (it % 251).toByte() }
        val out = dest()
        var last: Float? = null
        BackupArchive.copy(data.inputStream(), out, data.size.toLong()) { last = it }
        assertEquals(data.size.toLong(), out.length())
        assertEquals(1f, last!!, 0.01f)
    }

    @Test fun `detecta falta de espacio en la causa`() {
        assertTrue(BackupArchive.isNoSpace(IOException("write failed", IOException("ENOSPC (No space left on device)"))))
        assertTrue(!BackupArchive.isNoSpace(IOException("otra cosa")))
    }
}
