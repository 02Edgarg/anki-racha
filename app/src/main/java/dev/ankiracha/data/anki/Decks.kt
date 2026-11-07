package dev.ankiracha.data.anki

/** Un mazo tal como lo da la URI `decks`. Los padres ya incluyen los conteos de sus submazos. */
data class DeckInfo(
    val id: Long,
    /** Nombre completo con "::" ("Japonés::Kanji"). */
    val name: String,
    val learn: Int,
    val review: Int,
    val new: Int,
    val filtered: Boolean = false,
) {
    val pending: Int get() = learn + review + new

    /** `true` si el mazo es de primer nivel (no tiene padre). */
    val isTopLevel: Boolean get() = !name.contains(AnkiContract.DECK_SEPARATOR)

    /** `true` si este mazo está dentro de [ancestorName] (a cualquier profundidad). */
    fun isDescendantOf(ancestorName: String): Boolean =
        name.startsWith(ancestorName + AnkiContract.DECK_SEPARATOR)
}

/** Funciones puras sobre los mazos y las búsquedas; sin Android, para probarlas solas. */
object Decks {

    /**
     * Lee la columna `deck_count`: JSON `[learn, review, new]`. Se parsea a mano para no
     * depender de `org.json` (que en pruebas JVM es un stub). Devuelve `null` si no se entiende.
     */
    fun parseCounts(json: String?): Triple<Int, Int, Int>? {
        if (json == null) return null
        val parts = json.trim().removePrefix("[").removeSuffix("]").split(',')
        if (parts.size != 3) return null
        val n = parts.map { it.trim().toIntOrNull() ?: return null }
        return Triple(n[0], n[1], n[2])
    }

    /**
     * Suma de pendientes sin contar doble (Fase 0: los padres incluyen a sus submazos).
     *
     * - [included] `null` = "Todos": solo los mazos de primer nivel, igual que AnkiDroid
     *   (`DeckNode.totalCardsDue()`, issue 17605).
     * - Con una lista: los mazos incluidos que no tienen un ancestro también incluido.
     *   Si se incluye un padre, sus submazos ya van en su conteo.
     */
    fun pendingTotal(decks: List<DeckInfo>, included: Set<Long>?): Int {
        if (included == null) return decks.filter { it.isTopLevel }.sumOf { it.pending }
        val chosen = decks.filter { it.id in included }
        val chosenNames = chosen.map { it.name }
        return chosen
            .filter { deck -> chosenNames.none { other -> deck.isDescendantOf(other) } }
            .sumOf { it.pending }
    }

    /**
     * Los IDs elegidos más todos sus submazos. `did:` no incluye submazos por sí solo
     * (Fase 0), así que la búsqueda necesita la lista completa. `null` = todos.
     */
    fun withDescendants(decks: List<DeckInfo>, selected: Set<Long>?): Set<Long>? {
        if (selected == null) return null
        val names = decks.filter { it.id in selected }.map { it.name }
        return decks
            .filter { d -> d.id in selected || names.any { d.isDescendantOf(it) } }
            .mapTo(LinkedHashSet()) { it.id }
    }

    /**
     * Búsqueda con sintaxis del navegador de Anki: `prop:rated=-k`, más `did:` si hay mazos.
     * Anki la convierte en una consulta sobre `revlog` con `ease > 0` entre los cortes del día.
     */
    fun ratedQuery(daysAgo: Int, deckIds: Set<Long>?): String {
        require(daysAgo >= 0) { "daysAgo negativo: $daysAgo" }
        val base = "prop:rated=${-daysAgo}"
        if (deckIds == null) return base
        // Sin mazos elegidos, la búsqueda no debe encontrar nada (did:0 no existe).
        val ids = if (deckIds.isEmpty()) "0" else deckIds.sorted().joinToString(",")
        return "$base did:$ids"
    }
}
