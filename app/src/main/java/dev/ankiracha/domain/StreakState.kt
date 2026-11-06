package dev.ankiracha.domain

import java.time.LocalDate
import kotlin.math.max

/**
 * Lo que se sabe de un día de Anki, venga de la API, del muestreo, del importador o de la
 * señal manual. [previousOutcome] es cómo se resolvió el día la última vez que se cerró
 * (`null` si nunca se ha cerrado); el motor lo usa para detectar correcciones y para
 * respetar días congelados fuera de la ventana de corrección.
 */
data class DayFact(
    val date: LocalDate,
    val studied: Boolean,
    /** Estudiado y con 0 pendientes en los mazos incluidos. Solo cuenta si [studied]. */
    val complete: Boolean = false,
    /** Estimado de tarjetas hechas ese día. */
    val cardsDone: Int = 0,
    val previousOutcome: DayOutcome? = null,
) {
    /**
     * Fusión de dos fuentes (sección 9): un día es estudiado si cualquiera lo dice.
     * Nunca pasa de estudiado a no estudiado.
     */
    fun mergedWith(other: DayFact): DayFact {
        require(date == other.date) { "No se pueden fusionar días distintos: $date y ${other.date}" }
        return DayFact(
            date = date,
            studied = studied || other.studied,
            complete = complete || other.complete,
            cardsDone = max(cardsDone, other.cardsDone),
            previousOutcome = previousOutcome ?: other.previousOutcome,
        )
    }
}

/** Cómo quedó un día cerrado. */
enum class DayOutcome {
    ESTUDIADO,
    CONGELADO,
    SIN_ESTUDIO,
}

/** Resolución de un día cerrado tras el recálculo. Se guarda en Room. */
data class DayResolution(
    val date: LocalDate,
    val outcome: DayOutcome,
    val streakAfter: Int,
    val freezersAfter: Int,
)

enum class EventType {
    CONGELADOR_GANADO,
    CONGELADOR_GASTADO,
    CONGELADOR_PERDIDO,
    RACHA_ROTA,
    CORRECCION,
}

enum class Motivo {
    /** La racha llegó a un múltiplo de los días por hito. */
    HITO,
    /** Día completo: estudiado y 0 pendientes. */
    TERMINAR_TODO,
    /** Día cerrado sin estudio. */
    DIA_SIN_ESTUDIO,
    /** Un día cerrado cambió al llegar datos nuevos (sincronización o importación). */
    CORRECCION_SYNC,
}

/**
 * Evento de racha para la tabla `streak_events`.
 *
 * [key] identifica el evento de forma estable: recalcular con los mismos datos produce las
 * mismas claves, así que guardar con "insertar o ignorar" nunca duplica eventos.
 */
data class StreakEvent(
    val date: LocalDate,
    val type: EventType,
    val motivo: Motivo,
    val freezersDelta: Int,
    val streakAfter: Int,
    val freezersAfter: Int,
    /** Texto libre para depurar (no forma parte de la clave salvo en correcciones). */
    val detail: String? = null,
) {
    val key: String
        get() = buildString {
            append(date).append('|').append(type).append('|').append(motivo)
            if (type == EventType.CORRECCION && detail != null) append('|').append(detail)
        }
}

/** Estado visual de la flama (sección 6). El estado "Error" lo decide la capa de datos. */
enum class FlameState {
    /** Hoy aún no estudio y hay racha. */
    APAGADA,
    /** Hoy ya estudié. */
    ENCENDIDA,
    /** Hoy estudié y terminé todo. */
    COMPLETA,
    /** Ayer se gastó un congelador y hoy aún no estudio. */
    CONGELADA,
    /** Racha en 0 y hoy aún no estudio. */
    SIN_RACHA,
}

/** Estado de la racha para el día de Anki actual. */
data class StreakState(
    /** Día de Anki actual (nunca anterior al último día cerrado + 1). */
    val today: LocalDate,
    /** Racha mostrada: incluye hoy si ya se estudió. */
    val streak: Int,
    val freezers: Int,
    val longestStreak: Int,
    val studiedToday: Boolean,
    val completeToday: Boolean,
    val cardsToday: Int,
    val frozenYesterday: Boolean,
    /** Último día cerrado (hoy − 1) o `null` si no hay historial. */
    val lastClosedDay: LocalDate?,
    val flame: FlameState,
)

data class StreakResult(
    val state: StreakState,
    /** Un registro por cada día cerrado desde el primer día estudiado. */
    val resolutions: List<DayResolution>,
    /** Todos los eventos del historial, en orden. Guardar con "insertar o ignorar" por [StreakEvent.key]. */
    val events: List<StreakEvent>,
) {
    /** Eventos desde [date] (incluido); útil para la pantalla de toque. */
    fun eventsSince(date: LocalDate): List<StreakEvent> = events.filter { !it.date.isBefore(date) }
}
