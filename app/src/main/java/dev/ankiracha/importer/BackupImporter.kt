package dev.ankiracha.importer

import dev.ankiracha.data.DayLedger
import dev.ankiracha.data.Recompute
import dev.ankiracha.data.SettingsRepo
import dev.ankiracha.data.db.DaySource
import dev.ankiracha.data.db.DayUpdate
import dev.ankiracha.domain.AnkiDayCalendar
import dev.ankiracha.domain.EventType
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/** Archivo elegido por el usuario (lo da el selector del sistema). */
class BackupInput(
    val name: String,
    /** Tamaño en bytes si el proveedor lo informa. */
    val size: Long?,
    val open: () -> InputStream,
)

/**
 * Importador del historial (sección 9). Kotlin puro: Android entra por [openReader] y por las
 * funciones que recibe, así que las pruebas usan fuentes falsas.
 *
 * 1. Copia el archivo a [workDir] (caché) y lo abre como ZIP.
 * 2. Extrae `collection.anki21b` (zstd) → `anki21` → `anki2`.
 * 3. Recorre `revlog` y agrupa por día de Anki con la zona del teléfono y la hora de corte.
 * 4. Registra cada día como estudiado (fuente IMPORTACION). La fusión es la de siempre: un día
 *    es estudiado si cualquier fuente lo dice; nunca se borra estudio.
 * 5. Lee de AnkiDroid los días entre el respaldo y hoy ([syncAfter]) y recalcula la racha
 *    desde todo el historial. Los congelados se respetan (motor, Fase 1).
 * 6. Borra los temporales y devuelve el resumen.
 *
 * Importar dos veces el mismo respaldo da el mismo resultado: los días se fusionan con OR y
 * máximo, y los eventos tienen clave única.
 */
