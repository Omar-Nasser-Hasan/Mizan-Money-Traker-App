// Copyright (c) 2026 Mizan contributors
package app.mizan.domain.io

import app.mizan.domain.assets.AssetType
import app.mizan.domain.ledger.AccountType
import app.mizan.domain.ledger.AmountRange
import app.mizan.domain.ledger.PaymentType
import java.math.BigDecimal
import java.time.LocalDate

enum class MizanImportKind { EXPENSE, INCOME, TRANSFER, ASSET_BUY, DEBT_OPENING, DEBT_BORROW, DEBT_LEND, DEBT_REPAY_IN, DEBT_REPAY_OUT }

data class MizanImportEvent(
    val eventId: String,
    val sourceRef: String,
    val date: LocalDate,
    val kind: MizanImportKind,
    val account: String,
    val accountType: AccountType,
    val currency: String,
    val amountMinor: Long,
    val category: String?,
    val payee: String?,
    val paymentType: PaymentType,
    val note: String,
    val destination: String?,
    val assetId: String?,
    val assetName: String?,
    val assetType: AssetType?,
    val assetSymbol: String?,
    val assetUnit: String?,
    val assetGoldForm: String?,
    val quantity: BigDecimal?,
    val unitPrice: BigDecimal?,
    val feeMinor: Long,
    val debtId: String?,
    val debtPerson: String?,
    val debtDirection: String?,
    val debtPrincipalMinor: Long?,
    val debtOpenedAt: LocalDate?,
    val debtDueDate: LocalDate?,
)

data class MizanImportReview(
    val sourceRef: String,
    val note: String,
)

data class MizanImportPreview(
    val events: List<MizanImportEvent>,
    val bucketTotalsMinor: Map<WalletBucket, Long>,
    val reviews: List<MizanImportReview>,
    val errors: List<ImportIssue>,
    val rowsWithErrors: Int = 0,
)

