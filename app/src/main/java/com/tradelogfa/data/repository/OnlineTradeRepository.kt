package com.tradelogfa.data.repository

import com.tradelogfa.app.account.OnlineJournalController
import com.tradelogfa.app.account.OnlineJournalReadStatus
import com.tradelogfa.app.account.OnlineJournalState
import com.tradelogfa.app.account.OnlineJournalWriteOperation
import com.tradelogfa.data.remote.SupabaseTradeSessionException
import com.tradelogfa.domain.model.CompletedTrade
import com.tradelogfa.domain.model.GregorianJournalDate
import com.tradelogfa.domain.model.SavedTrade
import com.tradelogfa.domain.model.TradeId
import com.tradelogfa.domain.model.TradeImageId
import com.tradelogfa.domain.repository.OnlineTradeFailure
import com.tradelogfa.domain.repository.OnlineTradeProblem
import com.tradelogfa.domain.repository.OnlineTradeRequestException
import com.tradelogfa.domain.repository.TradeImageSource
import com.tradelogfa.domain.repository.TradeImageWriteException
import com.tradelogfa.domain.repository.TradeRepository
import io.github.jan.supabase.exceptions.HttpRequestException
import io.github.jan.supabase.exceptions.RestException
import io.ktor.client.plugins.HttpRequestTimeoutException
import java.io.Closeable
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.time.YearMonth
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.takeWhile
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** One in-memory, server-confirmed snapshot for the visible account journal. */
internal class OnlineTradeRepository(
    private val remote: TradeRepository,
    private val connected: StateFlow<Boolean>,
    parentScope: CoroutineScope,
) : TradeRepository, OnlineJournalController, Closeable {
    private val job = SupervisorJob(parentScope.coroutineContext[Job])
    private val closed = AtomicBoolean(false)
    private val visible = MutableStateFlow(false)
    private val refreshRequests = MutableStateFlow(0L)
    private val writes = Mutex()
    private val current = MutableStateFlow(OnlineJournalState())
    override val state: StateFlow<OnlineJournalState> = current.asStateFlow()

    init {
        CoroutineScope(parentScope.coroutineContext + job).launch {
            combine(visible, connected, refreshRequests) { showing, online, version -> Triple(showing, online, version) }
                .collectLatest { (showing, online) ->
                    if (!online) {
                        update { it.copy(readStatus = OnlineJournalReadStatus.Failed(OnlineTradeProblem.OFFLINE)) }
                    } else if (showing) {
                        refreshWhileVisible()
                    }
                }
        }
    }

    override fun setVisible(visible: Boolean) {
        if (!closed.get()) this.visible.value = visible
    }

    override fun refresh() {
        if (!closed.get()) refreshRequests.update { it + 1L }
    }

    override fun observeTrades(): Flow<List<SavedTrade>> = state
        .takeWhile { it.readStatus != OnlineJournalReadStatus.Closed }
        .mapNotNull { it.snapshot }
        .distinctUntilChanged()

    override fun observeTrades(date: GregorianJournalDate): Flow<List<SavedTrade>> = observeTrades().map { trades ->
        trades.filter { it.trade.journalDate == date }.sortedBy { it.id.value }
    }.distinctUntilChanged()

    override fun observeTrades(month: YearMonth): Flow<List<SavedTrade>> = observeTrades().map { trades ->
        trades.filter { YearMonth.from(it.trade.journalDate.value) == month }
            .sortedWith(compareBy<SavedTrade> { it.trade.journalDate.value }.thenBy { it.id.value })
    }.distinctUntilChanged()

    override suspend fun getTrade(id: TradeId): SavedTrade? = readOnline { remote.getTrade(id) }

    override suspend fun <T> readTradeImage(tradeId: TradeId, imageId: TradeImageId, read: (TradeImageSource) -> T): T? =
        readOnline { remote.readTradeImage(tradeId, imageId, read) }

    override suspend fun createTrade(trade: CompletedTrade): TradeId = createTrade(trade, emptyList())

    override suspend fun createTrade(trade: CompletedTrade, imagesToCopy: List<TradeImageSource>): TradeId =
        write(OnlineJournalWriteOperation.SAVING) { remote.createTrade(trade, imagesToCopy) }

    override suspend fun updateTrade(trade: SavedTrade) = updateTrade(trade, emptyList())

    override suspend fun updateTrade(trade: SavedTrade, imagesToCopy: List<TradeImageSource>) =
        write(OnlineJournalWriteOperation.SAVING) { remote.updateTrade(trade, imagesToCopy) }

    override suspend fun deleteTrade(id: TradeId) =
        write(OnlineJournalWriteOperation.DELETING) { remote.deleteTrade(id) }

    private suspend fun refreshWhileVisible() {
        var retryDelay = FIRST_RETRY_MILLIS
        while (true) {
            currentCoroutineContext().ensureActive()
            val error = loadSnapshot()
            val wait = when (error) {
                null -> POLL_MILLIS.also { retryDelay = FIRST_RETRY_MILLIS }
                OnlineTradeProblem.RATE_LIMITED, OnlineTradeProblem.ACCESS, OnlineTradeProblem.BACKEND_NOT_READY -> MAX_RETRY_MILLIS
                else -> retryDelay.also { retryDelay = (retryDelay * 2).coerceAtMost(MAX_RETRY_MILLIS) }
            }
            delay(wait)
        }
    }

    private suspend fun loadSnapshot(): OnlineTradeProblem? {
        update { it.copy(readStatus = OnlineJournalReadStatus.Loading) }
        return try {
            val snapshot = remote.observeTrades().first()
            currentCoroutineContext().ensureActive()
            update { it.copy(snapshot = snapshot, readStatus = OnlineJournalReadStatus.Current) }
            null
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            val problem = error.onlineProblem() ?: OnlineTradeProblem.REJECTED
            update {
                it.copy(
                    snapshot = it.snapshot.takeUnless { problem == OnlineTradeProblem.ACCESS },
                    readStatus = OnlineJournalReadStatus.Failed(problem),
                )
            }
            problem
        }
    }

    private suspend fun <T> readOnline(action: suspend () -> T): T {
        requireOnline()
        return try {
            action()
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            throw OnlineTradeRequestException(OnlineTradeFailure(error.onlineProblem() ?: throw error), error)
        }
    }

    private suspend fun <T> write(operation: OnlineJournalWriteOperation, action: suspend () -> T): T = writes.withLock {
        requireOnline()
        update { it.copy(writeOperation = operation) }
        try {
            action().also { refresh() }
        } catch (error: CancellationException) {
            // A cancelled request can already be committed. Reconcile, without replaying the write.
            refresh()
            throw error
        } catch (error: Exception) {
            val problem = error.onlineProblem() ?: throw error
            val uncertain = problem == OnlineTradeProblem.CONNECTION || problem == OnlineTradeProblem.OFFLINE ||
                problem == OnlineTradeProblem.SERVER
            if (uncertain || problem == OnlineTradeProblem.ACCESS) refresh()
            throw OnlineTradeRequestException(OnlineTradeFailure(problem, outcomeUnknown = uncertain), error)
        } finally {
            update { it.copy(writeOperation = null) }
        }
    }

    private fun requireOnline() {
        if (closed.get()) throw OnlineTradeRequestException(OnlineTradeFailure(OnlineTradeProblem.ACCESS))
        if (!connected.value) throw OnlineTradeRequestException(OnlineTradeFailure(OnlineTradeProblem.OFFLINE))
    }

    private fun Exception.onlineProblem(): OnlineTradeProblem? = when (this) {
        is SupabaseTradeSessionException -> OnlineTradeProblem.ACCESS
        is RestException -> when (statusCode) {
            401, 403 -> OnlineTradeProblem.ACCESS
            404 -> OnlineTradeProblem.BACKEND_NOT_READY
            429 -> OnlineTradeProblem.RATE_LIMITED
            in 500..599 -> OnlineTradeProblem.SERVER
            else -> OnlineTradeProblem.REJECTED
        }
        is HttpRequestException, is HttpRequestTimeoutException, is UnknownHostException,
        is SocketException, is SocketTimeoutException ->
            if (connected.value) OnlineTradeProblem.CONNECTION else OnlineTradeProblem.OFFLINE
        is TradeImageWriteException -> (cause as? Exception)?.onlineProblem()
        else -> null
    }

    private fun update(transform: (OnlineJournalState) -> OnlineJournalState) {
        current.update { if (closed.get()) it else transform(it) }
    }

    override fun close() {
        if (!closed.compareAndSet(false, true)) return
        job.cancel()
        current.value = OnlineJournalState(readStatus = OnlineJournalReadStatus.Closed)
    }

    private companion object {
        const val POLL_MILLIS = 30_000L
        const val FIRST_RETRY_MILLIS = 5_000L
        const val MAX_RETRY_MILLIS = 60_000L
    }
}
