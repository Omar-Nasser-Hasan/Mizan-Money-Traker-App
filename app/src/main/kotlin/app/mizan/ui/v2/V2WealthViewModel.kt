// Copyright (c) 2026 Mizan contributors
package app.mizan.ui.v2

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.mizan.data.db.AccountBalanceRow
import app.mizan.data.db.AccountEntity
import app.mizan.data.db.AssetEntity
import app.mizan.data.db.AssetTransactionEntity
import app.mizan.data.db.CurrencyEntity
import app.mizan.data.db.DebtEntity
import app.mizan.data.db.DebtRepaymentRow
import app.mizan.data.db.FxRateEntity
import app.mizan.data.db.PriceSnapshotEntity
import app.mizan.data.db.StatsEntryRow
import app.mizan.data.db.WealthEntryRow
import app.mizan.data.inflation.InflationHistory
import app.mizan.data.inflation.InflationRepository
import app.mizan.data.repository.MizanRepository
import app.mizan.domain.assets.HoldingsPerformance
import app.mizan.domain.assets.HoldingsPerformanceCalculator
import app.mizan.domain.money.MoneyMath
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate

/** Everything Wealth reads from the ledger. */
data class V2WealthInputs(
    val accounts: List<AccountEntity>,
    val balances: List<AccountBalanceRow>,
    val currencies: List<CurrencyEntity>,
    val assets: List<AssetEntity>,
    val trades: List<AssetTransactionEntity>,
    val prices: List<PriceSnapshotEntity>,
    val fxHistory: List<FxRateEntity>,
    val statsEntries: List<StatsEntryRow>,
    val wealthEntries: List<WealthEntryRow>,
    val debts: List<DebtEntity>,
    val debtRepayments: List<DebtRepaymentRow>,
)

/** What the Wealth screen shows. The trend and the inflation view arrive after the first paint; null means not ready yet. */
data class V2WealthUiState(
    val accounts: List<AccountEntity>,
    val valuesByAccount: Map<String, Long>,
    val snapshot: V2WealthSnapshot,
    val holdingsPerformance: HoldingsPerformance,
    val netWorthTrend: Pair<List<LocalDate>, List<Long>>?,
    val inflationSnapshot: V2WealthInflationSnapshot?,
    val inflationHistory: InflationHistory?,
)

/** The calculations behind Wealth. They are plain CPU work and are only ever called from the view model's dispatcher. */
interface V2WealthComputation {
    fun snapshot(
        inputs: V2WealthInputs,
        now: Instant,
        ensureActive: () -> Unit,
    ): V2WealthSnapshot

    fun trend(
        inputs: V2WealthInputs,
        now: Instant,
        ensureActive: () -> Unit,
    ): Pair<List<LocalDate>, List<Long>>

    fun inflation(
        inputs: V2WealthInputs,
        snapshot: V2WealthSnapshot,
        history: InflationHistory?,
        now: Instant,
        ensureActive: () -> Unit,
    ): V2WealthInflationSnapshot

    object Default : V2WealthComputation {
        override fun snapshot(
            inputs: V2WealthInputs,
            now: Instant,
            ensureActive: () -> Unit,
        ): V2WealthSnapshot =
            V2WealthModels.build(
                inputs.accounts,
                inputs.balances,
                inputs.currencies,
                inputs.assets,
                inputs.trades,
                inputs.prices,
                inputs.fxHistory,
                inputs.statsEntries,
                now,
                inputs.debts,
                inputs.debtRepayments,
                ensureActive,
            )

        override fun trend(
            inputs: V2WealthInputs,
            now: Instant,
            ensureActive: () -> Unit,
        ): Pair<List<LocalDate>, List<Long>> =
            V2WealthModels.buildNetWorthTrend(
                inputs.accounts,
                inputs.balances,
                inputs.currencies,
                inputs.assets,
                inputs.trades,
                inputs.prices,
                inputs.fxHistory,
                inputs.statsEntries,
                inputs.debts,
                inputs.debtRepayments,
                now,
                inputs.wealthEntries,
                ensureActive,
            )

        override fun inflation(
            inputs: V2WealthInputs,
            snapshot: V2WealthSnapshot,
            history: InflationHistory?,
            now: Instant,
            ensureActive: () -> Unit,
        ): V2WealthInflationSnapshot =
            V2WealthModels.buildInflationSnapshot(
                inputs.accounts,
                inputs.balances,
                inputs.currencies,
                inputs.assets,
                inputs.trades,
                inputs.prices,
                inputs.fxHistory,
                inputs.statsEntries,
                snapshot.summary.holdings,
                now,
                history?.monthlyChanges.orEmpty(),
                inputs.debts,
                inputs.debtRepayments,
                inputs.wealthEntries,
                ensureActive,
            )
    }
}

