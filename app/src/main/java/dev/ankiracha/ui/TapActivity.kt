package dev.ankiracha.ui

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.lifecycleScope
import dev.ankiracha.MainActivity
import dev.ankiracha.container
import dev.ankiracha.data.AnkiSync
import dev.ankiracha.data.anki.AnkiStatus
import dev.ankiracha.domain.EventType
import dev.ankiracha.domain.StreakResult
import dev.ankiracha.ui.tap.TapExit
import dev.ankiracha.ui.tap.TapInput
import dev.ankiracha.ui.tap.TapModel
import dev.ankiracha.ui.tap.TapModels
import dev.ankiracha.ui.tap.TapScreen
import dev.ankiracha.ui.tap.TapSeen
import dev.ankiracha.ui.theme.AnkiRachaTheme
import dev.ankiracha.ui.theme.FondoPantalla
import dev.ankiracha.widget.WidgetUpdater
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Pantalla de toque (sección 8):
 * 1. Sincroniza con AnkiDroid; espera como máximo [TAP_BUDGET_MS]. Si tarda más, usa el
 *    último estado guardado y la sincronización sigue en segundo plano.
 * 2. Arma el [TapModel] con el estado y los eventos que aún no se han mostrado.
 * 3. Muestra las escenas especiales y luego abre AnkiDroid (o, en error, el botón a la
 *    solución). Un toque en cualquier parte salta la pantalla.
 * 4. Guarda lo visto, actualiza el widget y se cierra (`noHistory`, `excludeFromRecents`).
 */
class TapActivity : ComponentActivity() {

    private var model by mutableStateOf<TapModel?>(null)
    private var lastEventId: Long? = null
    private var leaving = false

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            AnkiRachaTheme {
                val m = model
                if (m == null) {
                    Box(Modifier.fillMaxSize().background(FondoPantalla))
                } else {
                    TapScreen(m, onDone = ::finishAndOpen, onFix = ::fix, onClose = ::close)
                }
            }
        }
        lifecycleScope.launch {
            val built = runCatching { build() }.getOrElse {
                // Cualquier falla leyendo datos: abrir AnkiDroid igual, como antes de la Fase 4.
                AnkiIntents.openAnkiDroid(this@TapActivity) || openMain()
                close()
                return@launch
            }
            model = built
            // Duración 0: sin pantalla. close() necesita el modelo para guardar lo visto.
            if (built.scenes.isEmpty()) finishAndOpen()
        }
    }

    private suspend fun build(): TapModel {
        val c = container
        val before = c.settings.current()
        val result: StreakResult?
        val status: AnkiStatus?
        if (!before.onboarded) {
            result = null
            status = null
        } else {
            // En el scope de la app: si se pasa del presupuesto, termina sola y redibuja el widget.
            val sync = c.appScope.async { c.sync.sync(AnkiSync.Trigger.TOQUE) }
            val fresh = withTimeoutOrNull(TAP_BUDGET_MS) { sync.await() }
            status = fresh?.status ?: c.ankiSource.status()
            result = fresh?.recompute?.result
                ?: c.settings.current().lastSyncAtMs?.let { c.streakRepository.snapshot(it) }
        }
        val s = c.settings.current()
        val state = result?.state
        val unseen = state?.let { c.streakRepository.unseenEvents(s.tapSeenEventId, it.today) }
        lastEventId = unseen?.lastId
        val rules = s.toRules()
        return TapModels.build(
            TapInput(
                onboarded = s.onboarded,
                status = status,
                state = state,
                newEvents = unseen?.events.orEmpty(),
                seen = s.tapSeenDay?.let { day ->
                    TapSeen(day, s.tapSeenStudied, s.tapSeenComplete)
                },
                freezersEarnedToday = result?.events?.count {
                    it.type == EventType.CONGELADOR_GANADO && it.date == state?.today
                } ?: 0,
                freezerCap = rules.freezerCap,
                rolloverHour = rules.rolloverHour,
                durationMs = s.tapDurationMs.coerceIn(0, 3000),
            ),
        )
    }

    /** Fin normal o "toca para saltar": guarda lo visto y abre AnkiDroid. */
    private fun finishAndOpen() {
        if (leaving) return
        leaving = true
        val m = model
        if (m == null || m.exit == TapExit.OpenAnkiDroid) {
            if (!AnkiIntents.openAnkiDroid(this)) openMain()
        } else {
            fix()
            return
        }
        close()
    }

    /** Botón de la solución en el estado de error. */
    private fun fix() {
        leaving = true
        val exit = model?.exit as? TapExit.Fix
        when (exit?.status) {
            AnkiStatus.NOT_INSTALLED -> AnkiIntents.openPlayStore(this) || openMain()
            AnkiStatus.API_DISABLED -> AnkiIntents.openAnkiDroidSettings(this) || openMain()
            AnkiStatus.UNAVAILABLE -> AnkiIntents.openAnkiDroid(this) || openMain()
            // El permiso se pide desde la app (necesita un launcher de permisos); sin onboarding, igual.
            AnkiStatus.NO_PERMISSION, AnkiStatus.OK, null -> openMain()
        }
        close()
    }

    /** Guarda lo visto (solo si hubo datos), actualiza el widget y cierra. */
    private fun close() {
        leaving = true
        val m = model
        val app = applicationContext
        val c = container
        val eventId = lastEventId
        c.appScope.launch {
            val seen = m?.nextSeen
            if (m == null || m.consumeEvents) {
                c.settings.update { s ->
                    if (seen == null) s else s.copy(
                        tapSeenDay = seen.day,
                        tapSeenStudied = seen.studied,
                        tapSeenComplete = seen.complete,
                        tapSeenEventId = eventId ?: s.tapSeenEventId,
                    )
                }
            }
            runCatching { WidgetUpdater.update(app) }
        }
        finish()
    }

    private fun openMain(): Boolean {
        startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        return true
    }

    private companion object {
        /** Sección 8: máximo 300 ms esperando datos frescos antes de seguir. */
        const val TAP_BUDGET_MS = 300L
    }
}