/** Parser for the single-sheet `Mizan Import` workbook manifest. Amounts in the file are major units. */
object MizanImportParser {
    fun preview(csv: String): MizanImportPreview {
        val rows =
            runCatching { parseCsv(csv) }.getOrElse {
                return MizanImportPreview(emptyList(), emptyMap(), emptyList(), listOf(ImportIssue(ImportFault.CSV_UNCLOSED_QUOTE)))
            }
        if (rows.size < 2) return MizanImportPreview(emptyList(), emptyMap(), emptyList(), listOf(ImportIssue(ImportFault.NO_EVENTS)))
        val headers = rows.first().map { it.trim().lowercase() }
        val errors = mutableListOf<ImportIssue>()
        var rowsWithErrors = 0
        val reviews = mutableListOf<MizanImportReview>()
        val events = mutableListOf<MizanImportEvent>()
        val seenIds = mutableSetOf<String>()

        rows.drop(1).forEachIndexed { index, row ->
            val lineNumber = index + 2

            fun raw(name: String): String =
                headers
                    .indexOf(name)
                    .takeIf { it >= 0 }
                    ?.let { row.getOrNull(it)?.trim().orEmpty() }
                    .orEmpty()
            val eventKind = raw("event_kind").uppercase()
            if (eventKind == "REVIEW") {
                reviews += MizanImportReview(raw("source_ref"), raw("note").ifBlank { "Source mapping requires review." })
                return@forEachIndexed
            }
            if (headers.none { it == "event_kind" }) {
                errors += ImportIssue(ImportFault.MISSING_KIND_COLUMN, row = lineNumber)
                rowsWithErrors++
                return@forEachIndexed
            }
            runCatching {
                val eventId = raw("event_id").also { if (it.isBlank()) throw ImportFaultException(ImportFault.MISSING_FIELD, "event_id") }
                if (!seenIds.add(eventId)) throw ImportFaultException(ImportFault.DUPLICATE_EVENT_ID, eventId)
                val date = LocalDate.parse(raw("date"))
                val kind = MizanImportKind.valueOf(eventKind)
                val account = raw("account").also { if (it.isBlank()) throw ImportFaultException(ImportFault.MISSING_FIELD, "account") }
                val currency =
                    raw("currency").uppercase().also {
                        if (!it.matches(Regex("[A-Z]{3}"))) throw ImportFaultException(ImportFault.INVALID_CURRENCY)
                    }
                val decimals = currencyDecimals(currency)
                val amount = importedMinor("amount", raw("amount"), decimals, AmountRange.POSITIVE)
                val accountType = AccountType.valueOf(raw("account_type").ifBlank { "BANK" }.uppercase())
                val paymentType = paymentType(raw("payment_type"))
                val destination = raw("destination").ifBlank { null }
                if (kind == MizanImportKind.TRANSFER) {
                    if (destination == null) throw ImportFaultException(ImportFault.TRANSFER_NEEDS_DESTINATION)
                    if (destination == account) throw ImportFaultException(ImportFault.TRANSFER_SAME_ACCOUNT)
                }

                val assetId: String?
                val assetName: String?
                val assetType: AssetType?
                val assetSymbol: String?
                val assetUnit: String?
                val assetGoldForm: String?
                val quantity: BigDecimal?
                val unitPrice: BigDecimal?
                val feeMinor: Long
                if (kind == MizanImportKind.ASSET_BUY) {
                    assetId = raw("asset_id").also { if (it.isBlank()) throw ImportFaultException(ImportFault.MISSING_FIELD, "asset_id") }
                    assetName =
                        raw("asset_name").also { if (it.isBlank()) throw ImportFaultException(ImportFault.MISSING_FIELD, "asset_name") }
                    assetType = AssetType.valueOf(raw("asset_type").uppercase())
                    assetSymbol = raw("asset_symbol").ifBlank { assetName }
                    assetUnit =
                        raw("asset_unit").also { if (it.isBlank()) throw ImportFaultException(ImportFault.MISSING_FIELD, "asset_unit") }
                    assetGoldForm = raw("asset_gold_form").ifBlank { null }
                    quantity =
                        raw("quantity").toBigDecimal().also {
                            if (it <=
                                BigDecimal.ZERO
                            ) {
                                throw ImportFaultException(ImportFault.QUANTITY_NOT_POSITIVE)
                            }
                        }
                    unitPrice =
                        raw("unit_price").toBigDecimal().also {
                            if (it <=
                                BigDecimal.ZERO
                            ) {
                                throw ImportFaultException(ImportFault.UNIT_PRICE_NOT_POSITIVE)
                            }
                        }
                    feeMinor =
                        if (raw("fee").isBlank()) 0L else importedMinor("fee", raw("fee"), decimals, AmountRange.ZERO_OR_MORE)
                } else {
                    assetId = null
                    assetName = null
                    assetType = null
                    assetSymbol = null
                    assetUnit = null
                    assetGoldForm = null
                    quantity = null
                    unitPrice = null
                    feeMinor = 0L
                }

                val debtId: String?
                val debtPerson: String?
                val debtDirection: String?
                val debtPrincipal: Long?
                val debtOpenedAt: LocalDate?
                val debtDueDate: LocalDate?
                if (kind in
                    setOf(
                        MizanImportKind.DEBT_OPENING,
                        MizanImportKind.DEBT_BORROW,
                        MizanImportKind.DEBT_LEND,
                        MizanImportKind.DEBT_REPAY_IN,
                        MizanImportKind.DEBT_REPAY_OUT,
                    )
                ) {
                    debtId = raw("debt_id").also { if (it.isBlank()) throw ImportFaultException(ImportFault.MISSING_FIELD, "debt_id") }
                    debtPerson = raw("debt_person").ifBlank { null }
                    debtDirection = raw("debt_direction").uppercase().ifBlank { null }
                    if (kind == MizanImportKind.DEBT_OPENING || kind == MizanImportKind.DEBT_BORROW || kind == MizanImportKind.DEBT_LEND) {
                        if (debtPerson.isNullOrBlank()) throw ImportFaultException(ImportFault.MISSING_FIELD, "debt_person")
                        if (debtDirection !in setOf("BORROWED", "LENT")) throw ImportFaultException(ImportFault.DEBT_DIRECTION_INVALID)
                        if (kind != MizanImportKind.DEBT_OPENING) {
                            if (!(
                                    (kind == MizanImportKind.DEBT_BORROW && debtDirection == "BORROWED") ||
                                        (kind == MizanImportKind.DEBT_LEND && debtDirection == "LENT")
                                )
                            ) {
                                throw ImportFaultException(ImportFault.DEBT_KIND_DIRECTION_MISMATCH)
                            }
                        }
                        debtPrincipal =
                            if (raw("debt_principal").isBlank()) {
                                amount
                            } else {
                                importedMinor("debt_principal", raw("debt_principal"), decimals, AmountRange.ZERO_OR_MORE)
                            }
                        if (debtPrincipal != amount) throw ImportFaultException(ImportFault.DEBT_PRINCIPAL_MISMATCH)
                        debtOpenedAt = raw("debt_opened_at").takeIf(String::isNotBlank)?.let(LocalDate::parse) ?: date
                        debtDueDate = raw("debt_due_date").takeIf(String::isNotBlank)?.let(LocalDate::parse)
                    } else {
                        debtPrincipal = null
                        debtOpenedAt = null
                        debtDueDate = null
                    }
                } else {
                    debtId = null
                    debtPerson = null
                    debtDirection = null
                    debtPrincipal = null
                    debtOpenedAt = null
                    debtDueDate = null
                }

                MizanImportEvent(
                    eventId,
                    raw("source_ref"),
                    date,
                    kind,
                    account,
                    accountType,
                    currency,
                    amount,
                    raw("category").ifBlank { null },
                    raw("payee").ifBlank { null },
                    paymentType,
                    raw("note"),
                    destination,
                    assetId,
                    assetName,
                    assetType,
                    assetSymbol,
                    assetUnit,
                    assetGoldForm,
                    quantity,
                    unitPrice,
                    feeMinor,
                    debtId,
                    debtPerson,
                    debtDirection,
                    debtPrincipal,
                    debtOpenedAt,
                    debtDueDate,
                ).also(events::add)
            }.onFailure {
                errors +=
                    ImportIssue(
                        (it as? ImportFaultException)?.fault ?: ImportFault.ROW_UNREADABLE,
                        row = lineNumber,
                        subject = (it as? ImportFaultException)?.subject,
                    )
                rowsWithErrors++
            }
        }

        val totals = linkedMapOf<WalletBucket, Long>()

        fun add(
            account: String,
            currency: String,
            amount: Long,
        ) {
            val bucket = WalletBucket(account, currency)
            totals[bucket] = Math.addExact(totals[bucket] ?: 0L, amount)
        }
        events.forEach { event ->
            if (event.kind == MizanImportKind.DEBT_OPENING) return@forEach
            val sign =
                when (event.kind) {
                    MizanImportKind.EXPENSE,
                    MizanImportKind.TRANSFER,
                    MizanImportKind.ASSET_BUY,
                    MizanImportKind.DEBT_LEND,
                    MizanImportKind.DEBT_REPAY_OUT,
                    -> -1L

                    else -> 1L
                }
            add(event.account, event.currency, Math.multiplyExact(event.amountMinor, sign))
            if (event.kind == MizanImportKind.TRANSFER) {
                add(requireNotNull(event.destination), event.currency, event.amountMinor)
            }
        }
        return MizanImportPreview(events, totals, reviews, errors, rowsWithErrors)
    }

