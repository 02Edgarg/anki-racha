package dev.ankiracha.widget

import dev.ankiracha.domain.FlameState
import dev.ankiracha.domain.StreakState
import dev.ankiracha.text.Plurals
import java.time.LocalDate

/*
 * Modelo del widget en Kotlin puro (sin Android): decide qué se dibuja a partir del
 * estado de la racha. WidgetRenderer solo traduce este modelo a RemoteViews.
 */

/** Estado visual del widget (sección 7): los cinco de la flama más "Error". */
enum class WidgetVisual {
    APAGADA,
    ENCENDIDA,
    COMPLETA,
    CONGELADA,
    SIN_RACHA,
    ERROR,
    ;

    /** Estados con animación por cuadros en el widget (los demás son estáticos). */
    val animated: Boolean get() = this == APAGADA || this == ENCENDIDA || this == COMPLETA || this == CONGELADA

    companion object {
        fun of(flame: FlameState): WidgetVisual = when (flame) {
            FlameState.APAGADA -> APAGADA
            FlameState.ENCENDIDA -> ENCENDIDA
            FlameState.COMPLETA -> COMPLETA
            FlameState.CONGELADA -> CONGELADA
            FlameState.SIN_RACHA -> SIN_RACHA
        }
    }
}

/** Tamaño del widget según las celdas que ocupa. */
enum class WidgetSize {
    /** 2×1: flama + número + congeladores. */
    COMPACTO,
    /** 2×2: alcance, pendientes, flama, número, cubitos. */
    NORMAL,
    /** 4×2: lo anterior + frase de estado y tarjetas de hoy. */
    AMPLIO,
    ;

    companion object {
        /**
         * Ancho mínimo (dp) a partir del cual se usa el layout amplio. One UI (S25 Ultra)
         * reporta ≈ 240 dp para 3 celdas y ≈ 380 dp para 4: el amplio solo cabe bien en 4.
         */
        const val AMPLIO_MIN_WIDTH_DP = 300f

        /**
         * Alto (dp) por debajo del cual se usa el layout compacto. One UI reporta ≈ 103 dp
         * para 1 fila (incluye el margen) y ≈ 196 dp para 2; el 2×2 necesita unos 155 dp.
         */
        const val COMPACTO_MAX_HEIGHT_DP = 140f

        /**
         * Elige el layout con el tamaño que reporta el lanzador. Android < 12 solo da
         * rangos (mín/máx); se recomienda pasar el ancho mínimo y el alto mínimo, que son
         * los del modo vertical, para no cortar contenido.
         */
        fun from(widthDp: Float, heightDp: Float): WidgetSize = when {
            heightDp in 0f..<COMPACTO_MAX_HEIGHT_DP -> COMPACTO
            widthDp >= AMPLIO_MIN_WIDTH_DP -> AMPLIO
            else -> NORMAL
        }
    }
}

/** Cómo se dibuja cada cubito de la fila de congeladores. */
enum class FreezerSlot {
    /** Congelador disponible. */
    LLENO,
    /** Congelador ganado hoy (borde dorado). */
    NUEVO,
    /** Hueco hasta el tope. */
    VACIO,
}

/** A dónde lleva el toque. */
enum class TapTarget {
    /** Pantalla de toque (refresca, celebra y abre AnkiDroid). */
    PANTALLA_TOQUE,
    /** La solución del problema (permiso, API, instalar AnkiDroid). Nunca abre AnkiDroid. */
    SOLUCION,
}

/** Problema que impide leer AnkiDroid; los textos los arma la capa de datos (StatusText). */
data class WidgetProblem(
    /** Línea principal, p. ej. "Activa la API de AnkiDroid". */
    val title: String,
    /** Línea secundaria, p. ej. "Toca para arreglarlo". */
    val detail: String = "Toca para arreglarlo",
)

