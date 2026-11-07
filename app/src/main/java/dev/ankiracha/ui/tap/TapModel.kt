package dev.ankiracha.ui.tap

import dev.ankiracha.data.anki.AnkiStatus
import dev.ankiracha.domain.EventType
import dev.ankiracha.domain.FlameState
import dev.ankiracha.domain.Motivo
import dev.ankiracha.domain.StreakEvent
import dev.ankiracha.domain.StreakState
import dev.ankiracha.ui.StatusText
import dev.ankiracha.widget.FreezerSlot
import dev.ankiracha.widget.WidgetModels
import java.time.LocalDate

/**
 * Pantalla de toque (sección 8), en Kotlin puro: decide qué escenas mostrar, con qué
 * animación, textos y tiempos. [TapScreen] solo las dibuja y [TapActivity] solo las
 * reproduce, guarda lo visto y abre AnkiDroid o la solución.
 */

/** Animación Lottie de cada escena; el archivo es `res/raw/<rawName>.json`. */
enum class TapAnim(val rawName: String, val loops: Boolean) {
    FLAME_OUT("tap_flame_out", true),
    FLAME_LIT("tap_flame_lit", true),
    FLAME_COMPLETE("tap_flame_complete", true),
    FLAME_FROZEN("tap_flame_frozen", true),
    FLAME_NONE("tap_flame_none", false),
    /** Apagada → encendida: estudio nuevo detectado. */
    IGNITE("tap_ignite", false),
    /** Cubo de hielo que cae: congelador ganado. */
    FREEZER_EARNED("tap_freezer_earned", false),
    /** Se pierde por tope lleno: el cubo cae y se deshace. */
    FREEZER_LOST("tap_freezer_lost", false),
    /** El hielo envuelve la flama: día salvado con un congelador. */
    FREEZER_SPENT("tap_freezer_spent", false),
    /** La flama se apaga hasta quedar gris. */
    STREAK_BROKEN("tap_streak_broken", false),
    /** El hielo se derrite y la flama vuelve: corrección por sincronización. */
    STREAK_RESTORED("tap_streak_restored", false),
    ERROR("tap_error", false),
}

/** Colores de la paleta del diseño; [TapScreen] los traduce a `Color`. */
enum class Accent { FLAMA, ORO, HIELO, CENIZA, BRASA }

enum class ChipIcon { ARRIBA, COPO, ESCUDO, ALERTA, REPARAR }

enum class SceneKind {
    /** Estado del día sin nada nuevo que celebrar. */
    STATE,
    /** Apagada → encendida. */
    LIT,
    /** Congelador por hito de racha (o perdido por tope). */
    MILESTONE,
    /** Día completo: congelador por terminar todo (o perdido por tope). */
    COMPLETE,
    /** Uno o más días salvados con congelador. */
    FREEZER_SPENT,
    STREAK_BROKEN,
    /** Un día cerrado cambió al sincronizar (Fase 0, decisión 3). */
    CORRECTION,
    ERROR,
}

data class Chip(val text: String, val icon: ChipIcon, val accent: Accent)

data class TapScene(
    val kind: SceneKind,
    val anim: TapAnim,
    val accent: Accent,
    val chip: Chip? = null,
    /** Número grande con "DÍAS DE RACHA"; `null` = no se muestra. */
    val number: Int? = null,
    val headline: String,
    val body: String? = null,
    /** Línea final de color (diseño: "Racha de 4 días · día completo"). */
    val footer: String? = null,
    /** Mostrar las tarjetas de congeladores y tarjetas de hoy. */
    val showStats: Boolean = true,
    /** `null` = la escena no avanza sola (error). */
    val durationMs: Int? = null,
)

data class TapStats(
    val slots: List<FreezerSlot>,
    /** "×7" cuando hay más congeladores que cubitos dibujados. */
    val overflow: String?,
    val freezerText: String,
    /** "≈ 42"; `null` si hoy aún no se estudia. */
    val cardsValue: String?,
    val cardsLabel: String,
)

