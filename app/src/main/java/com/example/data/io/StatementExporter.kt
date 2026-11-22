package com.example.data.io

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import com.example.domain.Formatters
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

data class TabularExportDocument(
    val title: String,
    val subtitleLines: List<String>,
    val headers: List<String>,
    val rows: List<List<String>>,
    val summaryLines: List<String>
)

object StatementExporter {

    fun exportCsv(output: OutputStream, doc: TabularExportDocument) {
        output.write(byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte())) // UTF-8 BOM for Arabic Excel
        val sb = StringBuilder()
        sb.appendLine(escapeCsv(doc.title))
        doc.subtitleLines.forEach { sb.appendLine(escapeCsv(it)) }
        sb.appendLine()
        sb.appendLine(doc.headers.joinToString(",") { escapeCsv(it) })
        for (row in doc.rows) {
            sb.appendLine(row.joinToString(",") { escapeCsv(it) })
        }
        if (doc.summaryLines.isNotEmpty()) {
            sb.appendLine()
            doc.summaryLines.forEach { sb.appendLine(escapeCsv(it)) }
        }
        output.write(sb.toString().toByteArray(Charsets.UTF_8))
        output.flush()
    }

    private fun escapeCsv(value: String): String {
        val needsQuotes = value.contains(',') || value.contains('"') || value.contains('\n') || value.contains('\r')
        return if (needsQuotes) {
            "\"${value.replace("\"", "\"\"")}\""
        } else {
            value
        }
    }

    fun exportPdf(output: OutputStream, doc: TabularExportDocument) {
        val pdf = PdfDocument()
        val nativeSucceeded = try {
            val pageWidth = 595 // A4
            val pageHeight = 842
            val margin = 32f
            val contentWidth = pageWidth - (margin * 2)

            val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#103B59")
                textSize = 16f
                typeface = Typeface.DEFAULT_BOLD
                textAlign = Paint.Align.RIGHT
            }
            val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#4A5568")
                textSize = 10.5f
                textAlign = Paint.Align.RIGHT
            }
            val headerBgPaint = Paint().apply {
                color = Color.parseColor("#103B59")
                style = Paint.Style.FILL
            }
            val headerTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 9.5f
                typeface = Typeface.DEFAULT_BOLD
                textAlign = Paint.Align.RIGHT
            }
            val cellPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#252525")
                textSize = 9f
                textAlign = Paint.Align.RIGHT
            }
            val stripePaint = Paint().apply {
                color = Color.parseColor("#F2F5FA")
                style = Paint.Style.FILL
            }
            val linePaint = Paint().apply {
                color = Color.parseColor("#E5E7EB")
                strokeWidth = 0.8f
            }

            var pageNumber = 1
            var page = pdf.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create())
            var canvas: Canvas = page.canvas
            var y = 44f

            fun drawTableHeader() {
                val colCount = doc.headers.size.coerceAtLeast(1)
                val colW = contentWidth / colCount
                canvas.drawRect(margin, y, pageWidth - margin, y + 24f, headerBgPaint)
                doc.headers.forEachIndexed { idx, h ->
                    val rightX = (pageWidth - margin) - (idx * colW) - 6f
                    canvas.drawText(h.take(18), rightX, y + 16f, headerTextPaint)
                }
                y += 28f
            }

            canvas.drawText(doc.title, pageWidth - margin, y, titlePaint)
            y += 18f
            doc.subtitleLines.forEach { line ->
                canvas.drawText(line, pageWidth - margin, y, subPaint)
                y += 14f
            }
            y += 8f
            drawTableHeader()

            val colCount = doc.headers.size.coerceAtLeast(1)
            val colW = contentWidth / colCount

            doc.rows.forEachIndexed { rowIdx, row ->
                if (y > pageHeight - 70f) {
                    pdf.finishPage(page)
                    pageNumber++
                    page = pdf.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create())
                    canvas = page.canvas
                    y = 40f
                    drawTableHeader()
                }
                if (rowIdx % 2 == 1) {
                    canvas.drawRect(margin, y - 12f, pageWidth - margin, y + 8f, stripePaint)
                }
                row.forEachIndexed { colIdx, value ->
                    if (colIdx < colCount) {
                        val rightX = (pageWidth - margin) - (colIdx * colW) - 6f
                        canvas.drawText(value.take(22), rightX, y + 2f, cellPaint)
                    }
                }
                canvas.drawLine(margin, y + 8f, pageWidth - margin, y + 8f, linePaint)
                y += 20f
            }

            if (doc.summaryLines.isNotEmpty()) {
                if (y > pageHeight - (doc.summaryLines.size * 18f + 40f)) {
                    pdf.finishPage(page)
                    pageNumber++
                    page = pdf.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create())
                    canvas = page.canvas
                    y = 44f
                }
                y += 14f
                doc.summaryLines.forEach { line ->
                    canvas.drawText(line, pageWidth - margin, y, titlePaint.apply { textSize = 11f })
                    y += 16f
                }
            }

            pdf.finishPage(page)
            pdf.writeTo(output)
            output.flush()
            true
        } catch (_: Throwable) {
            false
        } finally {
            runCatching { pdf.close() }
        }

        if (!nativeSucceeded) {
            writeMinimalPdfFallback(output, doc)
        }
    }

    private fun writeMinimalPdfFallback(output: OutputStream, doc: TabularExportDocument) {
        val lines = buildList {
            add(doc.title)
            addAll(doc.subtitleLines)
            add(doc.headers.joinToString(" | "))
            doc.rows.forEach { add(it.joinToString(" | ")) }
            addAll(doc.summaryLines)
        }
        val streamContent = buildString {
            appendLine("BT")
            appendLine("/F1 11 Tf")
            var y = 780
            lines.take(40).forEach { line ->
                val asciiSafe = line.replace("(", "[").replace(")", "]")
                    .map { if (it.code in 32..126) it else '?' }
                    .joinToString("")
                appendLine("1 0 0 1 40 $y Tm ($asciiSafe) Tj")
                y -= 16
            }
            appendLine("ET")
        }
        val objects = listOf(
            "1 0 obj << /Type /Catalog /Pages 2 0 R >> endobj\n",
            "2 0 obj << /Type /Pages /Kids [3 0 R] /Count 1 >> endobj\n",
            "3 0 obj << /Type /Page /Parent 2 0 R /MediaBox [0 0 595 842] /Contents 4 0 R /Resources << /Font << /F1 5 0 R >> >> >> endobj\n",
            "4 0 obj << /Length ${streamContent.toByteArray(Charsets.US_ASCII).size} >> stream\n$streamContent\nendstream endobj\n",
            "5 0 obj << /Type /Font /Subtype /Type1 /BaseFont /Helvetica >> endobj\n"
        )
        val out = StringBuilder("%PDF-1.4\n")
        val offsets = mutableListOf(0)
        objects.forEach { obj ->
            offsets += out.length
            out.append(obj)
        }
        val xrefPos = out.length
        out.append("xref\n0 ${objects.size + 1}\n0000000000 65535 f \n")
        offsets.drop(1).forEach { off ->
            out.append(String.format("%010d 00000 n \n", off))
        }
        out.append("trailer << /Size ${objects.size + 1} /Root 1 0 R >>\nstartxref\n$xrefPos\n%%EOF\n")
        output.write(out.toString().toByteArray(Charsets.UTF_8))
        output.flush()
    }

    /**
     * Generates a valid OOXML Excel (.xlsx) workbook using ZipOutputStream.
     */
    fun exportXlsx(output: OutputStream, doc: TabularExportDocument) {
        val allRows = buildList {
            add(listOf(doc.title))
            doc.subtitleLines.forEach { add(listOf(it)) }
            add(emptyList())
            add(doc.headers)
            addAll(doc.rows)
            if (doc.summaryLines.isNotEmpty()) {
                add(emptyList())
                doc.summaryLines.forEach { add(listOf(it)) }
            }
        }

        val sheetXml = buildString {
            append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
            append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">""")
            append("""<sheetViews><sheetView rightToLeft="1" workbookViewId="0"/></sheetViews>""")
            append("<sheetData>")
            allRows.forEachIndexed { rIdx, row ->
                val rowNum = rIdx + 1
                append("""<row r="$rowNum">""")
                row.forEachIndexed { cIdx, cellVal ->
                    val colRef = columnIndexToLetters(cIdx) + rowNum
                    val numeric = Formatters.parseSafeAmount(cellVal)
                    val isPureNumber = numeric != null && cellVal.trim().matches(Regex("^-?[0-9.,]+$"))
                    if (isPureNumber) {
                        append("""<c r="$colRef"><v>$numeric</v></c>""")
                    } else {
                        append("""<c r="$colRef" t="inlineStr"><is><t>${escapeXml(cellVal)}</t></is></c>""")
                    }
                }
                append("</row>")
            }
            append("</sheetData></worksheet>")
        }

        val contentTypes = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
  <Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
