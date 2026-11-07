package dev.ankiracha.work

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import dev.ankiracha.container
import dev.ankiracha.data.AnkiSync
import dev.ankiracha.widget.WidgetUpdater

/**
 * Muestreo: lee AnkiDroid y recalcula. Corre cada 15 min y también como sincronización
 * inmediata desde [BootReceiver]. Un estado de error no es un fallo de la tarea: se guarda
 * y el widget lo muestra, así que siempre devuelve éxito (no hay reintentos inútiles).
 */
class SampleWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val c = applicationContext.container
        if (!c.settings.current().onboarded) return Result.success()
        val trigger = inputData.getString(WorkScheduler.KEY_TRIGGER)
            ?.let { name -> AnkiSync.Trigger.entries.firstOrNull { it.name == name } }
            ?: AnkiSync.Trigger.PERIODICO
        c.sync.sync(trigger)
        WidgetUpdater.update(applicationContext)
        return Result.success()
    }
}

/**
 * Cierre del día: corre unos minutos después de la hora de corte. La sincronización detecta
 * el día nuevo, vuelve a consultar los últimos días cerrados y aplica las reglas. Después se
 * reprograma para el siguiente corte.
 */
class DayCloseWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val c = applicationContext.container
        val s = c.settings.current()
        if (!s.onboarded) return Result.success()
        c.sync.sync(AnkiSync.Trigger.CORTE)
        WidgetUpdater.update(applicationContext)
        WorkScheduler.scheduleDayClose(applicationContext, s.rolloverHour)
        return Result.success()
    }
}
