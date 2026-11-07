package dev.ankiracha

import android.app.Application
import android.content.Context
import android.content.pm.ApplicationInfo
import dev.ankiracha.widget.WidgetUpdater
import dev.ankiracha.work.Reminders
import dev.ankiracha.work.WorkScheduler
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch

class AnkiRachaApp : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        // Si ya se hizo el onboarding, asegura las tareas de fondo (KEEP: no las reinicia).
        container.appScope.launch {
            val s = container.settings.current()
            if (s.onboarded) WorkScheduler.ensureScheduled(this@AnkiRachaApp, s)
        }
        // Cada sincronización (app, toque, onboarding, depuración) redibuja el widget.
        // Los workers además lo llaman directo para no depender de que el proceso siga vivo.
        container.appScope.launch {
            container.sync.latest.drop(1).collect { result ->
                runCatching { WidgetUpdater.update(this@AnkiRachaApp) }
                // Ya se estudió hoy: el aviso de "flama apagada" sobra.
                if (result?.recompute?.result?.state?.studiedToday == true) Reminders.dismiss(this@AnkiRachaApp)
            }
        }
    }
}

val Context.container: AppContainer
    get() = (applicationContext as AnkiRachaApp).container

/** Compilación debug (sin depender de BuildConfig, que AGP 9 no genera por defecto). */
val Context.isDebugBuild: Boolean
    get() = (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
