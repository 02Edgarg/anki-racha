package dev.ankiracha.importer

import dev.ankiracha.domain.AnkiDayCalendar
import java.time.Instant
import java.time.LocalDate
import java.util.TreeMap

/**
 * Agrupa repasos del `revlog` por día de Anki (zona del teléfono + hora de corte).
 *
 * Pensado para recorrer millones de filas sin cargarlas en memoria: las filas llegan
 * ordenadas por `id` (milisegundos epoch), así que solo se guarda el conjunto de tarjetas
 * del día en curso. Si un día reaparece fuera de orden (raro: `id` no monótono por relojes
 * mal puestos), sus conteos se suman.
 */
class ReviewDayCounter(private val calendar: AnkiDayCalendar) {

    private val days = TreeMap<LocalDate, IntArray>() // [repasos, tarjetas]

    private var current: LocalDate? = null
    private var currentStartMs = Long.MAX_VALUE
    private var currentEndMs = Long.MIN_VALUE
    private var currentReviews = 0
    private val currentCards = HashSet<Long>()

    var total: Long = 0
        private set

    fun add(reviewIdMs: Long, cardId: Long) {
        // Atajo: casi siempre la fila cae en el mismo día que la anterior.
        if (reviewIdMs !in currentStartMs until currentEndMs) {
            val day = calendar.dayOf(Instant.ofEpochMilli(reviewIdMs))
            if (day != current) {
                flush()
                current = day
            }
            currentStartMs = calendar.startOf(day).toEpochMilli()
            currentEndMs = calendar.endOf(day).toEpochMilli()
        }
        currentReviews++
        currentCards.add(cardId)
        total++
    }

    /** Días encontrados, en orden. */
    fun result(): List<ImportedDay> {
        flush()
        return days.map { (date, acc) -> ImportedDay(date, acc[0], acc[1]) }
    }

    private fun flush() {
        val day = current ?: return
        if (currentReviews > 0) {
            val acc = days.getOrPut(day) { IntArray(2) }
            acc[0] += currentReviews
            acc[1] += currentCards.size
        }
        current = null
        currentStartMs = Long.MAX_VALUE
        currentEndMs = Long.MIN_VALUE
        currentReviews = 0
        currentCards.clear()
    }
}
