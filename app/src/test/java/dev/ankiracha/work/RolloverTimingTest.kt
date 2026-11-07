package dev.ankiracha.work

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Duration
import java.time.LocalDateTime
import java.time.ZoneId

class RolloverTimingTest {

    private val mx = ZoneId.of("America/Mexico_City")
    private val ny = ZoneId.of("America/New_York")

    private fun local(zone: ZoneId, y: Int, m: Int, d: Int, h: Int, min: Int = 0) =
        LocalDateTime.of(y, m, d, h, min).atZone(zone).toInstant()

    @Test fun deNocheCierraALaMadrugadaSiguiente() {
        val now = local(mx, 2026, 11, 6, 21)
        assertEquals(local(mx, 2026, 11, 7, 4, 2), RolloverTiming.nextClose(now, mx, 4))
        assertEquals(Duration.ofHours(7).plusMinutes(2), RolloverTiming.delayUntilNextClose(now, mx, 4))
    }

    @Test fun antesDelCorteCierraElMismoDia() {
        val now = local(mx, 2026, 11, 7, 2)
        assertEquals(local(mx, 2026, 11, 7, 4, 2), RolloverTiming.nextClose(now, mx, 4))
    }

    @Test fun justoEnElCorteEsperaAlSiguiente() {
        val now = local(mx, 2026, 11, 7, 4)
        assertEquals(local(mx, 2026, 11, 8, 4, 2), RolloverTiming.nextClose(now, mx, 4))
    }

    @Test fun corteALaMedianoche() {
        val now = local(mx, 2026, 11, 6, 23, 30)
        assertEquals(local(mx, 2026, 11, 7, 0, 2), RolloverTiming.nextClose(now, mx, 0))
    }

    @Test fun cambioDeHorarioEnNuevaYork() {
        // 1 nov 2026: el reloj vuelve de 2:00 a 1:00. El día dura 25 h; el corte sigue a las 4:00.
        val now = local(ny, 2026, 10, 31, 22)
        assertEquals(local(ny, 2026, 11, 1, 4, 2), RolloverTiming.nextClose(now, ny, 4))
        // 6 h 02 de reloj (22:00 → 4:02) + la hora repetida = 7 h 02 reales de espera.
        assertEquals(Duration.ofHours(7).plusMinutes(2), RolloverTiming.delayUntilNextClose(now, ny, 4))
    }
}
