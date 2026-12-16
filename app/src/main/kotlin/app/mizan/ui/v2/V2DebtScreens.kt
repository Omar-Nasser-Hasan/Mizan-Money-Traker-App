// Copyright (c) 2026 Mizan contributors
@file:Suppress("ktlint:standard:function-naming", "ktlint:standard:max-line-length")

package app.mizan.ui.v2

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.mizan.R
import app.mizan.data.db.CurrencyEntity
import app.mizan.data.db.DebtEntity
import app.mizan.data.repository.DeletedDebtUndo
import app.mizan.data.repository.MizanRepository
import app.mizan.domain.ledger.EntryAmount
import app.mizan.domain.ledger.EntryCalculator
import app.mizan.domain.ledger.PaymentType
import app.mizan.domain.plan.DebtBalance
import app.mizan.ui.v2.theme.Mizan
import app.mizan.ui.v2.theme.MizanSpace
import app.mizan.ui.v2.theme.MizanType
import app.mizan.worker.PlanningReminderScheduler
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

@Composable
fun V2DebtsScreen(
    repository: MizanRepository,
    hideAmounts: Boolean,
    onNavigate: (V2Route) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val debts by remember(repository) { repository.observeAllDebts() }.collectAsStateWithLifecycle(emptyList())
    val repayments by remember(repository) { repository.observeDebtRepaymentTotals() }.collectAsStateWithLifecycle(emptyList())
    val currencies by remember(repository) { repository.observeCurrencies() }.collectAsStateWithLifecycle(emptyList())
    val rates by remember(repository) { repository.observeLatestFxRates() }.collectAsStateWithLifecycle(emptyList())
    val accounts by remember(repository) { repository.observeAccounts() }.collectAsStateWithLifecycle(emptyList())
    val balances by remember(repository) { repository.observeAllAccountBalances() }.collectAsStateWithLifecycle(emptyList())
    val today = LocalDate.now(ZoneId.of("Africa/Cairo"))
    val totals = repayments.associate { it.debtId to it.repaidMinor }
    val cardData = debts.map { GoalDebtCalculations.debt(it, totals[it.id] ?: 0L, today) }
    val owed =
        cardData.filter { it.debt.status == "ACTIVE" && it.debt.direction == "LENT" }.sumOf {
            GoalDebtCalculations.convertEgp(it.balance.outstandingMinor, it.debt.currency, currencies, rates)
        }
    val owing =
        cardData.filter { it.debt.status == "ACTIVE" && it.debt.direction == "BORROWED" }.sumOf {
            GoalDebtCalculations.convertEgp(it.balance.outstandingMinor, it.debt.currency, currencies, rates)
        }
    var tab by rememberSaveable { mutableStateOf("ACTIVE") }
    var repaymentDebtId by remember { mutableStateOf<String?>(null) }
    val rows =
        cardData.filter {
            it.debt.status != "DELETED" &&
                if (tab == "ACTIVE") it.debt.status == "ACTIVE" else it.debt.status != "ACTIVE"
        }
    val owedRows = rows.filter { it.debt.direction == "LENT" }
    val owingRows = rows.filter { it.debt.direction == "BORROWED" }
    Column(Modifier.fillMaxSize()) {
        Segmented(
            listOf(
                stringResource(R.string.home_budgets),
                stringResource(R.string.stats_waterfall_planned),
                stringResource(R.string.debt_goals),
                stringResource(R.string.debt_debts),
            ),
            3,
            { index ->
                onNavigate(
                    if (index ==
                        0
                    ) {
                        V2Route.Budgets
                    } else if (index ==
                        1
                    ) {
                        V2Route.PlannedPayments
                    } else if (index ==
                        2
                    ) {
                        V2Route.Goals
                    } else {
                        V2Route.Debts
                    },
                )
            },
            Modifier.padding(horizontal = MizanSpace.screen, vertical = 8.dp),
        )
        Segmented(
            listOf(stringResource(R.string.debt_active), stringResource(R.string.debt_closed)),
            if (tab ==
                "ACTIVE"
            ) {
                0
            } else {
                1
            },
            { tab = if (it == 0) "ACTIVE" else "CLOSED" },
            Modifier.padding(horizontal = MizanSpace.screen),
        )
        LazyColumn(
            Modifier.weight(1f).padding(horizontal = MizanSpace.screen),
            verticalArrangement = Arrangement.spacedBy(MizanSpace.inCard),
            contentPadding =
                androidx.compose.foundation.layout
                    .PaddingValues(vertical = 12.dp),
        ) {
            item {
                ListCard(Modifier.fillMaxWidth()) {
                    Row(Modifier.fillMaxWidth().padding(18.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(stringResource(R.string.p15_receivables), style = MizanType.labelCaps)
                            AmountText(owed, "EGP", hideAmounts = hideAmounts, textStyle = MizanType.section)
                        }
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(stringResource(R.string.p15_payables), style = MizanType.labelCaps)
                            AmountText(owing, "EGP", hideAmounts = hideAmounts, textStyle = MizanType.section)
                        }
                    }
                }
            }
            item { Text(stringResource(R.string.debt_owed_to_you_records, owedRows.size), style = MizanType.section) }
            if (owedRows.isEmpty()) {
                item {
                    ListCard(
                        Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            stringResource(R.string.debt_nothing_is_owed_to_you_right),
                            Modifier.padding(18.dp),
                            style = MizanType.bodySmall,
                        )
                    }
                }
            }
            items(owedRows, key = { it.debt.id }) { row ->
                V2DebtCard(
                    row,
                    currencies.firstOrNull { it.code == row.debt.currency }?.decimals ?: return@items,
                    hideAmounts,
                    onEdit = { onNavigate(V2Route.EditDebt(row.debt.id)) },
                    onRepay = {
                        repaymentDebtId =
                            row.debt.id
                    },
                    onRemind = { PlanningReminderScheduler.remindDebt(context, row.debt.id) },
                )
            }
            item { Text(stringResource(R.string.debt_you_owe_records, owingRows.size), style = MizanType.section) }
            if (owingRows.isEmpty()) {
                item {
                    ListCard(
                        Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            stringResource(R.string.debt_nothing_borrowed_right_now),
                            Modifier.padding(18.dp),
                            style = MizanType.bodySmall,
                        )
                    }
                }
            }
            items(owingRows, key = { it.debt.id }) { row ->
                V2DebtCard(
                    row,
                    currencies.firstOrNull { it.code == row.debt.currency }?.decimals ?: return@items,
                    hideAmounts,
                    onEdit = { onNavigate(V2Route.EditDebt(row.debt.id)) },
                    onRepay = {
                        repaymentDebtId =
                            row.debt.id
                    },
                    onRemind = { PlanningReminderScheduler.remindDebt(context, row.debt.id) },
                )
            }
        }
    }
    repaymentDebtId?.let { id ->
        val debt = debts.firstOrNull { it.id == id }
        val decimals = currencies.firstOrNull { it.code == debt?.currency }?.decimals
        if (debt != null && decimals != null) {
            val accountOptions = accounts.filter { account -> balances.any { it.accountId == account.id && it.currency == debt.currency } }
            var amount by rememberSaveable(id) { mutableStateOf("") }
            var date by rememberSaveable(id) { mutableStateOf(today.toString()) }
            var accountId by rememberSaveable(id) { mutableStateOf(debt.accountId) }
            var paymentType by rememberSaveable(id) { mutableStateOf(PaymentType.CASH) }
            val amountResult = debtAmount(amount, debt.currency, currencies)
            val minor = (amountResult as? EntryAmount.Valid)?.minor ?: 0L
            BottomSheet(onDismissRequest = { repaymentDebtId = null }) {
                Text(stringResource(R.string.debt_add_repayment, debt.person), style = MizanType.section)
                Text(stringResource(R.string.debt_remaining), style = MizanType.bodySmall)
                AmountText((debt.principalMinor - (totals[id] ?: 0L)).coerceAtLeast(0L), debt.currency, hideAmounts = hideAmounts)
                Field(
                    amount,
                    { amount = it },
                    stringResource(R.string.debt_amount, debt.currency),
                    errorText = amountInputError(amountResult, debt.currency, decimals),
                    masked = hideAmounts,
                )
                Field(date, { date = it }, stringResource(R.string.debt_date_yyyy_mm_dd))
                Text(stringResource(R.string.p13_account), style = MizanType.labelCaps)
                accountOptions.forEach { account ->
                    val bucket = balances.first { it.accountId == account.id && it.currency == debt.currency }
                    FilterChip(
                        "${account.name} · ${
                            amountLabel(bucket.openingMinor + bucket.entryMinor, debt.currency, AmountStyle.NEUTRAL, hideAmounts)
                        }",
                        accountId == account.id,
                        { accountId = account.id },
                    )
                }
                Text(cashMoveLabel(debt.direction), style = MizanType.labelCaps)
                ChipRow {
                    listOf(PaymentType.CASH, PaymentType.BANK_TRANSFER).forEach { option ->
                        FilterChip(paymentLabel(option), paymentType == option, { paymentType = option })
                    }
                }
                MizanButton(
                    stringResource(R.string.debt_post_repayment),
                    {
                        if (minor in 1..(debt.principalMinor - (totals[id] ?: 0L)).coerceAtLeast(0L) &&
                            runCatching { LocalDate.parse(date) }.isSuccess &&
                            accountId.isNotBlank()
                        ) {
                            scope.launch {
                                repository.repayDebt(id, minor, accountId, LocalDate.parse(date), paymentType)
                                repaymentDebtId = null
                            }
                        }
                    },
                    Modifier.fillMaxWidth(),
                    enabled =
                        minor in 1..(debt.principalMinor - (totals[id] ?: 0L)).coerceAtLeast(0L) && accountId.isNotBlank(),
                )
            }
        }
    }
}

