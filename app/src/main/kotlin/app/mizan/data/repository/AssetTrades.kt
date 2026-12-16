// Copyright (c) 2026 Mizan contributors
package app.mizan.data.repository

import app.mizan.data.db.AssetTransactionEntity
import app.mizan.domain.assets.AssetLotRules
import app.mizan.domain.assets.AssetTransaction
import app.mizan.domain.assets.AssetTransactionKind
import app.mizan.domain.assets.AverageCost
import app.mizan.domain.assets.AverageCostPosition
import app.mizan.domain.assets.LotViolation
import java.math.BigDecimal
import java.time.LocalDate

fun AssetTransactionEntity.toDomainTrade(): AssetTransaction =
    AssetTransaction(
        id = id,
        assetId = assetId,
        kind = AssetTransactionKind.valueOf(kind),
        date = LocalDate.parse(date),
        quantity = BigDecimal(quantity),
        unitPrice = BigDecimal(unitPrice),
        feeMinor = feeMinor,
        totalMinor = totalMinor,
        txnId = txnId,
        note = note,
    )

/**
 * The moving-average position of a trade history, or null when the history cannot be real (a sale larger than the
 * holding on its date). Screens use it so one bad history leaves that holding out instead of crashing the screen.
 */
fun safePosition(trades: List<AssetTransaction>): AverageCostPosition? =
    if (AssetLotRules.firstViolation(trades) != null) null else runCatching { AverageCost.position(trades) }.getOrNull()

/** A trade change that would leave a sale larger than the holding on its date. */
class AssetLotRefusedException(
    val violation: LotViolation,
) : IllegalStateException("A sale on ${violation.date} is larger than the holding on that date")