    private fun paymentType(value: String): PaymentType =
        when (value.trim().uppercase()) {
            "", "CASH" -> PaymentType.CASH
            "DEBIT" -> PaymentType.DEBIT
            "CREDIT" -> PaymentType.CREDIT
            "TRANSFER", "BANK_TRANSFER" -> PaymentType.BANK_TRANSFER
            "MOBILE" -> PaymentType.MOBILE
            "INSTAPAY" -> PaymentType.INSTAPAY
            "WEB_PAYMENT", "OTHER" -> PaymentType.OTHER
            else -> throw ImportFaultException(ImportFault.UNKNOWN_PAYMENT_TYPE)
        }

    private fun currencyDecimals(currency: String): Int =
        when (currency) {
            "JPY" -> 0
            "KWD" -> 3
            else -> 2
        }

    private fun parseCsv(csv: String): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        val fields = mutableListOf<String>()
        val text = StringBuilder()
        var quoted = false
        var index = if (csv.startsWith('\uFEFF')) 1 else 0

        fun field() {
            fields += text.toString()
            text.clear()
        }

        fun row() {
            field()
            if (fields.any(String::isNotBlank)) rows += fields.toList()
            fields.clear()
        }

        while (index < csv.length) {
            val char = csv[index]
            when {
                char == '"' && quoted && csv.getOrNull(index + 1) == '"' -> {
                    text.append('"')
                    index++
                }

                char == '"' -> {
                    quoted = !quoted
                }

                char == ',' && !quoted -> {
                    field()
                }

                char == '\n' && !quoted -> {
                    row()
                }

                char == '\r' && !quoted -> {
                }

                else -> {
                    text.append(char)
                }
            }
            index++
        }
        if (quoted) throw ImportFaultException(ImportFault.CSV_UNCLOSED_QUOTE)
        if (text.isNotEmpty() || fields.isNotEmpty()) row()
        return rows
    }
}
