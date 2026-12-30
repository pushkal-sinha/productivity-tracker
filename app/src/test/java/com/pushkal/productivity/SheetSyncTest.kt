package com.pushkal.productivity

import org.apache.poi.xssf.usermodel.XSSFWorkbook
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[28])
class SheetSyncTest {
    private fun task(id: String, title: String, date: String = "2026-12-30") = JSONObject().apply {
        put("id", id)
        put("title", title)
        put("date", date)
        put("start", "09:00")
        put("end", "09:30")
        put("cat", "Work")
        put("high", false)
        put("notes", "")
        put("days", JSONArray())
        put("until", "")
        put("done", JSONArray())
        put("remind", JSONArray())
        put("onHoliday", false)
    }

    private fun array(vararg values: JSONObject) = JSONArray().apply { values.forEach { put(it) } }

    private fun newWorkbook(): XSSFWorkbook {
        // Trigger SheetSync's Android-compatible StAX configuration first.
        SheetSync.parseTasks("""{"tasks":[]}""")
        return XSSFWorkbook()
    }

    @Test fun createsOneBasicTasksSheetWithHiddenMetadata() {
        val tasks = array(task("task-1", "Workout"))
        newWorkbook().use { book ->
            SheetSync.populateWorkbook(book, tasks)
            assertEquals(1, book.numberOfSheets)
            val sheet = book.getSheet("Tasks")
            val header = sheet.getRow(0)
            assertEquals(
                listOf("ID", "Date", "Task", "Start", "End", "Category", "Priority", "Notes", "Completed"),
                (0..8).map { header.getCell(it).stringCellValue }
            )
            assertTrue(sheet.isColumnHidden(9))
            assertEquals("Workout", sheet.getRow(1).getCell(2).stringCellValue)
            assertEquals("task-1", sheet.getRow(1).getCell(0).stringCellValue)
        }
    }

    @Test fun roundTripsTaskFieldsAndPreservesAppOnlyMetadata() {
        val original = task("task-1", "Workout").put("customField", "keep me")
            .put("days", JSONArray().put("Mon").put("Wed"))
            .put("done", JSONArray().put("2026-12-30"))
        newWorkbook().use { book ->
            SheetSync.populateWorkbook(book, array(original))
            val restored = SheetSync.readWorkbook(book).getJSONObject(0)
            assertEquals("Workout", restored.getString("title"))
            assertEquals("keep me", restored.getString("customField"))
            assertEquals(2, restored.getJSONArray("days").length())
            assertEquals("2026-12-30", restored.getJSONArray("done").getString(0))
        }
    }

    @Test fun importsVisibleExcelEditsIntoTaskRecords() {
        val original = task("task-1", "Old title")
        newWorkbook().use { book ->
            SheetSync.populateWorkbook(book, array(original))
            val row = book.getSheet("Tasks").getRow(1)
            row.getCell(2).setCellValue("Edited in Excel")
            row.getCell(5).setCellValue("Learning")
            row.getCell(6).setCellValue("High")
            row.getCell(8).setCellValue("TRUE")
            val imported = SheetSync.readWorkbook(book).getJSONObject(0)
            assertEquals("Edited in Excel", imported.getString("title"))
            assertEquals("Learning", imported.getString("cat"))
            assertTrue(imported.getBoolean("high"))
            assertEquals("2026-12-30", imported.getJSONArray("done").getString(0))
        }
    }

    @Test fun importsLegacySnapshotWorkbooks() {
        newWorkbook().use { book ->
            val legacy = book.createSheet("App Data")
            legacy.createRow(0).createCell(0).setCellValue("Snapshot JSON (do not edit)")
            val json = JSONObject().put("tasks", array(task("legacy-1", "Legacy task")))
                .put("library", JSONObject().put("movies", JSONArray()).put("books", JSONArray()))
                .put("downtime", JSONArray()).put("autoLog", JSONArray()).toString()
            legacy.createRow(1).createCell(0).setCellValue(json)
            assertEquals("Legacy task", SheetSync.readWorkbook(book).getJSONObject(0).getString("title"))
        }
    }

    @Test fun prefersLegacySnapshotWhenImportingThePreviousMultiTabFormat() {
        newWorkbook().use { book ->
            val oldTasks = book.createSheet("Tasks")
            oldTasks.createRow(0).createCell(0).setCellValue("Title")
            val legacy = book.createSheet("App Data")
            legacy.createRow(0).createCell(0).setCellValue("Snapshot JSON (do not edit)")
            val json = JSONObject().put("tasks", array(task("legacy-2", "Recovered task")))
                .put("library", JSONObject().put("movies", JSONArray()).put("books", JSONArray()))
                .put("downtime", JSONArray()).put("autoLog", JSONArray()).toString()
            legacy.createRow(1).createCell(0).setCellValue(json)
            assertEquals("Recovered task", SheetSync.readWorkbook(book).getJSONObject(0).getString("title"))
        }
    }

    @Test fun workbookOnlyEditsWinWhenAppTaskIsUnchanged() {
        val base = task("task-1", "Original")
        val local = task("task-1", "Original")
        val sheet = task("task-1", "Excel edit")
        val merged = SheetSync.mergeTasks(array(base), array(local), array(sheet))
        assertEquals("Excel edit", merged.getJSONObject(0).getString("title"))
    }

    @Test fun appEditsWinWhenBothSidesChangedTheSameTask() {
        val base = task("task-1", "Original")
        val local = task("task-1", "App edit")
        val sheet = task("task-1", "Excel edit")
        val merged = SheetSync.mergeTasks(array(base), array(local), array(sheet))
        assertEquals("App edit", merged.getJSONObject(0).getString("title"))
    }

    @Test fun mergesIndependentFieldsChangedOnEachSide() {
        val base = task("task-1", "Original").put("notes", "Old note")
        val local = task("task-1", "App title").put("notes", "Old note")
        val sheet = task("task-1", "Original").put("notes", "Excel note")
        val merged = SheetSync.mergeTasks(array(base), array(local), array(sheet)).getJSONObject(0)
        assertEquals("App title", merged.getString("title"))
        assertEquals("Excel note", merged.getString("notes"))
    }

    @Test fun mergesNewTasksAndHonorsDeletionsFromEitherSide() {
        val base = task("existing", "Existing")
        val appNew = task("app-new", "App new")
        val sheetNew = task("sheet-new", "Sheet new")
        val merged = SheetSync.mergeTasks(
            array(base),
            array(base, appNew),
            array(base, sheetNew)
        )
        assertEquals(3, merged.length())
        val appDeleted = SheetSync.mergeTasks(array(base), JSONArray(), array(base))
        val sheetDeleted = SheetSync.mergeTasks(array(base), array(base), JSONArray())
        assertEquals(0, appDeleted.length())
        assertEquals(0, sheetDeleted.length())
    }

    @Test fun parseRequiresTasksArray() {
        assertFalse(runCatching { SheetSync.parseTasks("{}") }.isSuccess)
    }
}
