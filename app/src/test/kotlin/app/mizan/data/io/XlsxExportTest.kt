// Copyright (c) 2026 Mizan contributors
package app.mizan.data.io

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.zip.ZipInputStream

class XlsxExportTest {
    private fun sheet(bytes: ByteArray): String =
        ZipInputStream(bytes.inputStream()).use { zip ->
            generateSequence { zip.nextEntry }.first { it.name == "xl/worksheets/sheet1.xml" }.let { zip.readBytes().decodeToString() }
        }

    @Test
    fun `creates an office workbook with a records sheet`() {
        val names =
            ZipInputStream(XlsxExport.records(emptyList()).inputStream()).use { zip ->
                generateSequence { zip.nextEntry?.name }.toList()
            }
        assertTrue("xl/workbook.xml" in names)
        assertTrue("xl/worksheets/sheet1.xml" in names)
    }

    @Test
    fun `amounts are numbers with the currency's real decimals`() {
        val rows =
            listOf(
                recordRow("KWD", -1_235),
                recordRow("JPY", -500),
                recordRow("EGP", -12_345),
            )
        val xml = sheet(XlsxExport.records(rows, mapOf("KWD" to 3, "JPY" to 0, "EGP" to 2)))
        assertTrue(xml.contains("<v>-1.235</v>"))
        assertTrue(xml.contains("<v>-500</v>"))
        assertTrue(xml.contains("<v>-123.45</v>"))
        assertFalse(xml.contains("<v>-12345</v>"))
    }

    @Test
    fun `text that looks like a formula is stored as text`() {
        val xml = sheet(XlsxExport.records(listOf(recordRow(note = "=1+1"))))
        assertTrue(xml.contains("t=\"inlineStr\"><is><t>=1+1</t>"))
    }
}
