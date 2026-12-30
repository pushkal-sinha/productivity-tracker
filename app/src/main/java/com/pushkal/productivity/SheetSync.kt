package com.pushkal.productivity

import android.content.Context
import android.net.Uri
import org.apache.poi.ss.usermodel.WorkbookFactory
import org.apache.poi.xssf.usermodel.XSSFWorkbook
import org.json.JSONArray
import org.json.JSONObject

/** Stores a complete app snapshot plus readable data tabs in a user-selected XLSX file. */
internal data class SheetTable(
    val name: String,
    val columns: List<String>,
    val rows: List<List<String>>,
    val fullRecords: List<String>
)

object SheetSync {
    private val managedSheets = listOf("App Data", "Tasks", "Movies & Shows", "Books", "Downtime", "Automation")

    fun write(context: Context, uri: Uri, snapshot: String, existingFile: Boolean = true) {
        val data = ProductivitySnapshot.parseAndValidate(snapshot)
        val workbook = if (existingFile) {
            context.contentResolver.openInputStream(uri)?.use { input ->
                val existing = WorkbookFactory.create(input)
                existing as? XSSFWorkbook ?: run {
                    existing.close()
                    error("Please select an .xlsx workbook.")
                }
            } ?: XSSFWorkbook()
        } else XSSFWorkbook()

        workbook.use { book ->
            populateWorkbook(book, data)
            val output = context.contentResolver.openOutputStream(uri, "wt")
                ?: error("Cannot write to the selected spreadsheet.")
            output.use { book.write(it) }
        }
    }

    /** Converts the app snapshot to a stable, testable tabular representation. */
    internal fun buildTables(data: JSONObject): List<SheetTable> {
        val library = data.optJSONObject("library") ?: JSONObject()
        return listOf(
            table("Tasks", data.optJSONArray("tasks"), listOf("ID" to "id", "Title" to "title", "Date" to "date", "Start" to "start", "End" to "end", "Category" to "cat", "Completed dates" to "done")),
            table("Movies & Shows", library.optJSONArray("movies"), listOf("ID" to "id", "Title" to "title", "Type" to "type", "Genre" to "genre", "Year" to "year", "Status" to "status", "Rating" to "rating")),
            table("Books", library.optJSONArray("books"), listOf("ID" to "id", "Title" to "title", "Author" to "author", "Genre" to "genre", "Status" to "status", "Page" to "page", "Pages" to "pages", "Rating" to "rating")),
            table("Downtime", data.optJSONArray("downtime"), listOf("ID" to "id", "Title" to "title", "Kind" to "kind", "Date" to "date", "Start" to "start", "Minutes" to "minutes", "Completed" to "done")),
            table("Automation", data.optJSONArray("autoLog"), listOf("ID" to "id", "Task ID" to "taskId", "Title" to "title", "Date" to "date", "Reason" to "reason", "Status" to "status"))
        )
    }

    private fun table(name: String, values: JSONArray?, columns: List<Pair<String, String>>): SheetTable {
        val rows = mutableListOf<List<String>>()
        val records = mutableListOf<String>()
        for (i in 0 until (values?.length() ?: 0)) {
            val item = values?.optJSONObject(i) ?: continue
            rows += columns.map { (_, key) ->
                when (val value = item.opt(key)) {
                    null, JSONObject.NULL -> ""
                    is String -> value
                    is Number, is Boolean -> value.toString()
                    else -> value.toString()
                }
            }
            records += item.toString()
        }
        return SheetTable(name, columns.map { it.first }, rows, records)
    }

    internal fun encodeSnapshot(data: JSONObject): List<String> =
        data.toString().chunked(30000)

    internal fun decodeSnapshot(chunks: List<String>): String {
        val json = chunks.joinToString("")
        ProductivitySnapshot.parseAndValidate(json)
        return json
    }

    /** Replaces app-managed tabs but leaves unrelated user workbook sheets untouched. */
    internal fun populateWorkbook(book: XSSFWorkbook, data: JSONObject) {
        managedSheets.forEach { name ->
            val index = book.getSheetIndex(name)
            if (index >= 0) book.removeSheetAt(index)
        }

        val raw = book.createSheet("App Data")
        raw.createRow(0).createCell(0).setCellValue("Snapshot JSON (do not edit)")
        encodeSnapshot(data).forEachIndexed { index, chunk ->
            raw.createRow(index + 1).createCell(0).setCellValue(chunk)
        }
        raw.setColumnWidth(0, 100 * 256)

        buildTables(data).forEach { table ->
            val sheet = book.createSheet(table.name)
            val header = sheet.createRow(0)
            table.columns.forEachIndexed { index, title -> header.createCell(index).setCellValue(title) }
            val payloadColumn = table.columns.size
            header.createCell(payloadColumn).setCellValue("Full record JSON")
            table.rows.forEachIndexed { rowIndex, values ->
                val row = sheet.createRow(rowIndex + 1)
                values.forEachIndexed { col, value -> row.createCell(col).setCellValue(value) }
                row.createCell(payloadColumn).setCellValue(table.fullRecords[rowIndex])
            }
            sheet.createFreezePane(0, 1)
            table.columns.indices.forEach { sheet.setColumnWidth(it, 20 * 256) }
            sheet.setColumnWidth(payloadColumn, 50 * 256)
        }
    }

    fun read(context: Context, uri: Uri): String {
        val input = context.contentResolver.openInputStream(uri)
            ?: error("Cannot read the selected spreadsheet.")
        input.use {
            WorkbookFactory.create(it).use { book -> return readWorkbook(book) }
        }
    }

    internal fun readWorkbook(book: org.apache.poi.ss.usermodel.Workbook): String {
        val sheet = book.getSheet("App Data")
            ?: error("This workbook has no Productivity Tracker app data. Sync to it first.")
        val chunks = (1..sheet.lastRowNum).map { rowIndex ->
            sheet.getRow(rowIndex)?.getCell(0)?.stringCellValue.orEmpty()
        }
        return decodeSnapshot(chunks)
    }

}