class BackupImporter(
    private val ledger: DayLedger,
    private val settings: SettingsRepo,
    private val workDir: File,
    private val zone: () -> ZoneId,
    private val openReader: (File) -> RevlogReader,
    private val unpackZstd: (InputStream, OutputStream) -> Unit = ZstdUnpacker::unpack,
    /**
     * Lee AnkiDroid revisando al menos los últimos [recheckDays] días cerrados y recalcula.
     * Devuelve `null` si AnkiDroid no respondió; entonces solo se recalcula.
     */
    private val syncAfter: suspend (recheckDays: Int) -> Recompute?,
    /** Mazos incluidos con sus submazos (`null` = todos). */
    private val resolveDecks: suspend (Set<Long>?) -> Set<Long>?,
    /** Marca como vistos en la pantalla de toque los eventos que generó la importación. */
    private val markEventsSeen: suspend () -> Unit,
    private val nowMs: () -> Long,
) {

    suspend fun import(input: BackupInput, onProgress: (ImportProgress) -> Unit = {}): ImportSummary {
        val job = currentCoroutineContext()[Job]
        val checkCancelled = { job?.ensureActive() ?: Unit }
        val reporter = ProgressReporter(onProgress)

        workDir.deleteRecursively()
        if (!workDir.mkdirs() && !workDir.isDirectory) throw ImportException(ImportError.SIN_ESPACIO)
        try {
            // 1. Copiar
            reporter.step(ImportStep.COPIANDO, if (input.size != null) 0f else null)
            val archive = File(workDir, "respaldo.zip")
            val stream = try {
                input.open()
            } catch (e: Exception) {
                throw ImportException(ImportError.NO_SE_ABRE, e)
            }
            BackupArchive.copy(stream, archive, input.size, checkCancelled) { reporter.report(ImportStep.COPIANDO, it) }

            // 2. Descomprimir
            reporter.step(ImportStep.DESCOMPRIMIENDO, 0f)
            val db = File(workDir, "coleccion.db")
            val format = BackupArchive.extractCollection(archive, db, unpackZstd, checkCancelled) {
                reporter.report(ImportStep.DESCOMPRIMIENDO, it)
            }
            archive.delete() // libera espacio antes de leer

            // 3. Leer repasos
            reporter.step(ImportStep.LEYENDO, 0f)
            val read = openReader(db).use { reader -> readDays(reader, checkCancelled, reporter) }
            checkCancelled()

            // 4–5. Registrar y recalcular
            reporter.step(ImportStep.CALCULANDO, null)
            return apply(input.name, format, read)
        } finally {
            workDir.deleteRecursively()
        }
    }

    private class ReadResult(
        val days: List<ImportedDay>,
        val reviews: Long,
        val ankiRollover: Int?,
        val rolloverUsed: Int,
        val rolloverAdopted: Boolean,
    )

    private suspend fun readDays(reader: RevlogReader, checkCancelled: () -> Unit, reporter: ProgressReporter): ReadResult {
        val ankiRollover = reader.rolloverHour()
        // Durante el onboarding todavía no hay días guardados: se adopta la hora de corte de
        // Anki para que coincidan. Después, cambiarla movería días ya cerrados; solo se avisa.
        var s = settings.current()
        val adopt = !s.onboarded && ankiRollover != null && ankiRollover != s.rolloverHour
        if (adopt) {
            settings.update { it.copy(rolloverHour = ankiRollover!!) }
            s = settings.current()
        }
        val deckIds = resolveDecks(s.includedDecks)

        val total = reader.count(deckIds)
        if (total == 0L) throw ImportException(ImportError.SIN_REPASOS)

        val counter = ReviewDayCounter(AnkiDayCalendar(zone(), s.rolloverHour))
        reader.forEach(deckIds) { id, cid ->
            counter.add(id, cid)
            if (counter.total % 4096 == 0L) {
                checkCancelled()
                reporter.report(ImportStep.LEYENDO, (counter.total.toFloat() / total).coerceAtMost(1f))
            }
        }
        reporter.report(ImportStep.LEYENDO, 1f)
        return ReadResult(counter.result(), counter.total, ankiRollover, s.rolloverHour, adopt)
    }

    private suspend fun apply(fileName: String, format: CollectionFormat, read: ReadResult): ImportSummary {
        val today = ledger.currentDay()
        val (valid, future) = read.days.partition { !it.date.isAfter(today) }
        if (valid.isEmpty()) throw ImportException(ImportError.SIN_REPASOS)

        val newDays = valid.count { ledger.day(it.date)?.studied != true }
        ledger.record(
            valid.map { DayUpdate(it.date, DaySource.IMPORTACION, studied = true, cardsDone = it.cards) },
        )
        // "Arranca con 0": si es la primera vez, los congeladores se otorgan desde hoy.
        settings.update {
            it.copy(
                historyImported = true,
                freezerAwardsStart = it.freezerAwardsStart ?: today,
                lastImportAtMs = nowMs(),
                // Ajustes la sugiere si no coincide con la de Anki Racha (Fase 6).
                ankiRolloverHint = read.ankiRollover ?: it.ankiRolloverHint,
            )
        }

        // Días entre el último repaso del respaldo y hoy: se leen de AnkiDroid antes de
        // recalcular, para no cerrarlos sin datos (el respaldo pudo exportarse hace días).
        val lastDay = valid.last().date
        val gap = ChronoUnit.DAYS.between(lastDay, today).toInt()
        val synced = syncAfter(gap)
        val recompute = synced ?: ledger.recompute()
        // Lo que cambió con la importación lo cuenta este resumen; la pantalla de toque no lo
        // repite (sería el historial viejo).
        markEventsSeen()

        val state = recompute.result.state
        return ImportSummary(
            fileName = fileName,
            format = format,
            daysImported = valid.size,
            reviews = valid.sumOf { it.reviews.toLong() },
            firstDay = valid.first().date,
            lastDay = lastDay,
            newDays = newDays,
            currentStreak = state.streak,
            longestStreak = state.longestStreak,
            freezers = state.freezers,
            corrections = recompute.newEvents.count { it.type == EventType.CORRECCION },
            ankiRollover = read.ankiRollover,
            rolloverUsed = read.rolloverUsed,
            rolloverAdopted = read.rolloverAdopted,
            checkedWithAnkiDroid = synced != null,
            futureDaysIgnored = future.size,
        )
    }

    /** Reduce los avisos a uno por punto porcentual para no saturar la interfaz. */
    private class ProgressReporter(private val sink: (ImportProgress) -> Unit) {
        private var step: ImportStep? = null
        private var lastPercent = -1

        fun step(s: ImportStep, fraction: Float?) {
            step = s
            lastPercent = fraction?.let { (it * 100).toInt() } ?: -1
            sink(ImportProgress(s, fraction))
        }

        fun report(s: ImportStep, fraction: Float?) {
            if (s != step) return
            val percent = fraction?.let { (it * 100).toInt() } ?: -1
            if (percent == lastPercent) return
            lastPercent = percent
            sink(ImportProgress(s, fraction))
        }
    }
}
