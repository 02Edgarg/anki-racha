package dev.ankiracha.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import dev.ankiracha.data.anki.AnkiContract

/** Atajos para mandar al usuario a donde se arregla cada problema. */
object AnkiIntents {

    /** Abre AnkiDroid. @return `false` si no está instalado. */
    fun openAnkiDroid(context: Context): Boolean {
        val intent = context.packageManager.getLaunchIntentForPackage(AnkiContract.PACKAGE) ?: return false
        return start(context, intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    /**
     * Intenta abrir los ajustes de AnkiDroid con la acción estándar APPLICATION_PREFERENCES.
     * Si AnkiDroid no la declara, abre la app y el usuario sigue la ruta del texto
     * (Ajustes → Avanzado).
     */
    fun openAnkiDroidSettings(context: Context): Boolean {
        val prefs = Intent(Intent.ACTION_APPLICATION_PREFERENCES)
            .setPackage(AnkiContract.PACKAGE)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (prefs.resolveActivity(context.packageManager) != null && start(context, prefs)) return true
        return openAnkiDroid(context)
    }

    fun openPlayStore(context: Context): Boolean {
        val market = Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=${AnkiContract.PACKAGE}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (start(context, market)) return true
        val web = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("https://play.google.com/store/apps/details?id=${AnkiContract.PACKAGE}"),
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return start(context, web)
    }

    /** Ajustes de Anki Racha, para conceder el permiso si se negó "no volver a preguntar". */
    fun openOwnAppSettings(context: Context): Boolean = start(
        context,
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
    )

    private fun start(context: Context, intent: Intent): Boolean = try {
        context.startActivity(intent)
        true
    } catch (_: ActivityNotFoundException) {
        false
    } catch (_: SecurityException) {
        false
    }
}
