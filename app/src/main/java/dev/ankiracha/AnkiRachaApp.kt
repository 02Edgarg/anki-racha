package dev.ankiracha

import android.app.Application
import android.content.Context
import android.content.pm.ApplicationInfo
import dev.ankiracha.work.WorkScheduler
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
            if (s.onboarded) WorkScheduler.ensureScheduled(this@AnkiRachaApp, s.rolloverHour)
        }
    }
}

val Context.container: AppContainer
    get() = (applicationContext as AnkiRachaApp).container

/** Compilación debug (sin depender de BuildConfig, que AGP 9 no genera por defecto). */
val Context.isDebugBuild: Boolean
    get() = (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
