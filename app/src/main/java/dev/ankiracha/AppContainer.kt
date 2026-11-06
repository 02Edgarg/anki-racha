package dev.ankiracha

import android.content.Context
import dev.ankiracha.data.StreakRepository
import dev.ankiracha.data.db.AppDatabase
import dev.ankiracha.domain.Rules
import java.time.Clock

/**
 * Inyección manual (sección 3). En la Fase 2 se crea desde una clase Application y se
 * agrega AnkiDroidSource; en la Fase 6 las reglas salen de SettingsStore (DataStore).
 */
class AppContainer(
    context: Context,
    /** Reloj del sistema con la zona vigente en cada llamada. */
    val clock: () -> Clock = { Clock.systemDefaultZone() },
    rules: suspend () -> Rules = { Rules() },
) {
    val database: AppDatabase by lazy { AppDatabase.build(context) }

    val streakRepository: StreakRepository by lazy {
        StreakRepository(database.streakDao(), clock, rules)
    }
}
