package dev.ankiracha.work

import android.content.Context
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import dev.ankiracha.data.AnkiSync
import dev.ankiracha.data.Settings
import java.time.Instant
import java.time.ZoneId
import java.util.concurrent.TimeUnit

/**
 * Tareas de fondo (sección 7, "Actualización"):
 * - cada 15 min ([SampleWorker], el mínimo de WorkManager);
 * - justo después de la hora de corte ([DayCloseWorker], se reprograma solo);
 * - al arrancar el teléfono y al cambiar la hora o la zona ([BootReceiver] → [syncNow]);
 * - el aviso de "flama apagada" a la hora elegida ([ReminderWorker], Fase 6).
 *
 * Sin servicios en primer plano. Android puede retrasarlas en ahorro de batería; por eso
 * también se sincroniza al tocar el widget, y el muestreo de cada 15 min revisa el aviso.
 */
object WorkScheduler {
    private const val PERIODIC = "muestreo-15min"
    private const val DAY_CLOSE = "cierre-dia"
    private const val SYNC_NOW = "sincronizar-ahora"
    private const val REMINDER = "aviso-flama"
    const val KEY_TRIGGER = "trigger"

    /** Asegura las tareas. KEEP: no reinicia la periódica si ya existe. */
    fun ensureScheduled(context: Context, settings: Settings) {
        val wm = WorkManager.getInstance(context)
        wm.enqueueUniquePeriodicWork(
            PERIODIC,
            ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<SampleWorker>(15, TimeUnit.MINUTES).build(),
        )
        scheduleDayClose(context, settings.toRules().rolloverHour)
        scheduleReminder(context, settings)
    }

    /** (Re)programa el cierre del día. REPLACE: un cambio de hora o zona mueve el horario. */
    fun scheduleDayClose(context: Context, rolloverHour: Int) {
        val delay = RolloverTiming.delayUntilNextClose(Instant.now(), ZoneId.systemDefault(), rolloverHour)
        WorkManager.getInstance(context).enqueueUniqueWork(
            DAY_CLOSE,
            ExistingWorkPolicy.REPLACE,
            OneTimeWorkRequestBuilder<DayCloseWorker>()
                .setInitialDelay(delay.toMillis(), TimeUnit.MILLISECONDS)
                .build(),
        )
    }

    /** (Re)programa el aviso para su próxima hora, o lo cancela si está apagado. */
    fun scheduleReminder(context: Context, settings: Settings) {
        val wm = WorkManager.getInstance(context)
        if (!settings.reminderEnabled || !settings.onboarded) {
            wm.cancelUniqueWork(REMINDER)
            return
        }
        val delay = ReminderPolicy.delayUntilNext(
            Instant.now(),
            ZoneId.systemDefault(),
            settings.toRules().rolloverHour,
            settings.reminderHour,
            settings.reminderMinute,
        )
        wm.enqueueUniqueWork(
            REMINDER,
            ExistingWorkPolicy.REPLACE,
            OneTimeWorkRequestBuilder<ReminderWorker>()
                .setInitialDelay(delay.toMillis(), TimeUnit.MILLISECONDS)
                .build(),
        )
    }

    /** Sincronización inmediata en segundo plano (receptores del sistema). */
    fun syncNow(context: Context, trigger: AnkiSync.Trigger) {
        WorkManager.getInstance(context).enqueueUniqueWork(
            SYNC_NOW,
            ExistingWorkPolicy.REPLACE,
            OneTimeWorkRequestBuilder<SampleWorker>()
                .setInputData(workDataOf(KEY_TRIGGER to trigger.name))
                .build(),
        )
    }

    fun cancelAll(context: Context) {
        val wm = WorkManager.getInstance(context)
        listOf(PERIODIC, DAY_CLOSE, SYNC_NOW, REMINDER).forEach(wm::cancelUniqueWork)
    }
}