@Composable
fun V2DebtForm(
    repository: MizanRepository,
    debtId: String?,
    onSaved: () -> Unit,
    onBack: () -> Unit,
    hideAmounts: Boolean = false,
    onDeleted: (DeletedDebtUndo) -> Unit,
) {
    val accounts by remember(repository) { repository.observeAccounts() }.collectAsStateWithLifecycle(emptyList())
    val currencies by remember(repository) { repository.observeCurrencies() }.collectAsStateWithLifecycle(emptyList())
    val debts by remember(repository) { repository.observeAllDebts() }.collectAsStateWithLifecycle(emptyList())
    val balances by remember(repository) { repository.observeAllAccountBalances() }.collectAsStateWithLifecycle(emptyList())
    val scope = rememberCoroutineScope()
    var direction by rememberSaveable(debtId) { mutableStateOf("LENT") }
    var person by rememberSaveable(debtId) { mutableStateOf("") }
    var principal by rememberSaveable(debtId) { mutableStateOf("") }
    var currency by rememberSaveable(debtId) { mutableStateOf("EGP") }
    var accountId by rememberSaveable(debtId) { mutableStateOf("") }
    var paymentType by rememberSaveable(debtId) { mutableStateOf(PaymentType.CASH) }
    var openedAt by rememberSaveable(debtId) { mutableStateOf(LocalDate.now(ZoneId.of("Africa/Cairo")).toString()) }
    var dueDate by rememberSaveable(debtId) { mutableStateOf("") }
    var note by rememberSaveable(debtId) { mutableStateOf("") }
    var status by rememberSaveable(debtId) { mutableStateOf("ACTIVE") }
    var confirmDelete by rememberSaveable(debtId) { mutableStateOf(false) }
    var loaded by rememberSaveable(debtId) { mutableStateOf(debtId == null) }
    var deleting by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    // The stored amount cannot be shown until its currency's decimals are known.
    LaunchedEffect(debtId, currencies.isEmpty()) {
        if (loaded || currencies.isEmpty()) return@LaunchedEffect
        val existing = debtId?.let { repository.debt(it) } ?: return@LaunchedEffect
        val existingDecimals = currencies.firstOrNull { it.code == existing.currency }?.decimals ?: return@LaunchedEffect
        direction = existing.direction
        person = existing.person
        principal = BigDecimal.valueOf(existing.principalMinor, existingDecimals).toPlainString()
        currency = existing.currency
        accountId = existing.accountId
        openedAt = existing.openedAt
        dueDate = existing.dueDate.orEmpty()
        note = existing.note
        status = existing.status
        paymentType = runCatching { PaymentType.valueOf(existing.paymentType) }.getOrDefault(PaymentType.CASH)
        loaded = true
    }
    LaunchedEffect(accounts) { if (accountId.isBlank()) accountId = accounts.firstOrNull()?.id.orEmpty() }
    val decimals = currencies.firstOrNull { it.code == currency }?.decimals
    val settlementAccounts = accounts.filter { account -> balances.any { it.accountId == account.id && it.currency == currency } }
    LaunchedEffect(currency, settlementAccounts) {
        if (settlementAccounts.none { it.id == accountId }) {
            accountId =
                settlementAccounts.firstOrNull()?.id.orEmpty()
        }
    }
    val principalResult = debtAmount(principal, currency, currencies)
    val amountMinor = (principalResult as? EntryAmount.Valid)?.minor ?: 0L
    Column(Modifier.fillMaxSize()) {
        LazyColumn(
            Modifier.weight(1f).fillMaxWidth().padding(horizontal = MizanSpace.screen),
            verticalArrangement = Arrangement.spacedBy(MizanSpace.inCard),
            contentPadding =
                androidx.compose.foundation.layout
                    .PaddingValues(vertical = 12.dp),
        ) {
            item {
                Segmented(
                    listOf(stringResource(R.string.debt_i_lent), stringResource(R.string.debt_i_borrowed)),
                    if (direction ==
                        "LENT"
                    ) {
                        0
                    } else {
                        1
                    },
                    { direction = if (it == 0) "LENT" else "BORROWED" },
                )
            }
            item {
                Field(person, { person = it }, stringResource(R.string.debt_counterparty))
                val suggestions =
                    debts
                        .map { it.person }
                        .filter(String::isNotBlank)
                        .distinct()
                        .filterNot { it.equals(person, true) }
                        .take(8)
                if (suggestions.isNotEmpty()) {
                    Text(stringResource(R.string.debt_suggestions), style = MizanType.labelCaps)
                    ChipRow { suggestions.forEach { FilterChip(it, false, { person = it }) } }
                }
            }
            item {
                Field(
                    principal,
                    { principal = it },
                    stringResource(if (direction == "LENT") R.string.debt_amount_lent else R.string.debt_amount_borrowed),
                    errorText = decimals?.let { amountInputError(principalResult, currency, it) },
                    masked = hideAmounts,
                )
                Text(stringResource(R.string.p13_currency), style = MizanType.labelCaps)
                ChipRow {
                    currencies.filter { it.enabled }.sortedBy { it.code == "EGP" }.forEach { item ->
                        FilterChip(
                            item.code,
                            currency == item.code,
                            { currency = item.code },
                        )
                    }
                }
            }
            item {
                Text(cashMoveLabel(direction), style = MizanType.labelCaps)
                ChipRow {
                    listOf(PaymentType.CASH, PaymentType.BANK_TRANSFER).forEach { option ->
                        FilterChip(paymentLabel(option), paymentType == option, { paymentType = option })
                    }
                }
                Text(stringResource(R.string.debt_settlement_account), style = MizanType.labelCaps)
                if (settlementAccounts.isEmpty()) {
                    Text(
                        stringResource(R.string.debt_add_a_bucket_to_an_account, currency),
                        style = MizanType.bodySmall,
                    )
                }
                settlementAccounts.forEach { account ->
                    val balance = balances.first { it.accountId == account.id && it.currency == currency }
                    val shown =
                        if (decimals == null) {
                            ""
                        } else {
                            amountLabel(balance.openingMinor + balance.entryMinor, currency, AmountStyle.NEUTRAL, hideAmounts)
                        }
                    val label = "${account.name} · $shown"
                    FilterChip(label, accountId == account.id, { accountId = account.id })
                }
            }
            item {
                Field(openedAt, { openedAt = it }, stringResource(R.string.debt_date_yyyy_mm_dd))
                Field(dueDate, { dueDate = it }, stringResource(R.string.debt_due_date_optional))
                Field(note, {
                    note =
                        it
                }, stringResource(R.string.p13_note), singleLine = false)
            }
            item {
                Text(
                    stringResource(R.string.debt_lending_moves_cash_out_of_the),
                    style = MizanType.bodySmall,
                )
            }
        }
        FormActionBar {
            MizanButton(
                if (debtId == null) stringResource(R.string.debt_save_debt) else stringResource(R.string.asset_save_changes),
                {
                    if (person.isBlank() || amountMinor <= 0 || accountId.isBlank() ||
                        runCatching {
                            LocalDate.parse(
                                openedAt,
                            )
                        }.isFailure ||
                        (dueDate.isNotBlank() && runCatching { LocalDate.parse(dueDate) }.isFailure)
                    ) {
                        return@MizanButton
                    }
                    if (saving) return@MizanButton
                    // Set before the coroutine starts, so a second tap in the same frame cannot save the debt twice.
                    saving = true
                    scope.launch {
                        repository.saveDebt(
                            DebtEntity(
                                debtId ?: UUID.randomUUID().toString(),
                                person.trim(),
                                direction,
                                currency,
                                accountId,
                                amountMinor,
                                openedAt,
                                dueDate.takeIf(String::isNotBlank),
                                note.trim(),
                                status,
                                paymentType = paymentType.name,
                            ),
                        )
                        onSaved()
                    }
                },
                Modifier.fillMaxWidth(),
                enabled =
                    loaded && !deleting && !saving && person.isNotBlank() && amountMinor > 0 && accountId.isNotBlank() &&
                        settlementAccounts.any { it.id == accountId },
            )
            MizanButton(stringResource(R.string.p13_cancel), onBack, Modifier.fillMaxWidth(), MizanButtonKind.Ghost)
            if (debtId != null) {
                // Delete sits apart from Save and Cancel so a slip of the thumb cannot reach it.
                Spacer(Modifier.height(16.dp))
                MizanButton(
                    stringResource(R.string.debt_delete),
                    { confirmDelete = true },
                    Modifier.fillMaxWidth(),
                    MizanButtonKind.Danger,
                    enabled = !deleting,
                )
            }
        }
    }
    if (confirmDelete && debtId != null) {
        fun delete(keepRecords: Boolean) {
            confirmDelete = false
            // Save stays disabled from here on: the form closes as soon as the debt is deleted.
            deleting = true
            scope.launch {
                val undo = repository.deleteDebt(debtId, keepRecords)
                if (undo == null) onBack() else onDeleted(undo)
            }
        }
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.debt_delete_title)) },
            text = { Text(stringResource(R.string.debt_delete_message)) },
            confirmButton = {
                Column(horizontalAlignment = Alignment.End) {
                    TextButton(onClick = { delete(false) }) { Text(stringResource(R.string.debt_delete_with_records)) }
                    TextButton(onClick = { delete(true) }) { Text(stringResource(R.string.debt_delete_keep_records)) }
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.debt_keep)) }
            },
        )
    }
}