sealed interface TapExit {
    data object OpenAnkiDroid : TapExit
    /** No abre AnkiDroid: se muestra el botón de la solución y espera al usuario. */
    data class Fix(val status: AnkiStatus?, val action: String) : TapExit
}

/** Lo último que la pantalla de toque ya celebró. Se guarda en DataStore. */
data class TapSeen(val day: LocalDate, val studied: Boolean, val complete: Boolean)

data class TapInput(
    val onboarded: Boolean,
    /** Estado de la última sincronización (`null` = nunca sincronizó). */
    val status: AnkiStatus?,
    /** Estado de la racha; `null` si no hay datos guardados. */
    val state: StreakState?,
    /** Eventos que la pantalla no ha mostrado, en orden de inserción. */
    val newEvents: List<StreakEvent>,
    val seen: TapSeen?,
    /** Congeladores ganados hoy (borde dorado), contados igual que el widget. */
    val freezersEarnedToday: Int,
    val freezerCap: Int?,
    val rolloverHour: Int,
    /** `Settings.tapDurationMs`, 0–3000. */
    val durationMs: Int,
)

data class TapModel(
    /** Vacío = abrir AnkiDroid de inmediato (duración 0). */
    val scenes: List<TapScene>,
    val stats: TapStats?,
    val exit: TapExit,
    /** Qué guardar como visto al terminar; `null` = no tocar lo guardado (error). */
    val nextSeen: TapSeen?,
    /** `true` si los eventos recibidos ya se pueden marcar como vistos. */
    val consumeEvents: Boolean,
) {
    val totalMs: Int get() = scenes.sumOf { it.durationMs ?: 0 }
}

object TapModels {

    /** Ninguna escena especial dura menos que esto, aunque la duración configurada sea corta. */
    const val MIN_SPECIAL_MS = 900

    /** Máximo de escenas especiales por toque; las de menor prioridad se descartan. */
    const val MAX_SPECIALS = 3

    /** Eventos más viejos que esto no se celebran (vienen de una importación o de semanas sin tocar). */
    const val RECENT_DAYS = 7L

    fun build(input: TapInput): TapModel {
        val problem = problemOf(input)
        if (problem != null) return problem

        val state = input.state!!
        val stats = stats(state, input.freezersEarnedToday, input.freezerCap)
        val nextSeen = TapSeen(state.today, state.studiedToday, state.completeToday)

        if (input.durationMs <= 0) {
            return TapModel(emptyList(), stats, TapExit.OpenAnkiDroid, nextSeen, consumeEvents = true)
        }

        val specials = specials(input, state)
        val scenes = if (specials.isEmpty()) {
            listOf(stateScene(state, input.rolloverHour).copy(durationMs = input.durationMs))
        } else {
            val each = maxOf(input.durationMs, MIN_SPECIAL_MS)
            specials.map { it.copy(durationMs = each) }
        }
        return TapModel(scenes, stats, TapExit.OpenAnkiDroid, nextSeen, consumeEvents = true)
    }

    // ---------------------------------------------------------------- Error

    private fun problemOf(input: TapInput): TapModel? {
        val (title, detail, exit) = when {
            !input.onboarded -> Triple(
                "Termina de configurar Anki Racha",
                "Faltan unos pasos para leer tus mazos.",
                TapExit.Fix(null, "Abrir Anki Racha"),
            )
            // "No respondió" es transitorio (AnkiDroid cerrado): con datos guardados se muestran
            // esos y se abre AnkiDroid, que es justo lo que lo despierta.
            input.status == AnkiStatus.UNAVAILABLE && input.state != null -> return null
            input.status != null && input.status != AnkiStatus.OK -> {
                val p = StatusText.problem(input.status)!!
                Triple(p.title, p.detail, TapExit.Fix(input.status, p.action))
            }
            input.state == null -> Triple(
                "Aún no hay datos",
                "Abre Anki Racha para sincronizar con AnkiDroid.",
                TapExit.Fix(null, "Abrir Anki Racha"),
            )
            else -> return null
        }
        val scene = TapScene(
            kind = SceneKind.ERROR,
            anim = TapAnim.ERROR,
            accent = Accent.BRASA,
            headline = title,
            body = detail,
            showStats = false,
            durationMs = null,
        )
        return TapModel(listOf(scene), stats = null, exit = exit, nextSeen = null, consumeEvents = false)
    }

