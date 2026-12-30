package com.pushkal.productivity

import android.content.Context
import android.net.Uri
import org.apache.poi.ss.usermodel.WorkbookFactory
import org.apache.poi.xssf.usermodel.XSSFWorkbook
import org.json.JSONArray
import org.json.JSONObject

/** Stores a complete app snapshot plus readable data tabs in a user-selected XLSX file. */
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

    /** Replaces app-managed tabs but leaves unrelated user workbook sheets untouched. */
    internal fun populateWorkbook(book: XSSFWorkbook, data: JSONObject) {
        managedSheets.forEach { name ->
            val index = book.getSheetIndex(name)
            if (index >= 0) book.removeSheetAt(index)
        }

        val raw = book.createSheet("App Data")
        raw.createRow(0).createCell(0).setCellValue("Snapshot JSON (do not edit)")
        val json = data.toString()
        json.chunked(30000).forEachIndexed { index, chunk ->
            raw.createRow(index + 1).createCell(0).setCellValue(chunk)
        }
        raw.setColumnWidth(0, 100 * 256)

        writeArray(book, "Tasks", data.optJSONArray("tasks"), listOf("ID", "Title", "Date", "Start", "End", "Category", "Status"))
        val library = data.optJSONObject("library") ?: JSONObject()
        writeArray(book, "Movies & Shows", library.optJSONArray("movies"), listOf("ID", "Title", "Type", "Genre", "Year", "Status", "Rating"))
        writeArray(book, "Books", library.optJSONArray("books"), listOf("ID", "Title", "Author", "Genre", "Status", "Page", "Pages", "Rating"))
        writeArray(book, "Downtime", data.optJSONArray("downtime"), listOf("ID", "Title", "Kind", "Date", "Start", "Minutes", "Status"))
        writeArray(book, "Automation", data.optJSONArray("autoLog"), listOf("ID", "Task ID", "Title", "Date", "Reason", "Status"))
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
        val json = buildString {
            for (rowIndex in 1..sheet.lastRowNum) {
                append(sheet.getRow(rowIndex)?.getCell(0)?.stringCellValue.orEmpty())
            }
        }
        ProductivitySnapshot.parseAndValidate(json)
        return json
    }

    private fun writeArray(book: XSSFWorkbook, name: String, values: JSONArray?, columns: List<String>) {
        val sheet = book.createSheet(name)
        val header = sheet.createRow(0)
        columns.forEachIndexed { index, title -> header.createCell(index).setCellValue(title) }
        val payloadColumn = columns.size
        header.createCell(payloadColumn).setCellValue("Full record JSON")
        for (i in 0 until (values?.length() ?: 0)) {
            val item = values?.optJSONObject(i) ?: continue
            val row = sheet.createRow(i + 1)
            columns.forEachIndexed { col, key ->
                val value = item.opt(key)
                row.createCell(col).setCellValue(
                    when (value) {
                        null, JSONObject.NULL -> ""
                        is String -> value
                        is Number, is Boolean -> value.toString()
                        else -> value.toString()
                    }
                )
            }
            row.createCell(payloadColumn).setCellValue(item.toString())
        }
        sheet.createFreezePane(0, 1)
        columns.indices.forEach { sheet.setColumnWidth(it, 20 * 256) }
        sheet.setColumnWidth(payloadColumn, 50 * 256)
    }
}
