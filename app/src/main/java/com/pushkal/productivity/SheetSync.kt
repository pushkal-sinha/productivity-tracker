package com.pushkal.productivity

import android.content.Context
import android.net.Uri
import org.apache.poi.ss.usermodel.DataFormatter
import org.apache.poi.ss.usermodel.DateUtil
import org.apache.poi.ss.util.CellRangeAddress
import org.apache.poi.ss.usermodel.WorkbookFactory
import org.apache.poi.xssf.usermodel.XSSFWorkbook
import org.json.JSONArray
import org.json.JSONObject
import java.time.ZoneId
import java.util.UUID

/**
 * A deliberately simple, single-sheet workbook. The nine visible columns are
 * user-editable; a hidden metadata column preserves recurrence and reminder
 * fields that do not belong in the basic spreadsheet layout.
 */
object SheetSync {
    private val headers = listOf(
        "ID", "Date", "Task", "Start", "End", "Category", "Priority", "Notes", "Completed"
    )
    private const val METADATA_HEADER = "__AppData"
    private val legacySheets = listOf("App Data")

    init {
        // poi-android supplies Aalto's StAX implementation on Android.
        System.setProperty("org.apache.poi.javax.xml.stream.XMLInputFactory", "com.fasterxml.aalto.stax.InputFactoryImpl")
        System.setProperty("org.apache.poi.javax.xml.stream.XMLOutputFactory", "com.fasterxml.aalto.stax.OutputFactoryImpl")
        System.setProperty("org.apache.poi.javax.xml.stream.XMLEventFactory", "com.fasterxml.aalto.stax.EventFactoryImpl")
    }