/** Todo lo que el widget necesita saber, ya leído de Room/DataStore. */
data class WidgetInput(
    /** Último estado calculado; `null` si nunca se ha sincronizado. */
    val state: StreakState?,
    /** Día de Anki actual según el reloj, para detectar un estado de un día anterior. */
    val currentDay: LocalDate,
    /** Pendientes de los mazos incluidos en la última lectura; `null` si no se sabe. */
    val pending: Int?,
    /** "Todos los mazos", el nombre del mazo o "3 mazos". */
    val scopeLabel: String,
    /** Tope de congeladores (`null` = sin tope). */
    val freezerCap: Int?,
    /** Hora de corte (0–23) para "Termina antes de las 4:00". */
    val rolloverHour: Int,
    /** Congeladores ganados hoy (para marcar los cubitos con borde dorado). */
    val freezersEarnedToday: Int = 0,
    /** Problema actual con AnkiDroid; si no es `null`, el widget muestra "Error". */
    val problem: WidgetProblem? = null,
)

/** Lo que se dibuja. Todos los textos ya vienen formateados en español. */
data class WidgetModel(
    val visual: WidgetVisual,
    /** Arriba a la izquierda: alcance o "Anki Racha" en error. */
    val headerLeft: String,
    /**
     * [headerLeft] para el 2×2, donde junto a "Todo listo" no cabe "Todos los mazos" y se
     * cortaba en "Todos los ma…". Los nombres de mazo se quedan igual (y se cortan si no caben).
     */
    val headerLeftShort: String = headerLeft,
    /** Arriba a la derecha: "106 pend.", "Todo listo" o "sin datos". */
    val headerRight: String,
    /** `headerRight` va en dorado ("Todo listo"). */
    val headerRightGold: Boolean,
    val streak: Int,
    /** Bajo el número: "DÍAS DE RACHA" (2×2, 4×2) o "DÍAS" (2×1). */
    val streakLabel: String,
    val streakLabelShort: String,
    val freezers: Int,
    /** Cubitos a dibujar (máximo [MAX_SLOTS]). Vacío en "Sin racha" sin congeladores y en "Error". */
    val slots: List<FreezerSlot>,
    /**
     * Texto junto a los cubitos cuando no caben todos: "×7". `null` si los cubitos ya
     * dicen todo.
     */
    val slotsOverflow: String?,
    /** En lugar de los cubitos (2×2): "Repasa hoy para empezar". */
    val invitation: String?,
    /** 4×2: frase de estado (puede tener un salto de línea). */
    val headline: String,
    /** 4×2: segunda línea ("≈ 42 tarjetas hechas hoy", "Termina antes de las 4:00"). */
    val subline: String,
    /** 4×2: "3 de 5 congeladores". */
    val freezersText: String,
    /** Error: título y detalle (en los demás estados, `null`). */
    val problem: WidgetProblem?,
    val tap: TapTarget,
    /** El estado es de un día anterior (no se ha podido sincronizar desde el corte). */
    val stale: Boolean,
) {
    companion object {
        /** Cubitos que caben en la fila del diseño. */
        const val MAX_SLOTS = 5
    }
}

object WidgetModels {