    // ---------------------------------------------------------------- Escena de estado

    fun stateScene(state: StreakState, rolloverHour: Int): TapScene = when (state.flame) {
        FlameState.APAGADA -> TapScene(
            kind = SceneKind.STATE,
            anim = TapAnim.FLAME_OUT,
            accent = Accent.CENIZA,
            number = state.streak,
            headline = "¡Te falta tu racha de hoy!",
            body = endsBefore(rolloverHour),
        )
        FlameState.ENCENDIDA -> TapScene(
            kind = SceneKind.STATE,
            anim = TapAnim.FLAME_LIT,
            accent = Accent.FLAMA,
            number = state.streak,
            headline = "¡Racha encendida!",
            body = "Ya estudiaste hoy.",
        )
        FlameState.COMPLETA -> TapScene(
            kind = SceneKind.STATE,
            anim = TapAnim.FLAME_COMPLETE,
            accent = Accent.ORO,
            number = state.streak,
            headline = "¡Todo listo por hoy!",
            body = "No quedan tarjetas pendientes.",
        )
        FlameState.CONGELADA -> TapScene(
            kind = SceneKind.STATE,
            anim = TapAnim.FLAME_FROZEN,
            accent = Accent.HIELO,
            number = state.streak,
            headline = "Racha salvada con un congelador",
            body = "Repasa hoy para que vuelva a crecer. " + endsBefore(rolloverHour) + ".",
        )
        FlameState.SIN_RACHA -> TapScene(
            kind = SceneKind.STATE,
            anim = TapAnim.FLAME_NONE,
            accent = Accent.CENIZA,
            number = 0,
            headline = "Repasa hoy para empezar",
            body = "Una tarjeta basta para encender la flama.",
        )
    }

    /** "Termina antes de las 4:00": el mismo texto del widget amplio. */
    fun endsBefore(rolloverHour: Int): String = WidgetModels.deadline(rolloverHour)

    // ---------------------------------------------------------------- Escenas especiales

    private fun specials(input: TapInput, state: StreakState): List<TapScene> {
        val today = state.today
        val seen = input.seen
        // Sin nada visto (primer toque), solo lo de hoy. Después, solo lo reciente: una importación
        // inserta eventos de fechas viejas y esos ya los resume la pantalla del importador.
        val oldest = if (seen == null) today else today.minusDays(RECENT_DAYS)
        val events = input.newEvents.filter { !it.date.isBefore(oldest) }

        val corrections = events.filter { it.type == EventType.CORRECCION }
        val correctedDates = corrections.map { it.date }.toSet()
        // Lo que una corrección deshizo ya no se celebra ni se lamenta.
        val live = events.filter { it.type == EventType.CORRECCION || it.date !in correctedDates }

        val picked = ArrayList<Pair<Int, TapScene>>() // prioridad (menor = más importante) → escena

        if (corrections.isNotEmpty()) picked += 4 to correctionScene(corrections, state)

        val spent = live.filter { it.type == EventType.CONGELADOR_GASTADO }
        if (spent.isNotEmpty()) picked += 3 to spentScene(spent, state)

        val broken = live.lastOrNull { it.type == EventType.RACHA_ROTA }
        if (broken != null) picked += 5 to brokenScene(broken)

        val alreadyLit = seen != null && seen.day == today && seen.studied
        if (state.studiedToday && !alreadyLit) picked += 0 to litScene(state)

        val milestone = live.lastOrNull {
            it.motivo == Motivo.HITO &&
                (it.type == EventType.CONGELADOR_GANADO || it.type == EventType.CONGELADOR_PERDIDO)
        }
        if (milestone != null) picked += 1 to milestoneScene(milestone, input.freezerCap)

        val completeEvent = live.lastOrNull {
            it.motivo == Motivo.TERMINAR_TODO && it.date == today &&
                (it.type == EventType.CONGELADOR_GANADO || it.type == EventType.CONGELADOR_PERDIDO)
        }
        val alreadyComplete = seen != null && seen.day == today && seen.complete
        if (completeEvent != null || (state.completeToday && !alreadyComplete)) {
            picked += 2 to completeScene(state, completeEvent, input.freezerCap)
        }

        // Se queda con las de más prioridad y las muestra en orden de la historia.
        val kept = picked.sortedBy { it.first }.take(MAX_SPECIALS).map { it.second }
        return kept.sortedBy { STORY_ORDER.indexOf(it.kind) }
    }

