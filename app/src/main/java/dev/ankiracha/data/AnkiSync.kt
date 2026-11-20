package dev.ankiracha.data

import dev.ankiracha.data.anki.AnkiSource
import dev.ankiracha.data.anki.AnkiStatus
import dev.ankiracha.data.anki.AnkiUnavailableException
import dev.ankiracha.data.anki.Decks
import dev.ankiracha.data.anki.DetectionMethod
import dev.ankiracha.data.anki.SearchRejectedException
import dev.ankiracha.data.db.DaySource
import dev.ankiracha.data.db.DayUpdate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * Lee AnkiDroid, registra el día y recalcula la racha. Ocupa el lugar de `CountsSampler`
 * de la sección 11: con la Fase 0 la señal principal es `prop:rated` y los conteos quedan
 * para pendientes y como respaldo.
 *
 * Kotlin puro (sin Android) para probarlo con fuentes falsas.
 *
 * Cada [sync]:
 * 1. Revisa el estado (instalado, API, permiso). Si falla, no registra ni recalcula nada:
 *    cerrar días sin datos gastaría congeladores por error. El widget muestra "Error".
 * 2. Lee los mazos → pendientes de los mazos incluidos (sin contar doble).
 * 3. Método API: `prop:rated=0` → estudiado hoy y tarjetas hechas.
 *    Si el día cambió desde la última sincronización (cierre de día), vuelve a consultar los
 *    días cerrados: siempre los últimos 2 (Fase 0, decisión 3) y, si el teléfono estuvo sin
 *    sincronizar varios días, todos los intermedios (hasta [MAX_RECHECK_DAYS]).
 *    Método de conteos: estudiado si la lectura es menor que el máximo visto ese día.
 * 4. Registra todo y recalcula con el historial completo: las correcciones salen solas.
 */
