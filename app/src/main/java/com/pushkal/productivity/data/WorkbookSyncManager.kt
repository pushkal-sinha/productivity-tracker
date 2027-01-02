package com.pushkal.productivity.data

import android.content.Context
import android.net.Uri
import com.google.gson.Gson
import com.pushkal.productivity.ui.model.MyDayStoreState
import com.pushkal.productivity.ui.model.StoreStatus
import com.pushkal.productivity.ui.model.TaskItem
import com.pushkal.productivity.ui.model.EventItem
import com.pushkal.productivity.ui.model.GoalItem
import com.pushkal.productivity.ui.model.DowntimeItem
import com.pushkal.productivity.ui.model.WatchlistItem
import com.pushkal.productivity.ui.model.BookItem
import com.pushkal.productivity.ui.model.HolidayItem
import com.pushkal.productivity.ui.model.FocusSession
import com.pushkal.productivity.ui.model.RecurrenceRule
import com.pushkal.productivity.ui.model.RecurrenceType
import java.io.ByteArrayInputStream
import java.io.OutputStream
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

/**
 * A versioned AppData worksheet stores the complete state losslessly. Other
 * worksheets expose readable tables for review. Keep AppData as the first sheet
 * when editing the workbook; it is the authoritative backup/sync payload.
 */
object WorkbookSyncManager {
    const val DEFAULT_WORKBOOK_NAME = "Productivity Tracker.xlsx"
    private const val MARKER = "MYDAY_SYNC_V1:"
    private const val CHUNK_SIZE = 30000
    private val gson = Gson()

    fun encodeSnapshot(state: MyDayStoreState): String =
        MARKER + gson.toJson(state.copy(status = StoreStatus.READY, errorMessage = null))

    fun decodeSnapshot(raw: String): Result<MyDayStoreState> = runCatching {
        require(raw.startsWith(MARKER)) { "This workbook does not contain a Productivity Tracker snapshot." }
        val restored = gson.fromJson(raw.removePrefix(MARKER), MyDayStoreState::class.java)
            ?: error("Workbook snapshot is empty.")
        require(restored.tasks.map { it.id }.distinct().size == restored.tasks.size) { "Duplicate task IDs found in workbook." }
        require(restored.events.map { it.id }.distinct().size == restored.events.size) { "Duplicate event IDs found in workbook." }
        require(restored.goals.map { it.id }.distinct().size == restored.goals.size) { "Duplicate goal IDs found in workbook." }
        val restoredPreferences = restored.preferences ?: com.pushkal.productivity.ui.model.AppPreferences()
        restored.copy(
            status = StoreStatus.READY,
            errorMessage = null,
            lastWorkbookSyncIso = MyDayStoreEngine.nowIso(),
            tasks = restored.tasks.orEmpty().map { task ->
                task.copy(
                    subtasks = task.subtasks.orEmpty(),
                    completedSubtaskIndexes = task.completedSubtaskIndexes.orEmpty()
                )
            },
            goals = restored.goals.orEmpty().map { goal -> goal.copy(linkedTaskIds = goal.linkedTaskIds.orEmpty()) },
            focusSessions = restored.focusSessions.orEmpty(),
            syncQueue = emptyList(),
            preferences = restoredPreferences.copy(customCategories = restoredPreferences.customCategories.orEmpty())
        )
    }

