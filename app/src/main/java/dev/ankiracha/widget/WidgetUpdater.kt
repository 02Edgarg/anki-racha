package dev.ankiracha.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.util.Log
import dev.ankiracha.container
import dev.ankiracha.ui.TapActivity

/**
 * Dibuja todos los widgets con el último estado guardado (es el `WidgetRenderer` de la
 * sección 11). No consulta AnkiDroid: eso lo hace la sincronización, que llama aquí al
 * terminar. Así cada actualización es solo Room + DataStore, muy por debajo de 300 ms.
 */
object WidgetUpdater {

    private const val TAG = "WidgetUpdater"

    /** Actualiza todos los widgets (o solo [ids]). No hace nada si no hay widgets puestos. */
    suspend fun update(context: Context, ids: IntArray? = null) {
        val manager = AppWidgetManager.getInstance(context)
        val targets = ids ?: manager.getAppWidgetIds(ComponentName(context, StreakWidgetProvider::class.java))
        if (targets.isEmpty()) return

        val model = try {
            WidgetModels.build(input(context))
        } catch (e: Exception) {
            // Un fallo leyendo Room no debe dejar el widget en "No se pudo cargar".
            Log.e(TAG, "No se pudo armar el widget", e)
            WidgetModels.build(
                WidgetInput(
                    state = null, currentDay = java.time.LocalDate.MIN, pending = null,
                    scopeLabel = "", freezerCap = null, rolloverHour = 4,
                    problem = WidgetProblem("Algo falló", "Toca para abrir Anki Racha"),
                ),
            )
        }
        val tap = tapIntent(context)
        for (id in targets) {
            val options = manager.getAppWidgetOptions(id)
            // Antes de Android 12 solo hay rangos: ancho mínimo y alto máximo = modo vertical.
            val size = WidgetSize.from(
                options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 110).toFloat(),
                options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 110).toFloat(),
            )
            manager.updateAppWidget(id, WidgetViews.build(context, model, tap, size))
        }
    }

    /** Lo que el widget necesita, ya leído de DataStore y Room. */
    suspend fun input(context: Context): WidgetInput {
        val c = context.container
        val settings = c.settings.current()
        val snapshot = settings.lastSyncAtMs?.let { c.streakRepository.snapshot(it) }
        return WidgetInputs.from(settings, snapshot, c.streakRepository.currentDay())
    }

    /** Un solo PendingIntent para todos los estados: [TapActivity] decide a dónde ir. */
    private fun tapIntent(context: Context): PendingIntent = PendingIntent.getActivity(
        context,
        0,
        Intent(context, TapActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )
}
