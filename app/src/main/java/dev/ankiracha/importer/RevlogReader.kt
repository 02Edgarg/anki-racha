package dev.ankiracha.importer

import java.io.Closeable

/**
 * Lectura del `revlog` de la colección extraída. [AndroidRevlogReader] la implementa con
 * `android.database.sqlite`; las pruebas puras usan una en memoria.
 */
interface RevlogReader : Closeable {
    /** Repasos que cuentan como estudio (ver [RevlogSql]). */
    fun count(deckIds: Set<Long>?): Long

    /** Recorre los repasos en orden de `id` sin cargarlos en memoria. */
    fun forEach(deckIds: Set<Long>?, block: (reviewIdMs: Long, cardId: Long) -> Unit)

    /** Hora de corte guardada en la colección (`rollover`), o `null` si no se encuentra. */
    fun rolloverHour(): Int?
}

/**
 * Consultas del importador. Siguen la misma regla que `prop:rated` (Fase 0): `ease > 0`, así
 * que "Establecer fecha" y las reprogramaciones manuales no cuentan como estudio.
 *
 * - Con "Todos los mazos" se cuentan también los repasos de tarjetas ya borradas: son estudio
 *   real que la búsqueda de la API ya no ve.
 * - Con mazos elegidos se une con `cards`, igual que `did:` en Anki (mazo original incluido
 *   para tarjetas en mazos filtrados). Las tarjetas borradas no se pueden atribuir a un mazo.
 *
 * `ORDER BY id` recorre la llave primaria: no ordena en memoria.
 */
object RevlogSql {

    fun reviews(deckIds: Set<Long>?): String =
        if (deckIds == null) {
            "SELECT id, cid FROM revlog WHERE ease > 0 ORDER BY id"
        } else {
            "SELECT r.id, r.cid FROM revlog r JOIN cards c ON c.id = r.cid " +
                "WHERE r.ease > 0 AND ${deckFilter(deckIds)} ORDER BY r.id"
        }

    fun count(deckIds: Set<Long>?): String =
        if (deckIds == null) {
            "SELECT COUNT(*) FROM revlog WHERE ease > 0"
        } else {
            "SELECT COUNT(*) FROM revlog r JOIN cards c ON c.id = r.cid WHERE r.ease > 0 AND ${deckFilter(deckIds)}"
        }

    /** Esquema 18 (Anki 2.1.50+): tabla `config`, valor JSON en un blob. */
    const val ROLLOVER_CONFIG = "SELECT val FROM config WHERE key = 'rollover'"

    /** Esquema 11 (colecciones viejas): JSON en `col.conf`. */
    const val ROLLOVER_LEGACY = "SELECT conf FROM col"

    private fun deckFilter(ids: Set<Long>): String {
        // Lista vacía: ningún mazo. IN () no es SQL válido.
        val list = ids.sorted().joinToString(",").ifEmpty { "NULL" }
        return "(c.did IN ($list) OR c.odid IN ($list))"
    }

    private val ROLLOVER_IN_JSON = Regex("\"rollover\"\\s*:\\s*(\\d+)")

    /** Lee la hora de corte de `"4"` (config) o de `{"rollover": 4, …}` (col.conf). */
    fun parseRollover(text: String?): Int? {
        val t = text?.trim() ?: return null
        val n = t.toIntOrNull() ?: ROLLOVER_IN_JSON.find(t)?.groupValues?.get(1)?.toIntOrNull()
        return n?.takeIf { it in 0..23 }
    }
}
