package dev.ankiracha.data.anki

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.pm.ProviderInfo
import android.database.Cursor
import android.net.Uri
import android.os.Build
import android.util.Log
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * Lee AnkiDroid en el mismo teléfono con su ContentProvider. Solo lectura, sin internet.
 *
 * Notas del proveedor (Fase 0):
 * - Con "Habilitar API de AnkiDroid" apagado, el componente está deshabilitado:
 *   `resolveContentProvider` da `null` y `query()` devuelve `null`.
 * - Sin permiso lanza `SecurityException`; con una búsqueda inválida, `IllegalArgumentException`.
 * - Cada consulta espera a que AnkiDroid termine de arrancar: la primera con AnkiDroid
 *   cerrado puede tardar más de 300 ms. Por eso todo corre en [io].
 */
class AnkiDroidSource(
    context: Context,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) : AnkiSource {

    private val context = context.applicationContext
    private val pm: PackageManager get() = context.packageManager

    private val decksUri: Uri = Uri.parse("content://${AnkiContract.AUTHORITY}/${AnkiContract.DECKS_PATH}")
    private val cardsUri: Uri = Uri.parse("content://${AnkiContract.AUTHORITY}/${AnkiContract.CARDS_PATH}")

    override fun status(): AnkiStatus = when {
        packageInfo() == null -> AnkiStatus.NOT_INSTALLED
        providerInfo() == null -> AnkiStatus.API_DISABLED
        !hasPermission() -> AnkiStatus.NO_PERMISSION
        else -> AnkiStatus.OK
    }

    fun isInstalled(): Boolean = packageInfo() != null
    fun isApiEnabled(): Boolean = providerInfo() != null
    fun hasPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, AnkiContract.PERMISSION) == PackageManager.PERMISSION_GRANTED

    override fun ankiDroidVersion(): String? = packageInfo()?.versionName

    override suspend fun cardsAnsweredOn(daysAgo: Int, deckIds: Set<Long>?): Int {
        val query = Decks.ratedQuery(daysAgo, deckIds)
        return read { resolver ->
            try {
                resolver.query(cardsUri, arrayOf(AnkiContract.Card.ID), query, null, null)
            } catch (e: IllegalArgumentException) {
                throw SearchRejectedException(query, e)
            }
        }.use { it.count }
    }

    override suspend fun decks(): List<DeckInfo> {
        val projection = arrayOf(
            AnkiContract.Deck.ID,
            AnkiContract.Deck.NAME,
            AnkiContract.Deck.COUNTS,
            AnkiContract.Deck.DYN,
        )
        return read { it.query(decksUri, projection, null, null, null) }.use { c ->
            val idCol = c.getColumnIndexOrThrow(AnkiContract.Deck.ID)
            val nameCol = c.getColumnIndexOrThrow(AnkiContract.Deck.NAME)
            val countsCol = c.getColumnIndex(AnkiContract.Deck.COUNTS)
            val dynCol = c.getColumnIndex(AnkiContract.Deck.DYN)
            buildList {
                while (c.moveToNext()) {
                    val counts = if (countsCol >= 0) Decks.parseCounts(c.getString(countsCol)) else null
                    add(
                        DeckInfo(
                            id = c.getLong(idCol),
                            name = c.getString(nameCol).orEmpty(),
                            learn = counts?.first ?: 0,
                            review = counts?.second ?: 0,
                            new = counts?.third ?: 0,
                            filtered = dynCol >= 0 && c.getInt(dynCol) != 0,
                        ),
                    )
                }
            }
        }
    }

    /**
     * Corre una consulta en [io] y traduce los fallos a [AnkiUnavailableException].
     * `null` del ContentResolver = proveedor apagado, no instalado o AnkiDroid sin arrancar.
     *
     * Con AnkiDroid cerrado, la primera consulta puede devolver `null` o fallar mientras su
     * proceso arranca (en One UI pasa siempre). Si la revisión barata dice que todo está bien,
     * se reintenta tras [RETRY_DELAYS_MS]: la primera consulta ya despertó a AnkiDroid.
     */
    private suspend fun read(block: (android.content.ContentResolver) -> Cursor?): Cursor =
        withContext(io) {
            var last: Throwable? = null
            for ((attempt, wait) in RETRY_DELAYS_MS.withIndex()) {
                if (wait > 0) delay(wait)
                val cursor = try {
                    block(context.contentResolver)
                } catch (e: SecurityException) {
                    throw AnkiUnavailableException(AnkiStatus.NO_PERMISSION, e)
                } catch (e: SearchRejectedException) {
                    throw e
                } catch (e: RuntimeException) {
                    // Proveedor que desaparece, DeadObjectException envuelta, AnkiDroid arrancando…
                    last = e
                    null
                }
                if (cursor != null) {
                    if (attempt > 0) Log.i(TAG, "AnkiDroid respondió al intento ${attempt + 1}")
                    return@withContext cursor
                }
                val status = status()
                Log.w(TAG, "Consulta sin respuesta (intento ${attempt + 1}, estado $status)", last)
                // Instalado, API activa y con permiso: es transitorio, vale la pena reintentar.
                if (status != AnkiStatus.OK) throw AnkiUnavailableException(status, last)
            }
            throw AnkiUnavailableException(AnkiStatus.UNAVAILABLE, last)
        }

    private fun AnkiStatus.notOkOr(fallback: AnkiStatus) = if (this == AnkiStatus.OK) fallback else this

    private fun packageInfo(): PackageInfo? = try {
        if (Build.VERSION.SDK_INT >= 33) {
            pm.getPackageInfo(AnkiContract.PACKAGE, PackageManager.PackageInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageInfo(AnkiContract.PACKAGE, 0)
        }
    } catch (_: PackageManager.NameNotFoundException) {
        null
    }

    /** `null` si AnkiDroid no está o si su API está apagada (componente deshabilitado). */
    private fun providerInfo(): ProviderInfo? =
        if (Build.VERSION.SDK_INT >= 33) {
            pm.resolveContentProvider(AnkiContract.AUTHORITY, PackageManager.ComponentInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            pm.resolveContentProvider(AnkiContract.AUTHORITY, 0)
        }

    private companion object {
        const val TAG = "AnkiDroidSource"
        /** Espera antes de cada intento: inmediato, y dos reintentos mientras AnkiDroid arranca. */
        val RETRY_DELAYS_MS = longArrayOf(0, 500, 1500)
    }
}