    fun build(input: WidgetInput): WidgetModel {
        input.problem?.let { return errorModel(input, it) }
        val state = input.state ?: return errorModel(
            input,
            WidgetProblem("Abre Anki Racha", "Toca para configurarla"),
        )

        // Si el último estado es de un día anterior (WorkManager retrasado, teléfono apagado),
        // lo de "hoy" ya no vale: se muestra como "aún no estudias hoy" con la racha guardada
        // hasta que la siguiente sincronización cierre el día.
        val stale = state.today.isBefore(input.currentDay)
        val visual = if (stale) {
            if (state.streak == 0) WidgetVisual.SIN_RACHA else WidgetVisual.APAGADA
        } else {
            WidgetVisual.of(state.flame)
        }
        val cardsToday = if (stale) 0 else state.cardsToday
        val earnedToday = if (stale) 0 else input.freezersEarnedToday

        val slots = slots(state.freezers, input.freezerCap, earnedToday)
        val showInvitation = visual == WidgetVisual.SIN_RACHA && state.freezers == 0
        val deadline = deadline(input.rolloverHour)

        val (headline, subline) = when (visual) {
            WidgetVisual.APAGADA -> "¡Te falta tu racha de hoy!" to deadline
            WidgetVisual.ENCENDIDA -> "¡Racha encendida!\nYa estudiaste hoy." to cardsLine(cardsToday)
            WidgetVisual.COMPLETA -> "¡Terminaste todo!\nDía completo." to cardsLine(cardsToday)
            WidgetVisual.CONGELADA -> "Racha salvada\ncon un congelador" to deadline
            WidgetVisual.SIN_RACHA -> "Repasa hoy\npara empezar una racha" to deadline
            WidgetVisual.ERROR -> error("inalcanzable")
        }

        val complete = visual == WidgetVisual.COMPLETA
        return WidgetModel(
            visual = visual,
            headerLeft = input.scopeLabel,
            headerLeftShort = shortScope(input.scopeLabel),
            headerRight = when {
                complete -> "Todo listo"
                input.pending == null -> "—"
                else -> "${input.pending} pend."
            },
            headerRightGold = complete,
            streak = state.streak,
            streakLabel = "DÍAS DE RACHA",
            streakLabelShort = Plurals.of(state.streak, "DÍA", "DÍAS"),
            freezers = state.freezers,
            slots = if (showInvitation) emptyList() else slots.first,
            slotsOverflow = if (showInvitation) null else slots.second,
            invitation = if (showInvitation) "Repasa hoy para empezar" else null,
            headline = headline,
            subline = subline,
            freezersText = freezersText(state.freezers, input.freezerCap),
            problem = null,
            tap = TapTarget.PANTALLA_TOQUE,
            stale = stale,
        )
    }

    /** "Todos los mazos" → "Todos"; cualquier otro alcance se queda igual. */
    internal fun shortScope(scope: String): String = if (scope == ALL_DECKS) "Todos" else scope

    private const val ALL_DECKS = "Todos los mazos"

    private fun errorModel(input: WidgetInput, problem: WidgetProblem) = WidgetModel(
        visual = WidgetVisual.ERROR,
        headerLeft = "Anki Racha",
        headerRight = "sin datos",
        headerRightGold = false,
        streak = input.state?.streak ?: 0,
        streakLabel = "DÍAS DE RACHA",
        streakLabelShort = "DÍAS",
        freezers = input.state?.freezers ?: 0,
        slots = emptyList(),
        slotsOverflow = null,
        invitation = null,
        headline = problem.title,
        subline = problem.detail,
        freezersText = "",
        problem = problem,
        tap = TapTarget.SOLUCION,
        stale = false,
    )

    /**
     * Fila de cubitos: tantos huecos como el tope (máximo 5). Los ganados hoy van al final
     * de los llenos con borde dorado. Si hay más congeladores que cubitos, se agrega "×N"
     * con el total disponible.
     */
    internal fun slots(freezers: Int, cap: Int?, earnedToday: Int): Pair<List<FreezerSlot>, String?> {
        val total = WidgetModel.MAX_SLOTS.coerceAtMost(cap ?: WidgetModel.MAX_SLOTS)
        val filled = freezers.coerceIn(0, total)
        val nuevos = earnedToday.coerceIn(0, filled)
        val list = List(total) { i ->
            when {
                i < filled - nuevos -> FreezerSlot.LLENO
                i < filled -> FreezerSlot.NUEVO
                else -> FreezerSlot.VACIO
            }
        }
        // Solo cuando los cubitos no alcanzan a decir cuántos hay.
        val overflow = if (freezers > total) "×$freezers" else null
        return list to overflow
    }

    internal fun freezersText(freezers: Int, cap: Int?): String = when {
        cap != null -> "$freezers de $cap congeladores"
        else -> Plurals.freezers(freezers)
    }

    internal fun cardsLine(cards: Int): String = when {
        cards <= 0 -> "Sigue cuando quieras"
        else -> "≈ ${Plurals.count(cards, "tarjeta hecha", "tarjetas hechas")} hoy"
    }

    /** "Termina antes de las 4:00", "de la 1:00", "de medianoche". */
    internal fun deadline(hour: Int): String = when (hour) {
        0 -> "Termina antes de medianoche"
        1, 13 -> "Termina antes de la $hour:00"
        else -> "Termina antes de las $hour:00"
    }
}
