// Copyright (c) 2026 Mizan contributors
@file:Suppress("ktlint:standard:max-line-length")

package app.mizan.data.repository

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.paging.PagingSource
import androidx.room.withTransaction
import app.mizan.data.backup.BackupArchive
import app.mizan.data.backup.BackupPassphraseVault
import app.mizan.data.backup.BackupResult
import app.mizan.data.backup.PreferenceBackup
import app.mizan.data.db.AccountBalanceRow
import app.mizan.data.db.AccountBucketEntity
import app.mizan.data.db.AccountDao
import app.mizan.data.db.AccountEntity
import app.mizan.data.db.AppDatabase
import app.mizan.data.db.AssetDao
import app.mizan.data.db.AssetEntity
import app.mizan.data.db.AssetTransactionEntity
import app.mizan.data.db.BudgetAlertEntity
import app.mizan.data.db.BudgetEntity
import app.mizan.data.db.CategoryEntity
import app.mizan.data.db.CurrencyDao
import app.mizan.data.db.CurrencyEntity
import app.mizan.data.db.DailyRecordNet
import app.mizan.data.db.DebtEntity
import app.mizan.data.db.EntryEntity
import app.mizan.data.db.FxRateDao
import app.mizan.data.db.FxRateEntity
import app.mizan.data.db.GoalContributionEntity
import app.mizan.data.db.GoalEntity
import app.mizan.data.db.GoalLinkEntity
import app.mizan.data.db.InboxDao
import app.mizan.data.db.InboxDraftEntity
import app.mizan.data.db.IncomeSetupDao
import app.mizan.data.db.IncomeSourceEntity
import app.mizan.data.db.LabelEntity
import app.mizan.data.db.LedgerDao
import app.mizan.data.db.PagedRecordRow
import app.mizan.data.db.PayeeEntity
import app.mizan.data.db.PlannedOccurrenceEntity
import app.mizan.data.db.PlannedPaymentEntity
import app.mizan.data.db.PlanningDao
import app.mizan.data.db.PriceSnapshotEntity
import app.mizan.data.db.RecordRow
import app.mizan.data.db.RecordTemplateEntity
import app.mizan.data.db.ReferenceDataDao
import app.mizan.data.db.SplitLineEntity
import app.mizan.data.db.SplitTemplateEntity
import app.mizan.data.db.StatsRecordRow
import app.mizan.data.db.TxnEntity
import app.mizan.data.db.UnlinkedInvestmentRecord
import app.mizan.data.io.CsvExport
import app.mizan.data.io.ExportFiles
import app.mizan.data.io.PdfExport
import app.mizan.data.io.XlsxExport
import app.mizan.data.prices.priceKey
import app.mizan.domain.assets.Asset
import app.mizan.domain.assets.AssetLotRules
import app.mizan.domain.assets.AssetTransaction
import app.mizan.domain.assets.AssetTransactionKind
import app.mizan.domain.assets.AssetType
import app.mizan.domain.assets.GoldRatios
import app.mizan.domain.entry.SmsDraft
import app.mizan.domain.entry.SmsDraftKind
import app.mizan.domain.entry.SmsDuplicateWindow
import app.mizan.domain.io.WalletCsvImporter
import app.mizan.domain.ledger.AccountType
import app.mizan.domain.ledger.AdjustmentRequest
import app.mizan.domain.ledger.AssetCashRequest
import app.mizan.domain.ledger.DebtRequest
import app.mizan.domain.ledger.ExpenseRequest
import app.mizan.domain.ledger.IncomeRequest
import app.mizan.domain.ledger.LedgerPosting
import app.mizan.domain.ledger.LedgerService
import app.mizan.domain.ledger.PaymentType
import app.mizan.domain.ledger.TransferRequest
import app.mizan.domain.ledger.TxnKind
import app.mizan.domain.ledger.TxnStatus
import app.mizan.domain.ledger.reconciledByDefault
import app.mizan.domain.money.MoneyMath
import app.mizan.domain.money.bankAdjustedRate
import app.mizan.domain.plan.DebtBalance
import app.mizan.domain.ports.GoldPriceProvider
import app.mizan.domain.ports.RecordQuery
import app.mizan.domain.stats.CurrencyRate
import app.mizan.domain.stats.PaymentSourceBalancesCalculator
import app.mizan.domain.stats.TrackerAmounts
import app.mizan.domain.stats.TrackerRules
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs

data class MarketRate(
    val egpPerUnit: BigDecimal,
    val fetchedAt: Long,
)

/** What a debt delete did, so that Undo can put it back. */
data class DeletedDebtUndo(
    val debtId: String,
    /** The records that went to Trash with the debt, or that were unlinked from it. */
    val transactionIds: List<String>,
    val keptRecords: Boolean,
)

private const val DEBT_DELETED = "DELETED"
private val Context.dataStore by preferencesDataStore("mizan_preferences")
private val cairo = ZoneId.of("Africa/Cairo")

