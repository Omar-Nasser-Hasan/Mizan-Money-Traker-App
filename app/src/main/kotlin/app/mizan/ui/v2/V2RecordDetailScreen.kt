// Copyright (c) 2026 Mizan contributors
@file:Suppress("ktlint:standard:function-naming", "ktlint:standard:max-line-length")

package app.mizan.ui.v2

import android.graphics.ImageDecoder
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.mizan.R
import app.mizan.data.db.RecordRow
import app.mizan.data.repository.MizanRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.math.BigDecimal
import java.math.RoundingMode

@Composable
fun V2RecordDetailScreen(
    repository: MizanRepository,
    transactionId: String,
    hideAmounts: Boolean,
    onEdit: () -> Unit,
    onBack: () -> Unit,
    onDuplicated: (String) -> Unit,
) {
    val uiResources = LocalContext.current.resources
    val rows by remember(repository, transactionId) { repository.observeRecordRows(transactionId) }.collectAsStateWithLifecycle(emptyList())
    val assets by remember(repository) { repository.observeAssets() }.collectAsStateWithLifecycle(emptyList())
    val assetTransactions by remember(repository) { repository.observeAllAssetTransactions() }.collectAsStateWithLifecycle(emptyList())
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var confirmReconciledEdit by remember(transactionId) { mutableStateOf(false) }
    var zoomedUri by remember { mutableStateOf<String?>(null) }
    var selectedAssetTransactionId by remember(transactionId) { mutableStateOf<String?>(null) }
    var linking by remember(transactionId) { mutableStateOf(false) }
    var confirmUnlink by remember(transactionId) { mutableStateOf(false) }
    val launcher =
        rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia()) { uris ->
            if (uris.isNotEmpty()) {
                scope.launch {
                    repository.addRecordAttachments(transactionId, uris.map(Uri::toString))
                }
            }
        }
    val first = rows.firstOrNull()
    if (first == null) {
        MzEmptyState(
            title = stringResource(R.string.record_record_unavailable),
            description = stringResource(R.string.record_this_record_may_have_been_deleted),
            actionLabel = stringResource(R.string.setup_back),
            onAction = onBack,
            modifier = Modifier.fillMaxSize(),
        )
        return
    }
    val assetLinkedEditBlocked =
        stringResource(
            if (first.kind == "INVESTMENT") R.string.record_investment_linked_edit_blocked else R.string.record_asset_linked_edit_blocked,
        )
    val linkedDuplicateBlocked = stringResource(R.string.record_linked_duplicate_blocked)
    val linkedMessage = stringResource(R.string.record_link_done)
    val linkFailedMessage = stringResource(R.string.record_link_failed)
    val unlinkedMessage = stringResource(R.string.investment_unlinked)
    val unlinkUndoLabel = stringResource(R.string.investment_unlink_undo)
    val linkedLot = first.assetTxnId?.let { id -> assetTransactions.firstOrNull { it.id == id } }
    // Edits of a record linked to a holding lot happen from the holding, so every Edit action here explains why it opens nothing.
    val editRecord: () -> Unit =
        if (first.assetTxnId != null) {
            { scope.launch { snackbar.showSnackbar(assetLinkedEditBlocked) } }
        } else {
            onEdit
        }
    val outgoingTransferLeg = rows.firstOrNull { it.amountMinor < 0 }
    val headlineAmount = if (first.kind == "TRANSFER") outgoingTransferLeg?.amountMinor ?: 0L else rows.sumOf(RecordRow::amountMinor)
    val headlineCurrency = if (first.kind == "TRANSFER") outgoingTransferLeg?.currency ?: first.currency else first.currency
    val kindTitle =
        when {
            first.kind == "EXPENSE" -> stringResource(R.string.stats_expense)
            first.kind == "INCOME" -> stringResource(R.string.home_income)
            first.kind == "TRANSFER" -> stringResource(R.string.record_transfer)
            first.kind.startsWith("ASSET_") -> stringResource(R.string.home_invested)
            first.kind == "INVESTMENT" -> stringResource(R.string.entry_kind_investment)
            first.kind.startsWith("DEBT_") -> stringResource(R.string.record_debt)
            else -> first.kind.replace('_', ' ')
        }
    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(horizontal = MzSpacing.sideMargin),
            verticalArrangement = Arrangement.spacedBy(MzSpacing.gutter),
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.padding(top = 8.dp)) {
                    Text(first.categoryName ?: first.payeeName ?: kindTitle, style = MzTypography.title)
                    Text(
                        "$kindTitle · ${first.bookedDate} · ${first.status.lowercase()}",
                        color = LocalMzTokens.current.textDim,
                        style = MzTypography.bodySmall,
                    )
                    if (first.status == "UNCLEARED") MzChip(stringResource(R.string.record_uncleared), true, {})
                    if (first.kind.startsWith("ASSET_") ||
                        first.kind == "INVESTMENT"
                    ) {
                        MzChip(stringResource(R.string.home_invested), true, {})
                    }
                    AmountText(
                        headlineAmount,
                        headlineCurrency,
                        kindAmountStyle(first),
                        hideAmounts,
                        textStyle = MzTypography.hero,
                        showCurrency = true,
                    )
                }
            }
            if (first.kind == "TRANSFER") {
                item {
                    val sent = rows.firstOrNull { it.amountMinor < 0 }
                    val received = rows.firstOrNull { it.amountMinor > 0 }
                    if (sent != null && received != null) {
                        val rate = impliedRate(sent, received)
                        MzCard(Modifier.fillMaxWidth().clickable(onClick = editRecord)) {
                            Column(Modifier.padding(MzSpacing.gutter), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(stringResource(R.string.record_from, sent.accountName), style = MzTypography.body)
                                AmountText(sent.amountMinor, sent.currency, AmountStyle.TRANSFER, hideAmounts)
                                Text(stringResource(R.string.record_to, received.accountName), style = MzTypography.body)
                                AmountText(received.amountMinor, received.currency, AmountStyle.TRANSFER, hideAmounts)
                                Text(
                                    stringResource(R.string.record_implied_rate_1, sent.currency, rate, received.currency),
                                    color = LocalMzTokens.current.textDim,
                                    style = MzTypography.bodySmall,
                                )
                            }
                        }
                    }
                }
            } else if (first.kind == "INCOME" && rows.size > 1) {
                item { Text(stringResource(R.string.record_income_allocations), style = MzTypography.labelCaps) }
                items(
                    rows,
                    key = RecordRow::entryId,
                ) { row -> RecordLeg(row, hideAmounts, stringResource(R.string.p13_allocation), editRecord) }
            } else {
                items(
                    rows,
                    key = RecordRow::entryId,
                ) { row ->
                    RecordLeg(
                        row,
                        hideAmounts,
                        if (row.kind.startsWith("ASSET_") ||
                            row.kind == "INVESTMENT"
                        ) {
                            stringResource(R.string.home_invested)
                        } else {
                            null
                        },
                        editRecord,
                    )
                }
            }
            if (first.kind == "TRANSFER") {
                items(
                    rows.filter { it.kind != "TRANSFER" },
                    key = RecordRow::entryId,
                ) { row -> RecordLeg(row, hideAmounts, null, editRecord) }
            }
            first.note.takeIf(String::isNotBlank)?.let { note ->
                item {
                    MzCard(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(MzSpacing.gutter)) {
                            Text(stringResource(R.string.p13_note), style = MzTypography.labelCaps)
                            Text(note, style = MzTypography.body)
                        }
                    }
                }
            }
            first.labels.takeIf(String::isNotBlank)?.let { labels ->
                item { Text(stringResource(R.string.record_labels, labels.replace('|', '·')), style = MzTypography.bodySmall) }
            }
            item {
                Text(stringResource(R.string.record_attachments), style = MzTypography.labelCaps)
                val attachments = first.attachments.split('|').filter(String::isNotBlank)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                    items(attachments, key = { it }) { uri ->
                        RecordAttachment(uri, Modifier.size(96.dp).clickable { zoomedUri = uri })
                    }
                    item {
                        MzChip(stringResource(R.string.record_add_receipt), false, {
                            launcher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        })
                    }
                }
            }
            item {
                if (first.kind == "INVESTMENT" && first.assetTxnId == null) {
                    val matchingLots =
                        assetTransactions
                            .filter { it.kind == "BUY" && it.deletedAt == null }
                            .mapNotNull { lot ->
                                assets.firstOrNull { it.id == lot.assetId && it.quoteCurrency == first.currency }?.let { asset ->
                                    asset to
                                        lot
                                }
                            }
                    MzCard(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(MzSpacing.gutter), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(stringResource(R.string.record_link_title), style = MzTypography.title)
                            Text(
                                stringResource(R.string.record_link_help),
                                style = MzTypography.bodySmall,
                                color = LocalMzTokens.current.textDim,
                            )
                            if (matchingLots.isEmpty()) {
                                Text(stringResource(R.string.record_link_no_lots, first.currency), style = MzTypography.bodySmall)
                            } else {
                                matchingLots.forEach { (asset, lot) ->
                                    MzChip(
                                        lotLabel(asset, lot, hideAmounts),
                                        selectedAssetTransactionId == lot.id,
                                        { selectedAssetTransactionId = lot.id },
                                    )
                                }
                                MzButton(
                                    stringResource(if (linking) R.string.record_link_busy else R.string.record_link_action),
                                    onClick = {
                                        val lotId = selectedAssetTransactionId ?: return@MzButton
                                        linking = true
                                        scope.launch {
                                            runCatching { repository.linkInvestmentRecordsToLot(lotId, setOf(transactionId)) }
                                                .onSuccess { snackbar.showSnackbar(linkedMessage) }
                                                .onFailure { snackbar.showSnackbar(linkFailedMessage) }
                                            linking = false
                                        }
                                    },
                                    Modifier.fillMaxWidth(),
                                    MzButtonStyle.SECONDARY,
                                    enabled = !linking,
                                )
                            }
                        }
                    }
                }
            }
            item {
                if (first.kind == "INVESTMENT" && first.assetTxnId != null) {
                    val linkedAsset = linkedLot?.let { lot -> assets.firstOrNull { it.id == lot.assetId } }
                    MzCard(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(MzSpacing.gutter), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(stringResource(R.string.investment_unlink_title), style = MzTypography.title)
                            if (linkedLot != null && linkedAsset != null) {
                                Text(lotLabel(linkedAsset, linkedLot, hideAmounts), style = MzTypography.body)
                            }
                            Text(
                                stringResource(R.string.investment_unlink_help),
                                style = MzTypography.bodySmall,
                                color = LocalMzTokens.current.textDim,
                            )
                            MzButton(
                                stringResource(R.string.investment_unlink_action),
                                { confirmUnlink = true },
                                Modifier.fillMaxWidth(),
                                MzButtonStyle.SECONDARY,
                            )
                        }
                    }
                }
            }
            item {
                if (first.status == "RECONCILED" && !confirmReconciledEdit) {
                    MzButton(stringResource(R.string.record_edit_reconciled_record), {
                        confirmReconciledEdit = true
                    }, Modifier.fillMaxWidth(), MzButtonStyle.SECONDARY)
                } else {
                    MzButton(
                        if (first.status ==
                            "RECONCILED"
                        ) {
                            stringResource(R.string.record_confirm_edit_reconciled_record)
                        } else {
                            stringResource(R.string.record_edit_record)
                        },
                        editRecord,
                        Modifier.fillMaxWidth(),
                    )
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MzButton(stringResource(R.string.record_duplicate_record), {
                        scope.launch {
                            if (first.debtId != null || first.assetTxnId != null) {
                                snackbar.showSnackbar(linkedDuplicateBlocked)
                            } else {
                                repository.duplicateRecord(transactionId)?.let(onDuplicated)
                            }
                        }
                    }, Modifier.weight(1f), MzButtonStyle.SECONDARY)
                    MzButton(stringResource(R.string.record_delete), {
                        scope.launch {
                            val refused = runCatching { repository.deleteRecord(transactionId) }.exceptionOrNull()
                            if (refused != null) {
                                snackbar.showSnackbar(uiResources.getString(restoreErrorMessage(refused)))
                                return@launch
                            }
                            val result =
                                snackbar.showSnackbar(
                                    uiResources.getString(R.string.record_record_deleted),
                                    actionLabel = uiResources.getString(R.string.p13_undo),
                                )
                            if (result == androidx.compose.material3.SnackbarResult.ActionPerformed) {
                                runCatching { repository.restoreRecord(transactionId) }.exceptionOrNull()?.let {
                                    snackbar.showSnackbar(uiResources.getString(restoreErrorMessage(it)))
                                }
                            } else {
                                onBack()
                            }
                        }
                    }, Modifier.weight(1f), MzButtonStyle.SECONDARY)
                }
            }
            if (confirmReconciledEdit) {
                item {
                    Text(
                        stringResource(R.string.record_this_record_is_reconciled_confirming_will),
                        color = LocalMzTokens.current.warning,
                        style = MzTypography.bodySmall,
                    )
                }
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
    }
    if (confirmUnlink) {
        AlertDialog(
            onDismissRequest = { confirmUnlink = false },
            title = { Text(stringResource(R.string.investment_unlink_confirm_title)) },
            text = { Text(stringResource(R.string.investment_unlink_confirm_message)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmUnlink = false
                    scope.launch {
                        val previousLotId = repository.unlinkInvestmentRecord(transactionId) ?: return@launch
                        val result = snackbar.showSnackbar(unlinkedMessage, actionLabel = unlinkUndoLabel)
                        if (result == androidx.compose.material3.SnackbarResult.ActionPerformed) {
                            runCatching { repository.linkInvestmentRecordsToLot(previousLotId, setOf(transactionId)) }
                                .onFailure { snackbar.showSnackbar(linkFailedMessage) }
                        }
                    }
                }) { Text(stringResource(R.string.investment_unlink_confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmUnlink = false }) { Text(stringResource(R.string.investment_unlink_cancel)) }
            },
        )
    }
    zoomedUri?.let { uri ->
        AlertDialog(
            onDismissRequest = { zoomedUri = null },
            confirmButton = { TextButton(onClick = { zoomedUri = null }) { Text(stringResource(R.string.p13_close)) } },
            text = { RecordAttachment(uri, Modifier.fillMaxWidth().height(480.dp)) },
        )
    }
}

