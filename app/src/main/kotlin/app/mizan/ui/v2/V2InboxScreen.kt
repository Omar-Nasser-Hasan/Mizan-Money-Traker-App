// Copyright (c) 2026 Mizan contributors
@file:Suppress("ktlint:standard:function-naming")

package app.mizan.ui.v2

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.mizan.R
import app.mizan.data.db.AccountEntity
import app.mizan.data.db.InboxDraftEntity
import app.mizan.data.repository.MizanRepository
import app.mizan.ui.v2.theme.Mizan
import app.mizan.ui.v2.theme.MizanSpace
import app.mizan.ui.v2.theme.MizanType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant

@Composable
fun V2InboxScreen(
    repository: MizanRepository,
    hideAmounts: Boolean,
    lastAccountId: String?,
    onConfirm: (InboxDraftEntity) -> Unit,
    onEdit: (String) -> Unit,
    onBack: () -> Unit,
) {
    val drafts by remember(repository) { repository.observeInboxDrafts() }.collectAsStateWithLifecycle(emptyList())
    val accounts by remember(repository) { repository.observeAccounts() }.collectAsStateWithLifecycle(emptyList())
    val expenses by remember(repository, "EXPENSE") { repository.observeCategories("EXPENSE") }.collectAsStateWithLifecycle(emptyList())
    val incomes by remember(repository, "INCOME") { repository.observeCategories("INCOME") }.collectAsStateWithLifecycle(emptyList())
    val learnedCategories by remember(repository) { repository.observeLearnedPayeeCategories() }.collectAsStateWithLifecycle(emptyMap())
    val categoryNames = remember(expenses, incomes) { (expenses + incomes).associate { it.id to it.name } }
    var duplicateIds by remember { mutableStateOf(emptySet<String>()) }
    val scope = rememberCoroutineScope()
    val suggestedAccount = accounts.firstOrNull { it.id == lastAccountId } ?: accounts.firstOrNull { !it.archived }
    LaunchedEffect(drafts) {
        duplicateIds =
            withContext(Dispatchers.IO) {
                drafts.filter { repository.isPossibleInboxDuplicate(it) }.map { it.id }.toSet()
            }
    }
    if (drafts.isEmpty()) {
        EmptyState(
            stringResource(R.string.inbox_inbox_is_clear),
            stringResource(R.string.inbox_sms_and_notification_drafts_appear_here),
            stringResource(R.string.setup_back),
            onBack,
            Modifier.fillMaxSize(),
        )
        return
    }
    LazyColumn(
        Modifier.fillMaxSize().padding(horizontal = MizanSpace.screen),
        verticalArrangement = Arrangement.spacedBy(MizanSpace.inCard),
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(stringResource(R.string.inbox_inbox), style = MizanType.section)
                Text(stringResource(R.string.inbox_review_each_draft_before_it_reaches), color = Mizan.colors.dim)
            }
        }
        items(drafts, key = InboxDraftEntity::id) { draft ->
            InboxDraftCard(
                draft = draft,
                account = suggestedAccount,
                suggestedCategory =
                    draft.merchant
                        ?.trim()
                        ?.lowercase()
                        ?.let(learnedCategories::get)
                        ?.let(categoryNames::get),
                possibleDuplicate = draft.id in duplicateIds,
                hideAmounts = hideAmounts,
                onConfirm = { onConfirm(draft) },
                onEdit = { onEdit(draft.id) },
                onDismiss = { scope.launch { repository.rejectInboxDraft(draft.id) } },
            )
        }
    }
}

@Composable
internal fun InboxDraftCard(
    draft: InboxDraftEntity,
    account: AccountEntity?,
    suggestedCategory: String?,
    possibleDuplicate: Boolean,
    hideAmounts: Boolean,
    onConfirm: () -> Unit,
    onEdit: () -> Unit,
    onDismiss: () -> Unit,
) {
    ListCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(MizanSpace.inCard), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(draft.merchant ?: draft.kind.lowercase().replaceFirstChar(Char::uppercase), style = MizanType.section)
                if (possibleDuplicate) {
                    Text(
                        stringResource(R.string.inbox_possible_duplicate),
                        color = Mizan.colors.expense,
                        style = MizanType.bodySmall,
                    )
                }
            }
            // A message whose amount was not read can only be completed in Entry.
            val amount = draft.amountMinor
            if (amount != null) {
                AmountText(
                    amount,
                    draft.currency,
                    when (draft.kind) {
                        "INCOME" -> AmountStyle.INCOME
                        "TRANSFER" -> AmountStyle.TRANSFER
                        "REVERSAL" -> AmountStyle.NEUTRAL
                        else -> AmountStyle.EXPENSE
                    },
                    hideAmounts,
                )
            } else {
                Text(stringResource(R.string.amount_not_read), color = Mizan.colors.warning, style = MizanType.section)
            }
            val occurred = Instant.ofEpochMilli(draft.occurredAt).atZone(java.time.ZoneId.of("Africa/Cairo"))
            Text(
                "${draft.source} · ${draft.sender} · ${occurred.toLocalDate()} ${occurred.toLocalTime().withSecond(0).withNano(0)}",
                style = MizanType.bodySmall,
            )
            Text(
                stringResource(R.string.inbox_suggested_category, suggestedCategory ?: stringResource(R.string.inbox_choose_in_entry)),
                style = MizanType.bodySmall,
            )
            Text(
                stringResource(R.string.inbox_suggested_account, account?.name ?: stringResource(R.string.inbox_choose_in_entry)),
                style = MizanType.bodySmall,
            )
            if (draft.kind == "REVERSAL") {
                Text(
                    if (draft.linkedDraftId !=
                        null
                    ) {
                        stringResource(R.string.inbox_reversal_matched_to_an_earlier_draft)
                    } else {
                        stringResource(R.string.inbox_possible_reversal_confirm_as_a_balance)
                    },
                    color = Mizan.colors.dim,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (amount != null) {
                    MizanButton(
                        if (draft.kind ==
                            "REVERSAL"
                        ) {
                            stringResource(R.string.inbox_confirm_adjustment)
                        } else {
                            stringResource(R.string.inbox_confirm)
                        },
                        onConfirm,
                        Modifier.weight(1f),
                    )
                }
                MizanButton(stringResource(R.string.p13_edit), onEdit, Modifier.weight(1f), MizanButtonKind.Secondary)
            }
            MizanButton(stringResource(R.string.inbox_dismiss), onDismiss, Modifier.fillMaxWidth(), MizanButtonKind.Ghost)
        }
    }
}
