package dev.ankiracha

import android.content.Context
import dev.ankiracha.data.AnkiSync
import dev.ankiracha.data.Settings
import dev.ankiracha.data.SettingsActions
import dev.ankiracha.data.SettingsEffects
import dev.ankiracha.data.SettingsStore
import dev.ankiracha.data.StreakRepository
import dev.ankiracha.data.anki.AnkiDroidSource
import dev.ankiracha.data.db.AppDatabase
import dev.ankiracha.importer.ImportController
import dev.ankiracha.widget.WidgetUpdater
import dev.ankiracha.work.Reminders
import dev.ankiracha.work.WorkScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import java.time.Clock

/** Inyección manual (sección 3). Lo construye [AnkiRachaApp] una sola vez. */
class AppContainer(
    context: Context,
    /** Reloj del sistema con la zona vigente en cada llamada. */
    val clock: () -> Clock = { Clock.systemDefaultZone() },
) {
    private val appContext = context.applicationContext

    /** Para trabajo que debe sobrevivir a una pantalla (sincronizar tras un receptor, etc.). */
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val settings: SettingsStore by lazy { SettingsStore(appContext) }

    val database: AppDatabase by lazy { AppDatabase.build(appContext) }

    val streakRepository: StreakRepository by lazy {
        StreakRepository(database.streakDao(), clock) { settings.current().toRules() }
    }

    val ankiSource: AnkiDroidSource by lazy { AnkiDroidSource(appContext) }

    val sync: AnkiSync by lazy {
        AnkiSync(ankiSource, streakRepository, settings) { clock().millis() }
    }

    val importer: ImportController by lazy { ImportController(appContext, this) }

    /** Acciones de Ajustes (Fase 6). */
    val actions: SettingsActions by lazy {
        SettingsActions(
            ledger = streakRepository,
            settings = settings,
            sync = sync,
            effects = object : SettingsEffects {
                override suspend fun reschedule(settings: Settings) {
                    WorkScheduler.scheduleDayClose(appContext, settings.toRules().rolloverHour)
                    WorkScheduler.scheduleReminder(appContext, settings)
                }

                override suspend fun cancelAll() {
                    WorkScheduler.cancelAll(appContext)
                    Reminders.dismiss(appContext)
                }

                override suspend fun refreshWidget() {
                    runCatching { WidgetUpdater.update(appContext) }
                }
            },
            nowMs = { clock().millis() },
        )
    }
}