    private val STORY_ORDER = listOf(
        SceneKind.CORRECTION,
        SceneKind.FREEZER_SPENT,
        SceneKind.STREAK_BROKEN,
        SceneKind.LIT,
        SceneKind.MILESTONE,
        SceneKind.COMPLETE,
    )

    private fun litScene(state: StreakState) = TapScene(
        kind = SceneKind.LIT,
        anim = TapAnim.IGNITE,
        accent = Accent.FLAMA,
        chip = Chip("+1 día de racha", ChipIcon.ARRIBA, Accent.FLAMA),
        number = state.streak,
        headline = if (state.streak == 1) "¡Empezaste una racha nueva!" else "¡Encendiste la flama de hoy!",
    )

    private fun milestoneScene(e: StreakEvent, cap: Int?): TapScene {
        val lost = e.type == EventType.CONGELADOR_PERDIDO
        return TapScene(
            kind = SceneKind.MILESTONE,
            anim = if (lost) TapAnim.FREEZER_LOST else TapAnim.FREEZER_EARNED,
            accent = Accent.HIELO,
            chip = if (lost) {
                Chip("Tope lleno", ChipIcon.ALERTA, Accent.BRASA)
            } else {
                Chip("Congelador ganado", ChipIcon.COPO, Accent.HIELO)
            },
            headline = "¡${days(e.streakAfter)} de racha!",
            body = if (lost) {
                "Ganaste un congelador, pero ya tienes ${cap ?: e.freezersAfter} y se perdió. Úsalos o sube el tope en Ajustes."
            } else {
                "Llegaste a un hito. Guarda este congelador para un día difícil."
            },
            footer = "Racha de ${days(e.streakAfter)}",
        )
    }

    private fun completeScene(state: StreakState, e: StreakEvent?, cap: Int?): TapScene {
        val lost = e?.type == EventType.CONGELADOR_PERDIDO
        val gained = e?.type == EventType.CONGELADOR_GANADO
        return TapScene(
            kind = SceneKind.COMPLETE,
            anim = when {
                lost -> TapAnim.FREEZER_LOST
                gained -> TapAnim.FREEZER_EARNED
                else -> TapAnim.FLAME_COMPLETE
            },
            accent = if (gained || lost) Accent.HIELO else Accent.ORO,
            chip = when {
                gained -> Chip("Congelador ganado", ChipIcon.COPO, Accent.HIELO)
                lost -> Chip("Tope lleno", ChipIcon.ALERTA, Accent.BRASA)
                else -> null
            },
            headline = "¡Terminaste todo!",
            body = when {
                gained -> "No quedan tarjetas pendientes en tus mazos. Guarda este congelador para un día difícil."
                lost -> "No quedan tarjetas pendientes. Ya tienes ${cap ?: state.freezers} congeladores, así que este se perdió."
                else -> "No quedan tarjetas pendientes en tus mazos."
            },
            footer = "Racha de ${days(state.streak)} · día completo",
        )
    }