@Singleton
class MizanRepository
    @Inject
    constructor(
        private val currencies: CurrencyDao,
        private val database: AppDatabase,
        private val fxRates: FxRateDao,
        private val accounts: AccountDao,
        private val reference: ReferenceDataDao,
        private val incomeSetup: IncomeSetupDao,
        private val inbox: InboxDao,
        private val planning: PlanningDao,
        private val ledger: LedgerDao,
        private val assetDao: AssetDao,
        private val goldPriceProvider: GoldPriceProvider,
        @ApplicationContext private val context: Context,
        private val client: OkHttpClient,
        private val clock: Clock,
    ) {
        val walletImport = WalletImportWriter(database, clock, ::effectiveRate)

        val mizanImport = MizanImportWriter(database, clock, ::effectiveRate)

        val templateSettings = TemplateSettingsWriter(database)

        val referenceSettings = ReferenceSettingsWriter(database)

        val settings =
            app.mizan.data.settings
                .SettingsStore(context.dataStore)

        private val restoring = kotlinx.coroutines.flow.MutableStateFlow(false)
        val restoreInProgress: kotlinx.coroutines.flow.StateFlow<Boolean> = restoring

        fun observeAccounts(): Flow<List<AccountEntity>> = accounts.observeActive()

        private val tracker by lazy { TrackerEffects(database) }

        fun observePaymentSourceBalances(): Flow<TrackerAmounts> =
            database.paymentSourceBalanceDao().observe().map { it.toTrackerAmounts() }

        /** Cash, Bank and Card owed with Unallocated, ready to show; emitted only once everything it needs has loaded. */
        fun observeTrackerSnapshot(): Flow<TrackerSnapshot> =
            combine(
                combine(
                    observePaymentSourceBalances(),
                    observeAllAccountBalances(),
                    accounts.observeActive(),
                    observeLatestFxRates(),
                    currencies.observeAll(),
                ) { tracker, balances, accountList, fxRates, currencyList ->
                    TrackerInputs(tracker, balances, accountList, fxRates, currencyList)
                },
                ledger.observeCashBankIncomeTotals(),
            ) { inputs, incomeTotals ->
                val (tracker, balances, accountList, fxRates, currencyList) = inputs
                val included = accountList.filter { it.includeInSourceReconciliation && !it.archived }.mapTo(hashSetOf()) { it.id }
                val cards = accountList.filter { it.type == AccountType.CREDIT_CARD.name }.mapTo(hashSetOf()) { it.id }
                val decimals = currencyList.associate { it.code to it.decimals }
                val rates =
                    fxRates.associate { it.currency to CurrencyRate(BigDecimal(it.egpPerUnit), decimals[it.currency] ?: 2) } +
                        ("EGP" to CurrencyRate(BigDecimal.ONE, decimals["EGP"] ?: 2))
                val includedRows = balances.filter { it.accountId in included }
                val ledgerBalances =
                    ledgerWithKnownIncome(
                        includedRows
                            .filter { it.accountId !in cards }
                            .groupBy { it.currency }
                            .mapValues { (_, rows) -> rows.sumOf { it.balanceMinor } },
                        incomeTotals,
                        included,
                    )
                val cardRows = includedRows.filter { it.accountId in cards }
                val cardsStored = cardsStoredEgpMinor(cardRows)
                val cardNoRate =
                    cardRows.filter { it.openingMinor != 0L && it.openingEgpPerUnit == null }.mapTo(
                        sortedSetOf(),
                    ) { it.currency }
                TrackerSnapshot(
                    tracker,
                    PaymentSourceBalancesCalculator.reconcile(ledgerBalances, tracker, rates, cardsStored).let {
                        it.copy(noRateCurrencies = it.noRateCurrencies + cardNoRate)
                    },
                    decimals,
                    fxRates.associate { it.currency to it.fetchedAt },
                )
            }.flowOn(Dispatchers.Default)

        /**
         * One time: income saved while the tracker counted only the lines landing in included accounts gets the rest of its
         * full amount. Runs once per install (and per restore of an older backup that never ran it).
         */
        suspend fun completePartialIncomeEffects() {
            if (context.dataStore.data.first()[INCOME_FULL_EFFECT_DONE] == true) return
            applyIncomeCompletion()
            context.dataStore.edit { it[INCOME_FULL_EFFECT_DONE] = true }
        }

        /** Completes every live income record that stored only a share of its effect; returns how many it changed. */
        suspend fun applyIncomeCompletion(): Int =
            database.withTransaction {
                database.paymentSourceBalanceDao().liveIncomeWithEffects().count { tracker.completeIncome(it) }
            }

        suspend fun setPaymentSourceBalances(amounts: TrackerAmounts) {
            require(amounts.creditOwedMinor >= 0) { "Credit card amount owed cannot be negative." }
            database.withTransaction {
                database.paymentSourceBalanceDao().clear()
                database.paymentSourceBalanceDao().save(amounts.toBalanceRows())
            }
        }

        suspend fun moveTrackedCashBank(
            currency: String,
            amountMinor: Long,
            fromBank: Boolean,
        ) = database.withTransaction { tracker.moveBetweenCashAndBank(currency, amountMinor, fromBank) }

        fun observeCurrencies(): Flow<List<CurrencyEntity>> = currencies.observeAll()

        fun observeCategories(kind: String): Flow<List<CategoryEntity>> = reference.observeCategories(kind)

        fun observeAllCategories(): Flow<List<CategoryEntity>> = reference.observeSetupCategories()

        fun observeLabels() =
            combine(reference.observeLabels(), settings.snapshots) { rows, preferences ->
                val order =
                    preferences[app.mizan.data.settings.SettingText.LABEL_ORDER]
                        .split(
                            '|',
                        ).withIndex()
                        .associate { it.value to it.index }
                rows.sortedWith(compareBy<app.mizan.data.db.LabelEntity> { order[it.id] ?: Int.MAX_VALUE }.thenBy { it.name })
            }

        fun observeAllLabels() = reference.observeAllLabels()

        fun observePayees() = reference.observePayees()

        fun observeInboxDrafts() = inbox.observePending()

        fun observeInboxDraft(id: String) = inbox.observe(id)

        fun observeSmsInboxEnabled(): Flow<Boolean> = context.dataStore.data.map { it[SMS_INBOX_ENABLED] ?: false }

        fun observeNotificationInboxEnabled(): Flow<Boolean> = context.dataStore.data.map { it[NOTIFICATION_INBOX_ENABLED] ?: false }

        suspend fun setSmsInboxEnabled(enabled: Boolean) = context.dataStore.edit { it[SMS_INBOX_ENABLED] = enabled }

        suspend fun setNotificationInboxEnabled(enabled: Boolean) = context.dataStore.edit { it[NOTIFICATION_INBOX_ENABLED] = enabled }

        suspend fun saveInboxDraft(value: InboxDraftEntity): Boolean = inbox.insert(value) != -1L

        suspend fun rejectInboxDraft(id: String) = inbox.setStatus(id, "REJECTED")

        /** Drops the message text of drafts handled before it was dropped on handling. */
        suspend fun blankHandledInboxText() {
            inbox.blankHandledMessages()
        }

        /** The same amount and payee already recorded on the draft's Cairo day (or within two minutes, when the SMS has a time). */
        suspend fun isPossibleInboxDuplicate(draft: InboxDraftEntity): Boolean {
            val amount = draft.amountMinor ?: return false
            val (from, to) = SmsDuplicateWindow.range(Instant.ofEpochMilli(draft.occurredAt))
            return ledger.hasPossibleInboxDuplicate(amount, draft.currency, draft.merchant?.trim()?.takeIf { it.isNotEmpty() }, from, to)
        }

        suspend fun postInboxDraft(
            id: String,
            posting: LedgerPosting,
            labelIds: Set<String> = emptySet(),
            receiptUris: List<String> = emptyList(),
        ) {
            database.withTransaction {
                check(inbox.findById(id)?.status == "PENDING") { "Inbox draft was already handled" }
                post(posting, labelIds, receiptUris)
                inbox.setStatus(id, "CONFIRMED")
            }
        }

        suspend fun postInboxAdjustment(
            id: String,
            accountId: String,
            currency: String,
            deltaMinor: Long,
        ) {
            database.withTransaction {
                requireConfirmable(inbox.findById(id))
                postBalanceAdjustment(accountId, currency, deltaMinor)
                inbox.setStatus(id, "CONFIRMED")
            }
        }

        suspend fun captureInboxDraft(
            source: String,
            draft: SmsDraft,
        ): Boolean {
            val entity = draft.toInboxDraft(source, clock.millis())
            val id = entity.id
            return database.withTransaction {
                val amountMinor = entity.amountMinor
                // A reversal whose amount was not read stays in the Inbox instead of cancelling anything.
                if (draft.kind != SmsDraftKind.REVERSAL || amountMinor == null) return@withTransaction saveInboxDraft(entity)
                val original =
                    draft.reference?.let { inbox.findByReference(it, id) }
                        ?: inbox.findReversalFallback(
                            amountMinor,
                            draft.currency,
                            draft.merchant,
                            draft.cardLastFour,
                            draft.occurredAt.minusSeconds(3 * 86_400).toEpochMilli(),
                            draft.occurredAt.plusSeconds(3 * 86_400).toEpochMilli(),
                            id,
                        )
                val inserted = saveInboxDraft(entity.copy(linkedDraftId = original?.id))
                if (inserted && original?.status == "PENDING") {
                    inbox.setStatus(original.id, "DISMISSED")
                    inbox.setStatus(id, "DISMISSED")
                }
                inserted
            }
        }

        fun observeIncomeSources() = incomeSetup.observeSources()

        fun observeSplitTemplates() = incomeSetup.observeTemplates()

        fun observeAllSplitLines() = incomeSetup.observeAllSplitLines()

        fun observeSplitLines(templateId: String) = incomeSetup.observeLines(templateId)

        fun observeAllRecordTemplates() = incomeSetup.observeAllRecordTemplates()

        fun observeRecordTemplates(kind: String) = incomeSetup.observeRecordTemplates(kind)

        fun observeBudgets() = planning.observeBudgets()

        fun observeGoals() = planning.observeGoals()

        fun observeGoalLinks(goalId: String) = planning.observeGoalLinks(goalId)

        fun observeAllGoalLinks() = planning.observeAllGoalLinks()

        fun observeGoalContributions(goalId: String) = planning.observeGoalContributions(goalId)

        fun observeAllGoalContributions() = planning.observeAllGoalContributions()

        fun observePlannedPayments() = planning.observePlanned()

        fun observePlannedOccurrences() = planning.observeOccurrences()

        suspend fun activePlannedPayments() = planning.activePlanned()

        suspend fun activePlannedPayment(id: String) = planning.activePlanned(id)

        suspend fun activeBudgets() = planning.activeBudgets()

        suspend fun saveGoal(value: GoalEntity) = planning.upsertGoal(value)

        suspend fun saveGoalLink(value: GoalLinkEntity) = planning.upsertGoalLink(value)

        suspend fun replaceGoalLinks(
            goalId: String,
            links: List<GoalLinkEntity>,
        ) = database.withTransaction {
            planning.deleteGoalLinks(goalId)
            for (link in links) planning.upsertGoalLink(link)
        }

        suspend fun saveGoalContribution(value: GoalContributionEntity) = planning.upsertGoalContribution(value)

        suspend fun goal(id: String): GoalEntity? = planning.goal(id)

        suspend fun debt(id: String): DebtEntity? = planning.debt(id)

        suspend fun allDebts(): List<DebtEntity> = planning.allDebts()

        suspend fun setGoalStatus(
            id: String,
            status: String,
        ) = planning.setGoalStatus(id, status)

        suspend fun plannedOccurrence(
            plannedId: String,
            dueDate: String,
        ) = planning.occurrence(plannedId, dueDate)

        suspend fun recordBudgetAlert(
            budgetId: String,
            periodStart: String,
            thresholdPct: Int,
        ): Boolean = planning.insertBudgetAlert(BudgetAlertEntity(budgetId, periodStart, thresholdPct, clock.millis())) != -1L

        suspend fun budgetSpent(
            start: String,
            end: String,
            scope: String,
            scopeIds: String,
        ): Long = planning.spentForBudget(start, end, scope, scopeIds)

        suspend fun activeAccounts() = accounts.active()

        suspend fun activeDebts() = planning.activeDebts()

        suspend fun activeTransactionCount(date: LocalDate): Int = ledger.countActiveOn(date.toString())

        /** Makes an encrypted backup; the result lists any receipt that could not be read and so is not in it. */
        suspend fun createBackup(passphrase: CharArray) =
            withContext(
                Dispatchers.IO,
            ) { BackupArchive(context, database).create(passphrase, PreferenceBackup.encode(context.dataStore.data.first())) }

        suspend fun setBackupPassphrase(passphrase: CharArray) =
            withContext(Dispatchers.IO) {
                context.dataStore.edit { it[BACKUP_PASSPHRASE] = BackupPassphraseVault.encrypt(passphrase) }
            }

        suspend fun createScheduledBackup(): BackupResult? =
            withContext(Dispatchers.IO) {
                val stored = context.dataStore.data.first()[BACKUP_PASSPHRASE] ?: return@withContext null
                val passphrase = BackupPassphraseVault.decrypt(stored) ?: return@withContext null
                try {
                    BackupArchive(context, database).create(passphrase, PreferenceBackup.encode(context.dataStore.data.first()))
                } finally {
                    passphrase.fill('\u0000')
                }
            }

        suspend fun previewBackup(
            file: java.io.File,
            passphrase: CharArray,
        ) = withContext(Dispatchers.IO) { BackupArchive(context, database).preview(file, passphrase) }

        suspend fun restoreBackup(
            file: java.io.File,
            passphrase: CharArray,
        ) = withContext(Dispatchers.IO) {
            restoring.value = true
            val previousPreferences = context.dataStore.data.first()
            try {
                // The file is decrypted once. Preferences are written last, inside the restore, so a failure there
                // puts the database and receipts back too.
                BackupArchive(context, database).restore(file, passphrase) { decoded ->
                    runBlocking {
                        if (decoded != null) context.dataStore.updateData { decoded }
                        setBackupPassphrase(passphrase)
                    }
                }
            } catch (failure: Exception) {
                runCatching { context.dataStore.updateData { previousPreferences } }
                restoring.value = false
                throw failure
            }
        }

        suspend fun localBackups() = withContext(Dispatchers.IO) { BackupArchive(context, database).localBackups() }

        /** Writes an Excel-friendly UTF-8 CSV without ever loading Room on the main thread. */
        suspend fun exportCsv(): java.io.File =
            withContext(Dispatchers.IO) {
                val destination = exportDirectory()
                java.io.File(destination, "mizan-records-${clock.millis()}.csv").also { file ->
                    file.writeBytes(CsvExport.records(ledger.exportRows()))
                }
            }

        suspend fun exportXlsx(): java.io.File =
            withContext(Dispatchers.IO) {
                val destination = exportDirectory()
                java.io.File(destination, "mizan-records-${clock.millis()}.xlsx").also { file ->
                    file.writeBytes(XlsxExport.records(ledger.exportRows(), currencyDecimals()))
                }
            }

        suspend fun exportPdf(): java.io.File =
            withContext(Dispatchers.IO) {
                val destination = exportDirectory()
                java.io.File(destination, "mizan-records-${clock.millis()}.pdf").also { file ->
                    PdfExport.records(file, ledger.exportRows(), currencyDecimals())
                }
            }

        /** Deletes export files older than an hour; they are unencrypted copies of the ledger. */
        suspend fun purgeExports() {
            withContext(Dispatchers.IO) { ExportFiles.purge(java.io.File(context.filesDir, "exports"), clock.millis()) }
        }

        private suspend fun exportDirectory(): java.io.File {
            purgeExports()
            return java.io.File(context.filesDir, "exports").also { it.mkdirs() }
        }

        private suspend fun currencyDecimals(): Map<String, Int> = currencies.observeAll().first().associate { it.code to it.decimals }

        suspend fun previewWalletCsv(file: java.io.File) = withContext(Dispatchers.IO) { WalletCsvImporter.preview(file.readText()) }

        suspend fun markPlannedOccurrence(
            plannedId: String,
            dueDate: String,
            status: String,
        ) = planning.upsertOccurrence(PlannedOccurrenceEntity(plannedId, dueDate, status))

        /** Posts the actual ledger transaction before marking a planned occurrence paid. */
        suspend fun markPlannedPaid(
            plannedId: String,
            dueDate: String,
        ) {
            val payment = requireNotNull(planning.activePlanned(plannedId)) { "Planned payment is unavailable" }
            if (planning.occurrence(plannedId, dueDate)?.status == "PAID") return
            val date = LocalDate.parse(dueDate)
            val sourceDecimals = requireNotNull(currencies.find(payment.currency)) { "Unknown currency" }.decimals
            val sourceRate = requireNotNull(effectiveRate(payment.currency, date)) { "No booking rate for ${payment.currency}" }
            val bookedAt = Instant.ofEpochMilli(clock.millis())
            val kind = payment.kind
            val posting =
                when (kind) {
                    "EXPENSE" -> {
                        LedgerService().postExpense(
                            ExpenseRequest(
                                payment.accountId,
                                payment.currency,
                                payment.amountMinor,
                                sourceDecimals,
                                sourceRate,
                                payment.categoryId ?: UNCATEGORIZED_ID,
                                bookedAt,
                                date,
                                payment.payeeId,
                                "Planned: ${payment.name}",
                                TxnStatus.CLEARED,
                                paymentType(payment.paymentType),
                            ),
                        )
                    }

                    "INCOME" -> {
                        LedgerService().postIncome(
                            IncomeRequest(
                                payment.accountId,
                                payment.currency,
                                payment.amountMinor,
                                sourceDecimals,
                                sourceRate,
                                bookedAt,
                                date,
                                payment.categoryId,
                                payment.payeeId,
                                "Planned: ${payment.name}",
                                TxnStatus.CLEARED,
                                paymentType(payment.paymentType),
                            ),
                        )
                    }

                    "TRANSFER" -> {
                        val target = requireNotNull(payment.toAccountId) { "Planned transfer needs a destination account" }
                        val targetAccount = requireNotNull(accounts.find(target)) { "Transfer account is unavailable" }
                        require(targetAccount.defaultCurrency == payment.currency) { "A planned transfer must be in one currency" }
                        LedgerService().postTransfer(
                            TransferRequest(
                                payment.accountId,
                                payment.currency,
                                payment.amountMinor,
                                sourceDecimals,
                                sourceRate,
                                target,
                                payment.currency,
                                payment.amountMinor,
                                sourceDecimals,
                                sourceRate,
                                bookedAt,
                                date,
                                "Planned: ${payment.name}",
                                TxnStatus.CLEARED,
                                paymentType(payment.paymentType),
                            ),
                        )
                    }

                    else -> {
                        error("Unsupported planned payment kind")
                    }
                }
            post(posting, plannedOccurrence = plannedId to dueDate)
        }

        fun observeDebts() = planning.observeDebts()

        fun observeAllDebts() = planning.observeAllDebts()

        fun observeDebtRepaymentTotals() = planning.observeDebtRepaymentTotals()

        fun observeDebtRepaymentRows() = planning.observeDebtRepaymentRows()

        suspend fun debtRepayments(debtId: String): Long = planning.repayments(debtId)

        fun observeHideAmounts(): Flow<Boolean> = context.dataStore.data.map { it[HIDE_AMOUNTS] ?: false }

        suspend fun hideAmountsEnabled(): Boolean = context.dataStore.data.first()[HIDE_AMOUNTS] ?: false

        fun observeStartupSettings(): Flow<app.mizan.security.StartupSettings> =
            context.dataStore.data.map { prefs ->
                app.mizan.security.StartupSettings(
                    prefs[ONBOARDING_COMPLETED] ?: accounts.active().isNotEmpty(),
                    prefs[APP_LOCK_ENABLED] ?: false,
                    prefs[LOCK_TIMEOUT_SECONDS] ?: 30,
                    prefs[SECURE_SCREENS] ?: false,
                )
            }

        suspend fun setOnboardingCompleted() = context.dataStore.edit { it[ONBOARDING_COMPLETED] = true }

        suspend fun beginOnboarding() = context.dataStore.edit { it[ONBOARDING_COMPLETED] = false }

        fun observeSetupCategories() = reference.observeSetupCategories()

        suspend fun finishOnboarding(
            setup: app.mizan.domain.accounts.OnboardingSetup,
            lockEnabled: Boolean = false,
            backupPassphrase: CharArray? = null,
        ) {
            require(
                !lockEnabled ||
                    app.mizan.security.DeviceSecurity
                        .available(context),
            ) { "Set up your device screen lock first" }
            val encrypted =
                backupPassphrase?.let { value ->
                    require(value.size >= 8) { "Use at least 8 characters" }
                    withContext(Dispatchers.IO) { BackupPassphraseVault.encrypt(value) }
                }
            OnboardingWriter(database).save(setup, LocalDate.now(clock.withZone(cairo)))
            context.dataStore.edit {
                it[ONBOARDING_COMPLETED] = true
                it[APP_LOCK_ENABLED] = lockEnabled
                if (encrypted != null) it[BACKUP_PASSPHRASE] = encrypted
            }
        }

        fun observeAppLockEnabled(): Flow<Boolean> = context.dataStore.data.map { it[APP_LOCK_ENABLED] ?: false }

        suspend fun setAppLockEnabled(enabled: Boolean) {
            require(
                !enabled ||
                    app.mizan.security.DeviceSecurity
                        .available(context),
            ) { "Set up your device screen lock first" }
            context.dataStore.edit { it[APP_LOCK_ENABLED] = enabled }
        }

        fun observeV2PeriodKind(): Flow<String> = context.dataStore.data.map { it[V2_PERIOD_KIND] ?: "MONTH" }

        fun observeV2PeriodStart(): Flow<String?> = context.dataStore.data.map { it[V2_PERIOD_START] }

        fun observeV2PeriodEnd(): Flow<String?> = context.dataStore.data.map { it[V2_PERIOD_END] }

        fun observeV2AccountFilter(): Flow<String?> = context.dataStore.data.map { it[V2_ACCOUNT_FILTER] }

        fun observeV2BaseCurrency(): Flow<String> = context.dataStore.data.map { "EGP" }

        fun observeLastUsedAccountId(): Flow<String?> = context.dataStore.data.map { it[LAST_USED_ACCOUNT_ID] }

        fun observeLearnedPayeeCategories(): Flow<Map<String, String>> =
            context.dataStore.data.map { preferences ->
                preferences
                    .asMap()
                    .entries
                    .mapNotNull { (key, value) ->
                        key.name
                            .removePrefix(LEARNED_PAYEE_PREFIX)
                            .takeIf { key.name.startsWith(LEARNED_PAYEE_PREFIX) }
                            ?.let { payee -> (value as? String)?.let { payee to it } }
                    }.toMap()
            }

        suspend fun learnPayeeCategory(
            payee: String,
            categoryId: String,
        ) {
            val normalized = payee.trim().lowercase()
            if (normalized.isNotBlank()) {
                context.dataStore.edit {
                    it[
                        stringPreferencesKey(
                            "$LEARNED_PAYEE_PREFIX$normalized",
                        ),
                    ] = categoryId
                }
            }
        }

        fun observeSecureScreens(): Flow<Boolean> = context.dataStore.data.map { it[SECURE_SCREENS] ?: false }

        fun observeLockTimeoutSeconds(): Flow<Int> = context.dataStore.data.map { it[LOCK_TIMEOUT_SECONDS] ?: 30 }

        fun observePlannedRemindersEnabled(): Flow<Boolean> = context.dataStore.data.map { it[PLANNED_REMINDERS_ENABLED] ?: true }

        fun observeBudgetAlertsEnabled(): Flow<Boolean> = context.dataStore.data.map { it[BUDGET_ALERTS_ENABLED] ?: true }

        fun observeDailyExpenseReminderEnabled(): Flow<Boolean> = context.dataStore.data.map { it[DAILY_EXPENSE_REMINDER_ENABLED] ?: false }

        fun observeDebtRemindersEnabled(): Flow<Boolean> = context.dataStore.data.map { it[DEBT_REMINDERS_ENABLED] ?: true }

        fun observeCreditCardRemindersEnabled(): Flow<Boolean> = context.dataStore.data.map { it[CREDIT_CARD_REMINDERS_ENABLED] ?: true }

        fun observeDailyExpenseReminderTime(): Flow<String> = context.dataStore.data.map { it[DAILY_EXPENSE_REMINDER_TIME] ?: "20:00" }

        fun observeQuietHoursStart(): Flow<String> = context.dataStore.data.map { it[QUIET_HOURS_START] ?: "22:00" }

        fun observeQuietHoursEnd(): Flow<String> = context.dataStore.data.map { it[QUIET_HOURS_END] ?: "07:00" }

        suspend fun setHideAmounts(enabled: Boolean) = context.dataStore.edit { it[HIDE_AMOUNTS] = enabled }

        suspend fun setV2Period(
            kind: String,
            start: String?,
            end: String?,
        ) = context.dataStore.edit { preferences ->
            preferences[V2_PERIOD_KIND] = kind
            if (start == null) preferences.remove(V2_PERIOD_START) else preferences[V2_PERIOD_START] = start
            if (end == null) preferences.remove(V2_PERIOD_END) else preferences[V2_PERIOD_END] = end
        }

        suspend fun setV2AccountFilter(accountId: String?) =
            context.dataStore.edit { preferences ->
                if (accountId == null) preferences.remove(V2_ACCOUNT_FILTER) else preferences[V2_ACCOUNT_FILTER] = accountId
            }

        suspend fun setV2BaseCurrency(currency: String) {
            require(currency.uppercase() == "EGP") { "Base currency is locked to EGP" }
            context.dataStore.edit { it[V2_BASE_CURRENCY] = currency.uppercase() }
        }

        suspend fun setLastUsedAccountId(accountId: String?) =
            context.dataStore.edit { preferences ->
                if (accountId == null) preferences.remove(LAST_USED_ACCOUNT_ID) else preferences[LAST_USED_ACCOUNT_ID] = accountId
            }

        suspend fun setSecureScreens(enabled: Boolean) = context.dataStore.edit { it[SECURE_SCREENS] = enabled }

        suspend fun setLockTimeoutSeconds(seconds: Int) {
            require(seconds in setOf(0, 30, 60, 300)) { "Unsupported lock timeout" }
            context.dataStore.edit { it[LOCK_TIMEOUT_SECONDS] = seconds }
        }

        suspend fun setPlannedRemindersEnabled(enabled: Boolean) = context.dataStore.edit { it[PLANNED_REMINDERS_ENABLED] = enabled }

        suspend fun setBudgetAlertsEnabled(enabled: Boolean) = context.dataStore.edit { it[BUDGET_ALERTS_ENABLED] = enabled }

        suspend fun setDailyExpenseReminderEnabled(enabled: Boolean) =
            context.dataStore.edit { it[DAILY_EXPENSE_REMINDER_ENABLED] = enabled }

        suspend fun setDebtRemindersEnabled(enabled: Boolean) = context.dataStore.edit { it[DEBT_REMINDERS_ENABLED] = enabled }

        suspend fun setCreditCardRemindersEnabled(enabled: Boolean) = context.dataStore.edit { it[CREDIT_CARD_REMINDERS_ENABLED] = enabled }

        suspend fun setDailyExpenseReminderTime(value: String) = context.dataStore.edit { it[DAILY_EXPENSE_REMINDER_TIME] = value }

        suspend fun setQuietHours(
            start: String,
            end: String,
        ) = context.dataStore.edit {
            it[QUIET_HOURS_START] = start
            it[QUIET_HOURS_END] = end
        }

        suspend fun plannedRemindersEnabled(): Boolean = context.dataStore.data.first()[PLANNED_REMINDERS_ENABLED] ?: true

        suspend fun budgetAlertsEnabled(): Boolean = context.dataStore.data.first()[BUDGET_ALERTS_ENABLED] ?: true

        suspend fun dailyExpenseReminderEnabled(): Boolean = context.dataStore.data.first()[DAILY_EXPENSE_REMINDER_ENABLED] ?: false

        suspend fun debtRemindersEnabled(): Boolean = context.dataStore.data.first()[DEBT_REMINDERS_ENABLED] ?: true

        suspend fun creditCardRemindersEnabled(): Boolean = context.dataStore.data.first()[CREDIT_CARD_REMINDERS_ENABLED] ?: true

        suspend fun dailyExpenseReminderTime(): LocalTime =
            context.dataStore.data
                .first()[DAILY_EXPENSE_REMINDER_TIME]
                .toLocalTimeOrDefault(LocalTime.of(20, 0))

        suspend fun notificationsMutedNow(now: LocalTime = LocalTime.now(cairo)): Boolean {
            val preferences = context.dataStore.data.first()
            if (preferences[booleanPreferencesKey("quiet_hours_enabled")] == false) return false
            val start = preferences[QUIET_HOURS_START].toLocalTimeOrDefault(LocalTime.of(22, 0))
            val end = preferences[QUIET_HOURS_END].toLocalTimeOrDefault(LocalTime.of(7, 0))
            return app.mizan.data.settings.QuietHours
                .muted(true, start, end, now)
        }

        /** Claims an alert identity atomically so notification retries cannot duplicate it. */
        suspend fun claimNotification(identity: String): Boolean {
            var claimed = false
            context.dataStore.edit { preferences ->
                val key = stringPreferencesKey("notification_sent_$identity")
                if (preferences[key] == null) {
                    preferences[key] = "1"
                    claimed = true
                }
            }
            return claimed
        }

        fun observeBuckets(accountId: String) = accounts.observeBuckets(accountId)

        fun observeBucketDeltas(accountId: String) = ledger.observeBucketDeltas(accountId)

        fun observeDailyDeltas(
            accountId: String,
            from: String,
        ) = ledger.observeDailyBaseDeltas(accountId, from)

        fun observeLatestFx(currency: String) = fxRates.observeLatest(currency)

        fun observeMarketRate(currency: String): Flow<MarketRate?> =
            if (currency == "EGP") {
                kotlinx.coroutines.flow.flowOf(MarketRate(BigDecimal.ONE, clock.millis()))
            } else {
                combine(fxRates.observeLatest(currency), settings.snapshots) { snapshot, preferences ->
                    val pin = preferences.pins[currency]?.let(::BigDecimal)
                    if (snapshot == null && pin == null) {
                        null
                    } else {
                        MarketRate(
                            bankAdjustedRate(
                                snapshot?.egpPerUnit?.let(::BigDecimal) ?: pin!!,
                                preferences.spreads[currency]?.let(::BigDecimal) ?: BigDecimal.ZERO,
                                pin,
                            ),
                            if (pin != null) preferences.pinUpdatedAt[currency] ?: snapshot?.fetchedAt ?: 0L else snapshot!!.fetchedAt,
                        )
                    }
                }
            }

        fun observeLatestFxRates(): Flow<List<FxRateEntity>> =
            combine(fxRates.observeLatestPerCurrency(), settings.snapshots, ::adjustedRates)

        fun observeFxHistory(): Flow<List<FxRateEntity>> =
            combine(fxRates.observeHistory(), settings.snapshots) { rows, preferences ->
                val latest = rows.groupBy { it.currency }.values.map { values -> values.maxBy { it.date } }
                val merged = rows.associateBy { it.date to it.currency }.toMutableMap()
                adjustedRates(latest, preferences).forEach { merged[it.date to it.currency] = it }
                merged.values.sortedWith(compareBy(FxRateEntity::date, FxRateEntity::currency))
            }.flowOn(Dispatchers.Default)

        private fun adjustedRates(
            rows: List<FxRateEntity>,
            preferences: app.mizan.data.settings.SettingsSnapshot,
        ): List<FxRateEntity> {
            val originals = rows.associateBy { it.currency }
            return (originals.keys + preferences.pins.keys).map { currency ->
                val original = originals[currency]
                val pin = preferences.pins[currency]?.let(::BigDecimal)
                val rate =
                    if (currency == "EGP") {
                        BigDecimal.ONE
                    } else {
                        bankAdjustedRate(
                            original?.egpPerUnit?.let(::BigDecimal) ?: pin!!,
                            preferences.spreads[currency]?.let(::BigDecimal) ?: BigDecimal.ZERO,
                            pin,
                        )
                    }
                FxRateEntity(
                    if (pin != null) LocalDate.now(clock.withZone(cairo)).toString() else original!!.date,
                    currency,
                    rate.toPlainString(),
                    if (pin != null) "Manual pin" else original!!.source,
                    if (pin != null) preferences.pinUpdatedAt[currency] ?: original?.fetchedAt ?: 0L else original!!.fetchedAt,
                )
            }
        }

        fun observeStatsRows(): Flow<List<StatsRecordRow>> = ledger.observeStatsRows()

        fun observeRecentRecords(limit: Int): Flow<List<RecordRow>> = ledger.observeRecent(limit)

        fun observeRecentRecordsForAccount(
            accountId: String,
            limit: Int,
        ): Flow<List<RecordRow>> = ledger.observeRecentForAccount(accountId, limit)

        fun observeRecordRows(transactionId: String): Flow<List<RecordRow>> = ledger.observeRowsForTransaction(transactionId)

        fun observeUncategorizedExpenseCount(): Flow<Int> = ledger.observeUncategorizedExpenseCount()

        fun observeDailyRecordNet(query: RecordQuery): Flow<List<DailyRecordNet>> =
            ledger.observeDailyRecordNet(
                query.accountId,
                query.accountIds,
                query.categoryId,
                query.labelId,
                query.kindGroup ?: query.kind?.name,
                query.status,
                query.currency,
                query.dateStart?.toString(),
                query.dateEnd?.toString(),
                query.amountMin,
                query.amountMax,
                query.search?.trim()?.takeIf { it.isNotEmpty() },
            )

        /** What was spent on [date] in EGP minor units (expense records only), for the widget. */
        suspend fun spentOn(date: LocalDate): Long = ledger.spentOn(date.toString()).coerceAtLeast(0L)

        suspend fun isPossibleDuplicate(
            accountId: String,
            amountMinor: Long,
            payeeId: String?,
            bookedAt: Instant,
            currency: String? = null,
        ): Boolean = ledger.hasPossibleDuplicate(accountId, amountMinor, payeeId, bookedAt.toEpochMilli(), currency)

        fun observeStatsEntries() = ledger.observeStatsEntries()

        fun observeWealthEntries() = ledger.observeWealthEntries()

        fun observeAccountBalances(): Flow<List<AccountBalanceRow>> = marketBalances(ledger.observeAccountBalances())

        fun observeAllAccountBalances(): Flow<List<AccountBalanceRow>> = marketBalances(ledger.observeAllAccountBalances())

        private fun marketBalances(rows: Flow<List<AccountBalanceRow>>): Flow<List<AccountBalanceRow>> =
            combine(rows, observeLatestFxRates()) { balances, rates ->
                val rateByCurrency = rates.associateBy { it.currency }
                balances.map {
                    val rate = rateByCurrency[it.currency]?.egpPerUnit ?: it.egpPerUnit
                    it.copy(egpPerUnit = rate, openingEgpPerUnit = it.openingEgpPerUnit ?: rate)
                }
            }.flowOn(Dispatchers.Default)

        fun observeAssets(): Flow<List<AssetEntity>> = assetDao.observeAssets()

        fun observeUnlinkedInvestmentRecords(currency: String): Flow<List<UnlinkedInvestmentRecord>> =
            ledger.observeUnlinkedInvestmentRecords(currency)

        /** Links existing Investment records to one selected buy lot atomically. */
        suspend fun linkInvestmentRecordsToLot(
            assetTransactionId: String,
            transactionIds: Set<String>,
        ) {
            require(transactionIds.isNotEmpty()) { "Select at least one Investment record" }
            val lot = requireNotNull(assetDao.assetTransaction(assetTransactionId)) { "Holding lot was not found" }
            require(
                lot.kind == AssetTransactionKind.BUY.name && lot.deletedAt == null,
            ) { "Only an active buy lot can receive linked records" }
            val asset = requireNotNull(assetDao.observeAsset(lot.assetId).first()) { "Holding was not found" }
            val now = clock.millis()
            database.withTransaction {
                transactionIds.forEach { transactionId ->
                    val transaction = requireNotNull(ledger.findTransaction(transactionId)) { "Investment record was not found" }
                    require(transaction.kind == TxnKind.INVESTMENT.name && transaction.assetTxnId == null) {
                        "Only unlinked Investment records can be linked"
                    }
                    val entries = ledger.entriesForTransaction(transactionId)
                    require(entries.size == 1 && entries.single().amountMinor < 0L) {
                        "Investment record must have one cash-outflow entry"
                    }
                    val entry = entries.single()
                    require(asset.quoteCurrency == entry.currency) {
                        "Lot currency must match the Investment record currency"
                    }
                    val account = requireNotNull(accounts.find(entry.accountId)) { "Investment account was not found" }
                    require(account.type == "INVESTMENT") { "Record must belong to an Investment account" }
                    check(ledger.linkInvestmentToAssetLot(transaction.id, lot.id, now) == 1) {
                        "Investment record changed before it could be linked"
                    }
                }
            }
        }

        /** Removes only the link of an Investment record to its lot and returns that lot, or null when it was not linked. */
        suspend fun unlinkInvestmentRecord(transactionId: String): String? =
            database.withTransaction {
                val lotId = ledger.findTransaction(transactionId)?.takeIf { it.kind == TxnKind.INVESTMENT.name }?.assetTxnId
                lotId?.takeIf { ledger.unlinkInvestmentFromAssetLot(transactionId, clock.millis()) == 1 }
            }

        fun observeAsset(id: String): Flow<AssetEntity?> = assetDao.observeAsset(id)

        fun observeAssetTransactions(id: String): Flow<List<AssetTransactionEntity>> = assetDao.observeTransactions(id)

        fun observeAllAssetTransactions(): Flow<List<AssetTransactionEntity>> = assetDao.observeAllTransactions()

        fun observeLatestAssetPrice(id: String): Flow<PriceSnapshotEntity?> = assetDao.observeLatestPrice(id)

        fun observeLatestPrices(): Flow<List<PriceSnapshotEntity>> = assetDao.observeLatestPrices()

        fun observePriceHistory(): Flow<List<PriceSnapshotEntity>> = assetDao.observePriceHistory()

        suspend fun saveAsset(asset: Asset) {
            require(asset.resaleDeductionPct >= BigDecimal.ZERO && asset.resaleDeductionPct <= BigDecimal(100)) {
                "Resale deduction must be from 0 to 100"
            }
            val now = clock.millis()
            val createdAt = assetDao.observeAsset(asset.id).first()?.createdAt ?: now
            assetDao.upsertAsset(
                AssetEntity(
                    asset.id,
                    asset.name,
                    asset.type.name,
                    asset.symbolOrKarats,
                    asset.quoteCurrency,
                    asset.unit,
                    asset.resaleDeductionPct.toPlainString(),
                    asset.archived,
                    createdAt,
                    now,
                    asset.goldForm,
                    asset.priceMode,
                ),
            )
        }

        /** Refuses a trade change that would leave a sale larger than the holding on its date. Call inside the write transaction. */
        private suspend fun requireLotsHold(
            assetId: String,
            change: (List<AssetTransaction>) -> List<AssetTransaction>,
        ) {
            val history = assetDao.activeTransactions(assetId).map { it.toDomainTrade() }
            AssetLotRules.firstViolation(change(history))?.let { throw AssetLotRefusedException(it) }
        }

        suspend fun archiveAsset(id: String) = assetDao.archiveAsset(id, clock.millis())

        suspend fun restoreAsset(id: String) = assetDao.setAssetArchived(id, false, clock.millis())

        suspend fun saveManualPrice(
            assetId: String,
            price: BigDecimal,
            currency: String,
            asOf: Instant = Instant.ofEpochMilli(clock.millis()),
        ) {
            require(price > BigDecimal.ZERO) { "Price must be positive" }
            assetDao.insertPrice(
                PriceSnapshotEntity("MANUAL:$assetId", assetId, price.toPlainString(), currency, asOf.toEpochMilli(), "Manual", true),
            )
        }

        /** A manual dealer 21K price calibrates every Egyptian gold denomination. */
        suspend fun saveManualGold21Price(
            price21K: BigDecimal,
            asOf: Instant = Instant.ofEpochMilli(clock.millis()),
        ) {
            require(price21K > BigDecimal.ZERO) { "Price must be positive" }
            GoldRatios.from21K(price21K).forEach { (name, price) ->
                assetDao.insertPrice(
                    PriceSnapshotEntity(
                        "GOLD_$name",
                        null,
                        price.toPlainString(),
                        "EGP",
                        asOf.toEpochMilli(),
                        "Manual 21K dealer price",
                        true,
                    ),
                )
            }
        }

        /** SPIKE-G1's best-effort public dealer aggregation. A failure deliberately preserves every cached price. */
        suspend fun refreshGoldPrices(): Result<Unit> =
            runCatching {
                val snapshot = requireNotNull(goldPriceProvider.latest()) { "Dealer gold price unavailable" }

                fun major(minor: Long): BigDecimal = BigDecimal.valueOf(minor).movePointLeft(2)
                listOf(
                    "24K" to major(snapshot.karats.getValue(24).buyEgp),
                    "21K" to major(snapshot.karats.getValue(21).buyEgp),
                    "18K" to major(snapshot.karats.getValue(18).buyEgp),
                    "POUND" to major(snapshot.pound.buyEgp),
                ).forEach { (karat, value) ->
                    assetDao.insertPrice(
                        PriceSnapshotEntity(
                            "GOLD_$karat",
                            null,
                            value.toPlainString(),
                            "EGP",
                            snapshot.asOf.toEpochMilli(),
                            snapshot.source,
                            false,
                        ),
                    )
                }
            }

        suspend fun refreshGoldPricesIfStale() {
            if (!settings.snapshots.first()[app.mizan.data.settings.SettingFlag.GOLD_AUTO]) return
            val latest = assetDao.latestPrice("GOLD_24K")
            if (latest == null || clock.millis() - latest.asOf > TWO_HOURS_MILLIS) refreshGoldPrices()
        }

        /** Atomically writes a holding trade and its one ASSET_BUY/ASSET_SELL cash ledger entry. */
        suspend fun postAssetTrade(
            trade: AssetTransaction,
            accountId: String,
            currencyDecimals: Int,
            rateToBase: BigDecimal,
            manualCurrentPrice: BigDecimal? = null,
            paymentType: PaymentType = PaymentType.BANK_TRANSFER,
        ) {
            require(
                trade.kind == AssetTransactionKind.BUY || trade.kind == AssetTransactionKind.SELL,
            ) { "Only buys and sells have cash legs" }
            val kind = if (trade.kind == AssetTransactionKind.BUY) TxnKind.ASSET_BUY else TxnKind.ASSET_SELL
            require(manualCurrentPrice == null || manualCurrentPrice > BigDecimal.ZERO) { "Current price must be positive" }
            val asset = requireNotNull(observeAsset(trade.assetId).first())
            val posting =
                LedgerService().postAssetCash(
                    AssetCashRequest(
                        accountId,
                        asset.quoteCurrency,
                        trade.totalMinor,
                        currencyDecimals,
                        rateToBase,
                        kind,
                        Instant.ofEpochMilli(clock.millis()),
                        trade.date,
                        trade.note,
                        paymentType,
                    ),
                )
            val now = clock.millis()
            database.withTransaction {
                requireLotsHold(trade.assetId) { it + trade }
                assetDao.persistTrade(
                    TxnEntity(
                        posting.transaction.id,
                        posting.transaction.kind.name,
                        posting.transaction.bookedAt.toEpochMilli(),
                        posting.transaction.bookedDate.toString(),
                        note = posting.transaction.note,
                        status = posting.transaction.status.name,
                        paymentType = posting.transaction.paymentType.name,
                        assetTxnId = trade.id,
                        createdAt = now,
                        updatedAt = now,
                    ),
                    posting.entries.single().let {
                        EntryEntity(it.id, it.txnId, it.accountId, it.currency, it.amountMinor, it.rateToBase.toPlainString(), it.baseMinor)
                    },
                    AssetTransactionEntity(
                        trade.id,
                        trade.assetId,
                        trade.kind.name,
                        trade.date.toString(),
                        trade.quantity.toPlainString(),
                        trade.unitPrice.toPlainString(),
                        trade.feeMinor,
                        trade.totalMinor,
                        posting.transaction.id,
                        trade.note,
                    ),
                )
                tracker.record(posting.transaction.id)
                manualCurrentPrice?.let { price ->
                    val priceKey =
                        asset.priceKey()
                    assetDao.insertPrice(
                        PriceSnapshotEntity(
                            priceKey,
                            asset.id.takeIf { asset.type != "GOLD" },
                            price.toPlainString(),
                            asset.quoteCurrency,
                            now,
                            "Manual opening price",
                            true,
                        ),
                    )
                }
            }
        }

        /** Records a pre-existing lot and its current quote without moving cash or creating a ledger transaction. */
        suspend fun recordOwnedAssetHolding(
            assetId: String,
            date: LocalDate,
            quantity: BigDecimal,
            unitCost: BigDecimal,
            currentPrice: BigDecimal,
            totalPaidMinor: Long? = null,
        ) {
            require(quantity > BigDecimal.ZERO) { "Quantity must be positive" }
            require(unitCost > BigDecimal.ZERO) { "Purchase price must be positive" }
            require(currentPrice > BigDecimal.ZERO) { "Current price must be positive" }
            val asset = requireNotNull(observeAsset(assetId).first()) { "Holding was not found" }
            val currency =
                observeCurrencies()
                    .first()
                    .firstOrNull { it.code == asset.quoteCurrency && it.enabled }
                    ?: error("${asset.quoteCurrency} is not enabled")
            val calculatedTotalMinor =
                quantity
                    .multiply(unitCost)
                    .movePointRight(currency.decimals)
                    .setScale(0, RoundingMode.HALF_UP)
                    .longValueExact()
            val totalMinor = totalPaidMinor ?: calculatedTotalMinor
            require(totalMinor >= 0L) { "Amount paid must not be negative" }
            val feeMinor = (totalMinor - calculatedTotalMinor).coerceAtLeast(0L)
            val now = clock.millis()
            val priceKey =
                asset.priceKey()
            database.withTransaction {
                assetDao.insertAssetTransaction(
                    AssetTransactionEntity(
                        id = UUID.randomUUID().toString(),
                        assetId = asset.id,
                        kind = AssetTransactionKind.BUY.name,
                        date = date.toString(),
                        quantity = quantity.toPlainString(),
                        unitPrice = unitCost.toPlainString(),
                        feeMinor = feeMinor,
                        totalMinor = totalMinor,
                        txnId = null,
                        note = "Opening holding",
                    ),
                )
                assetDao.insertPrice(
                    PriceSnapshotEntity(
                        key = priceKey,
                        assetId = asset.id.takeIf { asset.type != "GOLD" },
                        price = currentPrice.toPlainString(),
                        currency = asset.quoteCurrency,
                        asOf = now,
                        source = "Manual opening price",
                        isManual = true,
                    ),
                )
            }
        }

        /** Corrects an already-owned lot without creating or changing any cash ledger entries. */
        suspend fun updateOwnedAssetHolding(
            transactionId: String,
            date: LocalDate,
            quantity: BigDecimal,
            unitCost: BigDecimal,
            currentPrice: BigDecimal,
            totalPaidMinor: Long,
        ) {
            require(quantity > BigDecimal.ZERO) { "Quantity must be positive" }
            require(unitCost > BigDecimal.ZERO) { "Purchase price must be positive" }
            require(currentPrice > BigDecimal.ZERO) { "Current price must be positive" }
            require(totalPaidMinor >= 0L) { "Amount paid must not be negative" }
            val existing = requireNotNull(assetDao.assetTransaction(transactionId)) { "Owned lot was not found" }
            require(existing.kind == AssetTransactionKind.BUY.name && existing.txnId == null && existing.deletedAt == null) {
                "Only an owned lot without a cash transaction can be edited here"
            }
            val asset = requireNotNull(observeAsset(existing.assetId).first()) { "Holding was not found" }
            val currency =
                observeCurrencies()
                    .first()
                    .firstOrNull { it.code == asset.quoteCurrency && it.enabled }
                    ?: error("${asset.quoteCurrency} is not enabled")
            val calculatedCostMinor =
                quantity
                    .multiply(unitCost)
                    .movePointRight(currency.decimals)
                    .setScale(0, RoundingMode.HALF_UP)
                    .longValueExact()
            val feeMinor = (totalPaidMinor - calculatedCostMinor).coerceAtLeast(0L)
            val now = clock.millis()
            val priceKey =
                asset.priceKey()
            database.withTransaction {
                requireLotsHold(asset.id) { history ->
                    history.map {
                        if (it.id == transactionId) {
                            it.copy(date = date, quantity = quantity, unitPrice = unitCost, totalMinor = totalPaidMinor)
                        } else {
                            it
                        }
                    }
                }
                check(
                    assetDao.updateOwnedAssetTransaction(
                        transactionId,
                        asset.id,
                        date.toString(),
                        quantity.toPlainString(),
                        unitCost.toPlainString(),
                        feeMinor,
                        totalPaidMinor,
                    ) == 1,
                ) { "Owned lot could not be updated" }
                assetDao.insertPrice(
                    PriceSnapshotEntity(
                        priceKey,
                        asset.id.takeIf { asset.type != "GOLD" },
                        currentPrice.toPlainString(),
                        asset.quoteCurrency,
                        now,
                        "Manual opening price",
                        true,
                    ),
                )
            }
        }

        suspend fun updateAssetBuy(
            transactionId: String,
            date: LocalDate,
            quantity: BigDecimal,
            unitCost: BigDecimal,
            currentPrice: BigDecimal,
            totalPaidMinor: Long,
        ) {
            val existing = requireNotNull(assetDao.assetTransaction(transactionId)) { "Holding purchase was not found" }
            if (existing.txnId == null) {
                updateOwnedAssetHolding(transactionId, date, quantity, unitCost, currentPrice, totalPaidMinor)
                return
            }
            require(
                existing.kind == AssetTransactionKind.BUY.name && existing.deletedAt == null,
            ) { "Only active buy records can be edited" }
            require(quantity > BigDecimal.ZERO && unitCost > BigDecimal.ZERO && currentPrice > BigDecimal.ZERO && totalPaidMinor >= 0L) {
                "Enter positive quantity and prices, and a non-negative amount paid"
            }
            val asset = requireNotNull(observeAsset(existing.assetId).first()) { "Holding was not found" }
            val currency =
                observeCurrencies().first().firstOrNull { it.code == asset.quoteCurrency && it.enabled }
                    ?: error("${asset.quoteCurrency} is not enabled")
            val calculatedCostMinor =
                quantity
                    .multiply(
                        unitCost,
                    ).movePointRight(currency.decimals)
                    .setScale(0, RoundingMode.HALF_UP)
                    .longValueExact()
            val feeMinor = (totalPaidMinor - calculatedCostMinor).coerceAtLeast(0L)
            requireNotNull(ledger.findTransaction(existing.txnId)) { "The linked cash record is no longer active" }
            val entry = ledger.entriesForTransaction(existing.txnId).singleOrNull() ?: error("The linked cash record is invalid")
            val baseMinor = MoneyMath.baseMinor(-totalPaidMinor, currency.decimals, BigDecimal(entry.rateToBase))
            val dateInstant =
                date
                    .atTime(12, 0)
                    .atZone(cairo)
                    .toInstant()
                    .toEpochMilli()
            val now = clock.millis()
            val priceKey =
                asset.priceKey()
            database.withTransaction {
                requireLotsHold(asset.id) { history ->
                    history.map {
                        if (it.id == transactionId) {
                            it.copy(date = date, quantity = quantity, unitPrice = unitCost, totalMinor = totalPaidMinor)
                        } else {
                            it
                        }
                    }
                }
                val before = tracker.read(existing.txnId)
                val takenBack = tracker.reverse(existing.txnId)
                check(
                    assetDao.updateBoughtAssetTransaction(
                        transactionId,
                        date.toString(),
                        quantity.toPlainString(),
                        unitCost.toPlainString(),
                        feeMinor,
                        totalPaidMinor,
                    ) ==
                        1,
                ) {
                    "Purchase could not be updated"
                }
                check(
                    assetDao.updateBoughtTradeDate(transactionId, date.toString(), dateInstant, now) == 1,
                ) { "Linked cash record could not be updated" }
                check(
                    assetDao.updateBoughtTradeAmount(transactionId, -totalPaidMinor, baseMinor) == 1,
                ) { "Linked cash amount could not be updated" }
                tracker.edit(before, takenBack, existing.txnId)
                assetDao.insertPrice(
                    PriceSnapshotEntity(
                        priceKey,
                        asset.id.takeIf {
                            asset.type != "GOLD"
                        },
                        currentPrice.toPlainString(),
                        asset.quoteCurrency,
                        now,
                        "Manual opening price",
                        true,
                    ),
                )
            }
        }

        fun records(query: RecordQuery): PagingSource<Int, PagedRecordRow> =
            ledger.records(
                query.accountId,
                query.accountIds,
                query.categoryId,
                query.labelId,
                query.kindGroup ?: query.kind?.name,
                query.status,
                query.currency,
                query.dateStart?.toString(),
                query.dateEnd?.toString(),
                query.amountMin,
                query.amountMax,
                query.search?.trim()?.takeIf { it.isNotEmpty() },
            )

        fun observeRecordCount(query: RecordQuery): Flow<Int> =
            ledger.observeRecordCount(
                query.accountId,
                query.accountIds,
                query.categoryId,
                query.labelId,
                query.kindGroup ?: query.kind?.name,
                query.status,
                query.currency,
                query.dateStart?.toString(),
                query.dateEnd?.toString(),
                query.amountMin,
                query.amountMax,
                query.search?.trim()?.takeIf { it.isNotEmpty() },
            )

        suspend fun seedReferenceData() {
            currencies.upsertAll(defaultCurrencies)
            reference.seedCategories(defaultCategories)
        }

        suspend fun saveAccount(
            id: String = UUID.randomUUID().toString(),
            name: String,
            type: String,
            color: String,
            icon: String,
            currency: String,
            openingMinor: Long,
            includeInTotals: Boolean = true,
            includeInSourceReconciliation: Boolean? = null,
            creditLimitMinor: Long? = null,
            statementDay: Int? = null,
            dueDay: Int? = null,
            openingDate: String? = null,
            buckets: Map<String, Long>? = null,
        ): String {
            val today = openingDate ?: LocalDate.now(clock.withZone(cairo)).toString()
            database.withTransaction {
                // A caller that does not choose keeps the saved choice, or the type's default for a new account.
                val reconciled =
                    includeInSourceReconciliation
                        ?: accounts.find(id)?.includeInSourceReconciliation
                        ?: (includeInTotals && reconciledByDefault(type))
                accounts.upsert(
                    AccountEntity(
                        id,
                        name,
                        type,
                        color,
                        icon,
                        currency,
                        today,
                        includeInTotals,
                        false,
                        0,
                        creditLimitMinor,
                        statementDay,
                        dueDay,
                        reconciled,
                    ),
                )
                accounts.upsertBuckets(
                    (buckets ?: mapOf(currency to openingMinor)).map { (code, amount) ->
                        AccountBucketEntity(id, code, amount)
                    },
                )
            }
            return id
        }

        suspend fun postBalanceAdjustment(
            accountId: String,
            currency: String,
            deltaMinor: Long,
        ) {
            require(deltaMinor != 0L) { "Balance is already correct" }
            val date = LocalDate.now(clock.withZone(cairo))
            val rate = requireNotNull(effectiveRate(currency, date)) { "No rate for $currency" }
            val decimals = requireNotNull(currencies.find(currency)) { "Unknown currency: $currency" }.decimals
            val posting =
                LedgerService().postAdjustment(
                    AdjustmentRequest(accountId, currency, deltaMinor, decimals, rate, Instant.ofEpochMilli(clock.millis()), date),
                )
            val now = clock.millis()
            database.withTransaction {
                ledger.persistBatch(
                    listOf(
                        posting.transaction.let {
                            TxnEntity(
                                it.id,
                                it.kind.name,
                                it.bookedAt.toEpochMilli(),
                                it.bookedDate.toString(),
                                note = it.note,
                                status = it.status.name,
                                paymentType = it.paymentType.name,
                                createdAt = now,
                                updatedAt = now,
                            )
                        },
                    ),
                    posting.entries.map {
                        EntryEntity(it.id, it.txnId, it.accountId, it.currency, it.amountMinor, it.rateToBase.toPlainString(), it.baseMinor)
                    },
                )
            }
        }

        suspend fun addBucket(
            accountId: String,
            currency: String,
            openingMinor: Long,
        ) = accounts.upsertBuckets(listOf(AccountBucketEntity(accountId, currency, openingMinor)))

        suspend fun archiveAccount(
            id: String,
            archived: Boolean,
        ) = accounts.setArchived(id, archived)

        suspend fun saveCategory(value: CategoryEntity) = referenceSettings.save(value)

        suspend fun saveLabel(value: app.mizan.data.db.LabelEntity) = referenceSettings.save(value)

        suspend fun savePayee(value: PayeeEntity) = reference.upsertPayee(value)

        suspend fun saveIncomeSource(value: IncomeSourceEntity) = templateSettings.save(value)

        suspend fun saveSplitTemplate(
            template: SplitTemplateEntity,
            lines: List<SplitLineEntity>,
        ) = templateSettings.save(template, lines)

        suspend fun saveRecordTemplate(value: RecordTemplateEntity) = templateSettings.save(value)

        /** Editing never moves the day a budget started carrying from. */
        suspend fun saveBudget(value: BudgetEntity) =
            planning.upsertBudget(planning.budget(value.id)?.let { value.copy(createdAt = it.createdAt) } ?: value)

        fun observeWeekStart(): Flow<Int> = settings.snapshots.map { it.weekStart }.distinctUntilChanged()

        suspend fun weekStart(): Int = settings.snapshots.first().weekStart

        suspend fun setBudgetArchived(
            id: String,
            archived: Boolean,
        ) = planning.setBudgetArchived(id, archived)

        suspend fun savePlannedPayment(value: PlannedPaymentEntity) {
            if (value.kind == "TRANSFER") {
                val target = requireNotNull(value.toAccountId?.let { accounts.find(it) }) { "Planned transfer needs a destination account" }
                require(target.defaultCurrency == value.currency) { "A planned transfer must be in one currency" }
            }
            planning.upsertPlanned(value)
        }

        suspend fun setPlannedActive(
            id: String,
            active: Boolean,
        ) = planning.setPlannedActive(id, active)

        /**
         * Writes the debt and, for a new one, its lending or borrowing record. An existing debt that has no such
         * record (imported, or moved to Trash) never gets one, so saving it again moves no money.
         */
        suspend fun saveDebt(value: DebtEntity) {
            require(value.accountId.isNotBlank()) { "Debt account is required" }
            val date = LocalDate.parse(value.openedAt)
            val decimals = requireNotNull(currencies.find(value.currency)) { "Unknown currency" }.decimals
            val currentRate = effectiveRate(value.currency, date)
            val kind = if (value.direction == "LENT") TxnKind.DEBT_LEND else TxnKind.DEBT_BORROW
            val paymentType = PaymentType.entries.firstOrNull { it.name == value.paymentType } ?: PaymentType.CASH
            val now = clock.millis()
            database.withTransaction {
                val existing = planning.debt(value.id)
                if (existing != null) {
                    require(existing.status != DEBT_DELETED) { "Debt was deleted" }
                    val repaid = planning.repayments(value.id)
                    require(value.principalMinor >= repaid) { "Principal cannot be below repayments already recorded" }
                    if (repaid > 0L) {
                        require(value.currency == existing.currency) { "Debt currency cannot change after repayments" }
                        require(value.direction == existing.direction) { "Debt direction cannot change after repayments" }
                    }
                }
                val status = DebtBalance(value.principalMinor, planning.repayments(value.id)).status
                planning.upsertDebt(value.copy(paymentType = paymentType.name, status = status))
                val origin = if (existing == null) null else ledger.findDebtOrigin(value.id)
                if (existing != null && origin == null) return@withTransaction
                val oldEntry = origin?.let { ledger.entriesForTransaction(it.id).single() }
                // The booked rate and time stay unless the currency or the date changes.
                val keepBooking = origin != null && oldEntry?.currency == value.currency && origin.bookedDate == value.openedAt
                val rate =
                    if (keepBooking) {
                        BigDecimal(requireNotNull(oldEntry).rateToBase)
                    } else {
                        requireNotNull(currentRate) { "No booking rate for ${value.currency}" }
                    }
                val posting =
                    LedgerService().postDebt(
                        DebtRequest(
                            value.accountId,
                            value.currency,
                            value.principalMinor,
                            decimals,
                            rate,
                            kind,
                            Instant.ofEpochMilli(if (keepBooking) requireNotNull(origin).bookedAt else now),
                            date,
                            "Debt: ${value.person}",
                            paymentType = paymentType,
                        ),
                    )
                val entry = posting.entries.single()
                if (origin == null) {
                    ledger.persistBatch(
                        listOf(
                            TxnEntity(
                                posting.transaction.id,
                                posting.transaction.kind.name,
                                posting.transaction.bookedAt.toEpochMilli(),
                                posting.transaction.bookedDate.toString(),
                                note = posting.transaction.note,
                                status = posting.transaction.status.name,
                                paymentType = posting.transaction.paymentType.name,
                                debtId = value.id,
                                createdAt = now,
                                updatedAt = now,
                            ),
                        ),
                        listOf(
                            EntryEntity(
                                entry.id,
                                entry.txnId,
                                entry.accountId,
                                entry.currency,
                                entry.amountMinor,
                                entry.rateToBase.toPlainString(),
                                entry.baseMinor,
                            ),
                        ),
                    )
                    tracker.record(posting.transaction.id)
                } else {
                    val before = tracker.read(origin.id)
                    val takenBack = tracker.reverse(origin.id)
                    ledger.updateDebtOrigin(
                        origin.id,
                        posting.transaction.kind.name,
                        posting.transaction.bookedAt.toEpochMilli(),
                        date.toString(),
                        posting.transaction.note,
                        posting.transaction.paymentType.name,
                        now,
                    )
                    ledger.updateDebtOriginEntry(
                        requireNotNull(oldEntry).id,
                        entry.accountId,
                        entry.currency,
                        entry.amountMinor,
                        entry.rateToBase.toPlainString(),
                        entry.baseMinor,
                    )
                    tracker.edit(before, takenBack, origin.id)
                }
            }
        }

        suspend fun repayDebt(
            debtId: String,
            amountMinor: Long,
            accountId: String? = null,
            date: LocalDate = LocalDate.now(clock.withZone(cairo)),
            paymentType: PaymentType = PaymentType.CASH,
        ) {
            require(amountMinor > 0) { "Repayment amount must be positive" }
            val debt = requireNotNull(planning.debt(debtId)) { "Debt is unavailable" }
            require(debt.status == "ACTIVE") { "Debt is already closed" }
            require(
                amountMinor <= (debt.principalMinor - planning.repayments(debtId)).coerceAtLeast(0),
            ) { "Repayment exceeds amount outstanding" }
            val decimals = requireNotNull(currencies.find(debt.currency)) { "Unknown currency" }.decimals
            val rate = requireNotNull(effectiveRate(debt.currency, date)) { "No booking rate for ${debt.currency}" }
            val kind = if (debt.direction == "LENT") TxnKind.DEBT_REPAY_IN else TxnKind.DEBT_REPAY_OUT
            val settlementAccount = accountId ?: debt.accountId
            requireNotNull(accounts.find(settlementAccount)) { "Settlement account is unavailable" }
            val posting =
                LedgerService().postDebt(
                    DebtRequest(
                        settlementAccount,
                        debt.currency,
                        amountMinor,
                        decimals,
                        rate,
                        kind,
                        Instant.ofEpochMilli(clock.millis()),
                        date,
                        "Debt repayment: ${debt.person}",
                        paymentType = paymentType,
                    ),
                )
            val now = clock.millis()
            database.withTransaction {
                ledger.persistBatch(
                    listOf(
                        TxnEntity(
                            posting.transaction.id,
                            posting.transaction.kind.name,
                            posting.transaction.bookedAt.toEpochMilli(),
                            posting.transaction.bookedDate.toString(),
                            note = posting.transaction.note,
                            status = posting.transaction.status.name,
                            paymentType = posting.transaction.paymentType.name,
                            debtId = debt.id,
                            createdAt = now,
                            updatedAt = now,
                        ),
                    ),
                    posting.entries.map {
                        EntryEntity(it.id, it.txnId, it.accountId, it.currency, it.amountMinor, it.rateToBase.toPlainString(), it.baseMinor)
                    },
                )
                tracker.record(posting.transaction.id)
                refreshDebtStatus(debt.id)
            }
        }

        /**
         * Deletes a debt. Its records either go to Trash with it, returning what they took from the tracker, or stay
         * as they are and are no longer linked to it. Returns null when there is nothing to delete.
         */
        suspend fun deleteDebt(
            debtId: String,
            keepRecords: Boolean,
        ): DeletedDebtUndo? =
            database.withTransaction {
                val debt = planning.debt(debtId)
                if (debt == null || debt.status == DEBT_DELETED) return@withTransaction null
                val now = clock.millis()
                val records = ledger.allTransactionsForDebt(debtId)
                val affected = if (keepRecords) records else records.filter { it.deletedAt == null }
                if (keepRecords) {
                    ledger.detachDebt(debtId, now)
                } else {
                    // One timestamp marks the records that went together, so a restore can bring them all back.
                    affected.forEach {
                        tracker.reverse(it.id)
                        ledger.softDelete(it.id, now)
                    }
                }
                planning.setDebtStatus(debtId, DEBT_DELETED)
                DeletedDebtUndo(debtId, affected.map { it.id }, keepRecords)
            }

        suspend fun undoDeleteDebt(undo: DeletedDebtUndo) {
            database.withTransaction {
                if (planning.debt(undo.debtId)?.status != DEBT_DELETED) return@withTransaction
                if (undo.keptRecords) {
                    ledger.attachDebt(undo.transactionIds, undo.debtId, clock.millis())
                } else {
                    undo.transactionIds.forEach { restoreTransaction(it) }
                }
                reviveDebt(undo.debtId)
            }
        }

        private suspend fun reviveDebt(debtId: String) {
            planning.setDebtStatus(debtId, "ACTIVE")
            refreshDebtStatus(debtId)
        }

        /** Repayments decide whether a debt is open; a deleted debt stays deleted. */
        private suspend fun refreshDebtStatus(debtId: String?) {
            val debt = debtId?.let { planning.debt(it) } ?: return
            if (debt.status == DEBT_DELETED) return
            planning.setDebtStatus(debt.id, DebtBalance(debt.principalMinor, planning.repayments(debt.id)).status)
        }

        suspend fun archiveCategory(
            id: String,
            archived: Boolean,
        ) = referenceSettings.archive(id, archived)

        suspend fun archiveLabel(
            id: String,
            archived: Boolean,
        ) = reference.archiveLabel(id, archived)

        suspend fun archivePayee(
            id: String,
            archived: Boolean,
        ) = reference.archivePayee(id, archived)

        suspend fun deleteRecord(id: String) {
            database.withTransaction {
                val transaction = ledger.findTransaction(id) ?: return@withTransaction
                // Deleting a purchase that a later sale relies on would leave the sale without its holding.
                transaction.assetTxnId?.let { lotId ->
                    val lot = assetDao.assetTransaction(lotId)
                    if (lot != null && lot.txnId == id && ledger.activeAssetLinkCount(lotId, id) == 0) {
                        requireLotsHold(lot.assetId) { history -> history.filterNot { it.id == lotId } }
                    }
                }
                val deletedAt = clock.millis()
                ledger.softDelete(id, deletedAt)
                transaction.assetTxnId?.let { linkedLotId ->
                    val linkedLot = assetDao.assetTransaction(linkedLotId)
                    val linkedPurchaseIsDeleted = linkedLot?.txnId?.let { ledger.findTransaction(it) == null } == true
                    if (linkedLot != null && linkedPurchaseIsDeleted && ledger.activeAssetLinkCount(linkedLotId, id) == 0) {
                        assetDao.setAssetTransactionDeletedAt(linkedLotId, deletedAt)
                    }
                }
                tracker.reverse(id)
                reopenOccurrence(transaction)
                refreshDebtStatus(transaction.debtId)
            }
        }

        /** A deleted record no longer pays its planned occurrence: it is due again, and remembered for Undo. */
        private suspend fun reopenOccurrence(transaction: TxnEntity) {
            val occurrence = planning.occurrenceForTxn(transaction.id) ?: return
            // Records paid before the due date was stored on them learn it here, so Undo can find the occurrence.
            ledger.setPlannedLink(transaction.id, occurrence.plannedId, occurrence.dueDate)
            planning.deleteOccurrence(occurrence.plannedId, occurrence.dueDate)
        }

        /** Restoring a record of a deleted debt restores the debt and the records that were deleted with it. */
        suspend fun restoreRecord(id: String) {
            database.withTransaction {
                val transaction = ledger.findDeletedTransaction(id) ?: return@withTransaction
                if (transaction.replacedById != null) throw RestoreRefusedException(RestoreRefusal.REPLACED_ORIGINAL)
                val debtId = transaction.debtId
                if (debtId == null || planning.debt(debtId)?.status != DEBT_DELETED) {
                    if (debtId != null) checkRepaymentFits(transaction, debtId)
                    restoreTransaction(id)
                    refreshDebtStatus(debtId)
                    return@withTransaction
                }
                // The debt delete was the last delete among its records: nothing was left to delete afterwards.
                val records = ledger.allTransactionsForDebt(debtId)
                val deletedTogether = records.mapNotNull { it.deletedAt }.maxOrNull()
                records.filter { it.id == id || it.deletedAt == deletedTogether }.forEach { restoreTransaction(it.id) }
                reviveDebt(debtId)
            }
        }

        /** A repayment that was deleted may have been replaced by others since; it must still fit in what is owed. */
        private suspend fun checkRepaymentFits(
            transaction: TxnEntity,
            debtId: String,
        ) {
            if (transaction.kind != TxnKind.DEBT_REPAY_IN.name && transaction.kind != TxnKind.DEBT_REPAY_OUT.name) return
            val debt = planning.debt(debtId) ?: return
            val amount = ledger.entriesForTransaction(transaction.id).sumOf { abs(it.amountMinor) }
            if (planning.repayments(debtId) + amount > debt.principalMinor) throw RestoreRefusedException(RestoreRefusal.OVER_REPAYMENT)
        }

        private suspend fun restoreTransaction(id: String) {
            val transaction = ledger.findDeletedTransaction(id) ?: return
            ledger.restore(id, clock.millis())
            val plannedId = transaction.plannedId
            val dueDate = transaction.plannedDueDate
            if (plannedId != null && dueDate != null && planning.occurrence(plannedId, dueDate)?.status != "PAID") {
                planning.upsertOccurrence(PlannedOccurrenceEntity(plannedId, dueDate, "PAID", id))
            }
            transaction.assetTxnId?.let { linkedLotId ->
                val lot = assetDao.assetTransaction(linkedLotId)
                if (lot?.deletedAt != null) {
                    // A sale that comes back must still fit the holding it was made from.
                    requireLotsHold(lot.assetId) { it + lot.toDomainTrade() }
                    assetDao.setAssetTransactionDeletedAt(linkedLotId, null)
                }
            }
            tracker.reapply(id)
        }

        suspend fun addRecordAttachments(
            transactionId: String,
            uris: List<String>,
        ) = database.withTransaction {
            ledger.insertAttachments(
                uris.map { uri ->
                    app.mizan.data.db
                        .AttachmentEntity(UUID.randomUUID().toString(), transactionId, uri, "image/*")
                },
            )
        }

        suspend fun duplicateRecord(transactionId: String): String? =
            database.withTransaction {
                val original = ledger.findTransaction(transactionId) ?: return@withTransaction null
                require(
                    original.debtId == null && original.assetTxnId == null,
                ) { "A record linked to a debt or a holding lot cannot be duplicated" }
                val now = clock.millis()
                val duplicateId = UUID.randomUUID().toString()
                ledger.insertTransaction(
                    original.copy(
                        id = duplicateId,
                        status = if (original.status == "RECONCILED") "CLEARED" else original.status,
                        createdAt = now,
                        updatedAt = now,
                        deletedAt = null,
                    ),
                )
                ledger.insertEntries(
                    ledger.entriesForTransaction(transactionId).map { it.copy(id = UUID.randomUUID().toString(), txnId = duplicateId) },
                )
                val labels = ledger.labelsForTransaction(transactionId)
                tracker.record(duplicateId)
                if (labels.isNotEmpty()) ledger.insertLabels(labels.map { it.copy(txnId = duplicateId) })
                val attachments = ledger.attachmentsForTransaction(transactionId)
                if (attachments.isNotEmpty()) {
                    ledger.insertAttachments(
                        attachments.map { it.copy(id = UUID.randomUUID().toString(), txnId = duplicateId) },
                    )
                }
                duplicateId
            }

        fun observeTrash() = ledger.observeTrash()

        suspend fun zakatAnniversary(): Pair<Int, Int>? {
            val value = context.dataStore.data.first()[stringPreferencesKey("zakat_anniversary")] ?: return null
            return value.substringBefore("-").toInt() to value.substringAfter("-").toInt()
        }

        suspend fun setZakatAnniversary(
            month: Int,
            day: Int,
        ) {
            require(month in 1..12 && day in 1..30)
            context.dataStore.edit { it[stringPreferencesKey("zakat_anniversary")] = "$month-$day" }
            app.mizan.worker.ZakatReminderSchedule
                .schedule(context, month, day)
        }

        suspend fun prepareZakatEntry() {
            val label = reference.observeLabels().first().firstOrNull { it.name == "Zakat" }
            if (label == null) reference.upsertLabel(LabelEntity("system-zakat", "Zakat", "#3A924F"))
        }

        suspend fun purgeDeletedRecord(id: String) = ledger.purgeDeletedRecord(id)

        suspend fun purgeTrash() = ledger.purgeDeleted(clock.millis() - THIRTY_DAYS_MILLIS)

        suspend fun clearDevSeed(): Int = ledger.clearDevSeed()

        suspend fun seedFiveThousand(): Long = seedRecords(5_000)

        suspend fun seedFiftyThousand(): Long = seedRecords(50_000)

        private suspend fun seedRecords(count: Int): Long {
            require(count > 0)
            seedReferenceData()
            val existing = accounts.observeActive().first()
            val accountId =
                existing.firstOrNull()?.id
                    ?: saveAccount(
                        name = "M1 sample wallet",
                        type = "CASH",
                        color = "#F2B84B",
                        icon = "wallet",
                        currency = "EGP",
                        openingMinor = 1_000_000,
                    )
            val started = clock.millis()
            val now = Instant.ofEpochMilli(started)
            val today = LocalDate.now(clock.withZone(cairo))
            val transactions = ArrayList<TxnEntity>(count)
            val entries = ArrayList<EntryEntity>(count)
            repeat(count) { index ->
                val id = "dev-$index-${UUID.randomUUID()}"
                val date = today.minusDays((index % 120).toLong()).toString()
                val amount = -((index % 900 + 100) * 100L)
                transactions +=
                    TxnEntity(
                        id,
                        "EXPENSE",
                        now.toEpochMilli() - index,
                        date,
                        "groceries",
                        null,
                        "[DEV-SEED] record $index",
                        "CLEARED",
                        "CASH",
                        createdAt = started,
                        updatedAt = started,
                    )
                entries += EntryEntity("entry-$id", id, accountId, "EGP", amount, "1", amount)
            }
            ledger.persistBatch(transactions, entries)
            return clock.millis() - started
        }

        suspend fun post(
            posting: LedgerPosting,
            labelIds: Set<String> = emptySet(),
            receiptUris: List<String> = emptyList(),
            plannedOccurrence: Pair<String, String>? = null,
        ) {
            database.withTransaction {
                plannedOccurrence?.let { (plannedId, dueDate) ->
                    check(planning.occurrence(plannedId, dueDate)?.status != "PAID") { "Planned occurrence was already paid" }
                }
                val written = write(listOfNotNull(posting, posting.feePosting), plannedLink = plannedOccurrence)
                written.forEach { tracker.record(it) }
                writeExtras(posting.transaction.id, labelIds, receiptUris)
                plannedOccurrence?.let { (plannedId, dueDate) ->
                    planning.upsertOccurrence(PlannedOccurrenceEntity(plannedId, dueDate, "PAID", posting.transaction.id))
                }
            }
        }

        /** Persists a reviewed voice batch atomically, so a partial Save all can never leave duplicates. */
        suspend fun postAll(postings: List<LedgerPosting>) {
            require(postings.map { it.transaction.id }.distinct().size == postings.size) { "Voice batch contains duplicate ids" }
            if (postings.isEmpty()) return
            database.withTransaction { write(postings).forEach { tracker.record(it) } }
        }

        /**
         * Replaces a record atomically. The original is kept as edit history (never listed in Trash, never restored on its own)
         * so that [undoReplace] can bring it back; the replacement keeps its debt and the planned occurrence it paid.
         */
        suspend fun replaceRecord(
            previousTransactionId: String,
            posting: LedgerPosting,
            labelIds: Set<String> = emptySet(),
            receiptUris: List<String> = emptyList(),
        ): RecordEdit =
            database.withTransaction {
                val previous = ledger.findTransaction(previousTransactionId)
                require(previous?.assetTxnId == null) { "A record linked to a holding lot is edited from the holding" }
                val debt = previous?.debtId?.let { linkedDebt -> checkedDebtEdit(requireNotNull(previous), linkedDebt, posting) }
                val before = previous?.let { tracker.read(previousTransactionId) }
                val takenBack = previous?.let { tracker.reverse(previousTransactionId) }
                val occurrence = planning.occurrenceForTxn(previousTransactionId)
                val plannedId = previous?.plannedId ?: occurrence?.plannedId
                val dueDate = previous?.plannedDueDate ?: occurrence?.dueDate
                val link = if (plannedId != null && dueDate != null) plannedId to dueDate else null
                val written = write(listOfNotNull(posting, posting.feePosting), previous?.debtId, link)
                if (before == null) {
                    tracker.record(posting.transaction.id)
                } else {
                    // The replacement of an untracked record stays untracked.
                    tracker.edit(before, takenBack, posting.transaction.id)
                }
                // A fee typed during the edit is new money.
                posting.feePosting?.let { tracker.record(it.transaction.id) }
                writeExtras(posting.transaction.id, labelIds, receiptUris)
                ledger.softDelete(previousTransactionId, clock.millis())
                if (previous != null) ledger.setReplacedBy(previousTransactionId, posting.transaction.id)
                // Editing a paid record keeps its occurrence paid, now by the replacement.
                if (occurrence != null) planning.upsertOccurrence(occurrence.copy(txnId = posting.transaction.id))
                if (debt != null) applyDebtEdit(debt, posting)
                refreshDebtStatus(previous?.debtId)
                RecordEdit(previousTransactionId, posting.transaction.id, written.getOrNull(1))
            }

        /** Undo of an edit: the replacement (and any fee typed with it) goes away and the original is exactly as it was. */
        suspend fun undoReplace(edit: RecordEdit) {
            database.withTransaction {
                val previous = ledger.findDeletedTransaction(edit.previousId)
                if (previous?.replacedById != edit.newId || ledger.findTransaction(edit.newId) == null) return@withTransaction
                val now = clock.millis()
                listOfNotNull(edit.newId, edit.feeId).forEach { id ->
                    ledger.softDelete(id, now)
                    tracker.reverse(id)
                }
                ledger.restore(edit.previousId, now)
                ledger.setReplacedBy(edit.previousId, null)
                tracker.reapply(edit.previousId)
                planning.occurrenceForTxn(edit.newId)?.let { planning.upsertOccurrence(it.copy(txnId = edit.previousId)) }
                previous.debtId?.let { debtId -> restoreDebtFrom(previous, debtId) }
            }
        }

        /** An origin record defines its debt's principal, account, date and method; going back to it puts them back. */
        private suspend fun restoreDebtFrom(
            record: TxnEntity,
            debtId: String,
        ) {
            val debt = planning.debt(debtId) ?: return
            if (debt.status != DEBT_DELETED && (record.kind == TxnKind.DEBT_LEND.name || record.kind == TxnKind.DEBT_BORROW.name)) {
                val entry = ledger.entriesForTransaction(record.id).single()
                planning.upsertDebt(
                    debt.copy(
                        principalMinor = abs(entry.amountMinor),
                        accountId = entry.accountId,
                        openedAt = record.bookedDate,
                        paymentType = record.paymentType,
                    ),
                )
            }
            refreshDebtStatus(debtId)
        }

        /** A debt record keeps its kind, its debt and its currency; only amount, date, note, account and method change. */
        private suspend fun checkedDebtEdit(
            previous: TxnEntity,
            debtId: String,
            posting: LedgerPosting,
        ): DebtEntity {
            val debt = requireNotNull(planning.debt(debtId)) { "Debt is unavailable" }
            require(debt.status != DEBT_DELETED) { "Debt was deleted" }
            require(posting.transaction.kind.name == previous.kind) { "A debt record keeps its kind" }
            require(posting.feePosting == null && posting.entries.size == 1) { "A debt record has one entry and no fee" }
            require(posting.entries.single().currency == debt.currency) { "A debt record keeps the debt's currency" }
            return debt
        }

        /** An origin edit moves the debt's principal; a repayment edit must not exceed it. */
        private suspend fun applyDebtEdit(
            debt: DebtEntity,
            posting: LedgerPosting,
        ) {
            val entry = posting.entries.single()
            val amount = abs(entry.amountMinor)
            if (posting.transaction.kind == TxnKind.DEBT_LEND || posting.transaction.kind == TxnKind.DEBT_BORROW) {
                require(amount >= planning.repayments(debt.id)) { "Principal cannot be below repayments already recorded" }
                planning.upsertDebt(
                    debt.copy(
                        principalMinor = amount,
                        accountId = entry.accountId,
                        openedAt = posting.transaction.bookedDate.toString(),
                        paymentType = posting.transaction.paymentType.name,
                    ),
                )
            } else {
                require(planning.repayments(debt.id) <= debt.principalMinor) { "Repayment exceeds amount outstanding" }
            }
        }

        /** Inserts the records and their entries; the caller decides what they do to the tracker. */
        private suspend fun write(
            postings: List<LedgerPosting>,
            debtId: String? = null,
            plannedLink: Pair<String, String>? = null,
        ): List<String> {
            val now = clock.millis()
            ledger.persistBatch(
                postings.mapIndexed { index, current ->
                    TxnEntity(
                        id = current.transaction.id,
                        kind = current.transaction.kind.name,
                        bookedAt = current.transaction.bookedAt.toEpochMilli(),
                        bookedDate = current.transaction.bookedDate.toString(),
                        categoryId = current.transaction.categoryId,
                        payeeId = current.transaction.payeeId,
                        note = current.transaction.note,
                        status = current.transaction.status.name,
                        paymentType = current.transaction.paymentType.name,
                        createdAt = now,
                        updatedAt = now,
                        isCardPayment = paysCard(current),
                        debtId = debtId,
                        // Only the record itself pays the occurrence; a fee typed with it does not.
                        plannedId = plannedLink?.takeIf { index == 0 }?.first,
                        plannedDueDate = plannedLink?.takeIf { index == 0 }?.second,
                    )
                },
                postings.flatMap { current ->
                    current.entries.map {
                        EntryEntity(it.id, it.txnId, it.accountId, it.currency, it.amountMinor, it.rateToBase.toPlainString(), it.baseMinor)
                    }
                },
            )
            return postings.map { it.transaction.id }
        }

        private suspend fun paysCard(posting: LedgerPosting): Boolean {
            if (posting.transaction.kind != TxnKind.TRANSFER) return false
            val from = posting.entries.firstOrNull { it.amountMinor < 0L } ?: return false
            val to = posting.entries.firstOrNull { it.amountMinor > 0L } ?: return false
            return TrackerRules.isCardPayment(tracker.accountType(from.accountId), tracker.accountType(to.accountId))
        }

        private suspend fun writeExtras(
            transactionId: String,
            labelIds: Set<String>,
            receiptUris: List<String>,
        ) {
            ledger.insertLabels(
                labelIds.map { labelId ->
                    app.mizan.data.db
                        .RecordLabelEntity(transactionId, labelId)
                },
            )
            ledger.insertAttachments(
                receiptUris.map { uri ->
                    app.mizan.data.db
                        .AttachmentEntity(UUID.randomUUID().toString(), transactionId, uri, "image/*")
                },
            )
        }

        suspend fun setCurrencyEnabled(
            code: String,
            enabled: Boolean,
        ): Boolean {
            if (code == "EGP" && !enabled) return false
            if (!enabled && (accounts.bucketCount(code) > 0 || ledger.entryCount(code) > 0)) return false
            currencies.setEnabled(code, enabled)
            return true
        }

        suspend fun setManualPin(
            currency: String,
            rate: BigDecimal?,
        ) {
            require(currency != "EGP" && currency.matches(Regex("[A-Z]{3}")))
            require(rate == null || rate > BigDecimal.ZERO)
            context.dataStore.edit { preferences ->
                val key = pinKey(currency)
                val timeKey = longPreferencesKey("fx_pin_time_$currency")
                if (rate == null) {
                    preferences.remove(key)
                    preferences.remove(timeKey)
                } else {
                    preferences[key] = rate.toPlainString()
                    preferences[timeKey] = clock.millis()
                }
            }
        }

        suspend fun manualPin(currency: String): BigDecimal? =
            context.dataStore.data
                .first()[pinKey(currency)]
                ?.let(::BigDecimal)

        suspend fun effectiveRate(
            currency: String,
            date: LocalDate,
        ): BigDecimal? {
            if (currency == "EGP") return BigDecimal.ONE
            val preferences = settings.snapshots.first()
            val pin = preferences.pins[currency]?.let(::BigDecimal)
            val mid = fxRates.latestOnOrBefore(currency, date.toString())?.egpPerUnit?.let(::BigDecimal) ?: pin ?: return null
            return bankAdjustedRate(mid, preferences.spreads[currency]?.let(::BigDecimal) ?: BigDecimal.ZERO, pin)
        }

        suspend fun refreshFx(): Result<Unit> = withContext(Dispatchers.IO) { runCatching { refreshFxBlocking().getOrThrow() } }

        private suspend fun refreshFxBlocking(): Result<Unit> {
            val response = client.newCall(Request.Builder().url(FX_URL).build()).execute()
            response.use {
                if (!it.isSuccessful) return Result.failure(IllegalStateException("FX HTTP ${it.code}"))
                val root = Json.parseToJsonElement(it.body.string()).jsonObject
                if (root["result"]?.jsonPrimitive?.content != "success" || root["base_code"]?.jsonPrimitive?.content != "USD") {
                    return Result.failure(IllegalArgumentException("Invalid FX response"))
                }
                val rates = root["rates"]?.jsonObject ?: return Result.failure(IllegalArgumentException("Missing rates"))
                val egpPerUsd =
                    rates["EGP"]?.jsonPrimitive?.content?.let(::BigDecimal)
                        ?: return Result.failure(IllegalArgumentException("Missing EGP"))
                val fetchedAt =
                    root["time_last_update_unix"]
                        ?.jsonPrimitive
                        ?.content
                        ?.toLongOrNull()
                        ?.times(1000) ?: clock.millis()
                val date =
                    Instant
                        .ofEpochMilli(fetchedAt)
                        .atZone(cairo)
                        .toLocalDate()
                        .toString()
                val enabled = currencies.observeAll().first()
                val snapshots =
                    enabled.mapNotNull { currency ->
                        val rate =
                            if (currency.code ==
                                "EGP"
                            ) {
                                BigDecimal.ONE
                            } else {
                                rates[currency.code]
                                    ?.jsonPrimitive
                                    ?.content
                                    ?.let(
                                        ::BigDecimal,
                                    )?.let { egpPerUsd.divide(it, 12, java.math.RoundingMode.HALF_UP) }
                            }
                        rate?.let { FxRateEntity(date, currency.code, it.toPlainString(), "ExchangeRate-API", fetchedAt) }
                    }
                if (snapshots.isEmpty()) return Result.failure(IllegalArgumentException("No usable rates"))
                fxRates.upsertAll(snapshots)
                return Result.success(Unit)
            }
        }

        suspend fun refreshFxIfMissingOrStale() {
            val latest = fxRates.observeLatestFetch().first()
            if (latest == null || clock.millis() - latest > 24L * 60 * 60 * 1000) refreshFx()
        }

        private fun paymentType(value: String): PaymentType = runCatching { PaymentType.valueOf(value) }.getOrDefault(PaymentType.CASH)

        companion object {
            const val UNCATEGORIZED_ID = "system-uncategorized"
            const val FX_URL = "https://open.er-api.com/v6/latest/USD"
            private const val THIRTY_DAYS_MILLIS = 30L * 24 * 60 * 60 * 1000
            private const val TWO_HOURS_MILLIS = 2L * 60 * 60 * 1000
            private val INCOME_FULL_EFFECT_DONE = booleanPreferencesKey("income_full_effect_done")
            private val HIDE_AMOUNTS = booleanPreferencesKey("hide_amounts")
            private val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
            private val APP_LOCK_ENABLED = booleanPreferencesKey("app_lock_enabled")
            private val V2_PERIOD_KIND = stringPreferencesKey("v2_period_kind")
            private val V2_PERIOD_START = stringPreferencesKey("v2_period_start")
            private val V2_PERIOD_END = stringPreferencesKey("v2_period_end")
            private val V2_ACCOUNT_FILTER = stringPreferencesKey("v2_account_filter")
            private val V2_BASE_CURRENCY = stringPreferencesKey("v2_base_currency")
            private val LAST_USED_ACCOUNT_ID = stringPreferencesKey("last_used_account_id")
            private val SECURE_SCREENS = booleanPreferencesKey("secure_screens")
            private val LOCK_TIMEOUT_SECONDS = intPreferencesKey("lock_timeout_seconds")
            private val PLANNED_REMINDERS_ENABLED = booleanPreferencesKey("planned_reminders_enabled")
            private val BUDGET_ALERTS_ENABLED = booleanPreferencesKey("budget_alerts_enabled")
            private val DAILY_EXPENSE_REMINDER_ENABLED = booleanPreferencesKey("daily_expense_reminder_enabled")
            private val DEBT_REMINDERS_ENABLED = booleanPreferencesKey("debt_reminders_enabled")
            private val CREDIT_CARD_REMINDERS_ENABLED = booleanPreferencesKey("credit_card_reminders_enabled")
            private val DAILY_EXPENSE_REMINDER_TIME = stringPreferencesKey("daily_expense_reminder_time")
            private val QUIET_HOURS_START = stringPreferencesKey("quiet_hours_start")
            private val QUIET_HOURS_END = stringPreferencesKey("quiet_hours_end")
            private val BACKUP_PASSPHRASE = stringPreferencesKey("backup_passphrase_keystore_wrapped")
            private val SMS_INBOX_ENABLED = booleanPreferencesKey("sms_inbox_enabled")
            private val NOTIFICATION_INBOX_ENABLED = booleanPreferencesKey("notification_inbox_enabled")
            private const val LEARNED_PAYEE_PREFIX = "learned_payee_"

            private fun String?.toLocalTimeOrDefault(default: LocalTime): LocalTime =
                this?.let { runCatching { LocalTime.parse(it) }.getOrNull() } ?: default

            private fun pinKey(code: String): Preferences.Key<String> = stringPreferencesKey("fx_pin_$code")

            private val defaultCurrencies =
                listOf(
                    CurrencyEntity("EGP", "Egyptian pound", "E£", 2, true),
                    CurrencyEntity("USD", "US dollar", "$", 2, true),
                    CurrencyEntity("EUR", "Euro", "€", 2, true),
                    CurrencyEntity("GBP", "Pound sterling", "£", 2, true),
                    CurrencyEntity("SAR", "Saudi riyal", "ر.س", 2, true),
                    CurrencyEntity("AED", "UAE dirham", "د.إ", 2, true),
                    CurrencyEntity("KWD", "Kuwaiti dinar", "د.ك", 3, true),
                    CurrencyEntity("QAR", "Qatari riyal", "ر.ق", 2, true),
                    CurrencyEntity("CHF", "Swiss franc", "CHF", 2, true),
                    CurrencyEntity("JPY", "Japanese yen", "¥", 0, true),
                    CurrencyEntity("CAD", "Canadian dollar", "CA$", 2, true),
                    CurrencyEntity("AUD", "Australian dollar", "A$", 2, true),
                    CurrencyEntity("CNY", "Chinese yuan", "¥", 2, true),
                )
            private val defaultCategories =
                buildList {
                    add(CategoryEntity(UNCATEGORIZED_ID, name = "Uncategorized", icon = "inbox", color = "#64748B", kind = "EXPENSE"))
                    addExpenseBranch(
                        "food-drinks",
                        "Food & Drinks",
                        listOf(
                            "groceries" to "Groceries",
                            "restaurants" to "Restaurants & fast food",
                            "cafes" to "Cafés & drinks",
                            "delivery" to "Delivery",
                            "snacks" to "Snacks",
                        ),
                    )
                    addExpenseBranch(
                        "shopping",
                        "Shopping",
                        listOf(
                            "clothes" to "Clothes & shoes",
                            "electronics" to "Electronics & accessories",
                            "pharmacy" to "Pharmacy",
                            "beauty" to "Health & beauty",
                            "home-garden" to "Home & garden",
                            "gifts" to "Gifts",
                            "jewelry" to "Jewelry & accessories",
                            "kids" to "Kids",
                            "pets" to "Pets",
                            "stationery" to "Stationery & tools",
                            "shopping-other" to "Other",
                        ),
                    )
                    addExpenseBranch(
                        "housing",
                        "Housing",
                        listOf(
                            "rent" to "Rent",
                            "utilities" to "Electricity, water & gas",
                            "maintenance" to "Maintenance & repairs",
                            "furniture" to "Furniture & appliances",
                            "housing-insurance" to "Insurance",
                            "housing-services" to "Services",
                        ),
                    )
                    addExpenseBranch(
                        "transportation",
                        "Transportation",
                        listOf(
                            "taxi" to "Taxi & ride-hailing",
                            "public-transport" to "Public transport",
                            "long-distance" to "Long distance",
                            "business-trips" to "Business trips",
                        ),
                    )
                    addExpenseBranch(
                        "vehicle",
                        "Vehicle",
                        listOf(
                            "fuel" to "Fuel",
                            "parking" to "Parking & tolls",
                            "vehicle-maintenance" to "Maintenance",
                            "vehicle-insurance" to "Insurance & licensing",
                            "rental" to "Rental & leasing",
                        ),
                    )
                    addExpenseBranch(
                        "life-entertainment",
                        "Life & Entertainment",
                        listOf(
                            "subscriptions" to "Subscriptions",
                            "sports" to "Sports & fitness",
                            "hobbies" to "Hobbies",
                            "events" to "Events & culture",
                            "trips" to "Trips & hotels",
                            "education" to "Education & courses",
                            "health-care" to "Health care & doctor",
                            "charity" to "Charity & gifts",
                            "zakat" to "Zakat & sadaqah",
                            "life-events" to "Life events",
                            "alcohol" to "Alcohol & tobacco",
                        ),
                    )
                    addExpenseBranch(
                        "communication-pc",
                        "Communication & PC",
                        listOf(
                            "internet" to "Internet",
                            "mobile" to "Mobile credit & packages",
                            "software" to "Software & apps",
                            "postal" to "Postal",
                        ),
                    )
                    addExpenseBranch(
                        "financial-expenses",
                        "Financial expenses",
                        listOf(
                            "fees" to "Fees & charges",
                            "loan-interest" to "Loan interest & installments",
                            "taxes" to "Taxes",
                            "fines" to "Fines",
                            "financial-insurance" to "Insurance",
                            "advisory" to "Advisory",
                        ),
                    )
                    add(CategoryEntity("others", name = "Others", icon = "folder", color = "#64748B", kind = "EXPENSE", sortOrder = size))
                    listOf(
                        "salary" to "Salary & wages",
                        "freelance" to "Freelance & side income",
                        "business" to "Business",
                        "income-gifts" to "Gifts received",
                        "refunds" to "Refunds & cashback",
                        "interest" to "Interest & dividends",
                        "rental-income" to "Rental income",
                        "sale" to "Sale of items",
                        "other-income" to "Other income",
                    ).forEach { (id, name) ->
                        add(CategoryEntity(id, name = name, icon = "payments", color = "#10B981", kind = "INCOME", sortOrder = size))
                    }
                }

            private fun MutableList<CategoryEntity>.addExpenseBranch(
                id: String,
                name: String,
                children: List<Pair<String, String>>,
            ) {
                add(CategoryEntity(id, name = name, icon = "folder", color = "#F2B84B", kind = "EXPENSE", sortOrder = size))
                children.forEach { (childId, childName) ->
                    add(CategoryEntity(childId, id, childName, "tag", "#F2B84B", "EXPENSE", childId == "loan-interest", sortOrder = size))
                }
            }
        }
    }

/** What an edit did, enough for [MizanRepository.undoReplace] to take it back. */
data class RecordEdit(
    val previousId: String,
    val newId: String,
    val feeId: String? = null,
)

enum class RestoreRefusal { REPLACED_ORIGINAL, OVER_REPAYMENT }

/** A record cannot come back from Trash: it is edit history, or restoring it would repay a debt more than once. */
class RestoreRefusedException(
    val reason: RestoreRefusal,
) : IllegalStateException("Record cannot be restored: $reason")
