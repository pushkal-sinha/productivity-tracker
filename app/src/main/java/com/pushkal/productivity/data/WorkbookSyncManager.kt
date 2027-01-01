package com.pushkal.productivity.data

import android.content.Context
import android.net.Uri
import com.pushkal.productivity.ui.model.MyDayStoreState
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory

data class WorkbookImportReport(
    val importedTasksCount: Int,
    val mergedState: MyDayStoreState,
    val warnings: List<String> = emptyList()
)

object WorkbookSyncManager {
    const val DEFAULT_WORKBOOK_NAME = "Productivity Tracker.xlsx"

    fun readWorkbookFromUri(context: Context, uri: Uri): Result<String> = runCatching {
        val name = uri.lastPathSegment?.lowercase().orEmpty()
        val stream = context.contentResolver.openInputStream(uri)
            ?: error("Unable to open selected workbook.")
        stream.use { input ->
            if (name.endsWith(".xlsx") || isZipStream(input)) {
                context.contentResolver.openInputStream(uri)!!.use { zipStream ->
                    parseXlsxToCsv(zipStream)
                }
            } else {
                BufferedReader(InputStreamReader(input)).readText()
            }
        }
    }

    private fun isZipStream(stream: java.io.InputStream): Boolean {
        val header = ByteArray(2)
        val read = stream.read(header)
        return read == 2 && header[0] == 'P'.code.toByte() && header[1] == 'K'.code.toByte()
    }

