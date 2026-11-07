package dev.ankiracha.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dev.ankiracha.data.anki.AnkiStatus
import dev.ankiracha.data.anki.DetectionMethod
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.time.LocalDate

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

/** [SettingsRepo] sobre DataStore Preferences. */
class SettingsStore(context: Context) : SettingsRepo {

    private val store = context.applicationContext.settingsDataStore

    override val settings: Flow<Settings> = store.data.map { it.toSettings() }

    override suspend fun current(): Settings = settings.first()

    override suspend fun update(transform: (Settings) -> Settings) {
        store.edit { prefs ->
            val updated = transform(prefs.toSettings())
            prefs.write(updated)
        }
    }

    private object K {
        val ROLLOVER = intPreferencesKey("rollover_hour")
        /** −1 = sin tope. */
        val CAP = intPreferencesKey("freezer_cap")
        val MILESTONE = intPreferencesKey("milestone_days")
        val COMPLETE_BONUS = booleanPreferencesKey("complete_bonus")
        val AWARDS_START = longPreferencesKey("freezer_awards_start_epoch_day")
        val TAP_MS = intPreferencesKey("tap_duration_ms")
        val MANUAL = booleanPreferencesKey("manual_signal")
        /** Ausente = "Todos"; si no, IDs separados por comas (puede ser vacío). */
        val DECKS = stringPreferencesKey("included_decks")
        val METHOD = stringPreferencesKey("detection_method")
        val ONBOARDED = booleanPreferencesKey("onboarded")
        val IMPORTED = booleanPreferencesKey("history_imported")
        val LAST_IMPORT_AT = longPreferencesKey("last_import_at_ms")
        val LAST_SYNC_DAY = longPreferencesKey("last_sync_epoch_day")
        val LAST_STATUS = stringPreferencesKey("last_status")
        val LAST_SYNC_AT = longPreferencesKey("last_sync_at_ms")
        val LAST_PENDING = intPreferencesKey("last_pending")
        val TAP_DAY = longPreferencesKey("tap_seen_epoch_day")
        val TAP_STUDIED = booleanPreferencesKey("tap_seen_studied")
        val TAP_COMPLETE = booleanPreferencesKey("tap_seen_complete")
        val TAP_EVENT = longPreferencesKey("tap_seen_event_id")
        // Fase 6
        val KNOWN_DECKS = stringPreferencesKey("known_decks")
        val DECKS_LABEL = stringPreferencesKey("included_decks_label")
        val REMINDER_ON = booleanPreferencesKey("reminder_enabled")
        val REMINDER_H = intPreferencesKey("reminder_hour")
        val REMINDER_M = intPreferencesKey("reminder_minute")
        val REMINDER_DAY = longPreferencesKey("reminder_last_epoch_day")
        val ANKI_ROLLOVER = intPreferencesKey("anki_rollover_hint")
    }

    private fun parseIds(raw: String): Set<Long> = raw.split(',').mapNotNull { it.trim().toLongOrNull() }.toSet()

    private fun Preferences.toSettings(): Settings {
        val d = Settings()
        return Settings(
            rolloverHour = this[K.ROLLOVER] ?: d.rolloverHour,
            freezerCap = when (val cap = this[K.CAP]) {
                null -> d.freezerCap
                -1 -> null
                else -> cap
            },
            milestoneDays = this[K.MILESTONE] ?: d.milestoneDays,
            completeBonus = this[K.COMPLETE_BONUS] ?: d.completeBonus,
            freezerAwardsStart = this[K.AWARDS_START]?.let(LocalDate::ofEpochDay),
            tapDurationMs = this[K.TAP_MS] ?: d.tapDurationMs,
            manualSignal = this[K.MANUAL] ?: d.manualSignal,
            includedDecks = this[K.DECKS]?.let(::parseIds),
            knownDecks = this[K.KNOWN_DECKS]?.let(::parseIds),
            includedDecksLabel = this[K.DECKS_LABEL],
            reminderEnabled = this[K.REMINDER_ON] ?: d.reminderEnabled,
            reminderHour = this[K.REMINDER_H] ?: d.reminderHour,
            reminderMinute = this[K.REMINDER_M] ?: d.reminderMinute,
            reminderLastDay = this[K.REMINDER_DAY]?.let(LocalDate::ofEpochDay),
            ankiRolloverHint = this[K.ANKI_ROLLOVER],
            method = this[K.METHOD]?.let { name -> DetectionMethod.entries.firstOrNull { it.name == name } },
            onboarded = this[K.ONBOARDED] ?: false,
            historyImported = this[K.IMPORTED] ?: false,
            lastImportAtMs = this[K.LAST_IMPORT_AT],
            lastSyncDay = this[K.LAST_SYNC_DAY]?.let(LocalDate::ofEpochDay),
            lastStatus = this[K.LAST_STATUS]?.let { name -> AnkiStatus.entries.firstOrNull { it.name == name } },
            lastSyncAtMs = this[K.LAST_SYNC_AT],
            lastPending = this[K.LAST_PENDING],
            tapSeenDay = this[K.TAP_DAY]?.let(LocalDate::ofEpochDay),
            tapSeenStudied = this[K.TAP_STUDIED] ?: false,
            tapSeenComplete = this[K.TAP_COMPLETE] ?: false,
            tapSeenEventId = this[K.TAP_EVENT],
        )
    }

    private fun MutablePreferences.write(s: Settings) {
        this[K.ROLLOVER] = s.rolloverHour
        this[K.CAP] = s.freezerCap ?: -1
        this[K.MILESTONE] = s.milestoneDays
        this[K.COMPLETE_BONUS] = s.completeBonus
        setOrRemove(K.AWARDS_START, s.freezerAwardsStart?.toEpochDay())
        this[K.TAP_MS] = s.tapDurationMs
        this[K.MANUAL] = s.manualSignal
        setOrRemove(K.DECKS, s.includedDecks?.sorted()?.joinToString(","))
        setOrRemove(K.KNOWN_DECKS, s.knownDecks?.sorted()?.joinToString(","))
        setOrRemove(K.DECKS_LABEL, s.includedDecksLabel)
        this[K.REMINDER_ON] = s.reminderEnabled
        this[K.REMINDER_H] = s.reminderHour
        this[K.REMINDER_M] = s.reminderMinute
        setOrRemove(K.REMINDER_DAY, s.reminderLastDay?.toEpochDay())
        setOrRemove(K.ANKI_ROLLOVER, s.ankiRolloverHint)
        setOrRemove(K.METHOD, s.method?.name)
        this[K.ONBOARDED] = s.onboarded
        this[K.IMPORTED] = s.historyImported
        setOrRemove(K.LAST_IMPORT_AT, s.lastImportAtMs)
        setOrRemove(K.LAST_SYNC_DAY, s.lastSyncDay?.toEpochDay())
        setOrRemove(K.LAST_STATUS, s.lastStatus?.name)
        setOrRemove(K.LAST_SYNC_AT, s.lastSyncAtMs)
        setOrRemove(K.LAST_PENDING, s.lastPending)
        setOrRemove(K.TAP_DAY, s.tapSeenDay?.toEpochDay())
        this[K.TAP_STUDIED] = s.tapSeenStudied
        this[K.TAP_COMPLETE] = s.tapSeenComplete
        setOrRemove(K.TAP_EVENT, s.tapSeenEventId)
    }

    private fun <T> MutablePreferences.setOrRemove(key: Preferences.Key<T>, value: T?) {
        if (value == null) remove(key) else this[key] = value
    }
}
