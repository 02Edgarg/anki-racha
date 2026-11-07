package dev.ankiracha.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.os.Bundle
import dev.ankiracha.container
import dev.ankiracha.data.AnkiSync
import dev.ankiracha.work.WorkScheduler
import kotlinx.coroutines.launch

/**
 * Widget de racha (sección 7). `updatePeriodMillis = 0`: las actualizaciones vienen de la
 * sincronización (WorkManager cada 15 min, cierre del día, receptores y toque).
 *
 * El lanzador llama a [onUpdate] al poner un widget y tras actualizar la app: se dibuja de
 * inmediato con lo guardado y se pide una sincronización para traer datos frescos.
 */
class StreakWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        redraw(context, ids, syncAfter = true)
    }

    /** Antes de Android 12 el layout se elige aquí; en 12+ el lanzador lo elige solo. */
    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) {
        redraw(context, intArrayOf(id), syncAfter = false)
    }

    private fun redraw(context: Context, ids: IntArray, syncAfter: Boolean) {
        val pending = goAsync()
        val c = context.container
        c.appScope.launch {
            try {
                WidgetUpdater.update(context, ids)
                if (syncAfter && c.settings.current().onboarded) {
                    WorkScheduler.syncNow(context, AnkiSync.Trigger.SISTEMA)
                }
            } finally {
                pending.finish()
            }
        }
    }
}
