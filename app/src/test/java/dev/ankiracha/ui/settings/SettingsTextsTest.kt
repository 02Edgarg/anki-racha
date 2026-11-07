package dev.ankiracha.ui.settings

import dev.ankiracha.data.RulesImpact
import dev.ankiracha.data.Settings
import dev.ankiracha.data.anki.AnkiStatus
import dev.ankiracha.domain.EventType
import dev.ankiracha.domain.FlameState
import dev.ankiracha.domain.Motivo
import dev.ankiracha.domain.StreakEvent
import dev.ankiracha.domain.StreakState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class SettingsTextsTest {

    private val zone = ZoneId.of("America/Mexico_City")
    private val day = LocalDate.of(2026, 11, 6)
    private fun ms(h: Int, m: Int, d: LocalDate = day) = d.atTime(h, m).atZone(zone).toInstant().toEpochMilli()

    @Test fun `segundos con coma decimal`() {
        assertEquals("1,2 s", SettingsTexts.seconds(1200))
        assertEquals("0 s", SettingsTexts.seconds(0))
        assertEquals("3 s", SettingsTexts.seconds(3000))
        assertEquals("0,1 s", SettingsTexts.seconds(99))
    }

    @Test fun `horas`() {
        assertEquals("4:00", SettingsTexts.hour(4))
        assertEquals("21:05", SettingsTexts.time(21, 5))
        assertEquals("0:00", SettingsTexts.time(0, 0))
    }

    @Test fun `tope de 1 a 20 o sin tope`() {
        assertEquals(6, SettingsTexts.capUp(5))
        assertNull(SettingsTexts.capUp(20))
        assertNull(SettingsTexts.capUp(null))
        assertEquals(20, SettingsTexts.capDown(null))
        assertEquals(1, SettingsTexts.capDown(1))
        assertEquals("Sin tope", SettingsTexts.capValue(null))
        assertEquals("5", SettingsTexts.capValue(5))
    }

    @Test fun `numero escrito a mano`() {
        assertEquals(12, SettingsTexts.parseNumber("12", 1, 20))
        assertEquals(7, SettingsTexts.parseNumber(" 7 ", 1, 30))
        assertNull(SettingsTexts.parseNumber("", 1, 20))
        assertNull(SettingsTexts.parseNumber("0", 1, 20))
        assertNull(SettingsTexts.parseNumber("21", 1, 20))
        assertNull(SettingsTexts.parseNumber("abc", 1, 20))
    }

    @Test fun `subtitulo de dias por hito`() {
        assertEquals("+1 congelador cada 5 días de racha", SettingsTexts.milestoneSubtitle(5))
        assertEquals("+1 congelador cada día de racha", SettingsTexts.milestoneSubtitle(1))
    }

    @Test fun `sugerencia de hora de corte solo si no coincide`() {
        assertNull(SettingsTexts.rolloverHint(Settings()))
        assertNull(SettingsTexts.rolloverHint(Settings(ankiRolloverHint = 4)))
        assertEquals(
            "Tu Anki cambia de día a las 0:00 (según el respaldo importado).",
            SettingsTexts.rolloverHint(Settings(ankiRolloverHint = 0)),
        )
    }

    @Test fun `estado de la conexion`() {
        val now = Instant.ofEpochMilli(ms(22, 0))
        val ok = SettingsTexts.connection(AnkiStatus.OK, ms(21, 48), now, zone)
        assertTrue(ok.ok)
        assertEquals("API activa · lectura local, sin internet · leído hace 12 min", ok.subtitle)
        assertFalse(SettingsTexts.connection(AnkiStatus.API_DISABLED, null, now, zone).ok)
        assertFalse(SettingsTexts.connection(null, null, now, zone).ok)
    }

    @Test fun `hace cuanto se leyo`() {
        val now = Instant.ofEpochMilli(ms(22, 0))
        assertEquals("leído hace un momento", SettingsTexts.ago(ms(21, 59, ) + 30_000, now, zone))
        assertEquals("leído a las 9:30", SettingsTexts.ago(ms(9, 30), now, zone))
        assertEquals("leído el 5 nov 2026", SettingsTexts.ago(ms(9, 30, day.minusDays(1)), now, zone))
    }

    @Test fun `ultima importacion`() {
        assertEquals("Última importación: 6 nov 2026, 23:16", SettingsTexts.lastImport(ms(23, 16), zone))
        assertEquals("Última importación: 6 nov, 23:16", SettingsTexts.lastImport(ms(23, 16), zone, day))
        assertEquals("Arranca con tu racha real desde un respaldo", SettingsTexts.lastImport(null, zone))
    }

    @Test fun `fecha corta omite el año en curso`() {
        assertEquals("6 nov", SettingsTexts.shortDate(day, day))
        assertEquals("10 dic 2022", SettingsTexts.shortDate(LocalDate.of(2022, 12, 10), day))
    }

    private fun state(streak: Int, freezers: Int) = StreakState(
        day, streak, freezers, 104, false, false, 0, false, day.minusDays(1), FlameState.APAGADA,
    )

    @Test fun `texto del cambio de reglas`() {
        val text = SettingsTexts.impactText(RulesImpact(state(7, 1), state(1, 0)))
        assertTrue(text.contains("pasaría de 7 a 1 día:"))
        assertTrue(text.contains("Congeladores: 1 → 0."))
        assertTrue(RulesImpact(state(7, 1), state(1, 0)).streakDrops)
        assertFalse(RulesImpact(state(7, 1), state(7, 3)).streakDrops)
        assertEquals(2, RulesImpact(state(7, 1), state(7, 3)).freezersDelta)
        assertFalse(RulesImpact(null, null).streakDrops)
    }

    private fun ev(type: EventType, motivo: Motivo, streak: Int = 5, freezers: Int = 2, detail: String? = null) =
        StreakEvent(day, type, motivo, 0, streak, freezers, detail)

    @Test fun `eventos del historial`() {
        assertEquals(
            EventLine("Congelador ganado", "Racha de 5 días · 2 congeladores", EventLine.Kind.GANADO),
            EventTexts.describe(ev(EventType.CONGELADOR_GANADO, Motivo.HITO)),
        )
        assertEquals(
            "Terminaste todo · 1 congelador",
            EventTexts.describe(ev(EventType.CONGELADOR_GANADO, Motivo.TERMINAR_TODO, freezers = 1)).detail,
        )
        assertEquals(
            "Día sin estudio · racha 5 · 2 congeladores",
            EventTexts.describe(ev(EventType.CONGELADOR_GASTADO, Motivo.DIA_SIN_ESTUDIO)).detail,
        )
        assertEquals(
            "Racha de 12 días · sin congeladores",
            EventTexts.describe(ev(EventType.RACHA_ROTA, Motivo.DIA_SIN_ESTUDIO, streak = 0, detail = "Racha de 12 días")).detail,
        )
        assertEquals(
            EventLine.Kind.PERDIDO,
            EventTexts.describe(ev(EventType.CONGELADOR_PERDIDO, Motivo.HITO, detail = "Tope de 5 lleno")).kind,
        )
        assertEquals(
            "De congelado a estudiado · racha 5",
            EventTexts.describe(ev(EventType.CORRECCION, Motivo.CORRECCION_SYNC, detail = "CONGELADO→ESTUDIADO")).detail,
        )
        assertEquals("Llegaron datos nuevos", EventTexts.correction("raro"))
        assertEquals(
            "Racha de 1 día · sin congeladores",
            EventTexts.describe(ev(EventType.RACHA_ROTA, Motivo.DIA_SIN_ESTUDIO, streak = 0, detail = "Racha de 1 días")).detail,
        )
        assertEquals("Racha de 11 días", EventTexts.fixPlural("Racha de 11 días"))
        assertEquals("Racha de 1 día · 1 congelador", EventTexts.describe(ev(EventType.CONGELADOR_GANADO, Motivo.HITO, 1, 1)).detail)
    }
}
