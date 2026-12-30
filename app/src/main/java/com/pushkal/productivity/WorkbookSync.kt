package com.pushkal.productivity

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.apache.poi.ss.usermodel.DataFormatter
import org.apache.poi.ss.usermodel.Row
import org.apache.poi.ss.usermodel.WorkbookFactory
import org.apache.poi.xssf.usermodel.XSSFWorkbook

data class WorkbookSyncResult(
    val tasks: List<TaskItem>,
    val message: String
)

/**
 * Two-way bridge between the app's local task list and a user-selected XLSX file.
 * The selected folder can be on device storage or a cloud document provider such as Drive.
 */
enum class WorkbookStartMode { CREATE_NEW, IMPORT_EXISTING, NORMAL }

object WorkbookSync {
    private const val FILE_NAME = "Productivity Tracker.xlsx"
    private val headers = listOf("ID", "Date", "Task", "Start", "End", "Category", "Priority", "Notes", "Completed")

    init {
        // poi-android supplies Aalto's StAX implementation for Android.
        System.setProperty("org.apache.poi.javax.xml.stream.XMLInputFactory", "com.fasterxml.aalto.stax.InputFactoryImpl")
        System.setProperty("org.apache.poi.javax.xml.stream.XMLOutputFactory", "com.fasterxml.aalto.stax.OutputFactoryImpl")
        System.setProperty("org.apache.poi.javax.xml.stream.XMLEventFactory", "com.fasterxml.aalto.stax.EventFactoryImpl")
    }

    suspend fun sync(context: Context, folderUri: Uri, localTasks: List<TaskItem>, mode: WorkbookStartMode = WorkbookStartMode.NORMAL, isFile: Boolean = false): Result<WorkbookSyncResult> =
        withContext(Dispatchers.IO) {
            runCatching {
                val folder = if (isFile) null else DocumentFile.fromTreeUri(context, folderUri)
                if (!isFile) {
                    requireNotNull(folder) { "The selected workbook folder is no longer available. Connect it again." }
                    require(folder!!.isDirectory) { "The selected location is not a folder." }
                }
                var file = if (isFile) DocumentFile.fromSingleUri(context, folderUri) else folder!!.findFile(FILE_NAME)
                if (isFile) require(file != null && file!!.exists()) { "The selected workbook could not be found." }
                if (mode == WorkbookStartMode.CREATE_NEW && file != null) {
                    error("A Productivity Tracker.xlsx already exists in this folder. Choose another folder or import the existing workbook.")
                }
                if (mode == WorkbookStartMode.IMPORT_EXISTING && file == null) {
                    error("No Productivity Tracker.xlsx was found in this folder. Choose the folder containing your existing workbook.")
                }
                val isNew = file == null
                if (file == null) file = requireNotNull(folder).createFile(
                    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                    FILE_NAME
                )
                val workbookFile = requireNotNull(file) { "Could not create the workbook in the selected folder." }

                val imported = if (isNew || workbookFile.length() == 0L) {
                    emptyList()
                } else {
                    val input = context.contentResolver.openInputStream(workbookFile.uri)
                        ?: error("Could not read the workbook. Check folder permissions.")
                    input.use { readTasks(it) }
                }

                // Stable IDs make repeated syncs idempotent. Workbook edits update matching tasks;
                // local-only tasks are retained and added to the sheet.
                val merged = localTasks.associateBy { it.id }.toMutableMap()
                imported.forEach { workbookTask -> merged[workbookTask.id] = workbookTask }
                val result = merged.values.sortedWith(compareBy<TaskItem> { it.date }.thenBy { it.start })

                val output = context.contentResolver.openOutputStream(workbookFile.uri, "wt")
                    ?: error("Could not write the workbook. Check folder permissions.")
                output.use { writeTasks(result, it) }

                WorkbookSyncResult(
                    tasks = result,
                    message = if (isNew) "Workbook created and synced · ${result.size} tasks"
                    else "Workbook synced · ${imported.size} imported · ${result.size} total tasks"
                )
            }
        }

    private fun readTasks(input: java.io.InputStream): List<TaskItem> {
        val workbook = WorkbookFactory.create(input)
        workbook.use { book ->
            val sheet = book.getSheet("Tasks") ?: book.getSheetAt(0)
            if (sheet.physicalNumberOfRows < 2) return emptyList()
            val formatter = DataFormatter()
            val header = sheet.getRow(0) ?: return emptyList()
            val columns = headers.associateWith { name ->
                (0 until header.lastCellNum.toInt()).firstOrNull {
                    formatter.formatCellValue(header.getCell(it)).trim().equals(name, true)
                } ?: -1
            }
            fun cell(row: Row, name: String, fallback: String = ""): String {
                val index = columns[name] ?: -1
                return if (index < 0) fallback else formatter.formatCellValue(row.getCell(index)).trim().ifBlank { fallback }
            }
            val tasks = mutableListOf<TaskItem>()
            for (index in 1..sheet.lastRowNum) {
                val row = sheet.getRow(index) ?: continue
                val id = cell(row, "ID").toLongOrNull() ?: continue
                val title = cell(row, "Task")
                val date = cell(row, "Date")
                if (title.isBlank() || date.isBlank()) continue
                tasks += TaskItem(
                    id = id,
                    title = title,
                    date = date,
                    start = cell(row, "Start", "09:00"),
                    end = cell(row, "End", "10:00"),
                    category = cell(row, "Category", "Personal"),
                    high = cell(row, "Priority").equals("High", true),
                    notes = cell(row, "Notes"),
                    done = cell(row, "Completed").equals("TRUE", true) ||
                        cell(row, "Completed").equals("Yes", true)
                )
            }
            return tasks
        }
    }

    private fun writeTasks(tasks: List<TaskItem>, output: java.io.OutputStream) {
        XSSFWorkbook().use { workbook ->
            val sheet = workbook.createSheet("Tasks")
            val headerStyle = workbook.createCellStyle().apply {
                setFillForegroundColor(org.apache.poi.ss.usermodel.IndexedColors.DARK_GREEN.index)
                setFillPattern(org.apache.poi.ss.usermodel.FillPatternType.SOLID_FOREGROUND)
                setFont(workbook.createFont().apply {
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
            tasks.forEachIndexed { rowIndex, task ->
                val row = sheet.createRow(rowIndex + 1)
                val values = listOf(
                    task.id.toString(), task.date, task.title, task.start, task.end,
                    task.category, if (task.high) "High" else "Normal", task.notes,
                    if (task.done) "TRUE" else "FALSE"
                )
                values.forEachIndexed { index, value -> row.createCell(index).setCellValue(value) }
            }
            headers.indices.forEach { sheet.setColumnWidth(it, when (it) {
                2, 7 -> 28 * 256
                else -> 16 * 256
            }) }
            sheet.createFreezePane(0, 1)
            workbook.write(output)
        }
    }
}