@Composable
private fun lotLabel(
    asset: app.mizan.data.db.AssetEntity,
    lot: app.mizan.data.db.AssetTransactionEntity,
    hideAmounts: Boolean,
): String =
    stringResource(
        R.string.record_lot_chip,
        asset.name,
        lot.quantity,
        asset.unit,
        lot.date,
        amountLabel(lot.totalMinor, asset.quoteCurrency, AmountStyle.NEUTRAL, hideAmounts),
    )

@Composable
private fun RecordLeg(
    row: RecordRow,
    hideAmounts: Boolean,
    tag: String?,
    onEdit: () -> Unit,
) {
    val style = if (row.kind == "TRANSFER") AmountStyle.TRANSFER else kindAmountStyle(row)
    MzCard(Modifier.fillMaxWidth().clickable(onClick = onEdit)) {
        Column(Modifier.padding(MzSpacing.gutter), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(row.accountName, style = MzTypography.body)
            AmountText(row.amountMinor, row.currency, style, hideAmounts, showCurrency = row.currency != "EGP")
            Text(
                stringResource(R.string.record_booked_at_egp_per_unit, row.rateToBase),
                color = LocalMzTokens.current.textDim,
                style = MzTypography.bodySmall,
            )
            tag?.let { MzChip(it, true, {}) }
        }
    }
}

