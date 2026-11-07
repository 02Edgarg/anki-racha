package dev.ankiracha.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import dev.ankiracha.domain.DayResolution
import dev.ankiracha.domain.StreakEvent
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

@Dao
abstract class StreakDao {

    // ---------- Días ----------

    @Query("SELECT * FROM day_records ORDER BY date")
    abstract suspend fun allDays(): List<DayRecord>

    @Query("SELECT * FROM day_records ORDER BY date")
    abstract fun observeDays(): Flow<List<DayRecord>>

    @Query("SELECT * FROM day_records WHERE date = :date")
    abstract suspend fun day(date: LocalDate): DayRecord?

    /** Último día cerrado = el más reciente con resolución guardada. */
    @Query("SELECT MAX(date) FROM day_records WHERE outcome IS NOT NULL")
    abstract suspend fun lastClosedDay(): LocalDate?

    @Upsert
    abstract suspend fun upsertDays(days: List<DayRecord>)

    /** Fusiona lecturas nuevas con lo guardado (OR en estudiado/completo, máximo en tarjetas). */
    @Transaction
    open suspend fun mergeDays(updates: List<DayUpdate>, nowMs: Long) {
        if (updates.isEmpty()) return
        val merged = LinkedHashMap<LocalDate, DayRecord>()
        for (u in updates) {
            val current = merged[u.date] ?: day(u.date)
            merged[u.date] = u.applyTo(current, nowMs)
        }
        upsertDays(merged.values.toList())
    }

    // ---------- Eventos ----------

    /** Devuelve el id de cada fila, o −1 si ya existía (misma clave). */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    abstract suspend fun insertEvents(events: List<StreakEventEntity>): List<Long>

    @Query("SELECT * FROM streak_events ORDER BY date, id")
    abstract suspend fun allEvents(): List<StreakEventEntity>

    /** Eventos guardados después de [afterId] (pantalla de toque: lo que no ha visto). */
    @Query("SELECT * FROM streak_events WHERE id > :afterId ORDER BY id")
    abstract suspend fun eventsAfter(afterId: Long): List<StreakEventEntity>

    @Query("SELECT COALESCE(MAX(id), 0) FROM streak_events")
    abstract suspend fun maxEventId(): Long

    @Query("SELECT * FROM streak_events ORDER BY date DESC, id DESC LIMIT :limit")
    abstract fun observeRecentEvents(limit: Int): Flow<List<StreakEventEntity>>

    // ---------- Recálculo ----------

    /**
     * Guarda el resultado del motor en una sola transacción: actualiza la resolución de los
     * días cerrados (creando los días sin registro) e inserta los eventos que falten.
     *
     * @return los eventos que no existían antes de esta llamada.
     */
    @Transaction
    open suspend fun saveResult(
        resolutions: List<DayResolution>,
        events: List<StreakEvent>,
        nowMs: Long,
    ): List<StreakEvent> {
        val existing = allDays().associateBy { it.date }
        val changed = resolutions.mapNotNull { r ->
            val current = existing[r.date]
            when {
                current == null -> DayRecord(date = r.date, updatedAtMs = nowMs).withResolution(r, nowMs)
                current.sameResolution(r) -> null
                else -> current.withResolution(r, nowMs)
            }
        }
        if (changed.isNotEmpty()) upsertDays(changed)

        if (events.isEmpty()) return emptyList()
        val ids = insertEvents(events.map { StreakEventEntity.from(it, nowMs) })
        return events.filterIndexed { i, _ -> ids[i] != -1L }
    }

    @Query("UPDATE day_records SET outcome = NULL, streakAfter = NULL, freezersAfter = NULL")
    abstract suspend fun clearResolutions()

    /**
     * Cambio de reglas: borra resoluciones y eventos y guarda el resultado nuevo, todo en una
     * transacción (el widget nunca ve un historial a medias). Devuelve todos los eventos.
     */
    @Transaction
    open suspend fun replaceResult(
        resolutions: List<DayResolution>,
        events: List<StreakEvent>,
        nowMs: Long,
    ): List<StreakEvent> {
        clearEvents()
        clearResolutions()
        return saveResult(resolutions, events, nowMs)
    }

    // ---------- Restablecer ----------

    @Query("DELETE FROM day_records")
    abstract suspend fun clearDays()

    @Query("DELETE FROM streak_events")
    abstract suspend fun clearEvents()

    @Transaction
    open suspend fun clearAll() {
        clearDays()
        clearEvents()
    }
}
