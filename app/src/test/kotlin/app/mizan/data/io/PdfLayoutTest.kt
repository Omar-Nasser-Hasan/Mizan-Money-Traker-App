// Copyright (c) 2026 Mizan contributors
package app.mizan.data.io

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PdfLayoutTest {
    @Test fun `a long line is wrapped and nothing exceeds the page width`() {
        val long = "word ".repeat(60).trim() + " " + "x".repeat(200)
        val lines = PdfLayout.wrap(long, PdfLayout.LINE_CHARS)
        assertTrue(lines.size > 3)
        assertTrue(lines.all { it.length <= PdfLayout.LINE_CHARS })
        assertEquals(long.replace(" ", "").length, lines.joinToString("").replace(" ", "").length)
    }

    @Test fun `amounts use the currency's decimals and totals are per currency`() {
        val rows =
            listOf(
                recordRow("KWD", -1_235, payee = "Shop"),
                recordRow("KWD", -765),
                recordRow("EGP", -12_345),
                recordRow("JPY", 500),
            )
        val lines = PdfLayout.lines(rows, mapOf("KWD" to 3, "JPY" to 0, "EGP" to 2))
        assertTrue(lines.any { it.contains("-1.235 KWD") && it.contains("Shop") })
        assertTrue(lines.contains("KWD  -2.000"))
        assertTrue(lines.contains("EGP  -123.45"))
        assertTrue(lines.contains("JPY  500"))
    }

    @Test fun `pages hold a fixed number of lines and an empty export still has one page`() {
        assertEquals(1, PdfLayout.pages(emptyList()).size)
        assertEquals(3, PdfLayout.pages(List(PdfLayout.LINES_PER_PAGE * 2 + 1) { "line" }).size)
    }
}