@Composable
private fun RecordAttachment(
    uri: String,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val bitmap by produceState<android.graphics.Bitmap?>(null, uri) {
        value =
            withContext(Dispatchers.IO) {
                runCatching {
                    ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, Uri.parse(uri)))
                }.getOrNull()
            }
    }
    if (bitmap != null) {
        Image(
            bitmap!!.asImageBitmap(),
            contentDescription = stringResource(R.string.record_receipt_image),
            modifier = modifier,
            contentScale = ContentScale.Crop,
        )
    } else {
        MzCard(modifier) {
            Text(stringResource(R.string.record_receipt), modifier = Modifier.padding(12.dp), color = LocalMzTokens.current.textDim)
        }
    }
}

private fun kindAmountStyle(row: RecordRow): AmountStyle =
    when {
        row.kind == "TRANSFER" -> AmountStyle.TRANSFER
        row.kind.startsWith("ASSET_") -> AmountStyle.INVESTMENT
        row.kind == "INVESTMENT" -> AmountStyle.INVESTMENT
        row.amountMinor < 0L -> AmountStyle.EXPENSE
        else -> AmountStyle.INCOME
    }

private fun impliedRate(
    sent: RecordRow,
    received: RecordRow,
): String {
    val sourceDecimals = currencyDecimals(sent.currency)
    val targetDecimals = currencyDecimals(received.currency)
    val sourceMajor = BigDecimal.valueOf(kotlin.math.abs(sent.amountMinor)).movePointLeft(sourceDecimals)
    val receivedMajor = BigDecimal.valueOf(kotlin.math.abs(received.amountMinor)).movePointLeft(targetDecimals)
    if (sourceMajor.signum() == 0) return "—"
    return receivedMajor.divide(sourceMajor, 6, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()
}

private fun currencyDecimals(currency: String): Int =
    when (currency) {
        "KWD" -> 3
        "JPY" -> 0
        else -> 2
    }
