package dev.ankiracha.data.anki

/**
 * Estado de la conexión con AnkiDroid. Todo lo que no sea [OK] se muestra como el estado
 * "Error" del widget, con un texto y un botón que llevan a la solución.
 */
enum class AnkiStatus {
    OK,
    /** AnkiDroid no está instalado (o no es visible: falta `<queries>`). */
    NOT_INSTALLED,
    /** "Habilitar API de AnkiDroid" está apagado: el proveedor está deshabilitado. */
    API_DISABLED,
    /** Falta el permiso READ_WRITE_DATABASE. */
    NO_PERMISSION,
    /** El proveedor existe pero la consulta devolvió `null` o falló por otra causa. */
    UNAVAILABLE,
}

/** Cómo se detecta el estudio del día (Fase 0, "Método elegido"). */
enum class DetectionMethod {
    /** Búsqueda `prop:rated` por la API: señal principal. */
    API,
    /** Método de conteos de la especificación (máximo − mínimo de pendientes): respaldo. */
    COUNTS,
}

/** Lectura fallida: AnkiDroid no está disponible por [status]. */
class AnkiUnavailableException(val status: AnkiStatus, cause: Throwable? = null) :
    Exception("AnkiDroid no disponible: $status", cause)

/** AnkiDroid rechazó la búsqueda (`IllegalArgumentException("Invalid Anki search query")`). */
class SearchRejectedException(val query: String, cause: Throwable? = null) :
    Exception("Búsqueda rechazada: $query", cause)

/**
 * Lo que la app necesita de AnkiDroid. La implementación real es [AnkiDroidSource]; las
 * pruebas usan una falsa, así la sincronización se prueba sin Android.
 */
interface AnkiSource {
    /** Revisión barata (sin consultar el proveedor): instalado, API activa y permiso. */
    fun status(): AnkiStatus

    /**
     * Tarjetas distintas respondidas hace [daysAgo] días de Anki (0 = hoy), con la hora de
     * corte de la colección. [deckIds] `null` = todos los mazos.
     *
     * @throws AnkiUnavailableException si el proveedor no responde.
     * @throws SearchRejectedException si esta versión de AnkiDroid no acepta `prop:rated`.
     */
    suspend fun cardsAnsweredOn(daysAgo: Int, deckIds: Set<Long>?): Int

    /** Todos los mazos del árbol con sus conteos. @throws AnkiUnavailableException */
    suspend fun decks(): List<DeckInfo>

    /** Versión instalada de AnkiDroid (para la pantalla de depuración), o `null`. */
    fun ankiDroidVersion(): String?
}
