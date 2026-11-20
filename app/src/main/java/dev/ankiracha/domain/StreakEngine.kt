package dev.ankiracha.domain

import dev.ankiracha.text.Plurals
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.max

/**
 * Motor de racha: función pura `(días, estado previo, reglas, ahora) → (estado nuevo, eventos)`.
 *
 * Recalcula siempre desde el historial completo (Fase 0, decisión 3), así que:
 * - es determinista e idempotente: con los mismos datos da el mismo estado y las mismas
 *   claves de eventos; nunca otorga ni gasta congeladores de más;
 * - las correcciones (un día congelado o sin estudio que luego aparece estudiado) salen solas:
 *   el congelador se "devuelve" porque ya no se gasta, y la racha se reconstruye.
 *
 * El "estado previo" es el resultado guardado de cada día ([DayFact.previousOutcome]) más el
 * último día cerrado ([lastClosedDay]), que impide reabrir días si la hora del teléfono se
 * mueve hacia atrás.
 *
 * Reglas (sección 5):
 * - Día estudiado: racha +1. Si la racha llega a un múltiplo de [Rules.milestoneDays], +1
 *   congelador (hito). Si además fue completo, +1 congelador.
 * - Día sin estudio con racha > 0 y congeladores: se gasta 1, el día queda congelado y la
 *   racha no cambia. Con racha 0 no se gasta nada (no hay racha que salvar).
 * - Día sin estudio sin congeladores: la racha vuelve a 0.
 * - Ganar con el tope lleno: el congelador se pierde (evento CONGELADOR_PERDIDO).
 * - Hoy todavía no se cierra: si ya se estudió, cuenta (y otorga lo que toque); si no, no
 *   se gasta congelador ni se rompe la racha hasta que el día cierre.
 */
object StreakEngine {

    fun compute(
        days: Collection<DayFact>,
        rules: Rules,
        now: Instant,
        zone: ZoneId,
        lastClosedDay: LocalDate? = null,
    ): StreakResult {
        val today = effectiveToday(now, zone, rules, lastClosedDay)
        val facts: Map<LocalDate, DayFact> = days
            .groupBy { it.date }
            .mapValues { (_, list) -> list.reduce(DayFact::mergedWith) }

        val start = facts.values
            .filter { it.studied && !it.date.isAfter(today) }
            .minOfOrNull { it.date }

        val replay = Replay(rules)
        // Días estrictamente anteriores a lockBefore ya no se corrigen si quedaron congelados.
        val lockBefore = today.minusDays(rules.correctionWindowDays.toLong())

        if (start != null) {
            var date: LocalDate = start
            while (date.isBefore(today)) {
                replay.closeDay(date, facts[date], locked = date.isBefore(lockBefore))
                date = date.plusDays(1)
            }
        }

        val todayFact = facts[today]
        val studiedToday = todayFact?.studied == true
        val completeToday = studiedToday && todayFact?.complete == true
        if (studiedToday) replay.studied(today, completeToday)

        val yesterday = replay.resolutions.lastOrNull()
        val frozenYesterday = yesterday != null &&
            yesterday.date == today.minusDays(1) &&
            yesterday.outcome == DayOutcome.CONGELADO

        val flame = when {
            studiedToday && completeToday -> FlameState.COMPLETA
            studiedToday -> FlameState.ENCENDIDA
            replay.streak == 0 -> FlameState.SIN_RACHA
            frozenYesterday -> FlameState.CONGELADA
            else -> FlameState.APAGADA
        }

        val state = StreakState(
            today = today,
            streak = replay.streak,
            freezers = replay.freezers,
            longestStreak = replay.longest,
            studiedToday = studiedToday,
            completeToday = completeToday,
            cardsToday = todayFact?.cardsDone ?: 0,
            frozenYesterday = frozenYesterday,
            lastClosedDay = if (start != null && start.isBefore(today)) today.minusDays(1) else lastClosedDay,
            flame = flame,
        )
        return StreakResult(state, replay.resolutions.toList(), replay.events.toList())
    }

    /**
     * Día de Anki actual, sin retroceder nunca a un día ya cerrado (hora del teléfono movida
     * hacia atrás). Las capas que registran lecturas deben fecharlas con este mismo valor.
     */
    fun effectiveToday(now: Instant, zone: ZoneId, rules: Rules, lastClosedDay: LocalDate?): LocalDate {
        val raw = AnkiDayCalendar(zone, rules.rolloverHour).dayOf(now)
        return if (lastClosedDay != null && !raw.isAfter(lastClosedDay)) lastClosedDay.plusDays(1) else raw
    }

    /** Estado mutable del recorrido; vive solo dentro de una llamada a [compute]. */
    private class Replay(private val rules: Rules) {
        var streak = 0
        var freezers = 0
        var longest = 0
        val resolutions = ArrayList<DayResolution>()
        val events = ArrayList<StreakEvent>()

        fun closeDay(date: LocalDate, fact: DayFact?, locked: Boolean) {
            val previous = fact?.previousOutcome
            val outcome = when {
                locked && previous == DayOutcome.CONGELADO -> DayOutcome.CONGELADO
                fact?.studied == true -> DayOutcome.ESTUDIADO
                streak > 0 && freezers > 0 -> DayOutcome.CONGELADO
                else -> DayOutcome.SIN_ESTUDIO
            }

            when (outcome) {
                DayOutcome.ESTUDIADO -> studied(date, fact?.complete == true)
                DayOutcome.CONGELADO -> if (freezers > 0) {
                    freezers--
                    events += event(date, EventType.CONGELADOR_GASTADO, Motivo.DIA_SIN_ESTUDIO, -1)
                }
                DayOutcome.SIN_ESTUDIO -> if (streak > 0) {
                    val lost = streak
                    streak = 0
                    events += event(
                        date, EventType.RACHA_ROTA, Motivo.DIA_SIN_ESTUDIO, 0,
                        detail = "Racha de ${Plurals.days(lost)}",
                    )
                }
            }

            if (previous != null && previous != outcome) {
                events += event(
                    date, EventType.CORRECCION, Motivo.CORRECCION_SYNC,
                    delta = if (previous == DayOutcome.CONGELADO && outcome != DayOutcome.CONGELADO) 1 else 0,
                    detail = "$previous→$outcome",
                )
            }
            resolutions += DayResolution(date, outcome, streak, freezers)
        }

        fun studied(date: LocalDate, complete: Boolean) {
            streak++
            longest = max(longest, streak)
            val awards = rules.freezerAwardsStart?.let { !date.isBefore(it) } ?: true
            if (!awards) return
            if (streak % rules.milestoneDays == 0) gain(date, Motivo.HITO)
            if (complete && rules.completeBonus) gain(date, Motivo.TERMINAR_TODO)
        }

        private fun gain(date: LocalDate, motivo: Motivo) {
            val cap = rules.freezerCap
            if (cap != null && freezers >= cap) {
                events += event(date, EventType.CONGELADOR_PERDIDO, motivo, 0, detail = "Tope de $cap lleno")
            } else {
                freezers++
                events += event(date, EventType.CONGELADOR_GANADO, motivo, 1)
            }
        }

        private fun event(
            date: LocalDate,
            type: EventType,
            motivo: Motivo,
            delta: Int,
            detail: String? = null,
        ) = StreakEvent(date, type, motivo, delta, streak, freezers, detail)
    }
}
