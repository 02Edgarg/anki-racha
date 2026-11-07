package dev.ankiracha.importer

import java.io.File
import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.io.RandomAccessFile
import java.util.zip.ZipException
import java.util.zip.ZipFile

/**
 * Lectura del respaldo `.colpkg` / `.apkg` (un ZIP). Kotlin/Java puro: se prueba en la JVM.
 *
 * Formatos vistos en un respaldo real de AnkiDroid (6 nov 2026): `meta` (protobuf, versión 3),
 * `collection.anki21b` (SQLite comprimido con zstd), `collection.anki2` (base vacía de 11
 * tarjetas que solo dice "actualiza Anki") y `media`. Por eso se busca en el orden de la
 * sección 9 y la base vieja solo se usa si no hay otra.
 */
object BackupArchive {

    /**
     * Extrae la base de la colección de [archive] a [dest].
     *
     * @param unpackZstd descompresor zstd (el real es [ZstdUnpacker]; en pruebas se puede cambiar).
     * @param onProgress fracción de la entrada leída (0–1).
     * @throws ImportException si no es un respaldo o está dañado.
     */
    fun extractCollection(
        archive: File,
        dest: File,
        unpackZstd: (InputStream, OutputStream) -> Unit,
        checkCancelled: () -> Unit = {},
        onProgress: (Float) -> Unit = {},
    ): CollectionFormat {
        val zip = try {
            ZipFile(archive)
        } catch (e: ZipException) {
            throw ImportException(ImportError.NO_ES_RESPALDO, e)
        }
        zip.use {
            val (format, entry) = CollectionFormat.entries
                .firstNotNullOfOrNull { f -> zip.getEntry(f.entry)?.let { f to it } }
                ?: throw ImportException(ImportError.NO_ES_RESPALDO)

            val size = entry.compressedSize.takeIf { it > 0 } ?: entry.size
            try {
                ProgressInputStream(zip.getInputStream(entry), size, checkCancelled, onProgress).use { input ->
                    dest.outputStream().buffered(BUFFER).use { out ->
                        if (format.zstd) unpackZstd(input, out) else input.copyTo(out, BUFFER)
                    }
                }
            } catch (e: IOException) {
                throw if (isNoSpace(e)) ImportException(ImportError.SIN_ESPACIO, e) else ImportException(ImportError.DANADO, e)
            }
            SqliteFile.prepare(dest)
            return format
        }
    }

    /** Copia [input] a [dest] reportando bytes copiados. */
    fun copy(
        input: InputStream,
        dest: File,
        size: Long?,
        checkCancelled: () -> Unit = {},
        onProgress: (Float?) -> Unit = {},
    ) {
        try {
            input.use { src ->
                dest.outputStream().use { out ->
                    val buf = ByteArray(BUFFER)
                    var copied = 0L
                    var lastReport = -1L
                    while (true) {
                        checkCancelled()
                        val n = src.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        copied += n
                        if (copied - lastReport >= REPORT_EVERY) {
                            lastReport = copied
                            onProgress(size?.takeIf { it > 0 }?.let { (copied.toFloat() / it).coerceIn(0f, 1f) })
                        }
                    }
                }
            }
        } catch (e: IOException) {
            throw if (isNoSpace(e)) ImportException(ImportError.SIN_ESPACIO, e) else ImportException(ImportError.NO_SE_ABRE, e)
        }
    }

    internal fun isNoSpace(e: Throwable): Boolean {
        var t: Throwable? = e
        while (t != null) {
            val m = t.message ?: ""
            if ("ENOSPC" in m || "No space left" in m) return true
            t = t.cause
        }
        return false
    }

    private const val BUFFER = 64 * 1024
    private const val REPORT_EVERY = 512 * 1024L
}

/** Ajustes al archivo SQLite extraído antes de abrirlo. */
object SqliteFile {
    private val MAGIC = "SQLite format 3\u0000".toByteArray(Charsets.US_ASCII)

    /**
     * Verifica que sea SQLite y lo pasa del modo WAL al de diario clásico (bytes 18 y 19 del
     * encabezado = 1). La colección de AnkiDroid viene en WAL (2, 2); abrir en solo lectura
     * una base WAL sin sus archivos `-wal`/`-shm` puede fallar. El archivo es una copia
     * temporal, así que modificarlo no toca nada del usuario.
     */
    fun prepare(file: File) {
        RandomAccessFile(file, "rw").use { raf ->
            if (raf.length() < 100) throw ImportException(ImportError.DANADO)
            val header = ByteArray(MAGIC.size)
            raf.readFully(header)
            if (!header.contentEquals(MAGIC)) throw ImportException(ImportError.DANADO)
            raf.seek(18)
            val write = raf.read()
            val read = raf.read()
            if (write == 2 || read == 2) {
                raf.seek(18)
                raf.write(byteArrayOf(1, 1))
            }
        }
    }
}

/** Cuenta los bytes leídos para la barra de progreso y revisa la cancelación. */
private class ProgressInputStream(
    input: InputStream,
    private val size: Long,
    private val checkCancelled: () -> Unit,
    private val onProgress: (Float) -> Unit,
) : FilterInputStream(input) {
    private var read = 0L
    private var lastReport = 0L

    override fun read(): Int {
        val b = super.read()
        if (b >= 0) advance(1)
        return b
    }

    override fun read(b: ByteArray, off: Int, len: Int): Int {
        val n = super.read(b, off, len)
        if (n > 0) advance(n.toLong())
        return n
    }

    private fun advance(n: Long) {
        read += n
        if (read - lastReport >= 256 * 1024) {
            lastReport = read
            checkCancelled()
            if (size > 0) onProgress((read.toFloat() / size).coerceIn(0f, 1f))
        }
    }
}
