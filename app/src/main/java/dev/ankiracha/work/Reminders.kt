package dev.ankiracha.work

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import dev.ankiracha.R
import dev.ankiracha.container
import dev.ankiracha.data.AnkiSync
import dev.ankiracha.ui.TapActivity
import java.time.Instant
import java.time.ZoneId

/**
 * Notificación de "flama apagada" (sección 10). La decisión es pura ([ReminderPolicy]); aquí
 * solo se publica, se quita y se recuerda que ya se avisó hoy.
 */
object Reminders {
    private const val CHANNEL = "aviso_racha"
    private const val ID = 21

    /** Android 13+ pide permiso para notificar; antes no hace falta. */
    fun canNotify(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED

    /**
     * Revisa una sincronización y avisa si toca. Solo la llaman el aviso programado y el
     * muestreo de cada 15 min: abrir la app o tocar el widget nunca dispara la notificación.
     */
    suspend fun check(context: Context, result: AnkiSync.SyncResult) {
        val c = context.container
        val s = c.settings.current()
        val reminder = ReminderPolicy.decide(
            settings = s,
            status = result.status,
            state = result.recompute?.result?.state,
            now = Instant.ofEpochMilli(c.clock().millis()),
            zone = ZoneId.systemDefault(),
        ) ?: return
        if (!canNotify(context)) return
        post(context, reminder)
        c.settings.update { it.copy(reminderLastDay = reminder.day) }
    }

    /** Quita el aviso (ya se estudió hoy o se restablecieron los datos). */
    fun dismiss(context: Context) {
        NotificationManagerCompat.from(context).cancel(ID)
    }

    private fun post(context: Context, reminder: ReminderPolicy.Reminder) {
        ensureChannel(context)
        // El toque abre la pantalla de toque: refresca la racha y abre AnkiDroid.
        val open = PendingIntent.getActivity(
            context,
            1,
            Intent(context, TapActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_flame)
            .setColor(ContextCompat.getColor(context, R.color.flama))
            .setContentTitle(reminder.title)
            .setContentText(reminder.text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(reminder.text))
            .setContentIntent(open)
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(ID, notification)
        } catch (_: SecurityException) {
            // Permiso retirado entre la revisión y el aviso: no hay nada más que hacer.
        }
    }

    private fun ensureChannel(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        if (manager.getNotificationChannel(CHANNEL) != null) return
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, "Aviso de racha", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "Te avisa si a la hora elegida todavía no has estudiado"
            },
        )
    }
}
