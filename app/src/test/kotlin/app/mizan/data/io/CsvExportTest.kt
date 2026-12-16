// Copyright (c) 2026 Mizan contributors
package app.mizan.data.io

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CsvExportTest {
    @Test fun emits_excel_friendly_bom_and_escaped_text() {
        val text = CsvExport.records(listOf(recordRow(note = "say \"hi\""))).decodeToString()
        assertTrue(text.startsWith("\uFEFFtransactionId,entryId"))
        assertTrue(text.contains("\"say \"\"hi\"\"\""))
    }

    @Test fun text_that_starts_like_a_formula_is_neutralised() {
        listOf("=HYPERLINK(\"http://x\")", "+1+1", "-2+3", "@SUM(A1)", "\tcmd", "\rcmd").forEach { note ->
            val text = CsvExport.records(listOf(recordRow(note = note))).decodeToString()
            assertTrue("$note should be prefixed", text.contains("\"'${note.replace("\"", "\"\"")}\""))
        }
    }

    @Test fun ordinary_text_and_negative_amounts_stay_raw() {
        val line = CsvExport.records(listOf(recordRow(amountMinor = -1250, note = "lunch", payee = "Cafe"))).decodeToString().lines()[1]
        assertTrue(line.contains("\"-1250\""))
        assertTrue(line.contains("\"lunch\""))
        assertEquals(false, line.contains("'"))
    }
}
