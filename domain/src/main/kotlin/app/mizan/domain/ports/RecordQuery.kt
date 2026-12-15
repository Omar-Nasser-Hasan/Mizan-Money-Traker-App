// Copyright (c) 2026 Mizan contributors
package app.mizan.domain.ports

import app.mizan.domain.ledger.TxnKind
import java.time.LocalDate

data class RecordQuery(
    val accountId: String? = null,
    val accountIds: String? = null,
    val categoryId: String? = null,
    val labelId: String? = null,
    val kind: TxnKind? = null,
    val kindGroup: String? = null,
    val status: String? = null,
    val currency: String? = null,
    val dateStart: LocalDate? = null,
    val dateEnd: LocalDate? = null,
    val amountMin: Long? = null,
    val amountMax: Long? = null,
    val search: String? = null,
)