    private fun spentScene(spent: List<StreakEvent>, state: StreakState): TapScene {
        val n = spent.size
        val last = spent.last()
        val whenText = if (n == 1) dayName(last.date, state.today) else "$n días sin estudio"
        return TapScene(
            kind = SceneKind.FREEZER_SPENT,
            anim = TapAnim.FREEZER_SPENT,
            accent = Accent.HIELO,
            chip = Chip(if (n == 1) "−1 congelador" else "−$n congeladores", ChipIcon.ESCUDO, Accent.HIELO),
            number = last.streakAfter,
            headline = "Racha salvada",
            body = if (n == 1) {
                "Usaste un congelador por $whenText. La racha sigue en ${days(last.streakAfter)}."
            } else {
                "Se usó un congelador por cada uno de los $whenText. La racha sigue en ${days(last.streakAfter)}."
            },
        )
    }

    private fun brokenScene(e: StreakEvent): TapScene {
        val lost = e.detail?.let { LOST_REGEX.find(it)?.groupValues?.get(1)?.toIntOrNull() }
        return TapScene(
            kind = SceneKind.STREAK_BROKEN,
            anim = TapAnim.STREAK_BROKEN,
            accent = Accent.CENIZA,
            number = 0,
            headline = if (lost != null) "Se apagó tu racha de ${days(lost)}" else "Se apagó tu racha",
            body = "No había congeladores para salvarla. Repasa hoy para empezar otra.",
        )
    }

    private fun correctionScene(corrections: List<StreakEvent>, state: StreakState): TapScene {
        val returned = corrections.count { it.freezersDelta > 0 }
        val dates = corrections.map { it.date }.distinct().sorted()
        val which = if (dates.size == 1) "del ${shortDate(dates.single())}" else "de ${dates.size} días"
        return TapScene(
            kind = SceneKind.CORRECTION,
            anim = TapAnim.STREAK_RESTORED,
            accent = Accent.FLAMA,
            chip = Chip("Racha recuperada", ChipIcon.REPARAR, Accent.FLAMA),
            number = state.streak,
            headline = "Llegaron repasos $which",
            body = when {
                returned == 1 -> "AnkiDroid sincronizó estudio que faltaba: se devolvió el congelador."
                returned > 1 -> "AnkiDroid sincronizó estudio que faltaba: se devolvieron $returned congeladores."
                else -> "AnkiDroid sincronizó estudio que faltaba y la racha se reconstruyó."
            },
        )
    }

    private val LOST_REGEX = Regex("""(\d+)""")

    // ---------------------------------------------------------------- Estadísticas

    /** Fila de cubitos y textos: los mismos que el widget ([WidgetModels]). */
    fun stats(state: StreakState, earnedToday: Int, cap: Int?): TapStats {
        val (slots, overflow) = WidgetModels.slots(state.freezers, cap, earnedToday)
        return TapStats(
            slots = slots,
            overflow = overflow,
            freezerText = WidgetModels.freezersText(state.freezers, cap),
            cardsValue = if (state.studiedToday) "≈ ${state.cardsToday}" else null,
            cardsLabel = if (state.cardsToday == 1) "tarjeta hoy" else "tarjetas hoy",
        )
    }

    // ---------------------------------------------------------------- Textos

    fun days(n: Int) = if (n == 1) "1 día" else "$n días"

    private val MONTHS = listOf("ene", "feb", "mar", "abr", "may", "jun", "jul", "ago", "sep", "oct", "nov", "dic")

    fun shortDate(date: LocalDate) = "${date.dayOfMonth} ${MONTHS[date.monthValue - 1]}"

    /** "ayer", "anteayer" o "el 3 nov". */
    fun dayName(date: LocalDate, today: LocalDate): String = when (date) {
        today.minusDays(1) -> "ayer"
        today.minusDays(2) -> "anteayer"
        else -> "el ${shortDate(date)}"
    }
}
