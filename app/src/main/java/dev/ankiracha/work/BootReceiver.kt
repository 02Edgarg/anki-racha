package dev.ankiracha.work

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import dev.ankiracha.container
import dev.ankiracha.data.AnkiSync
import kotlinx.coroutines.launch

/**
 * Arranque del teléfono, cambio de hora o de zona y actualización de la app.
 * Reprograma las tareas (el cierre del día depende de la zona) y sincroniza enseguida.
 *
 * Todas estas acciones están exentas del límite de broadcasts implícitos (Android 8+), así
 * que se pueden declarar en el manifiesto.
 */
class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action !in ACTIONS) return
        val pending = goAsync()
        val c = context.container
        c.appScope.launch {
            try {
                val s = c.settings.current()
                if (s.onboarded) {
                    // Reprograma también el cierre del día: la hora o la zona cambiaron.
                    WorkScheduler.ensureScheduled(context, s.rolloverHour)
                    WorkScheduler.syncNow(context, AnkiSync.Trigger.SISTEMA)
                }
            } finally {
                pending.finish()
            }
        }
    }

    private companion object {
        val ACTIONS = setOf(
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_TIME_CHANGED,      // "android.intent.action.TIME_SET"
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
        )
    }
}
