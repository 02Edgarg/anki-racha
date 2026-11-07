package dev.ankiracha.ui

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import dev.ankiracha.MainActivity
import dev.ankiracha.container
import dev.ankiracha.data.AnkiSync
import dev.ankiracha.data.anki.AnkiStatus
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Toque del widget. En la Fase 3 es invisible: sincroniza, deja que el widget se actualice
 * y abre AnkiDroid (o la solución si hay un problema). La Fase 4 le agrega la pantalla con
 * las animaciones; el flujo de fondo se queda igual.
 *
 * No queda en recientes (`excludeFromRecents`, `noHistory` en el manifiesto).
 */
class TapActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        lifecycleScope.launch {
            try {
                route()
            } finally {
                finish()
            }
        }
    }

    private suspend fun route() {
        val c = container
        if (!c.settings.current().onboarded) {
            openMain()
            return
        }
        // La sincronización corre en el scope de la app: si tarda más que el presupuesto,
        // AnkiDroid se abre igual y el widget se actualiza cuando termine (sección 8, paso 1).
        val sync = c.appScope.async { c.sync.sync(AnkiSync.Trigger.TOQUE) }

        when (c.ankiSource.status()) {
            AnkiStatus.OK -> {
                withTimeoutOrNull(TAP_BUDGET_MS) { sync.await() }
                if (!AnkiIntents.openAnkiDroid(this)) openMain()
            }
            AnkiStatus.NOT_INSTALLED -> if (!AnkiIntents.openPlayStore(this)) openMain()
            AnkiStatus.API_DISABLED -> AnkiIntents.openAnkiDroidSettings(this)
            // El permiso se pide desde la app (necesita una pantalla con launcher de permisos).
            AnkiStatus.NO_PERMISSION -> openMain()
            AnkiStatus.UNAVAILABLE -> if (!AnkiIntents.openAnkiDroid(this)) openMain()
        }
    }

    private fun openMain() {
        startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    private companion object {
        /** Sección 8: máximo 300 ms esperando datos frescos antes de seguir. */
        const val TAP_BUDGET_MS = 300L
    }
}
