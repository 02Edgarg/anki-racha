package dev.ankiracha.importer

import java.time.LocalDate

/** Pasos que muestra la pantalla del importador, en orden. */
enum class ImportStep(val label: String) {
    COPIANDO("Copiando respaldo"),
    DESCOMPRIMIENDO("Descomprimiendo colección"),
    LEYENDO("Leyendo repasos"),
    CALCULANDO("Calculando racha"),
}

/** Avance: paso actual y fracción de ese paso (0–1), o `null` si no se conoce el total. */
data class ImportProgress(val step: ImportStep, val fraction: Float?)

/** Base de datos encontrada dentro del respaldo, en el orden en que se busca (sección 9). */
enum class CollectionFormat(val entry: String, val zstd: Boolean) {
    /** Anki 2.1.50+ y AnkiDroid 2.16+: SQLite comprimido con zstd. */
    ANKI21B("collection.anki21b", zstd = true),
    ANKI21("collection.anki21", zstd = false),
    ANKI2("collection.anki2", zstd = false),
}

/** Errores que el usuario puede resolver; cada uno trae su texto. */
enum class ImportError(val title: String, val detail: String) {
    NO_ES_RESPALDO(
        "El archivo no es un respaldo de Anki",
        "Elige un .colpkg (o .apkg) exportado desde AnkiDroid.",
    ),
    SIN_REPASOS(
        "El respaldo no tiene repasos",
        "Exporta de nuevo la colección con «Incluir programación» activado.",
    ),
    DANADO(
        "No se pudo leer el respaldo",
        "El archivo parece incompleto o dañado. Exporta la colección otra vez.",
    ),
    SIN_ESPACIO(
        "No hay espacio suficiente",
        "Libera espacio en el teléfono: el respaldo se descomprime temporalmente.",
    ),
    NO_SE_ABRE(
        "No se pudo abrir el archivo",
        "Vuelve a elegirlo desde el selector de archivos.",
    ),
}

class ImportException(val error: ImportError, cause: Throwable? = null) :
    Exception(error.title + (cause?.message?.let { ": $it" } ?: ""), cause)

/** Un día de Anki encontrado en el `revlog` del respaldo. */
data class ImportedDay(
    val date: LocalDate,
    /** Filas de `revlog` (repasos). */
    val reviews: Int,
    /** Tarjetas distintas: la misma medida que `prop:rated` y que [dev.ankiracha.data.db.DayRecord.cardsDone]. */
    val cards: Int,
)

/** Resumen que se muestra al terminar (sección 9, paso 7). */
data class ImportSummary(
    val fileName: String,
    val format: CollectionFormat,
    /** Días con estudio en el respaldo (hasta hoy). */
    val daysImported: Int,
    val reviews: Long,
    val firstDay: LocalDate?,
    val lastDay: LocalDate?,
    /** Días que Anki Racha no tenía como estudiados antes de importar. */
    val newDays: Int,
    val currentStreak: Int,
    val longestStreak: Int,
    val freezers: Int,
    /** Días cerrados que cambiaron de resultado con la importación. */
    val corrections: Int,
    /** Hora de corte guardada en la colección (`null` si no se encontró). */
    val ankiRollover: Int?,
    /** Hora de corte con la que se agruparon los días. */
    val rolloverUsed: Int,
    /** `true` si se adoptó la hora de corte del respaldo (solo durante el onboarding). */
    val rolloverAdopted: Boolean,
    /** `true` si después de importar se leyeron los días recientes de AnkiDroid. */
    val checkedWithAnkiDroid: Boolean,
    /** Repasos con fecha posterior a hoy (reloj del teléfono atrasado); se ignoran. */
    val futureDaysIgnored: Int,
) {
    val rolloverMismatch: Boolean get() = ankiRollover != null && ankiRollover != rolloverUsed
}

/** Estado del importador que observa la pantalla. */
sealed interface ImportState {
    data object Idle : ImportState
    data class Running(val fileName: String, val progress: ImportProgress) : ImportState
    data class Done(val summary: ImportSummary) : ImportState
    data class Failed(val fileName: String?, val error: ImportError, val technical: String?) : ImportState
}
