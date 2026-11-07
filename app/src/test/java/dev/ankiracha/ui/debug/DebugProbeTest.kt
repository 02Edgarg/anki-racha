package dev.ankiracha.ui.debug

import dev.ankiracha.data.FakeAnkiSource
import dev.ankiracha.data.FakeClock
import dev.ankiracha.data.anki.AnkiStatus
import dev.ankiracha.data.anki.DeckInfo
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class DebugProbeTest {

    private val zone = ZoneId.of("America/Mexico_City")
    private val clock = FakeClock(LocalDate.of(2026, 11, 6).atTime(9, 6).atZone(zone).toInstant(), zone)
    private val anki = FakeAnkiSource(clock)
    private var t = 0L
    private val probe = DebugProbe(anki) { t += 5_000_000; t } // cada lectura del reloj avanza 5 ms

    private fun value(checks: List<DebugProbe.Check>, label: String) = checks.single { it.label == label }

    @Test fun reproduceLaChecklistDelTelefono() = runTest {
        anki.decks = listOf(
            DeckInfo(1, "Japonés", 6, 60, 20),
            DeckInfo(2, "Japonés::Kanji", 2, 20, 5),
            DeckInfo(3, "Inglés", 0, 15, 5),
        )
        for (k in 1..3) anki.study(k) // como el 6 nov: 3 días de racha, hoy aún sin estudio
        val checks = probe.run()
        assertEquals("106 (AnkiHeat: 106 el 6 nov)", value(checks, "Pendientes de primer nivel").value)
        assertTrue(value(checks, "Racha hacia atrás").value.startsWith("3 días"))
        assertEquals("0 tarjetas", value(checks, "prop:rated=0 (hoy)").value)
        assertEquals(true, value(checks, "Primera consulta (mazos)").ok)
        assertEquals(5L, value(checks, "Primera consulta (mazos)").ms)
        assertTrue(checks.any { it.label == "Suma de todas las filas" }) // muestra el doble conteo
    }

    @Test fun conApiApagadaTerminaSinCrash() = runTest {
        anki.status = AnkiStatus.API_DISABLED
        val checks = probe.run()
        assertEquals(false, value(checks, "Estado de la conexión").ok)
        assertEquals(true, value(checks, "Sin crash").ok)
    }

    @Test fun busquedaRechazadaSeReporta() = runTest {
        anki.rejectSearch = true
        val checks = probe.run()
        assertEquals(false, value(checks, "prop:rated").ok)
        assertTrue(DebugProbe.asText(checks).contains("✗ prop:rated"))
    }
}