</Types>"""

        val rootRels = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
</Relationships>"""

        val workbook = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
  <sheets><sheet name="Report" sheetId="1" r:id="rId1"/></sheets>
</workbook>"""

        val workbookRels = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/>
</Relationships>"""

        val buffer = ByteArrayOutputStream()
        ZipOutputStream(buffer).use { zip ->
            fun addEntry(name: String, content: String) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(content.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }
            addEntry("[Content_Types].xml", contentTypes)
            addEntry("_rels/.rels", rootRels)
            addEntry("xl/workbook.xml", workbook)
            addEntry("xl/_rels/workbook.xml.rels", workbookRels)
            addEntry("xl/worksheets/sheet1.xml", sheetXml)
        }
        output.write(buffer.toByteArray())
        output.flush()
    }

    private fun columnIndexToLetters(index: Int): String {
        var n = index
        val sb = StringBuilder()
        while (n >= 0) {
            sb.insert(0, ('A'.code + (n % 26)).toChar())
            n = (n / 26) - 1
        }
        return sb.toString()
    }

    private fun escapeXml(s: String): String = s
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&apos;")

    fun shareExportedFile(context: Context, fileName: String, mimeType: String, writer: (OutputStream) -> Unit) {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val file = File(dir, fileName)
        file.outputStream().use { writer(it) }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(Intent.createChooser(shareIntent, "مشاركة أو حفظ التقرير").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        })
    }
}