/**
 * Holds Wealth's calculations off the main thread. Each ledger change recomputes in stages: the snapshot and holdings
 * first, then the 30-day trend, then the after-inflation view, so the screen paints before the slow parts finish. A newer
 * ledger change cancels a calculation that is still running.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class V2WealthViewModel(
    inputs: Flow<V2WealthInputs>,
    inflationHistory: Flow<InflationHistory?>,
    refreshInflation: suspend () -> Unit,
    private val dispatcher: CoroutineDispatcher,
    private val computation: V2WealthComputation = V2WealthComputation.Default,
    scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
) : ViewModel(scope) {
    private var lastTrend: Pair<List<LocalDate>, List<Long>>? = null
    private var lastInflation: V2WealthInflationSnapshot? = null

    private val failedState = MutableStateFlow(false)

    /** True when the figures could not be calculated; the screen then shows a message instead of crashing. */
    val failed: StateFlow<Boolean> = failedState

    val state: StateFlow<V2WealthUiState?> =
        combine(inputs.distinctUntilChanged(), inflationHistory) { ledger, history -> ledger to history }
            .transformLatest { (ledger, history) ->
                val now = Instant.now()
                // Every stage checks for cancellation as it works, so a newer ledger change stops this one at once.
                val base =
                    try {
                        withContext(dispatcher) { stage(ledger, history, computation.snapshot(ledger, now) { ensureActive() }) }
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (failure: Exception) {
                        failedState.value = true
                        return@transformLatest
                    }
                failedState.value = false
                emit(base.copy(netWorthTrend = lastTrend, inflationSnapshot = lastInflation))
                val trend =
                    try {
                        withContext(dispatcher) { computation.trend(ledger, now) { ensureActive() } }
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (failure: Exception) {
                        emptyList<LocalDate>() to emptyList()
                    }
                lastTrend = trend
                emit(base.copy(netWorthTrend = trend, inflationSnapshot = lastInflation))
                val inflation =
                    try {
                        withContext(dispatcher) { computation.inflation(ledger, base.snapshot, history, now) { ensureActive() } }
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (failure: Exception) {
                        V2WealthInflationSnapshot(null, emptyList(), emptyList())
                    }
                lastInflation = inflation
                emit(base.copy(netWorthTrend = trend, inflationSnapshot = inflation))
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), null)

    init {
        viewModelScope.launch { refreshInflation() }
    }

    private fun stage(
        ledger: V2WealthInputs,
        history: InflationHistory?,
        snapshot: V2WealthSnapshot,
    ): V2WealthUiState {
        val included =
            ledger.accounts
                .filter { it.includeInTotals }
                .map { it.id }
                .toSet()
        val values =
            ledger.balances.filter { it.accountId in included }.groupBy { it.accountId }.mapValues { (_, rows) ->
                rows.fold(0L) { sum, row ->
                    Math.addExact(sum, row.currentEgpMinor ?: 0L)
                }
            }
        return V2WealthUiState(
            accounts = ledger.accounts,
            valuesByAccount = values,
            snapshot = snapshot,
            holdingsPerformance = HoldingsPerformanceCalculator.calculate(snapshot.summary.holdings),
            netWorthTrend = null,
            inflationSnapshot = null,
            inflationHistory = history,
        )
    }

    companion object {
        private const val STOP_TIMEOUT_MILLIS = 5_000L

        fun factory(
            repository: MizanRepository,
            inflationRepository: InflationRepository?,
        ): ViewModelProvider.Factory =
            viewModelFactory {
                initializer {
                    V2WealthViewModel(
                        inputs = ledgerInputs(repository),
                        inflationHistory = inflationRepository?.observeHistory() ?: flowOf(null),
                        refreshInflation = { inflationRepository?.refreshIfStale() },
                        dispatcher = Dispatchers.Default,
                    )
                }
            }

        @Suppress("UNCHECKED_CAST")
        private fun ledgerInputs(repository: MizanRepository): Flow<V2WealthInputs> =
            combine(
                listOf(
                    repository.observeAccounts(),
                    repository.observeAllAccountBalances(),
                    repository.observeCurrencies(),
                    repository.observeAssets(),
                    repository.observeAllAssetTransactions(),
                    repository.observePriceHistory(),
                    repository.observeFxHistory(),
                    repository.observeStatsEntries(),
                    repository.observeWealthEntries(),
                    repository.observeAllDebts(),
                    repository.observeDebtRepaymentRows(),
                ),
            ) { values ->
                V2WealthInputs(
                    values[0] as List<AccountEntity>,
                    values[1] as List<AccountBalanceRow>,
                    values[2] as List<CurrencyEntity>,
                    values[3] as List<AssetEntity>,
                    values[4] as List<AssetTransactionEntity>,
                    values[5] as List<PriceSnapshotEntity>,
                    values[6] as List<FxRateEntity>,
                    values[7] as List<StatsEntryRow>,
                    values[8] as List<WealthEntryRow>,
                    values[9] as List<DebtEntity>,
                    values[10] as List<DebtRepaymentRow>,
                )
            }
    }
}
