package dev.ankiracha.importer

import com.github.luben.zstd.ZstdInputStream
import java.io.InputStream
import java.io.OutputStream

/**
 * Descomprime `collection.anki21b` con zstd-jni, en flujo (sin cargar el archivo en memoria).
 * Acepta varios cuadros zstd seguidos, como los que escribe Anki.
 */
object ZstdUnpacker {
    fun unpack(input: InputStream, output: OutputStream) {
        ZstdInputStream(input).use { z -> z.copyTo(output, 64 * 1024) }
    }
}