    fun write(context: Context, uri: Uri, snapshot: String, existingFile: Boolean = true) {
        val tasks = parseTasks(snapshot)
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
            populateWorkbook(book, tasks)
            val output = context.contentResolver.openOutputStream(uri, "wt")
                ?: error("Cannot write to the selected spreadsheet.")
            output.use { book.write(it) }
        }
    }

    /**
     * Three-way sync using the last synced task list as a baseline.
     * Excel-only edits/deletions are imported; app-only edits/deletions are
     * retained; simultaneous edits to one task prefer the app copy.
     */
    fun sync(context: Context, uri: Uri, snapshot: String, baselineJson: String): JSONArray {
        val local = parseTasks(snapshot)
        val baseline = runCatching { JSONArray(baselineJson) }.getOrDefault(JSONArray())
        val workbookTasks = readTasks(context, uri, baseline)
        val merged = mergeTasks(baseline, local, workbookTasks)
        writeTasks(context, uri, merged)
        return merged
    }

    fun readTasks(context: Context, uri: Uri, baseline: JSONArray = JSONArray()): JSONArray {
        val input = context.contentResolver.openInputStream(uri)
            ?: error("Cannot read the selected spreadsheet.")
        input.use {
            WorkbookFactory.create(it).use { book -> return readWorkbook(book, baseline) }
        }
    }

    internal fun parseTasks(snapshot: String): JSONArray {
        val root = JSONObject(snapshot)
        return root.optJSONArray("tasks")
            ?: throw IllegalArgumentException("Spreadsheet sync requires a tasks array.")
    }

    internal fun populateWorkbook(book: XSSFWorkbook, tasks: JSONArray) {
        (legacySheets + "Tasks").forEach { name ->
            val index = book.getSheetIndex(name)
            if (index >= 0) book.removeSheetAt(index)
        }

        val sheet = book.createSheet("Tasks")
        val headerStyle = book.createCellStyle().apply {
            setFillForegroundColor(org.apache.poi.ss.usermodel.IndexedColors.DARK_GREEN.index)
            setFillPattern(org.apache.poi.ss.usermodel.FillPatternType.SOLID_FOREGROUND)
            setFont(book.createFont().apply {
                bold = true
                color = org.apache.poi.ss.usermodel.IndexedColors.WHITE.index
            })
        }
        val header = sheet.createRow(0)
        headers.forEachIndexed { index, title ->
            header.createCell(index).apply {
                setCellValue(title)
                cellStyle = headerStyle
            }
        }
        header.createCell(headers.size).apply {
            setCellValue(METADATA_HEADER)
            cellStyle = headerStyle
        }

        for (index in 0 until tasks.length()) {
            val task = tasks.optJSONObject(index) ?: continue
            val row = sheet.createRow(index + 1)
            val id = task.optString("id").ifBlank { UUID.randomUUID().toString() }
            val date = task.optString("date")
            val doneDates = task.optJSONArray("done") ?: JSONArray()
            val completed = (0 until doneDates.length()).any { doneDates.optString(it) == date }
            val values = listOf(
                id,
                date,
                task.optString("title"),
                task.optString("start", "09:00"),
                task.optString("end", "09:30"),
                task.optString("cat", "Work"),
                if (task.optBoolean("high", false)) "High" else "Normal",
                task.optString("notes"),
                if (completed) "TRUE" else "FALSE"
            )
            values.forEachIndexed { column, value -> row.createCell(column).setCellValue(value) }
            row.createCell(headers.size).setCellValue(task.toString())
        }

        sheet.setColumnWidth(0, 20 * 256)
        sheet.setColumnWidth(1, 15 * 256)
        sheet.setColumnWidth(2, 32 * 256)
        sheet.setColumnWidth(3, 12 * 256)
        sheet.setColumnWidth(4, 12 * 256)
        sheet.setColumnWidth(5, 18 * 256)
        sheet.setColumnWidth(6, 14 * 256)
        sheet.setColumnWidth(7, 36 * 256)
        sheet.setColumnWidth(8, 13 * 256)
        sheet.setColumnWidth(headers.size, 4 * 256)
        sheet.setColumnHidden(headers.size, true)
        sheet.createFreezePane(0, 1)
        sheet.setAutoFilter(CellRangeAddress(0, tasks.length(), 0, headers.lastIndex))
    }

    internal fun readWorkbook(book: org.apache.poi.ss.usermodel.Workbook, baseline: JSONArray = JSONArray()): JSONArray {
        val formatter = DataFormatter()
        fun readLegacySnapshot(): JSONArray? {
            val legacy = book.getSheet("App Data") ?: return null
            val chunks = (1..legacy.lastRowNum).map { rowIndex ->
                formatter.formatCellValue(legacy.getRow(rowIndex)?.getCell(0)).orEmpty()
            }
            return parseTasks(chunks.joinToString(""))
        }

        val sheet = book.getSheet("Tasks")
        if (sheet == null) {
            return readLegacySnapshot()
                ?: error("This workbook has no Tasks sheet. Choose a Productivity Tracker workbook.")
        }

        val header = sheet.getRow(0) ?: error("The Tasks sheet has no header row.")
        val columns = (0 until header.lastCellNum.toInt().coerceAtLeast(0)).associate { index ->
            formatter.formatCellValue(header.getCell(index)).trim().lowercase() to index
        }
        if (!columns.containsKey("task") || !columns.containsKey("date")) {
            return readLegacySnapshot()
                ?: error("The Tasks sheet must contain Task and Date columns.")
        }
        val baselineById = (0 until baseline.length()).mapNotNull { index ->
            baseline.optJSONObject(index)?.let { it.optString("id") to it }
        }.toMap()

        fun value(row: org.apache.poi.ss.usermodel.Row, name: String): String {
            val index = columns[name.lowercase()] ?: return ""
            val cell = row.getCell(index) ?: return ""
            if (name.equals("Date", true) && cell.cellType == org.apache.poi.ss.usermodel.Cell.CELL_TYPE_NUMERIC && DateUtil.isCellDateFormatted(cell)) {
                return cell.dateCellValue.toInstant().atZone(ZoneId.systemDefault()).toLocalDate().toString()
            }
            return formatter.formatCellValue(cell).trim()
        }

        val result = JSONArray()
        for (rowIndex in 1..sheet.lastRowNum) {
            val row = sheet.getRow(rowIndex) ?: continue
            val title = value(row, "Task")
            val date = value(row, "Date")
            if (title.isBlank() || date.isBlank()) continue

            val id = value(row, "ID").ifBlank { UUID.randomUUID().toString() }
            val metadataIndex = columns[METADATA_HEADER.lowercase()]
            val metadataText = metadataIndex?.let { formatter.formatCellValue(row.getCell(it)).trim() }.orEmpty()
            val record = runCatching {
                if (metadataText.startsWith("{")) JSONObject(metadataText)
                else baselineById[id]?.let { JSONObject(it.toString()) } ?: JSONObject()
            }.getOrElse { baselineById[id]?.let { JSONObject(it.toString()) } ?: JSONObject() }

            if (!record.has("days")) record.put("days", JSONArray())
            if (!record.has("done")) record.put("done", JSONArray())
            if (!record.has("remind")) record.put("remind", JSONArray())
            if (!record.has("onHoliday")) record.put("onHoliday", false)
            if (!record.has("subs")) record.put("subs", "")
            if (!record.has("until")) record.put("until", "")

            record.put("id", id)
            record.put("title", title)
            record.put("date", date)
            record.put("start", value(row, "Start").ifBlank { "09:00" })
            record.put("end", value(row, "End").ifBlank { "09:30" })
            record.put("cat", value(row, "Category").ifBlank { "Work" })
            record.put("high", value(row, "Priority").equals("High", true))
            record.put("notes", value(row, "Notes"))

            val done = record.optJSONArray("done") ?: JSONArray()
            val completed = value(row, "Completed").lowercase() in setOf("true", "yes", "1", "completed", "done", "x")
            val matchingDates = (0 until done.length()).filter { done.optString(it) == date }
            if (completed && matchingDates.isEmpty()) done.put(date)
            if (!completed) matchingDates.asReversed().forEach { done.remove(it) }
            record.put("done", done)
            result.put(record)
        }
        return result
    }

    internal fun mergeTasks(baseline: JSONArray, local: JSONArray, workbook: JSONArray): JSONArray {
        fun index(items: JSONArray): Map<String, JSONObject> = (0 until items.length()).mapNotNull { i ->
            items.optJSONObject(i)?.let { item ->
                item.optString("id").takeIf(String::isNotBlank)?.let { it to item }
            }
        }.toMap()

        val base = index(baseline)
        val app = index(local)
        val sheet = index(workbook)
        val ids = (base.keys + app.keys + sheet.keys).toSortedSet()
        val merged = ids.mapNotNull { id ->
            val before = base[id]
            val localTask = app[id]
            val sheetTask = sheet[id]
            val selected = when {
                before == null -> localTask ?: sheetTask
                localTask == null && sheetTask == null -> null
                localTask == null -> if (sameRecord(sheetTask, before)) null else sheetTask
                sheetTask == null -> if (sameRecord(localTask, before)) null else localTask
                else -> mergeRecord(before, localTask, sheetTask)
            }
            selected
        }.sortedWith(compareBy<JSONObject> { it.optString("date") }.thenBy { it.optString("start") })

        return JSONArray().apply { merged.forEach { put(it) } }
    }

    private fun mergeRecord(
        baseline: JSONObject,
        local: JSONObject,
        workbook: JSONObject
    ): JSONObject {
        val keys = (baseline.keys().asSequence().toList() +
            local.keys().asSequence().toList() +
            workbook.keys().asSequence().toList()).toSet()
        val merged = JSONObject()
        keys.forEach { key ->
            val baseHas = baseline.has(key)
            val localHas = local.has(key)
            val workbookHas = workbook.has(key)
            val baseValue = baseline.opt(key)
            val localValue = local.opt(key)
            val workbookValue = workbook.opt(key)
            val localChanged = !sameValue(localHas, localValue, baseHas, baseValue)
            val useLocal = localChanged // app wins when both sides changed the same field
            val present = if (useLocal) localHas else workbookHas
            if (present) merged.put(key, if (useLocal) localValue ?: JSONObject.NULL else workbookValue ?: JSONObject.NULL)
        }
        return merged
    }

    private fun sameValue(
        leftHas: Boolean,
        left: Any?,
        rightHas: Boolean,
        right: Any?
    ): Boolean = leftHas == rightHas && (!leftHas || normalized(left) == normalized(right))

    private fun sameRecord(left: JSONObject?, right: JSONObject?): Boolean {
        if (left == null || right == null) return left == right
        return normalized(left) == normalized(right)
    }

    private fun normalized(value: Any?): String = when (value) {
        is JSONObject -> value.keys().asSequence().toList().sorted().joinToString(
            prefix = "{", postfix = "}", separator = ","
        ) { key -> "$key:${normalized(value.opt(key))}" }
        is JSONArray -> (0 until value.length()).joinToString(
            prefix = "[", postfix = "]", separator = ","
        ) { index -> normalized(value.opt(index)) }
        JSONObject.NULL -> "null"
        null -> "null"
        else -> value.toString()
    }

    private fun writeTasks(context: Context, uri: Uri, tasks: JSONArray) {
        write(context, uri, JSONObject().put("tasks", tasks).toString(), existingFile = true)
    }
}
