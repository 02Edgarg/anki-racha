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
     * Los mazos elegidos que no están dentro de otro elegido: los que de verdad se suman.
     * Elegir "Japonés" y "Japonés::Kanji" es lo mismo que elegir solo "Japonés".
     */
    fun roots(decks: List<DeckInfo>, selected: Set<Long>): List<DeckInfo> {
        val chosen = decks.filter { it.id in selected }
        return chosen.filter { deck -> chosen.none { other -> deck.isDescendantOf(other.name) } }
    }

    /**
     * Nombre corto de la selección para el widget y Ajustes: "Todos los mazos", el último
     * tramo del nombre si es un solo mazo ("Kanji"), o "3 mazos".
     */
    fun label(decks: List<DeckInfo>, selected: Set<Long>?): String {
        if (selected == null) return ALL_LABEL
        val roots = roots(decks, selected)
        return when (roots.size) {
            0 -> "Ningún mazo"
            1 -> roots.single().name.substringAfterLast(AnkiContract.DECK_SEPARATOR)
            else -> "${roots.size} mazos"
        }
    }

    const val ALL_LABEL = "Todos los mazos"

    /** Selección después de que aparecieron mazos nuevos en AnkiDroid. */
    data class Adopted(val included: Set<Long>, val known: Set<Long>, val added: Set<Long>)

    /**
     * Sección 12: "los mazos nuevos entran incluidos". Con una selección explícita, un mazo
     * que no existía al elegirla ([known]) se agrega a [included]. Los mazos borrados se
     * quitan de las dos listas.
     *
     * @return `null` si no hay nada que cambiar ("Todos" o ningún mazo nuevo ni borrado).
     */
    fun adoptNew(decks: List<DeckInfo>, included: Set<Long>?, known: Set<Long>?): Adopted? {
        if (included == null || decks.isEmpty()) return null
        val all = decks.mapTo(LinkedHashSet()) { it.id }
        // Sin lista de conocidos (selección de antes de la Fase 6): se toma la actual como base.
        val baseline = known ?: return Adopted(included.intersect(all), all, emptySet())
        val added = all - baseline
        val keptIncluded = included.intersect(all)
        if (added.isEmpty() && keptIncluded == included && baseline == all) return null
        return Adopted(keptIncluded + added, all, added)
    }

    /** Una fila del selector de mazos de Ajustes. */
    data class PickerRow(
        val id: Long,
        val name: String,
        /** Último tramo del nombre ("Kanji"). */
        val shortName: String,
        /** 0 = primer nivel. */
        val depth: Int,
        val pending: Int,
        val checked: Boolean,
        /** Incluido porque un mazo padre está elegido: la casilla no se puede cambiar. */
        val implied: Boolean,
    )

    /** Árbol de mazos en el orden de AnkiDroid (alfabético por nombre completo). */
    fun pickerRows(decks: List<DeckInfo>, selected: Set<Long>): List<PickerRow> {
        val chosenNames = decks.filter { it.id in selected }.map { it.name }
        return decks
            .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.name.replace(AnkiContract.DECK_SEPARATOR, "\u0000") })
            .map { d ->
                val implied = chosenNames.any { d.isDescendantOf(it) }
                PickerRow(
                    id = d.id,
                    name = d.name,
                    shortName = d.name.substringAfterLast(AnkiContract.DECK_SEPARATOR),
                    depth = d.name.split(AnkiContract.DECK_SEPARATOR).size - 1,
                    pending = d.pending,
                    checked = implied || d.id in selected,
                    implied = implied,
                )
            }
    }

    /**
     * Cambia la casilla de [id]. Al elegir un padre se quitan sus submazos de la lista (ya van
     * incluidos); una casilla incluida por su padre no cambia.
     */
    fun toggle(decks: List<DeckInfo>, selected: Set<Long>, id: Long): Set<Long> {
        val deck = decks.firstOrNull { it.id == id } ?: return selected
        val chosenNames = decks.filter { it.id in selected }.map { it.name }
        if (chosenNames.any { deck.isDescendantOf(it) }) return selected
        return if (id in selected) {
            selected - id
        } else {
            val descendants = decks.filter { it.isDescendantOf(deck.name) }.map { it.id }.toSet()
            (selected - descendants) + id
        }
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
