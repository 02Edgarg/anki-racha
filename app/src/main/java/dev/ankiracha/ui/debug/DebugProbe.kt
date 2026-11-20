package dev.ankiracha.ui.debug

import dev.ankiracha.data.anki.AnkiSource
import dev.ankiracha.data.anki.AnkiStatus
import dev.ankiracha.data.anki.AnkiUnavailableException
import dev.ankiracha.data.anki.Decks
import dev.ankiracha.data.anki.SearchRejectedException
import dev.ankiracha.text.Plurals

/**
 * Pruebas de la checklist de la Fase 0 ("Checklist para el teléfono"). Hace falta dentro de
 * la app porque `adb shell content query` no tiene el permiso de AnkiDroid.
 *
 * Kotlin puro: corre sobre [AnkiSource] y mide cada consulta con [nanoTime].
 */
class DebugProbe(
    private val source: AnkiSource,
    private val nanoTime: () -> Long = System::nanoTime,
) {
    data class Check(val label: String, val value: String, val ok: Boolean? = null, val ms: Long? = null)

    suspend fun run(maxWalkBack: Int = 400): List<Check> {
        val out = ArrayList<Check>()
        out += Check("Versión de AnkiDroid", source.ankiDroidVersion() ?: "no instalado")

        val status = source.status()
        out += Check("Estado de la conexión", status.name, ok = status == AnkiStatus.OK)
        if (status != AnkiStatus.OK) {
            out += Check("Sin crash", "La revisión terminó sin error con estado $status", ok = true)
            return out
        }

        try {
            val (decks, decksMs) = timed { source.decks() }
            out += Check("Primera consulta (mazos)", "${decks.size} mazos", ok = decksMs < 300, ms = decksMs)

            val top = decks.filter { it.isTopLevel }
            out += Check("Pendientes de primer nivel", "${Decks.pendingTotal(decks, null)} (AnkiHeat: 106 el 6 nov)")
            top.forEach { d ->
                out += Check("  · ${d.name}", "${d.pending} = ${d.learn} apr + ${d.review} rep + ${d.new} nuevas")
            }
            val sumAll = decks.sumOf { it.pending }
            if (sumAll != Decks.pendingTotal(decks, null)) {
                out += Check("Suma de todas las filas", "$sumAll (cuenta doble, no se usa)")
            }

            val (today, todayMs) = timed { source.cardsAnsweredOn(0, null) }
            out += Check("prop:rated=0 (hoy)", Plurals.cards(today), ok = null, ms = todayMs)
            for (k in 1..2) {
                val (n, ms) = timed { source.cardsAnsweredOn(k, null) }
                out += Check("prop:rated=-$k", Plurals.cards(n), ms = ms)
            }

            val (back, backMs) = timed {
                var k = 1
                while (k <= maxWalkBack && source.cardsAnsweredOn(k, null) > 0) k++
                k - 1
            }
            val streak = back + if (today > 0) 1 else 0
            out += Check(
                "Racha hacia atrás",
                "$streak días ($back antes de hoy${if (today > 0) " + hoy" else ""}) · AnkiHeat: 3 el 6 nov",
                ms = backMs,
            )
        } catch (e: SearchRejectedException) {
            out += Check("prop:rated", "Rechazado por AnkiDroid → se usa el método de conteos", ok = false)
        } catch (e: AnkiUnavailableException) {
            out += Check("Consulta", "Falló con estado ${e.status}", ok = false)
        }
        return out
    }

    private suspend fun <T> timed(block: suspend () -> T): Pair<T, Long> {
        val start = nanoTime()
        val value = block()
        return value to (nanoTime() - start) / 1_000_000
    }

    companion object {
        fun asText(checks: List<Check>): String = checks.joinToString("\n") { c ->
            val mark = when (c.ok) { true -> "✓"; false -> "✗"; null -> "·" }
            "$mark ${c.label}: ${c.value}" + (c.ms?.let { " ($it ms)" } ?: "")
        }
    }
}
