// Copyright (c) 2026 Mizan contributors
package app.mizan.data.io

import app.mizan.data.db.RecordRow

object CsvExport {
    fun records(rows: List<RecordRow>): ByteArray {
        val header =
            "transactionId,entryId,bookedAt,bookedDate,kind,accountId,account,currency,amountMinor,rateToBase,baseMinor,categoryId,category,payeeId,payee,note,status,paymentType,plannedId,debtId,assetTxnId,labels,attachments,createdAt,updatedAt\n"
        val body =
            rows.joinToString("\n") { row ->
                listOf(
                    text(row.id),
                    text(row.entryId),
                    number(row.bookedAt),
                    text(row.bookedDate),
                    text(row.kind),
                    text(row.accountId),
                    text(row.accountName),
                    text(row.currency),
                    number(row.amountMinor),
                    number(row.rateToBase),
                    number(row.baseMinor),
                    text(row.categoryId.orEmpty()),
                    text(row.categoryName.orEmpty()),
                    text(row.payeeId.orEmpty()),
                    text(row.payeeName.orEmpty()),
                    text(row.note),
                    text(row.status),
                    text(row.paymentType),
                    text(row.plannedId.orEmpty()),
                    text(row.debtId.orEmpty()),
                    text(row.assetTxnId.orEmpty()),
                    text(row.labels),
                    text(row.attachments),
                    number(row.createdAt),
                    number(row.updatedAt),
                ).joinToString(",")
            }
        return ("\uFEFF" + header + body).encodeToByteArray()
    }

    /** A text cell that starts like a formula is prefixed with an apostrophe so a spreadsheet shows it instead of running it. */
    internal fun text(value: String): String = quote(if (value.isNotEmpty() && value[0] in FORMULA_STARTS) "'$value" else value)

    /** Numbers (a negative amount starts with "-") stay raw so the file stays machine-readable. */
    private fun number(value: Any): String = quote(value.toString())

    private fun quote(value: String): String = "\"${value.replace("\"", "\"\"")}\""

    private val FORMULA_STARTS = setOf('=', '+', '-', '@', '\t', '\r')
}
