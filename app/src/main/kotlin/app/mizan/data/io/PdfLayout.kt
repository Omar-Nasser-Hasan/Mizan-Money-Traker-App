// Copyright (c) 2026 Mizan contributors
package app.mizan.data.io

import app.mizan.data.db.RecordRow

/** The text of the PDF export, kept apart from drawing so it can be tested without a PDF document. */
internal object PdfLayout {
    const val LINE_CHARS = 88
    const val LINES_PER_PAGE = 44

    fun lines(
        rows: List<RecordRow>,
        decimals: Map<String, Int>,
    ): List<String> {
        val body =
            rows.flatMap { row ->
                val places = ExportAmounts.decimals(row.currency, decimals)
                wrap(
                    "${row.bookedDate}  ${row.kind}  ${row.accountName}  ${ExportAmounts.major(row.amountMinor, places)} ${row.currency}" +
                        row.payeeName?.let { "  $it" }.orEmpty(),
                    LINE_CHARS,
                )
            }
        val totals =
            rows
                .groupBy { it.currency }
                .toSortedMap()
                .map { (currency, group) ->
                    "$currency  ${ExportAmounts.major(group.sumOf { it.amountMinor }, ExportAmounts.decimals(currency, decimals))}"
                }
        return listOf("Mizan records export", "") + body + listOf("", "Net total per currency") + totals
    }

    fun pages(lines: List<String>): List<List<String>> = lines.chunked(LINES_PER_PAGE).ifEmpty { listOf(emptyList()) }

    /** Breaks a long line at spaces (or mid-word when a word is longer than the line) so nothing runs off the page. */
    fun wrap(
        text: String,
        width: Int,
    ): List<String> {
        val result = mutableListOf<String>()
        var line = StringBuilder()
        for (word in text.split(' ')) {
            var rest = word
            while (rest.length > width) {
                if (line.isNotEmpty()) {
                    result += line.toString()
                    line = StringBuilder()
                }
                result += rest.take(width)
                rest = rest.drop(width)
            }
            if (line.isNotEmpty() && line.length + 1 + rest.length > width) {
                result += line.toString()
                line = StringBuilder()
            }
            if (line.isNotEmpty()) line.append(' ')
            line.append(rest)
        }
        if (line.isNotEmpty() || result.isEmpty()) result += line.toString()
        return result
    }
}
