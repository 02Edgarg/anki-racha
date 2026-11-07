package dev.ankiracha.ui.settings

import dev.ankiracha.data.RulesImpact
import dev.ankiracha.data.Settings
import dev.ankiracha.data.anki.AnkiStatus
import dev.ankiracha.domain.DayOutcome
import dev.ankiracha.domain.EventType
import dev.ankiracha.domain.Motivo
import dev.ankiracha.domain.StreakEvent
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Textos y límites de la pantalla de Ajustes (Kotlin puro, con pruebas). */
object SettingsTexts {

    // ---------- Valores ----------

    /** 1200 → "1,2 s"; 0 → "0 s". */
    fun seconds(ms: Int): String {
        val tenths = (ms.coerceAtLeast(0) + 50) / 100
        return if (tenths % 10 == 0) "${tenths / 10} s" else "${tenths / 10},${tenths % 10} s"
    }

    fun hour(h: Int): String = "$h:00"

    fun time(h: Int, m: Int): String = "$h:${m.toString().padStart(2, '0')}"

    // ---------- Congeladores ----------

    const val CAP_MAX = 20
    const val MILESTONE_MAX = 30

    fun capValue(cap: Int?): String = cap?.toString() ?: "Sin tope"

    /** "+" del tope: 1 → … → 20 → sin tope (y ahí se queda). */
    fun capUp(cap: Int?): Int? = when {
        cap == null -> null
        cap >= CAP_MAX -> null
        else -> cap + 1
    }

    /** "−" del tope: sin tope → 20 → … → 1 (y ahí se queda). */
    fun capDown(cap: Int?): Int = when {
        cap == null -> CAP_MAX
        else -> (cap - 1).coerceAtLeast(1)
    }

    /** Texto del campo numérico → número dentro de [min]..[max]; `null` si está vacío o fuera de rango. */
    fun parseNumber(text: String, min: Int, max: Int): Int? =
        text.trim().toIntOrNull()?.takeIf { it in min..max }

    fun milestoneSubtitle(days: Int): String =
        if (days == 1) "+1 congelador cada día de racha" else "+1 congelador cada $days días de racha"

    // ---------- Día de Anki ----------

    /** Aviso bajo la hora de corte si el último respaldo traía otra. `null` si coinciden. */
    fun rolloverHint(s: Settings): String? {
        val anki = s.ankiRolloverHint ?: return null
        if (anki == s.rolloverHour) return null
        return "Tu Anki cambia de día a las ${hour(anki)} (según el respaldo importado)."
    }

    // ---------- Conexión ----------

    data class Connection(val ok: Boolean, val title: String, val subtitle: String)

    fun connection(status: AnkiStatus?, lastSyncAtMs: Long?, now: Instant, zone: ZoneId): Connection = when (status) {
        null -> Connection(false, "Sin leer AnkiDroid todavía", "Toca Probar para leer tus mazos")
        AnkiStatus.OK -> Connection(
            true,
            "Conectado a AnkiDroid",
            "API activa · lectura local, sin internet" + (lastSyncAtMs?.let { " · " + ago(it, now, zone) } ?: ""),
        )
        AnkiStatus.UNAVAILABLE -> Connection(false, "AnkiDroid no respondió", "Ábrelo una vez y vuelve a probar")
        AnkiStatus.NOT_INSTALLED -> Connection(false, "AnkiDroid no está instalado", "Instálalo para leer tus mazos")
        AnkiStatus.API_DISABLED -> Connection(false, "La API de AnkiDroid está apagada", "AnkiDroid → Ajustes → Avanzado")
        AnkiStatus.NO_PERMISSION -> Connection(false, "Falta el permiso de AnkiDroid", "Concede el permiso para leer tus mazos")
    }

    /** "leído hace un momento", "leído hace 12 min", "leído a las 21:05", "leído el 5 nov". */
    fun ago(ms: Long, now: Instant, zone: ZoneId): String {
        val minutes = (now.toEpochMilli() - ms) / 60_000
        val then = Instant.ofEpochMilli(ms).atZone(zone)
        return when {
            minutes < 1 -> "leído hace un momento"
            minutes < 60 -> "leído hace $minutes min"
            then.toLocalDate() == now.atZone(zone).toLocalDate() -> "leído a las ${time(then.hour, then.minute)}"
            else -> "leído el ${shortDate(then.toLocalDate())}"
        }
    }

    // ---------- Datos ----------

