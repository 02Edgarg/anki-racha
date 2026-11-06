package dev.ankiracha.data.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import dev.ankiracha.domain.DayFact
import dev.ankiracha.domain.DayOutcome
import dev.ankiracha.domain.DayResolution
import dev.ankiracha.domain.EventType
import dev.ankiracha.domain.Motivo
import dev.ankiracha.domain.StreakEvent
import java.time.LocalDate
import kotlin.math.max
import kotlin.math.min

/** Fuentes de un día; se guardan como máscara de bits en [DayRecord.sources]. */
object DaySource {
    const val API = 1          // búsqueda prop:rated
    const val MUESTREO = 2     // método de conteos (respaldo)
    const val IMPORTACION = 4  // respaldo .colpkg / .apkg
    const val MANUAL = 8       // "Marcar hoy como estudiado"
}

/**
 * Un registro por día de Anki. Mezcla dos cosas:
 * - hechos (estudiado, completo, tarjetas, conteos de pendientes), que solo crecen al fusionar;
 * - la resolución del último recálculo (outcome, racha y congeladores al cierre).
 *
 * También deja listo el modelo para el heatmap (sección 2): un registro por día con tarjetas.
 */
@Entity(tableName = "day_records")
data class DayRecord(
    @PrimaryKey val date: LocalDate,
    val studied: Boolean = false,
    val complete: Boolean = false,
    val cardsDone: Int = 0,
    val sources: Int = 0,
    /** Método de respaldo: máximo, mínimo y última suma de pendientes vistas en el día. */
    val pendingMax: Int? = null,
    val pendingMin: Int? = null,
    val pendingLast: Int? = null,
    /** Resolución del día cerrado; `null` mientras el día está abierto. */
    val outcome: DayOutcome? = null,
    val streakAfter: Int? = null,
    val freezersAfter: Int? = null,
    val updatedAtMs: Long = 0,
) {
    fun toFact() = DayFact(
        date = date,
        studied = studied,
        complete = complete,
        cardsDone = cardsDone,
        previousOutcome = outcome,
    )

    fun withResolution(r: DayResolution, nowMs: Long): DayRecord =
        copy(outcome = r.outcome, streakAfter = r.streakAfter, freezersAfter = r.freezersAfter, updatedAtMs = nowMs)

    fun sameResolution(r: DayResolution): Boolean =
        outcome == r.outcome && streakAfter == r.streakAfter && freezersAfter == r.freezersAfter
}

/**
 * Lectura nueva para un día. Se fusiona con lo guardado sin perder información:
 * estudiado y completo se combinan con OR, las tarjetas con el máximo.
 */
data class DayUpdate(
    val date: LocalDate,
    val source: Int,
    val studied: Boolean = false,
    val complete: Boolean = false,
    val cardsDone: Int = 0,
    /** Suma de pendientes de los mazos incluidos en esta lectura, si se conoce. */
    val pending: Int? = null,
) {
    fun applyTo(existing: DayRecord?, nowMs: Long): DayRecord {
        val base = existing ?: DayRecord(date = date)
        require(base.date == date) { "Fecha distinta: ${base.date} vs $date" }
        return base.copy(
            studied = base.studied || studied,
            complete = base.complete || complete,
            cardsDone = max(base.cardsDone, cardsDone),
            sources = base.sources or source,
            pendingMax = pending?.let { p -> base.pendingMax?.let { max(it, p) } ?: p } ?: base.pendingMax,
            pendingMin = pending?.let { p -> base.pendingMin?.let { min(it, p) } ?: p } ?: base.pendingMin,
            pendingLast = pending ?: base.pendingLast,
            updatedAtMs = nowMs,
        )
    }
}

/** Fila de `streak_events`. [eventKey] es único: insertar el mismo evento dos veces no duplica. */
@Entity(
    tableName = "streak_events",
    indices = [Index(value = ["eventKey"], unique = true), Index(value = ["date"])],
)
data class StreakEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val eventKey: String,
    val date: LocalDate,
    val type: String,
    val motivo: String,
    val freezersDelta: Int,
    val streakAfter: Int,
    val freezersAfter: Int,
    val detail: String?,
    val createdAtMs: Long,
) {
    fun toDomain() = StreakEvent(
        date = date,
        type = EventType.valueOf(type),
        motivo = Motivo.valueOf(motivo),
        freezersDelta = freezersDelta,
        streakAfter = streakAfter,
        freezersAfter = freezersAfter,
        detail = detail,
    )

    companion object {
        fun from(e: StreakEvent, nowMs: Long) = StreakEventEntity(
            eventKey = e.key,
            date = e.date,
            type = e.type.name,
            motivo = e.motivo.name,
            freezersDelta = e.freezersDelta,
            streakAfter = e.streakAfter,
            freezersAfter = e.freezersAfter,
            detail = e.detail,
            createdAtMs = nowMs,
        )
    }
}