    fun importWorkbookFromUri(context: Context, uri: Uri, current: MyDayStoreState): Result<WorkbookImportReport> = runCatching {
        val bytes = context.contentResolver.openInputStream(uri)?.use { input ->
            val output = java.io.ByteArrayOutputStream()
            val buffer = ByteArray(8192)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                require(output.size().toLong() + count <= 16L * 1024 * 1024) { "Workbook exceeds 16 MB." }
                output.write(buffer, 0, count)
            }
            output.toByteArray()
        }
            ?: error("Unable to open selected workbook.")
        if (bytes.size < 2 || bytes[0] != 'P'.code.toByte() || bytes[1] != 'K'.code.toByte()) {
            val text = bytes.toString(Charsets.UTF_8).removePrefix("\uFEFF")
            return@runCatching mergeFromRawText(current, text).getOrThrow()
        }
        val entries = mutableMapOf<String, ByteArray>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                if (!entry.isDirectory && (entry.name == "xl/workbook.xml" ||
                    entry.name == "xl/_rels/workbook.xml.rels" ||
                    entry.name == "xl/sharedStrings.xml" ||
                    entry.name.startsWith("xl/worksheets/"))) {
                    val output = java.io.ByteArrayOutputStream()
                    val buffer = ByteArray(8192)
                    var total = 0
                    while (true) {
                        val count = zip.read(buffer)
                        if (count < 0) break
                        total += count
                        require(total <= 8 * 1024 * 1024 && entries.values.sumOf { it.size.toLong() } + total <= 32L * 1024 * 1024) {
                            "Workbook is too large to import safely."
                        }
                        output.write(buffer, 0, count)
                    }
                    entries[entry.name] = output.toByteArray()
                }
                zip.closeEntry()
                entry = zip.nextEntry
            }
        }
        val shared = entries["xl/sharedStrings.xml"]?.let { parseSharedStrings(it) }.orEmpty()
        val sheetFiles = parseSheetFiles(
            entries["xl/workbook.xml"] ?: error("Workbook metadata is missing."),
            entries["xl/_rels/workbook.xml.rels"] ?: error("Workbook relationships are missing.")
        )
        val rowsByName = sheetFiles.mapNotNull { (name, file) ->
            val xml = entries[file] ?: return@mapNotNull null
            name to parseWorksheet(xml, shared)
        }.toMap()
        val appData = rowsByName["AppData"].orEmpty().mapNotNull { it.firstOrNull() }.joinToString("")
        val base = if (appData.startsWith(MARKER)) decodeSnapshot(appData).getOrThrow() else current
        val imported = applyEditableSheets(base, rowsByName)
        WorkbookImportReport(
            importedTasksCount = imported.tasks.size,
            mergedState = imported.copy(lastWorkbookSyncIso = MyDayStoreEngine.nowIso(), syncQueue = emptyList()),
            warnings = listOf("Imported editable worksheet rows. AppData preserves advanced settings and recurrence metadata.")
        )
    }

    private fun parseSheetFiles(workbookBytes: ByteArray, relationshipsBytes: ByteArray): List<Pair<String, String>> {
        val relParser = XmlPullParserFactory.newInstance().newPullParser()
        relParser.setInput(relationshipsBytes.inputStream(), "UTF-8")
        val targets = mutableMapOf<String, String>()
        var event = relParser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG && relParser.name == "Relationship") {
                val id = relParser.getAttributeValue(null, "Id")
                val target = relParser.getAttributeValue(null, "Target")
                if (!id.isNullOrBlank() && !target.isNullOrBlank()) {
                    targets[id] = if (target.startsWith("/")) target.removePrefix("/")
                    else "xl/" + target.removePrefix("xl/")
                }
            }
            event = relParser.next()
        }
        val parser = XmlPullParserFactory.newInstance().newPullParser()
        parser.setInput(workbookBytes.inputStream(), "UTF-8")
        val sheets = mutableListOf<Pair<String, String>>()
        event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG && parser.name == "sheet") {
                val name = parser.getAttributeValue(null, "name")
                val relId = parser.getAttributeValue("http://schemas.openxmlformats.org/officeDocument/2006/relationships", "id")
                    ?: parser.getAttributeValue(null, "r:id")
                val file = relId?.let(targets::get)
                if (!name.isNullOrBlank() && !file.isNullOrBlank()) sheets.add(name to file)
            }
            event = parser.next()
        }
        return sheets
    }

    private fun columnIndex(cellReference: String?): Int {
        if (cellReference.isNullOrBlank()) return 0
        var result = 0
        cellReference.takeWhile { it.isLetter() }.uppercase().forEach { ch ->
            result = result * 26 + (ch.code - 'A'.code + 1)
        }
        require(result in 1..256) { "Worksheet column is outside the supported range." }
        return result - 1
    }

    private fun parseWorksheet(bytes: ByteArray, shared: List<String>): List<List<String>> {
        val parser = XmlPullParserFactory.newInstance().newPullParser()
        parser.setInput(bytes.inputStream(), "UTF-8")
        val rows = mutableListOf<List<String>>()
        val row = sortedMapOf<Int, String>()
        var cellType = ""
        var currentColumn = 0
        var inCell = false
        var inValue = false
        val value = StringBuilder()
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> when (parser.name) {
                    "row" -> row.clear()
                    "c" -> {
                        inCell = true
                        cellType = parser.getAttributeValue(null, "t").orEmpty()
                        currentColumn = columnIndex(parser.getAttributeValue(null, "r"))
                        value.clear()
                    }
                    "v", "t" -> if (inCell) inValue = true
                }
                XmlPullParser.TEXT -> if (inValue) value.append(parser.text)
                XmlPullParser.END_TAG -> when (parser.name) {
                    "v", "t" -> inValue = false
                    "c" -> {
                        val raw = value.toString()
                        row[currentColumn] = if (cellType == "s") shared.getOrNull(raw.toIntOrNull() ?: -1).orEmpty() else raw
                        inCell = false
                    }
                    "row" -> if (row.isNotEmpty()) {
                        val maxColumn = row.lastKey()
                        require(rows.size < 20000) { "Worksheet has too many rows." }
                        rows.add((0..maxColumn).map { row[it].orEmpty() })
                    }
                }
            }
            event = parser.next()
        }
        return rows
    }

    private fun cell(rows: List<List<String>>, row: Int, column: Int): String =
        rows.getOrNull(row)?.getOrNull(column).orEmpty()

    private fun truth(value: String, fallback: Boolean = false): Boolean =
        when (value.trim().lowercase()) {
            "true", "yes", "1", "done", "completed" -> true
            "false", "no", "0", "" -> fallback
            else -> fallback
        }

    internal fun applyEditableSheets(base: MyDayStoreState, sheets: Map<String, List<List<String>>>): MyDayStoreState {
        val now = MyDayStoreEngine.nowIso()
        fun rows(name: String) = sheets[name].orEmpty().drop(1).filter { it.any(String::isNotBlank) }

        val oldTasks = base.tasks.associateBy { it.id }
        val tasks = if (sheets.containsKey("Tasks")) rows("Tasks").mapNotNull { r ->
            val id = cell(listOf(r), 0, 0).ifBlank { MyDayStoreEngine.newId("task") }
            val old = oldTasks[id]
            val title = cell(listOf(r), 0, 1).trim()
            if (title.isBlank()) return@mapNotNull null
            val recurrenceName = cell(listOf(r), 0, 12).uppercase()
            val recurrence = runCatching { RecurrenceType.valueOf(recurrenceName) }.getOrDefault(old?.recurrence?.type ?: RecurrenceType.NONE)
            (old ?: TaskItem(id, title, cell(listOf(r),0,2), start = cell(listOf(r),0,4), end = cell(listOf(r),0,5), durationLabel = "30 min", category = cell(listOf(r),0,6)))
                .copy(
                    title = title, dateIso = cell(listOf(r),0,2), endDateIso = cell(listOf(r),0,3),
                    start = cell(listOf(r),0,4), end = cell(listOf(r),0,5), category = cell(listOf(r),0,6),
                    highPriority = cell(listOf(r),0,7).equals("high", true),
                    isDone = truth(cell(listOf(r),0,8)), notes = cell(listOf(r),0,9),
                    subtasks = cell(listOf(r),0,10).split("|").map(String::trim).filter(String::isNotBlank),
                    completedSubtaskIndexes = cell(listOf(r),0,11).split("|").mapNotNull(String::toIntOrNull).toSet(),
                    recurrence = old?.recurrence?.copy(type = recurrence) ?: RecurrenceRule(type = recurrence),
                    reminderEnabled = truth(cell(listOf(r),0,13)),
                    reminderLabel = cell(listOf(r),0,14).ifBlank { old?.reminderLabel ?: "Off" },
                    updatedAtIso = now, version = (old?.version ?: 0) + 1
                )
        } else base.tasks

        val oldEvents = base.events.associateBy { it.id }
        val events = if (sheets.containsKey("Events")) rows("Events").mapNotNull { r ->
            val id = r.getOrNull(0).orEmpty().ifBlank { MyDayStoreEngine.newId("event") }
            val name = r.getOrNull(2).orEmpty().trim()
            if (name.isBlank()) return@mapNotNull null
            val old = oldEvents[id]
            (old ?: EventItem(id, r.getOrNull(1).orEmpty(), name, r.getOrNull(3).orEmpty()))
                .copy(kind = r.getOrNull(1).orEmpty(), name = name, dateIso = r.getOrNull(3).orEmpty(),
                    annual = truth(r.getOrNull(4).orEmpty(), true), reminderEnabled = truth(r.getOrNull(5).orEmpty(), true),
                    reminderTime24 = r.getOrNull(6).orEmpty().ifBlank { "09:00" }, updatedAtIso = now, version = (old?.version ?: 0) + 1)
        } else base.events

        val oldGoals = base.goals.associateBy { it.id }
        val goals = if (sheets.containsKey("Goals")) rows("Goals").mapNotNull { r ->
            val id = r.getOrNull(0).orEmpty().ifBlank { MyDayStoreEngine.newId("goal") }
            val title = r.getOrNull(1).orEmpty().trim()
            if (title.isBlank()) return@mapNotNull null
            val old = oldGoals[id]
            (old ?: GoalItem(id, title, r.getOrNull(2).orEmpty(), r.getOrNull(3).orEmpty()))
                .copy(title = title, bucket = r.getOrNull(2).orEmpty(), scope = r.getOrNull(3).orEmpty(),
                    progressPercent = r.getOrNull(4)?.toIntOrNull()?.coerceIn(0,100) ?: old?.progressPercent ?: 0,
                    linkedTaskIds = r.getOrNull(5).orEmpty().split("|").map(String::trim).filter(String::isNotBlank).toSet(),
                    updatedAtIso = now, version = (old?.version ?: 0) + 1)
        } else base.goals

        val oldDowntime = base.downtime.associateBy { it.id }
        val downtime = if (sheets.containsKey("Downtime")) rows("Downtime").mapNotNull { r ->
            val id = r.getOrNull(0).orEmpty().ifBlank { MyDayStoreEngine.newId("downtime") }
            val name = r.getOrNull(2).orEmpty().trim()
            if (name.isBlank()) return@mapNotNull null
            val old = oldDowntime[id]
            (old ?: DowntimeItem(id, r.getOrNull(1).orEmpty(), name, r.getOrNull(3).orEmpty()))
                .copy(kind = r.getOrNull(1).orEmpty(), name = name, dateIso = r.getOrNull(3).orEmpty(),
                    fullDay = truth(r.getOrNull(4).orEmpty()), startTime = r.getOrNull(5).orEmpty().ifBlank { "20:00" },
                    durationLabel = r.getOrNull(6).orEmpty().ifBlank { "1 h" }, notes = r.getOrNull(7).orEmpty(),
                    isDone = truth(r.getOrNull(8).orEmpty()), updatedAtIso = now, version = (old?.version ?: 0) + 1)
        } else base.downtime

        val oldMovies = base.movies.associateBy { it.id }
        val movies = if (sheets.containsKey("Movies")) rows("Movies").mapNotNull { r ->
            val id = r.getOrNull(0).orEmpty().ifBlank { MyDayStoreEngine.newId("movie") }
            val title = r.getOrNull(1).orEmpty().trim()
            if (title.isBlank()) return@mapNotNull null
            val old = oldMovies[id]
            (old ?: WatchlistItem(id, title, r.getOrNull(2).orEmpty(), r.getOrNull(3).orEmpty(), r.getOrNull(4).orEmpty(), r.getOrNull(7).orEmpty(), r.getOrNull(5).orEmpty()))
                .copy(title = title, mediaType = r.getOrNull(2).orEmpty(), genre = r.getOrNull(3).orEmpty(), year = r.getOrNull(4).orEmpty(),
                    status = r.getOrNull(5).orEmpty(), favourite = truth(r.getOrNull(6).orEmpty()), notes = r.getOrNull(7).orEmpty(),
                    updatedAtIso = now, version = (old?.version ?: 0) + 1)
        } else base.movies

        val oldBooks = base.books.associateBy { it.id }
        val books = if (sheets.containsKey("Books")) rows("Books").mapNotNull { r ->
            val id = r.getOrNull(0).orEmpty().ifBlank { MyDayStoreEngine.newId("book") }
            val title = r.getOrNull(1).orEmpty().trim()
            if (title.isBlank()) return@mapNotNull null
            val old = oldBooks[id]
            (old ?: BookItem(id, title, r.getOrNull(2).orEmpty(), r.getOrNull(3).orEmpty(), r.getOrNull(5).orEmpty()))
                .copy(title = title, author = r.getOrNull(2).orEmpty(), genre = r.getOrNull(3).orEmpty(),
                    year = r.getOrNull(4).orEmpty(), status = r.getOrNull(5).orEmpty(),
                    favourite = truth(r.getOrNull(6).orEmpty()), notes = r.getOrNull(7).orEmpty(),
                    updatedAtIso = now, version = (old?.version ?: 0) + 1)
        } else base.books

        val dayNotes = if (sheets.containsKey("Day Notes")) rows("Day Notes").mapNotNull { r ->
            val date = r.getOrNull(0).orEmpty().trim()
            val note = r.getOrNull(1).orEmpty()
            if (date.isBlank() || runCatching { java.time.LocalDate.parse(date) }.isFailure || note.isBlank()) null
            else date to note
        }.toMap() else base.dayNotes

        val holidays = if (sheets.containsKey("Holidays")) rows("Holidays").mapNotNull { r ->
            val date = r.getOrNull(0).orEmpty()
            val name = r.getOrNull(1).orEmpty().trim()
            if (date.isBlank() || name.isBlank()) null else HolidayItem(date, name, r.getOrNull(2).orEmpty(),
                r.getOrNull(3).orEmpty().ifBlank { base.preferences.regionCode }, r.getOrNull(4).orEmpty().ifBlank { "PERSONAL" })
        } else base.holidays

        val overrides = if (sheets.containsKey("Occurrence Overrides")) rows("Occurrence Overrides").mapNotNull { r ->
            val seriesId = r.getOrNull(1).orEmpty().trim()
            val date = r.getOrNull(2).orEmpty().trim()
            if (seriesId.isBlank() || runCatching { java.time.LocalDate.parse(date) }.isFailure) return@mapNotNull null
            val key = r.getOrNull(0).orEmpty().ifBlank { MyDayStoreEngine.occurrenceKey(seriesId, date) }
            val highPriority = r.getOrNull(9).orEmpty().takeIf { it.isNotBlank() }?.let { truth(it) }
            val reminderEnabled = r.getOrNull(14).orEmpty().takeIf { it.isNotBlank() }?.let { truth(it) }
            key to com.pushkal.productivity.ui.model.OccurrenceOverride(
                seriesId = seriesId,
                dateIso = date,
                completed = truth(r.getOrNull(3).orEmpty()),
                deleted = truth(r.getOrNull(4).orEmpty()),
                titleOverride = r.getOrNull(5).orEmpty().takeIf { it.isNotBlank() },
                startOverride = r.getOrNull(6).orEmpty().takeIf { it.isNotBlank() },
                endOverride = r.getOrNull(7).orEmpty().takeIf { it.isNotBlank() },
                categoryOverride = r.getOrNull(8).orEmpty().takeIf { it.isNotBlank() },
                highPriorityOverride = highPriority,
                notesOverride = r.getOrNull(10).orEmpty().takeIf { it.isNotBlank() },
                subtasksOverride = r.getOrNull(11).orEmpty().takeIf { it.isNotBlank() }?.split("|")?.map(String::trim)?.filter(String::isNotBlank),
                completedSubtaskIndexesOverride = r.getOrNull(12).orEmpty().takeIf { it.isNotBlank() }?.split("|")?.mapNotNull(String::toIntOrNull)?.toSet(),
                reminderLabelOverride = r.getOrNull(13).orEmpty().takeIf { it.isNotBlank() },
                reminderEnabledOverride = reminderEnabled
            )
        }.toMap() else base.occurrenceOverrides

        val focus = if (sheets.containsKey("Focus Sessions")) rows("Focus Sessions").mapNotNull { r ->
            val id = r.getOrNull(0).orEmpty().ifBlank { MyDayStoreEngine.newId("focus") }
            val started = r.getOrNull(1).orEmpty()
            val duration = r.getOrNull(2)?.toIntOrNull() ?: return@mapNotNull null
            val completed = r.getOrNull(3).orEmpty()
            if (started.isBlank() || completed.isBlank()) return@mapNotNull null
            FocusSession(id, started, duration, completed, r.getOrNull(4).orEmpty().ifBlank { "COMPLETED" })
        } else base.focusSessions

        require(tasks.map { it.id }.distinct().size == tasks.size) { "Tasks sheet contains duplicate IDs." }
        require(events.map { it.id }.distinct().size == events.size) { "Events sheet contains duplicate IDs." }
        require(goals.map { it.id }.distinct().size == goals.size) { "Goals sheet contains duplicate IDs." }
        require(downtime.map { it.id }.distinct().size == downtime.size) { "Downtime sheet contains duplicate IDs." }
        require(movies.map { it.id }.distinct().size == movies.size) { "Movies sheet contains duplicate IDs." }
        require(books.map { it.id }.distinct().size == books.size) { "Books sheet contains duplicate IDs." }
        require(tasks.all {
            it.title.isNotBlank() &&
                runCatching { java.time.LocalDate.parse(it.dateIso) }.isSuccess &&
                MyDayStoreEngine.parseTime24(it.start) != null &&
                MyDayStoreEngine.parseTime24(it.end) != null
        }) { "Tasks sheet has a missing title, invalid date, or invalid time." }
        require(events.all { it.name.isNotBlank() && runCatching { java.time.LocalDate.parse(it.dateIso) }.isSuccess }) {
            "Events sheet has a missing name or invalid date."
        }
        require(downtime.all {
            it.name.isNotBlank() && runCatching { java.time.LocalDate.parse(it.dateIso) }.isSuccess &&
                (it.fullDay || MyDayStoreEngine.parseTime24(it.startTime) != null)
        }) { "Downtime sheet has a missing name, invalid date, or invalid start time." }
        require(holidays.all { it.name.isNotBlank() && runCatching { java.time.LocalDate.parse(it.dateIso) }.isSuccess }) {
            "Holidays sheet has a missing name or invalid date."
        }
        val validTaskIds = tasks.map { it.id }.toSet()
        val sanitizedGoals = goals.map { goal ->
            goal.copy(linkedTaskIds = goal.linkedTaskIds.intersect(validTaskIds))
        }

        return base.copy(tasks = tasks, events = events, goals = sanitizedGoals, downtime = downtime, movies = movies,
            books = books, holidays = holidays, dayNotes = dayNotes, occurrenceOverrides = overrides, focusSessions = focus,
            status = StoreStatus.READY, errorMessage = null)
    }

    fun readWorkbookFromUri(context: Context, uri: Uri): Result<String> = runCatching {
        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: error("Unable to open selected workbook.")
        if (bytes.size >= 2 && bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte()) {
            parseXlsx(bytes)
        } else {
            bytes.toString(Charsets.UTF_8).removePrefix("\uFEFF")
        }
    }

    private fun parseXlsx(bytes: ByteArray): String {
        val entries = mutableMapOf<String, ByteArray>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                if (!entry.isDirectory) entries[entry.name] = zip.readBytes()
                zip.closeEntry()
                entry = zip.nextEntry
            }
        }
        val shared = entries["xl/sharedStrings.xml"]?.let { parseSharedStrings(it) }.orEmpty()
        val worksheet = entries["xl/worksheets/sheet1.xml"] ?: error("Workbook is missing its first worksheet.")
        val rows = parseWorksheet(worksheet, shared)
        val firstColumn = rows.mapNotNull { it.firstOrNull() }
        val snapshot = firstColumn.joinToString("")
        if (snapshot.startsWith(MARKER)) return snapshot
        if (rows.isEmpty()) error("Workbook worksheet is empty.")
        return rows.joinToString("\n") { row -> row.joinToString(",") { csvQuote(it) } }
    }

    private fun parseSharedStrings(bytes: ByteArray): List<String> {
        val parser = XmlPullParserFactory.newInstance().newPullParser()
        parser.setInput(bytes.inputStream(), "UTF-8")
        val values = mutableListOf<String>()
        val text = StringBuilder()
        var inItem = false
        var inText = false
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> when (parser.name) {
                    "si" -> { inItem = true; text.clear() }
                    "t" -> if (inItem) inText = true
                }
                XmlPullParser.TEXT -> if (inText) text.append(parser.text)
                XmlPullParser.END_TAG -> when (parser.name) {
                    "t" -> inText = false
                    "si" -> { values.add(text.toString()); inItem = false }
                }
            }
            event = parser.next()
        }
        return values
    }

    fun mergeFromRawText(state: MyDayStoreState, rawText: String): Result<WorkbookImportReport> {
        if (rawText.startsWith(MARKER)) {
            return decodeSnapshot(rawText).map { imported ->
                WorkbookImportReport(
                    importedTasksCount = imported.tasks.size,
                    mergedState = imported,
                    warnings = listOf("Full snapshot restored. Workbook snapshot is authoritative, including deleted records.")
                )
            }
        }
        val parsed = MyDayStoreEngine.parseWorkbookRows(rawText).getOrElse { return Result.failure(it) }
        val merged = MyDayStoreEngine.mergeWorkbookSnapshot(
            state = state,
            importedTasks = parsed,
            importedHolidays = state.holidays,
            importedEvents = state.events
        ).getOrElse { return Result.failure(it) }
        val overwritten = parsed.count { incoming -> state.tasks.any { it.id == incoming.id } }
        val warnings = if (overwritten > 0) listOf("$overwritten existing task(s) updated from legacy CSV.") else emptyList()
        return Result.success(WorkbookImportReport(parsed.size, merged, warnings))
    }

    @Synchronized
    fun writeWorkbookToUri(context: Context, uri: Uri, state: MyDayStoreState): Result<Unit> = runCatching {
        val output = context.contentResolver.openOutputStream(uri) ?: error("Unable to write to selected workbook.")
        output.use { writeXlsx(it, state.copy(syncQueue = emptyList(), lastWorkbookSyncIso = MyDayStoreEngine.nowIso())) }
    }

    private data class Sheet(val name: String, val rows: List<List<String>>)

    private fun workbookSheets(state: MyDayStoreState): List<Sheet> {
        val snapshotRows = encodeSnapshot(state).chunked(CHUNK_SIZE).map { listOf(it) }
        return listOf(
            Sheet("AppData", snapshotRows),
            Sheet("Tasks", listOf(listOf("ID","Title","Date","End date","Start","End","Category","Priority","Completed","Notes","Subtasks","Completed subtask indexes","Recurrence","Reminder enabled","Reminder label")) + state.tasks.map { t ->
                listOf(t.id,t.title,t.dateIso,t.endDateIso,t.start,t.end,t.category,if (t.highPriority) "High" else "Normal",t.isDone.toString(),t.notes,t.subtasks.joinToString(" | "),t.completedSubtaskIndexes.sorted().joinToString("|"),t.recurrence.type.name,t.reminderEnabled.toString(),t.reminderLabel)
            }),
            Sheet("Events", listOf(listOf("ID","Type","Name","Date","Annual","Reminder","Reminder time")) + state.events.map { e -> listOf(e.id,e.kind,e.name,e.dateIso,e.annual.toString(),e.reminderEnabled.toString(),e.reminderTime24) }),
            Sheet("Goals", listOf(listOf("ID","Title","Bucket","Scope","Progress percent","Linked task IDs")) + state.goals.map { g ->
                val linked = state.tasks.filter { it.id in g.linkedTaskIds }
                val progress = if (linked.isEmpty()) g.progressPercent else linked.count { it.isDone } * 100 / linked.size
                listOf(g.id,g.title,g.bucket,g.scope,progress.toString(),g.linkedTaskIds.joinToString("|"))
            }),
            Sheet("Downtime", listOf(listOf("ID","Type","Name","Date","Full day","Start","Duration","Notes","Completed")) + state.downtime.map { d -> listOf(d.id,d.kind,d.name,d.dateIso,d.fullDay.toString(),d.startTime,d.durationLabel,d.notes,d.isDone.toString()) }),
            Sheet("Day Notes", listOf(listOf("Date","Note")) + state.dayNotes.toSortedMap().map { (date, note) -> listOf(date, note) }),
            Sheet("Movies", listOf(listOf("ID","Title","Type","Genre","Year","Status","Favourite","Notes")) + state.movies.map { m -> listOf(m.id,m.title,m.mediaType,m.genre,m.year,m.status,m.favourite.toString(),m.notes) }),
            Sheet("Books", listOf(listOf("ID","Title","Author","Genre","Year","Status","Favourite","Notes")) + state.books.map { b -> listOf(b.id,b.title,b.author,b.genre,b.year,b.status,b.favourite.toString(),b.notes) }),
            Sheet("Holidays", listOf(listOf("Date","Name","Type","Region","Source")) + state.holidays.map { h -> listOf(h.dateIso,h.name,h.kind,h.regionCode,h.source) }),
            Sheet("Occurrence Overrides", listOf(listOf("Key","Series ID","Date","Completed","Deleted","Title","Start","End","Category","High priority","Notes","Subtasks","Completed subtask indexes","Reminder label","Reminder enabled")) + state.occurrenceOverrides.map { (key,o) -> listOf(key,o.seriesId,o.dateIso,o.completed.toString(),o.deleted.toString(),o.titleOverride.orEmpty(),o.startOverride.orEmpty(),o.endOverride.orEmpty(),o.categoryOverride.orEmpty(),o.highPriorityOverride?.toString().orEmpty(),o.notesOverride.orEmpty(),o.subtasksOverride?.joinToString("|").orEmpty(),o.completedSubtaskIndexesOverride?.sorted()?.joinToString("|").orEmpty(),o.reminderLabelOverride.orEmpty(),o.reminderEnabledOverride?.toString().orEmpty()) }),
            Sheet("Automation Logs", listOf(listOf("ID","Rule ID","Occurrence","Trigger","Status","Created","Decided")) + state.automationLogs.map { a -> listOf(a.id,a.ruleId,a.occurrenceKey,a.trigger,a.status,a.createdAtIso,a.decidedAtIso.orEmpty()) }),
            Sheet("Sync Queue", listOf(listOf("ID","Entity type","Entity ID","Operation","Version","Queued","Conflict","Summary")) + state.syncQueue.map { q -> listOf(q.id,q.entityType,q.entityId,q.operation,q.version.toString(),q.queuedAtIso,q.hasConflict.toString(),q.conflictSummary.orEmpty()) }),
            Sheet("Focus Sessions", listOf(listOf("ID","Started","Duration seconds","Completed","Status")) + state.focusSessions.orEmpty().map { f -> listOf(f.id,f.startedAtIso,f.durationSeconds.toString(),f.completedAtIso,f.status) })
        )
    }

    private fun xml(value: String): String = buildString {
        value.forEach { ch ->
            when (ch) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                else -> if (ch.code >= 32 || ch == '\n' || ch == '\r' || ch == '\t') append(ch)
            }
        }
    }

    private fun columnName(index: Int): String {
        var number = index + 1
        var result = ""
        while (number > 0) {
            val remainder = (number - 1) % 26
            result = ('A'.code + remainder).toChar().toString() + result
            number = (number - 1) / 26
        }
        return result
    }

    private fun worksheetXml(sheet: Sheet): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?><worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><sheetData>""")
        sheet.rows.forEachIndexed { rowIndex, cells ->
            val rowNumber = rowIndex + 1
            append("<row r=\"").append(rowNumber).append("\">")
            cells.forEachIndexed { colIndex, cell ->
                append("<c r=\"").append(columnName(colIndex)).append(rowNumber).append("\" t=\"inlineStr\"><is><t xml:space=\"preserve\">")
                append(xml(cell))
                append("</t></is></c>")
            }
            append("</row>")
        }
        append("</sheetData></worksheet>")
    }

    private fun writeXlsx(output: OutputStream, state: MyDayStoreState) {
        val sheets = workbookSheets(state)
        val contentTypes = buildString {
            append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?><Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types"><Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/><Default Extension="xml" ContentType="application/xml"/><Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>""")
            sheets.indices.forEach { i ->
                append("<Override PartName=\"/xl/worksheets/sheet").append(i + 1).append(".xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml\"/>")
            }
            append("</Types>")
        }
        val workbook = buildString {
            append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?><workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"><sheets>""")
            sheets.forEachIndexed { i, sheet ->
                append("<sheet name=\"").append(xml(sheet.name)).append("\" sheetId=\"").append(i + 1).append("\" r:id=\"rId").append(i + 1).append("\"/>")
            }
            append("</sheets></workbook>")
        }
        val relationships = buildString {
            append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?><Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""")
            sheets.indices.forEach { i ->
                append("<Relationship Id=\"rId").append(i + 1).append("\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet\" Target=\"worksheets/sheet").append(i + 1).append(".xml\"/>")
            }
            append("</Relationships>")
        }
        val rootRelationships = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?><Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/></Relationships>"""
        ZipOutputStream(output).use { zip ->
            fun add(path: String, value: String) {
                zip.putNextEntry(ZipEntry(path))
                zip.write(value.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }
            add("[Content_Types].xml", contentTypes)
            add("_rels/.rels", rootRelationships)
            add("xl/workbook.xml", workbook)
            add("xl/_rels/workbook.xml.rels", relationships)
            sheets.forEachIndexed { i, sheet -> add("xl/worksheets/sheet" + (i + 1) + ".xml", worksheetXml(sheet)) }
        }
    }

    private fun csvQuote(value: String): String = "\"" + value.replace("\"", "\"\"") + "\""
}