    private fun parseXlsxToCsv(inputStream: java.io.InputStream): String {
        val sharedStrings = mutableListOf<String>()
        val sheetRows = mutableListOf<List<String>>()
        val zipEntries = mutableMapOf<String, ByteArray>()

        ZipInputStream(inputStream).use { zis ->
            var entry: ZipEntry? = zis.nextEntry
            while (entry != null) {
                if (!entry.isDirectory) {
                    zipEntries[entry.name] = zis.readBytes()
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }

        zipEntries["xl/sharedStrings.xml"]?.let { bytes ->
            sharedStrings.addAll(parseSharedStrings(bytes))
        }

        val sheetEntryKey = zipEntries.keys.firstOrNull {
            it.startsWith("xl/worksheets/sheet") && it.endsWith(".xml")
        } ?: error("Workbook missing worksheet XML.")

        sheetRows.addAll(parseWorksheetRows(zipEntries.getValue(sheetEntryKey), sharedStrings))
        if (sheetRows.isEmpty()) error("Workbook worksheet is empty.")

        return sheetRows.joinToString("\n") { row ->
            row.joinToString(",") { cell -> cell.replace(",", " ") }
        }
    }

    private fun parseSharedStrings(bytes: ByteArray): List<String> {
        val factory = XmlPullParserFactory.newInstance()
        val parser = factory.newPullParser()
        parser.setInput(bytes.inputStream(), "UTF-8")
        val strings = mutableListOf<String>()
        val current = StringBuilder()
        var inSi = false
        var inText = false
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    if (parser.name == "si") {
                        inSi = true
                        current.clear()
                    } else if (inSi && parser.name == "t") {
                        inText = true
                    }
                }
                XmlPullParser.TEXT -> if (inText) current.append(parser.text)
                XmlPullParser.END_TAG -> {
                    if (parser.name == "t") inText = false
                    if (parser.name == "si") {
                        strings.add(current.toString())
                        inSi = false
                    }
                }
            }
            event = parser.next()
        }
        return strings
    }

    private fun parseWorksheetRows(bytes: ByteArray, sharedStrings: List<String>): List<List<String>> {
        val factory = XmlPullParserFactory.newInstance()
        val parser = factory.newPullParser()
        parser.setInput(bytes.inputStream(), "UTF-8")
        val rows = mutableListOf<List<String>>()
        var currentRow = mutableListOf<String>()
        var cellType: String? = null
        var inValue = false
        val valueBuf = StringBuilder()
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    when (parser.name) {
                        "row" -> currentRow = mutableListOf()
                        "c" -> {
                            cellType = parser.getAttributeValue(null, "t")
                            valueBuf.clear()
                        }
                        "v", "t" -> if (cellType != null) inValue = true
                    }
                }
                XmlPullParser.TEXT -> if (inValue) valueBuf.append(parser.text)
                XmlPullParser.END_TAG -> {
                    when (parser.name) {
                        "v", "t" -> inValue = false
                        "c" -> {
                            val raw = valueBuf.toString()
                            val resolved = if (cellType == "s") {
                                sharedStrings.getOrNull(raw.toIntOrNull() ?: -1).orEmpty()
                            } else {
                                raw
                            }
                            currentRow.add(resolved)
                            cellType = null
                        }
                        "row" -> if (currentRow.any { it.isNotBlank() }) rows.add(currentRow)
                    }
                }
            }
            event = parser.next()
        }
        return rows
    }

    fun mergeFromRawText(state: MyDayStoreState, rawText: String): Result<WorkbookImportReport> {
        val parsedTasks = MyDayStoreEngine.parseWorkbookRows(rawText).getOrElse {
            return Result.failure(it)
        }
        val merged = MyDayStoreEngine.mergeWorkbookSnapshot(
            state = state,
            importedTasks = parsedTasks,
            importedHolidays = state.holidays,
            importedEvents = state.events
        ).getOrElse { return Result.failure(it) }

        val warnings = mutableListOf<String>()
        val localIds = state.tasks.map { it.id }.toSet()
        val overwritten = parsedTasks.count { it.id in localIds }
        if (overwritten > 0) {
            warnings += "$overwritten existing task(s) updated from workbook (workbook wins)."
        }
        return Result.success(
            WorkbookImportReport(
                importedTasksCount = parsedTasks.size,
                mergedState = merged,
                warnings = warnings
            )
        )
    }

    fun writeWorkbookToUri(context: Context, uri: Uri, state: MyDayStoreState): Result<Unit> = runCatching {
        val name = uri.lastPathSegment?.lowercase().orEmpty()
        val stream = context.contentResolver.openOutputStream(uri)
            ?: error("Unable to write to selected workbook.")
        stream.use { out ->
            if (name.endsWith(".csv") || name.endsWith(".tsv")) {
                OutputStreamWriter(out).use { writer ->
                    writer.write(MyDayStoreEngine.exportWorkbookCsv(state))
                }
            } else {
                writeMinimalXlsx(out, state)
            }
        }
    }

    private fun writeMinimalXlsx(out: java.io.OutputStream, state: MyDayStoreState) {
        val headers = listOf("ID", "Date", "Task", "Start", "End", "Category", "Priority", "Notes", "Completed")
        val rows = listOf(headers) + state.tasks.map { t ->
            listOf(
                t.id,
                t.dateIso,
                t.title,
                t.start,
                t.end,
                t.category,
                if (t.highPriority) "High" else "Normal",
                t.notes,
                t.isDone.toString()
            )
        }

        fun escapeXml(s: String): String = s
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")

        val sheetRowsXml = buildString {
            rows.forEachIndexed { rIdx, cols ->
                val rowNum = rIdx + 1
                append("<row r=\"$rowNum\">")
                cols.forEachIndexed { cIdx, value ->
                    val colLetter = ('A'.code + cIdx).toChar()
                    append("<c r=\"$colLetter$rowNum\" t=\"inlineStr\"><is><t>")
                    append(escapeXml(value))
                    append("</t></is></c>")
                }
                append("</row>")
            }
        }

        val sheetXml = """<?xml version="1.0" encoding="UTF-8"?>
<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
  <sheetData>$sheetRowsXml</sheetData>
</worksheet>"""

        val contentTypesXml = """<?xml version="1.0" encoding="UTF-8"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
  <Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
</Types>"""

        val rootRelsXml = """<?xml version="1.0" encoding="UTF-8"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
</Relationships>"""

        val workbookXml = """<?xml version="1.0" encoding="UTF-8"?>
<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
  <sheets><sheet name="Tasks" sheetId="1" r:id="rId1"/></sheets>
</workbook>"""

        val workbookRelsXml = """<?xml version="1.0" encoding="UTF-8"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/>
</Relationships>"""

        ZipOutputStream(out).use { zos ->
            fun addEntry(path: String, content: String) {
                zos.putNextEntry(ZipEntry(path))
                zos.write(content.toByteArray(Charsets.UTF_8))
                zos.closeEntry()
            }
            addEntry("[Content_Types].xml", contentTypesXml)
            addEntry("_rels/.rels", rootRelsXml)
            addEntry("xl/workbook.xml", workbookXml)
            addEntry("xl/_rels/workbook.xml.rels", workbookRelsXml)
            addEntry("xl/worksheets/sheet1.xml", sheetXml)
        }
    }
}
