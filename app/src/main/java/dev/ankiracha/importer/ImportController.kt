package dev.ankiracha.importer

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import dev.ankiracha.AppContainer
import dev.ankiracha.data.AnkiSync
import dev.ankiracha.data.anki.Decks
import dev.ankiracha.widget.WidgetUpdater
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File

/**
 * Corre el importador en el scope de la app (sigue aunque se salga de la pantalla) y publica
 * su estado. Una importación a la vez.
 */
class ImportController(private val context: Context, private val c: AppContainer) {

    private val _state = MutableStateFlow<ImportState>(ImportState.Idle)
    val state: StateFlow<ImportState> = _state.asStateFlow()

    private var job: Job? = null

    private val importer by lazy {
        BackupImporter(
            ledger = c.streakRepository,
            settings = c.settings,
            workDir = File(context.cacheDir, "importacion"),
            zone = { c.clock().zone },
            openReader = ::AndroidRevlogReader,
            syncAfter = { days ->
                c.sync.sync(AnkiSync.Trigger.IMPORTACION, forceRecheck = true, minRecheckDays = days)
                    .recompute
            },
            resolveDecks = { selected ->
                selected?.let { ids -> runCatching { Decks.withDescendants(c.ankiSource.decks(), ids) }.getOrNull() ?: ids }
            },
            markEventsSeen = {
                val max = c.streakRepository.maxEventId()
                c.settings.update { s -> if (s.tapSeenEventId != null) s.copy(tapSeenEventId = max) else s }
            },
            nowMs = { c.clock().millis() },
        )
    }

    fun start(uri: Uri) {
        if (job?.isActive == true) return
        val (name, size) = describe(uri)
        _state.value = ImportState.Running(name, ImportProgress(ImportStep.COPIANDO, null))
        job = c.appScope.launch(Dispatchers.IO) {
            val input = BackupInput(name, size) {
                context.contentResolver.openInputStream(uri) ?: throw ImportException(ImportError.NO_SE_ABRE)
            }
            _state.value = try {
                val summary = importer.import(input) { p -> _state.value = ImportState.Running(name, p) }
                runCatching { WidgetUpdater.update(context) }
                ImportState.Done(summary)
            } catch (e: CancellationException) {
                _state.value = ImportState.Idle
                throw e
            } catch (e: ImportException) {
                Log.w(TAG, "Importación fallida", e)
                ImportState.Failed(name, e.error, e.cause?.message)
            } catch (e: Exception) {
                Log.e(TAG, "Importación fallida", e)
                val error = if (BackupArchive.isNoSpace(e)) ImportError.SIN_ESPACIO else ImportError.DANADO
                ImportState.Failed(name, error, e.message)
            } catch (e: OutOfMemoryError) {
                Log.e(TAG, "Sin memoria", e)
                ImportState.Failed(name, ImportError.DANADO, "Sin memoria")
            }
        }
    }

    fun cancel() {
        job?.cancel()
        _state.value = ImportState.Idle
    }

    /** Vuelve al inicio al salir de la pantalla si ya terminó (el resumen no se repite). */
    fun clearFinished() {
        if (_state.value is ImportState.Done || _state.value is ImportState.Failed) _state.value = ImportState.Idle
    }

    private fun describe(uri: Uri): Pair<String, Long?> {
        var name: String? = null
        var size: Long? = null
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)
                ?.use { cur ->
                    if (cur.moveToFirst()) {
                        name = cur.getString(0)
                        if (!cur.isNull(1)) size = cur.getLong(1)
                    }
                }
        }
        return (name ?: uri.lastPathSegment ?: "respaldo") to size?.takeIf { it > 0 }
    }

    private companion object {
        const val TAG = "Importador"
    }
}
