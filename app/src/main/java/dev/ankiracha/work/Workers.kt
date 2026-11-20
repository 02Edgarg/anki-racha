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
 *
 * El muestreo periódico también revisa el aviso de "flama apagada": si Android retrasó el
 * aviso programado, llega con el siguiente muestreo dentro de su ventana.
 */
class SampleWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val c = applicationContext.container
        if (!c.settings.current().onboarded) return Result.success()
        val trigger = inputData.getString(WorkScheduler.KEY_TRIGGER)
            ?.let { name -> AnkiSync.Trigger.entries.firstOrNull { it.name == name } }
            ?: AnkiSync.Trigger.PERIODICO
        val result = c.sync.sync(trigger)
        WidgetUpdater.update(applicationContext)
        if (trigger == AnkiSync.Trigger.PERIODICO) Reminders.check(applicationContext, result)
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
        if (!c.settings.current().onboarded) return Result.success()
        try {
            c.sync.sync(AnkiSync.Trigger.CORTE)
            WidgetUpdater.update(applicationContext)
        } finally {
            // Siempre se reprograma: si la sincronización lanza algo inesperado, el cierre del
            // día no debe quedarse sin programar hasta el siguiente arranque de la app.
            WorkScheduler.scheduleDayClose(applicationContext, c.settings.current().toRules().rolloverHour)
        }
        return Result.success()
    }
}

/**
 * Aviso de "flama apagada" (Fase 6): a la hora elegida lee AnkiDroid y, si hoy todavía no se
 * estudia y hay racha que perder, publica la notificación. Después se reprograma para mañana.
 */
class ReminderWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val c = applicationContext.container
        val s = c.settings.current()
        if (!s.onboarded || !s.reminderEnabled) return Result.success()
        try {
            val result = c.sync.sync(AnkiSync.Trigger.AVISO)
            WidgetUpdater.update(applicationContext)
            Reminders.check(applicationContext, result)
        } finally {
            WorkScheduler.scheduleReminder(applicationContext, c.settings.current())
        }
        return Result.success()
    }
}