class AnkiSync(
    private val source: AnkiSource,
    private val ledger: DayLedger,
    private val settings: SettingsRepo,
    private val nowMs: () -> Long = System::currentTimeMillis,
) {
    private val mutex = Mutex()

    private val _latest = MutableStateFlow<SyncResult?>(null)
    /** Último resultado; el widget (Fase 3) y la pantalla de toque (Fase 4) lo observan. */
    val latest: StateFlow<SyncResult?> = _latest.asStateFlow()

    enum class Trigger {
        APP, TOQUE, PERIODICO, CORTE, SISTEMA, ONBOARDING, DEPURACION, IMPORTACION,
        /** "Marcar hoy como estudiado" (señal manual, Fase 6). */
        MANUAL,
        /** Revisión del aviso de "flama apagada" (Fase 6). */
        AVISO,
        /** Un cambio en Ajustes (mazos, hora de corte). */
        AJUSTES,
    }

    data class SyncResult(
        val status: AnkiStatus,
        val trigger: Trigger,
        val method: DetectionMethod? = null,
        /** `null` si [status] no es OK: no se recalculó. */
        val recompute: Recompute? = null,
        /** Pendientes de los mazos incluidos. */
        val pending: Int? = null,
        /** Días cerrados que se volvieron a consultar en esta sincronización. */
        val recheckedDays: List<LocalDate> = emptyList(),
        /** `true` si en esta sincronización se pasó al método de respaldo. */
        val switchedToCounts: Boolean = false,
    ) {
        val ok: Boolean get() = status == AnkiStatus.OK
    }

    /**
     * @param forceRecheck vuelve a consultar los últimos días cerrados aunque el día no haya
     *   cambiado ("Resincronizar historial" y la pantalla de depuración).
     * @param minRecheckDays revisa al menos esta cantidad de días cerrados (hasta
     *   [MAX_RECHECK_DAYS]). El importador pasa los días entre el respaldo y hoy.
     */
    suspend fun sync(trigger: Trigger, forceRecheck: Boolean = false, minRecheckDays: Int = 0): SyncResult =
        mutex.withLock { syncLocked(trigger, forceRecheck, minRecheckDays) }

    /**
     * Consulta de prueba del onboarding (Fase 0, "Respaldo"): si `prop:rated=0` funciona, el
     * método es API; si AnkiDroid la rechaza, conteos. Guarda el resultado.
     *
     * @throws AnkiUnavailableException si AnkiDroid no responde.
     */
    suspend fun detectMethod(): DetectionMethod = mutex.withLock {
        val method = probe(Decks.withDescendants(source.decks(), settings.current().includedDecks))
        settings.update { it.copy(method = method) }
        method
    }

    /**
     * Arma el historial reciente sin respaldo: recorre `prop:rated=-1, -2, …` hacia atrás hasta
     * el primer día sin estudio (Fase 0, "Historial inicial sin respaldo"). Da la racha actual
     * con tantas consultas como días tenga. La racha más larga completa llega con el importador.
     *
     * @return días estudiados encontrados antes de hoy.
     */
    suspend fun backfillFromApi(maxDays: Int = MAX_BACKFILL_DAYS): Int = mutex.withLock {
        val s = settings.current()
        if (s.method != DetectionMethod.API) return@withLock 0
        val included = Decks.withDescendants(source.decks(), s.includedDecks)
        val today = ledger.currentDay()
        val updates = ArrayList<DayUpdate>()
        var k = 1
        while (k <= maxDays) {
            val n = source.cardsAnsweredOn(k, included)
            if (n == 0) break
            updates += DayUpdate(today.minusDays(k.toLong()), DaySource.API, studied = true, cardsDone = n)
            k++
        }
        ledger.record(updates)
        updates.size
    }

    /**
     * Último paso del onboarding: elige el método, arma el historial reciente si no hubo
     * importación, fija desde cuándo se otorgan congeladores ("arranca con 0") y sincroniza.
     */
    suspend fun finishOnboarding(): SyncResult {
        val method = detectMethod()
        val imported = settings.current().historyImported
        if (method == DetectionMethod.API && !imported) backfillFromApi()
        val today = ledger.currentDay()
        settings.update { it.copy(freezerAwardsStart = it.freezerAwardsStart ?: today) }
        val result = sync(Trigger.ONBOARDING, forceRecheck = true)
        // Al final: marcarlo cambia de pantalla. Si falló, el usuario puede reintentar.
        if (result.ok) settings.update { it.copy(onboarded = true) }
        return result
    }

    /**
     * Señal manual (sección 4): registra hoy como estudiado y sincroniza. Si AnkiDroid no
     * responde, la marca queda guardada y cuenta en la siguiente sincronización correcta (no
     * se recalcula sin datos para no cerrar días a ciegas).
     */
    suspend fun markToday(): SyncResult = mutex.withLock {
        ledger.record(listOf(DayUpdate(ledger.currentDay(), DaySource.MANUAL, studied = true)))
        syncLocked(Trigger.MANUAL, forceRecheck = false)
    }

    /** "Restablecer datos": olvida el último resultado (la pantalla de inicio no lo vuelve a mostrar). */
    fun clearLatest() {
        _latest.value = null
    }

    private suspend fun syncLocked(trigger: Trigger, forceRecheck: Boolean, minRecheckDays: Int = 0): SyncResult {
        val status = source.status()
        if (status != AnkiStatus.OK) return fail(status, trigger)

        return try {
            var s = settings.current()
            val today = ledger.currentDay()
            val decks = source.decks()
            // Mazos nuevos en AnkiDroid: entran solos a una selección explícita (sección 12).
            Decks.adoptNew(decks, s.includedDecks, s.knownDecks)?.let { adopted ->
                settings.update {
                    it.copy(
                        includedDecks = adopted.included,
                        knownDecks = adopted.known,
                        includedDecksLabel = Decks.label(decks, adopted.included),
                    )
                }
                s = settings.current()
            }
            val included = Decks.withDescendants(decks, s.includedDecks)
            val pending = Decks.pendingTotal(decks, s.includedDecks)

            var method = s.method ?: probe(included)
            var switched = false
            val updates = ArrayList<DayUpdate>()
            val rechecked = ArrayList<LocalDate>()

            if (method == DetectionMethod.API) {
                try {
                    val n = source.cardsAnsweredOn(0, included)
                    updates += DayUpdate(
                        date = today,
                        source = DaySource.API,
                        studied = n > 0,
                        complete = n > 0 && pending == 0,
                        cardsDone = n,
                        pending = pending,
                    )
                    for (k in 1..daysToRecheck(s.lastSyncDay, today, forceRecheck, minRecheckDays)) {
                        val date = today.minusDays(k.toLong())
                        val cards = source.cardsAnsweredOn(k, included)
                        rechecked += date
                        if (cards > 0) {
                            updates += DayUpdate(date, DaySource.API, studied = true, cardsDone = cards)
                        }
                    }
                } catch (_: SearchRejectedException) {
                    // Una versión nueva de AnkiDroid dejó de aceptar la búsqueda: respaldo.
                    method = DetectionMethod.COUNTS
                    switched = true
                    updates.clear()
                    rechecked.clear()
                }
            }
            if (method == DetectionMethod.COUNTS) updates += countsUpdate(today, pending)

            ledger.record(updates)
            val recompute = ledger.recompute()
            settings.update {
                it.copy(
                    method = method,
                    lastSyncDay = today,
                    lastStatus = AnkiStatus.OK,
                    lastSyncAtMs = nowMs(),
                    lastPending = pending,
                )
            }
            SyncResult(AnkiStatus.OK, trigger, method, recompute, pending, rechecked, switched)
                .also { _latest.value = it }
        } catch (e: AnkiUnavailableException) {
            fail(e.status, trigger)
        }
    }

    /** Método de respaldo (sección 4): estudiado si alguna lectura es menor que el máximo del día. */
    private suspend fun countsUpdate(today: LocalDate, pending: Int): DayUpdate {
        val existing = ledger.day(today)
        val max = maxOf(existing?.pendingMax ?: pending, pending)
        val min = minOf(existing?.pendingMin ?: pending, pending)
        val studied = min < max
        return DayUpdate(
            date = today,
            source = DaySource.MUESTREO,
            studied = studied,
            complete = studied && pending == 0,
            cardsDone = max - min,
            pending = pending,
        )
    }

    private suspend fun probe(included: Set<Long>?): DetectionMethod = try {
        source.cardsAnsweredOn(0, included)
        DetectionMethod.API
    } catch (_: SearchRejectedException) {
        DetectionMethod.COUNTS
    }

    private suspend fun fail(status: AnkiStatus, trigger: Trigger): SyncResult {
        settings.update { it.copy(lastStatus = status) }
        return SyncResult(status, trigger).also { _latest.value = it }
    }

    companion object {
        /** Días cerrados que siempre se revisan al cerrar el día (Fase 0, decisión 3). */
        const val RECHECK_WINDOW = 2
        /**
         * Tope de días a revisar si el teléfono pasó mucho tiempo sin sincronizar, o si el
         * respaldo importado es viejo. Los días más allá del tope se cerrarían sin datos (sin
         * estudio), así que es amplio: una consulta por día, y solo ocurre en esos casos.
         */
        const val MAX_RECHECK_DAYS = 365
        const val MAX_BACKFILL_DAYS = 3650

        /**
         * Cuántos días cerrados volver a consultar.
         * - Mismo día que la última sincronización: ninguno (salvo [force]).
         * - Día nuevo: los días desde la última sincronización, mínimo [RECHECK_WINDOW].
         * - Primera sincronización: [RECHECK_WINDOW].
         * - Nunca menos de [minDays] (importación: días entre el respaldo y hoy).
         */
        fun daysToRecheck(lastSyncDay: LocalDate?, today: LocalDate, force: Boolean, minDays: Int = 0): Int {
            val gap = when {
                lastSyncDay == null -> RECHECK_WINDOW
                !lastSyncDay.isBefore(today) -> 0
                else -> maxOf(RECHECK_WINDOW, ChronoUnit.DAYS.between(lastSyncDay, today).toInt())
            }
            return maxOf(if (force) maxOf(gap, RECHECK_WINDOW) else gap, minDays).coerceAtMost(MAX_RECHECK_DAYS)
        }
    }
}