@Composable
private fun cashMoveLabel(direction: String) =
    stringResource(if (direction == "LENT") R.string.debt_paid_from else R.string.debt_received_into)

@Composable
private fun paymentLabel(option: PaymentType) =
    stringResource(if (option == PaymentType.CASH) R.string.trade_method_cash else R.string.trade_method_bank)

@Composable
private fun V2DebtCard(
    row: DebtCardData,
    decimals: Int,
    hideAmounts: Boolean,
    onEdit: () -> Unit,
    onRepay: () -> Unit,
    onRemind: () -> Unit,
) {
    ListCard(Modifier.fillMaxWidth().clickable(onClick = onEdit)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Column(Modifier.weight(1f)) {
                    Text(row.debt.person, style = MizanType.section)
                    Text(
                        if (row.debt.direction ==
                            "LENT"
                        ) {
                            stringResource(R.string.debt_i_lent)
                        } else {
                            stringResource(R.string.debt_i_borrowed)
                        },
                        style = MizanType.bodySmall,
                    )
                }
                if (row.overdue &&
                    row.debt.status == "ACTIVE"
                ) {
                    Text(stringResource(R.string.debt_overdue), color = Mizan.colors.warning, style = MizanType.labelCaps)
                }
            }
            if (row.debt.note.isNotBlank()) Text(row.debt.note, style = MizanType.bodySmall)
            row.debt.dueDate?.let { Text(stringResource(R.string.debt_due, it), style = MizanType.bodySmall) }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(stringResource(R.string.debt_remaining), style = MizanType.bodySmall)
                AmountText(row.balance.outstandingMinor, row.debt.currency, hideAmounts = hideAmounts)
            }
            ProgressBar(if (row.debt.principalMinor > 0L) row.balance.repaymentsMinor.toFloat() / row.debt.principalMinor else 1f)
            Text(
                stringResource(
                    R.string.debt_repaid_remaining,
                    amountLabel(row.balance.repaymentsMinor, row.debt.currency, AmountStyle.NEUTRAL, hideAmounts),
                    amountLabel(row.balance.outstandingMinor, row.debt.currency, AmountStyle.NEUTRAL, hideAmounts),
                ),
                style = MizanType.bodySmall,
            )
            if (row.debt.status == "ACTIVE") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MizanButton(stringResource(R.string.debt_add_repayment_2), onRepay, Modifier.weight(1f))
                    MizanButton(stringResource(R.string.debt_remind), onRemind, Modifier.weight(1f), MizanButtonKind.Ghost)
                }
            }
        }
    }
}

/** Nothing is read until the currency's decimals are loaded. */
private fun debtAmount(
    text: String,
    currency: String,
    currencies: List<CurrencyEntity>,
): EntryAmount =
    currencies.firstOrNull { it.code == currency }?.let { EntryCalculator.parse(text, it.decimals) }
        ?: EntryAmount.Invalid(EntryAmount.Error.EMPTY)