    fun lastImport(ms: Long?, zone: ZoneId, today: LocalDate? = null): String {
        if (ms == null) return "Arranca con tu racha real desde un respaldo"
        val t = Instant.ofEpochMilli(ms).atZone(zone)
        return "Última importación: ${shortDate(t.toLocalDate(), today)}, ${time(t.hour, t.minute)}"
    }

    private val MONTHS = listOf("ene", "feb", "mar", "abr", "may", "jun", "jul", "ago", "sep", "oct", "nov", "dic")

    /** "6 nov" (mismo año que [reference]) o "6 nov 2025". */
    fun shortDate(date: LocalDate, reference: LocalDate? = null): String {
        val base = "${date.dayOfMonth} ${MONTHS[date.monthValue - 1]}"
        return if (reference != null && reference.year == date.year) base else "$base ${date.year}"
    }

    // ---------- Cambio de reglas ----------

    /** Texto del diálogo cuando las reglas nuevas bajarían la racha. */
    fun impactText(impact: RulesImpact): String {
        val before = impact.before ?: return ""
        val after = impact.after ?: return ""
        return buildString {
            append("Las reglas se aplican a todo tu historial. ")
            append("Con este cambio tu racha pasaría de ${before.streak} a ${after.streak} ")
            append(if (after.streak == 1) "día" else "días")
            append(": algún día sin estudio ya no tendría congelador. ")
            append("Congeladores: ${before.freezers} → ${after.freezers}.")
        }
    }

    // ---------- Restablecer ----------

    const val RESET_TITLE = "¿Restablecer datos?"
    const val RESET_TEXT =
        "Se borran la racha, el historial de días y los eventos. Tus ajustes se conservan. " +
            "Volverás a la configuración inicial para conectar AnkiDroid e importar tu historial."
}

/** Renglón del historial de eventos. */
data class EventLine(val title: String, val detail: String, val kind: Kind) {
    enum class Kind { GANADO, GASTADO, PERDIDO, ROTA, CORRECCION }
}

object EventTexts {

    fun describe(e: StreakEvent): EventLine {
        val streak = "racha ${e.streakAfter}"
        val freezers = when (e.freezersAfter) {
            1 -> "1 congelador"
            else -> "${e.freezersAfter} congeladores"
        }
        return when (e.type) {
            EventType.CONGELADOR_GANADO -> EventLine(
                "Congelador ganado",
                (if (e.motivo == Motivo.TERMINAR_TODO) "Terminaste todo" else "Racha de ${days(e.streakAfter)}") + " · $freezers",
                EventLine.Kind.GANADO,
            )
            EventType.CONGELADOR_GASTADO -> EventLine(
                "Congelador gastado",
                "Día sin estudio · $streak · $freezers",
                EventLine.Kind.GASTADO,
            )
            EventType.CONGELADOR_PERDIDO -> EventLine(
                "Congelador perdido",
                (if (e.motivo == Motivo.TERMINAR_TODO) "Terminaste todo" else "Hito de racha") +
                    " con el tope lleno · $freezers",
                EventLine.Kind.PERDIDO,
            )
            EventType.RACHA_ROTA -> EventLine(
                "Racha rota",
                e.detail?.let { "${fixPlural(it).replaceFirstChar(Char::uppercase)} · sin congeladores" } ?: "Día sin estudio y sin congeladores",
                EventLine.Kind.ROTA,
            )
            EventType.CORRECCION -> EventLine(
                "Día corregido",
                correction(e.detail) + " · $streak",
                EventLine.Kind.CORRECCION,
            )
        }
    }

    /** Eventos guardados antes de la Fase 6 dicen "Racha de 1 días". */
    internal fun fixPlural(detail: String) = detail.replace(Regex("""\b1 días\b"""), "1 día")

    private fun days(n: Int) = if (n == 1) "1 día" else "$n días"

    /** "CONGELADO→ESTUDIADO" → "De congelado a estudiado". */
    internal fun correction(detail: String?): String {
        val parts = detail?.split("→")?.mapNotNull { name -> DayOutcome.entries.firstOrNull { it.name == name } }
        if (parts == null || parts.size != 2) return "Llegaron datos nuevos"
        return "De ${outcome(parts[0])} a ${outcome(parts[1])}"
    }

    private fun outcome(o: DayOutcome) = when (o) {
        DayOutcome.ESTUDIADO -> "estudiado"
        DayOutcome.CONGELADO -> "congelado"
        DayOutcome.SIN_ESTUDIO -> "sin estudio"
    }
}
