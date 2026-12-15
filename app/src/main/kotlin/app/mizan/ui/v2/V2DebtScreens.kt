// Copyright (c) 2026 Mizan contributors
@file:Suppress("ktlint:standard:function-naming", "ktlint:standard:max-line-length")

package app.mizan.ui.v2

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
        MzSegmented(listOf("Budgets", "Planned", "Goals", "Debts"), 3, { index ->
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
        }, Modifier.padding(horizontal = MzSpacing.sideMargin, vertical = 8.dp))
        MzSegmented(
            listOf("Active", "Closed"),
            if (tab ==
                "ACTIVE"
            ) {
                0
            } else {
                1
            },
            { tab = if (it == 0) "ACTIVE" else "CLOSED" },
            Modifier.padding(horizontal = MzSpacing.sideMargin),
        )
        LazyColumn(
            Modifier.weight(1f).padding(horizontal = MzSpacing.sideMargin),
            verticalArrangement = Arrangement.spacedBy(MzSpacing.gutter),
            contentPadding =
                androidx.compose.foundation.layout
                    .PaddingValues(vertical = 12.dp),
        ) {
            item {
                MzCard(Modifier.fillMaxWidth()) {
                    Row(Modifier.fillMaxWidth().padding(18.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("You are owed", style = MzTypography.labelCaps)
                            AmountText(owed, "EGP", hideAmounts = hideAmounts, textStyle = MzTypography.title)
                        }
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("You owe", style = MzTypography.labelCaps)
                            AmountText(owing, "EGP", hideAmounts = hideAmounts, textStyle = MzTypography.title)
                        }
                    }
                }
            }
            item { Text("Owed to you · ${owedRows.size} records", style = MzTypography.title) }
            if (owedRows.isEmpty()) {
                item {
                    MzCard(
                        Modifier.fillMaxWidth(),
                    ) { Text("Nothing is owed to you right now", Modifier.padding(18.dp), style = MzTypography.bodySmall) }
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
            item { Text("You owe · ${owingRows.size} records", style = MzTypography.title) }
            if (owingRows.isEmpty()) {
                item {
                    MzCard(
                        Modifier.fillMaxWidth(),
                    ) { Text("Nothing borrowed right now", Modifier.padding(18.dp), style = MzTypography.bodySmall) }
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
            MzSheet(onDismissRequest = { repaymentDebtId = null }) {
                Text("Add repayment · ${debt.person}", style = MzTypography.title)
                Text("Remaining", style = MzTypography.bodySmall)
                AmountText((debt.principalMinor - (totals[id] ?: 0L)).coerceAtLeast(0L), debt.currency, hideAmounts = hideAmounts)
                MzInput(
                    amount,
                    { amount = it },
                    "Amount (${debt.currency})",
                    errorText = amountInputError(amountResult, debt.currency, decimals),
                    masked = hideAmounts,
                )
                MzInput(date, { date = it }, "Date (YYYY-MM-DD)")
                Text("Account", style = MzTypography.labelCaps)
                accountOptions.forEach { account ->
                    val bucket = balances.first { it.accountId == account.id && it.currency == debt.currency }
                    MzChip(
                        "${account.name} · ${if (hideAmounts) {
                            "••••••"
                        } else {
                            accountBalance(
                                bucket.openingMinor,
                                bucket.entryMinor,
                                decimals,
                            )
                        }} ${debt.currency}",
                        accountId == account.id,
                        { accountId = account.id },
                    )
                }
                Text(cashMoveLabel(debt.direction), style = MzTypography.labelCaps)
                MzChipRow {
                    listOf(PaymentType.CASH, PaymentType.BANK_TRANSFER).forEach { option ->
                        MzChip(paymentLabel(option), paymentType == option, { paymentType = option })
                    }
                }
                MzButton(
                    "Post repayment",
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
            Modifier.weight(1f).fillMaxWidth().padding(horizontal = MzSpacing.sideMargin),
            verticalArrangement = Arrangement.spacedBy(MzSpacing.gutter),
            contentPadding =
                androidx.compose.foundation.layout
                    .PaddingValues(vertical = 12.dp),
        ) {
            item {
                MzSegmented(
                    listOf("I lent", "I borrowed"),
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
                MzInput(person, { person = it }, "Counterparty")
                val suggestions =
                    debts
                        .map { it.person }
                        .filter(String::isNotBlank)
                        .distinct()
                        .filterNot { it.equals(person, true) }
                        .take(8)
                if (suggestions.isNotEmpty()) {
                    Text("Suggestions", style = MzTypography.labelCaps)
                    MzChipRow { suggestions.forEach { MzChip(it, false, { person = it }) } }
                }
            }
            item {
                MzInput(
                    principal,
                    { principal = it },
                    stringResource(if (direction == "LENT") R.string.debt_amount_lent else R.string.debt_amount_borrowed),
                    errorText = decimals?.let { amountInputError(principalResult, currency, it) },
                    masked = hideAmounts,
                )
                Text("Currency", style = MzTypography.labelCaps)
                MzChipRow {
                    currencies.filter { it.enabled }.sortedBy { it.code == "EGP" }.forEach { item ->
                        MzChip(
                            item.code,
                            currency == item.code,
                            { currency = item.code },
                        )
                    }
                }
            }
            item {
                Text(cashMoveLabel(direction), style = MzTypography.labelCaps)
                MzChipRow {
                    listOf(PaymentType.CASH, PaymentType.BANK_TRANSFER).forEach { option ->
                        MzChip(paymentLabel(option), paymentType == option, { paymentType = option })
                    }
                }
                Text("Settlement account", style = MzTypography.labelCaps)
                if (settlementAccounts.isEmpty()) {
                    Text(
                        "Add a $currency bucket to an account before creating this debt.",
                        style = MzTypography.bodySmall,
                    )
                }
                settlementAccounts.forEach { account ->
                    val balance = balances.first { it.accountId == account.id && it.currency == currency }
                    val shown = decimals?.let { accountBalance(balance.openingMinor, balance.entryMinor, it) }.orEmpty()
                    val label = "${account.name} · $shown $currency"
                    MzChip(label, accountId == account.id, { accountId = account.id })
                }
            }
            item {
                MzInput(openedAt, { openedAt = it }, "Date (YYYY-MM-DD)")
                MzInput(dueDate, { dueDate = it }, "Due date (optional)")
                MzInput(note, {
                    note =
                        it
                }, "Note", singleLine = false)
            }
            item {
                Text(
                    "Lending moves cash out of the account and creates something owed to you. It isn't an expense.",
                    style = MzTypography.bodySmall,
                )
            }
        }
        MzActionBar {
            MzButton(
                if (debtId == null) "Save debt" else "Save changes",
                {
                    if (person.isBlank() || amountMinor <= 0 || accountId.isBlank() ||
                        runCatching {
                            LocalDate.parse(
                                openedAt,
                            )
                        }.isFailure ||
                        (dueDate.isNotBlank() && runCatching { LocalDate.parse(dueDate) }.isFailure)
                    ) {
                        return@MzButton
                    }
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
                    loaded && !deleting && person.isNotBlank() && amountMinor > 0 && accountId.isNotBlank() &&
                        settlementAccounts.any { it.id == accountId },
            )
            if (debtId != null) {
                MzButton(
                    stringResource(R.string.debt_delete),
                    { confirmDelete = true },
                    Modifier.fillMaxWidth(),
                    MzButtonStyle.GHOST,
                )
            }
            MzButton("Cancel", onBack, Modifier.fillMaxWidth(), MzButtonStyle.GHOST)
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
    MzCard(Modifier.fillMaxWidth().clickable(onClick = onEdit)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Column(Modifier.weight(1f)) {
                    Text(row.debt.person, style = MzTypography.title)
                    Text(if (row.debt.direction == "LENT") "I lent" else "I borrowed", style = MzTypography.bodySmall)
                }
                if (row.overdue &&
                    row.debt.status == "ACTIVE"
                ) {
                    Text("Overdue", color = LocalMzTokens.current.warning, style = MzTypography.labelCaps)
                }
            }
            if (row.debt.note.isNotBlank()) Text(row.debt.note, style = MzTypography.bodySmall)
            row.debt.dueDate?.let { Text("Due $it", style = MzTypography.bodySmall) }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Remaining", style = MzTypography.bodySmall)
                AmountText(row.balance.outstandingMinor, row.debt.currency, hideAmounts = hideAmounts)
            }
            MzBudgetBar(if (row.debt.principalMinor > 0L) row.balance.repaymentsMinor.toFloat() / row.debt.principalMinor else 1f)
            Text(
                if (hideAmounts) {
                    "•••••• ${row.debt.currency} repaid · •••••• remaining"
                } else {
                    "${row.balance.repaymentsMinor.toBigDecimal().movePointLeft(
                        decimals,
                    ).toPlainString()} ${row.debt.currency} repaid · ${row.balance.outstandingMinor.toBigDecimal().movePointLeft(
                        decimals,
                    ).toPlainString()} remaining"
                },
                style = MzTypography.bodySmall,
            )
            if (row.debt.status == "ACTIVE") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MzButton("Add repayment", onRepay, Modifier.weight(1f))
                    MzButton("Remind", onRemind, Modifier.weight(1f), MzButtonStyle.GHOST)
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

private fun accountBalance(
    openingMinor: Long,
    entryMinor: Long,
    decimals: Int,
): String = BigDecimal.valueOf(openingMinor + entryMinor, decimals).toPlainString()
