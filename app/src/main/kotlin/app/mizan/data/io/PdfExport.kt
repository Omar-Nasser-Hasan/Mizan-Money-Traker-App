// Copyright (c) 2026 Mizan contributors
package app.mizan.data.io

import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import app.mizan.data.db.RecordRow
import java.io.File
import java.io.FileOutputStream

object PdfExport {
    fun records(
        file: File,
        rows: List<RecordRow>,
        decimals: Map<String, Int> = emptyMap(),
    ) {
        val document = PdfDocument()
        try {
            val pages = PdfLayout.pages(PdfLayout.lines(rows, decimals))
            pages.forEachIndexed { pageIndex, pageLines ->
                val page = document.startPage(PdfDocument.PageInfo.Builder(595, 842, pageIndex + 1).create())
                val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 10f }
                pageLines.forEachIndexed { lineIndex, line -> page.canvas.drawText(line, 36f, 44f + lineIndex * 16f, paint) }
                page.canvas.drawText("Page ${pageIndex + 1} of ${pages.size}", 36f, 812f, paint)
                document.finishPage(page)
            }
            FileOutputStream(file).use(document::writeTo)
        } finally {
            document.close()
        }
    }
}
