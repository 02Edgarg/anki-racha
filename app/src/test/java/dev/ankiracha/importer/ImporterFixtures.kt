package dev.ankiracha.importer

import java.io.File
import java.time.LocalDate
import java.time.ZoneId

internal val MX_ZONE: ZoneId = ZoneId.of("America/Mexico_City")

/** Milisegundos de [date] a la hora local dada en Mexico City. */
internal fun localMs(date: LocalDate, hour: Int = 12, minute: Int = 0, zone: ZoneId = MX_ZONE): Long =
    date.atTime(hour, minute).atZone(zone).toInstant().toEpochMilli()

/** Copia un recurso de `test/resources` a un archivo temporal. */
internal object TestResources {
    fun file(path: String): File {
        val stream = javaClass.classLoader!!.getResourceAsStream(path)
            ?: error("Falta el recurso de prueba $path (genéralo con tools/gen_sample_backup.py)")
        val out = File.createTempFile("res-", "-" + path.substringAfterLast('/'))
        out.deleteOnExit()
        stream.use { input -> out.outputStream().use { input.copyTo(it) } }
        return out
    }

    fun input(path: String): BackupInput {
        val f = file(path)
        return BackupInput(path.substringAfterLast('/'), f.length()) { f.inputStream() }
    }
}

/** `revlog` en memoria: cada fila es (id en ms, tarjeta). Ya filtrado por `ease > 0`. */
internal class FakeRevlogReader(
    private val rows: List<Pair<Long, Long>>,
    private val rollover: Int? = 4,
    /** Se llama antes de cada fila (para simular una cancelación a la mitad). */
    private val onRow: (Int) -> Unit = {},
) : RevlogReader {
    var requestedDecks: Set<Long>? = null
    var closed = false

    override fun count(deckIds: Set<Long>?): Long {
        requestedDecks = deckIds
        return rows.size.toLong()
    }

    override fun forEach(deckIds: Set<Long>?, block: (reviewIdMs: Long, cardId: Long) -> Unit) {
        rows.sortedBy { it.first }.forEachIndexed { i, (id, cid) ->
            onRow(i)
            block(id, cid)
        }
    }

    override fun rolloverHour() = rollover

    override fun close() {
        closed = true
    }

    companion object {
        /** Un repaso al mediodía de cada día, tarjeta = número de día. */
        fun studyOn(days: Iterable<LocalDate>, rollover: Int? = 4) =
            FakeRevlogReader(days.mapIndexed { i, d -> localMs(d) + i to d.dayOfMonth.toLong() }, rollover)
    }
}

internal fun dates(from: LocalDate, to: LocalDate): List<LocalDate> =
    generateSequence(from) { it.plusDays(1) }.takeWhile { !it.isAfter(to) }.toList()
