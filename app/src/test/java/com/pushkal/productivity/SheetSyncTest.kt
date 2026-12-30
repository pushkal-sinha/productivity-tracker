package com.pushkal.productivity

import org.apache.poi.xssf.usermodel.XSSFWorkbook
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SheetSyncTest {
    private fun snapshot(): String = JSONObject().apply {
        put("tasks", JSONArray().put(JSONObject().apply {
            put("id", "task-1"); put("title", "Workout"); put("date", "2026-12-30")
            put("done", JSONArray()); put("auto", JSONObject().put("on", true).put("type", "duration").put("minutes", 30))
        }))
        put("library", JSONObject().apply {
            put("movies", JSONArray().put(JSONObject().apply {
                put("id", "movie-1"); put("title", "Arrival"); put("type", "Movie")
                put("status", "To Watch"); put("rating", 0); put("customField", "preserve me")
            }))
            put("books", JSONArray().put(JSONObject().apply {
                put("id", "book-1"); put("title", "Project Hail Mary"); put("author", "Andy Weir")
                put("status", "Currently Reading"); put("page", 120); put("pages", 496)
            }))
        })
        put("downtime", JSONArray().put(JSONObject().apply {
            put("id", "plan-1"); put("kind", "movie"); put("ref", "movie-1")
            put("title", "Arrival"); put("date", "2026-12-31"); put("start", "20:00")
            put("minutes", 120); put("done", false)
        }))
        put("autoLog", JSONArray().put(JSONObject().apply {
            put("id", "log-1"); put("taskId", "task-1"); put("title", "Workout")
            put("status", "pending"); put("reason", "Duration reached")
        }))
        put("futureData", JSONObject().put("nested", JSONObject().put("enabled", true)))
    }.toString()

    @Test fun createsAllWorkbookTabsAndReadableRecords() {
        val data = ProductivitySnapshot.parseAndValidate(snapshot())
        XSSFWorkbook().use { workbook ->
            SheetSync.populateWorkbook(workbook, data)
            assertEquals(listOf("App Data", "Tasks", "Movies & Shows", "Books", "Downtime", "Automation"),
                (0 until workbook.numberOfSheets).map { workbook.getSheetName(it) })
            assertEquals("Workout", workbook.getSheet("Tasks").getRow(1).getCell(1).stringCellValue)
            assertEquals("Arrival", workbook.getSheet("Movies & Shows").getRow(1).getCell(1).stringCellValue)
            assertEquals("Project Hail Mary", workbook.getSheet("Books").getRow(1).getCell(1).stringCellValue)
            assertEquals("movie", workbook.getSheet("Downtime").getRow(1).getCell(2).stringCellValue)
            assertEquals("pending", workbook.getSheet("Automation").getRow(1).getCell(5).stringCellValue)
        }
    }

    @Test fun roundTripPreservesFullRecordsAndUnknownFields() {
        XSSFWorkbook().use { workbook ->
            SheetSync.populateWorkbook(workbook, ProductivitySnapshot.parseAndValidate(snapshot()))
            val restored = JSONObject(SheetSync.readWorkbook(workbook))
            assertEquals("Workout", restored.getJSONArray("tasks").getJSONObject(0).getString("title"))
            assertEquals("preserve me", restored.getJSONObject("library").getJSONArray("movies")
                .getJSONObject(0).getString("customField"))
            assertTrue(restored.getJSONObject("futureData").getJSONObject("nested").getBoolean("enabled"))
            assertEquals("movie-1", restored.getJSONArray("downtime").getJSONObject(0).getString("ref"))
        }
    }

    @Test fun updatingWorkbookPreservesUnmanagedSheets() {
        XSSFWorkbook().use { workbook ->
            workbook.createSheet("My Notes").createRow(0).createCell(0).setCellValue("keep this")
            workbook.createSheet("Tasks").createRow(0).createCell(0).setCellValue("old")
            SheetSync.populateWorkbook(workbook, ProductivitySnapshot.parseAndValidate(snapshot()))
            assertEquals("keep this", workbook.getSheet("My Notes").getRow(0).getCell(0).stringCellValue)
            assertEquals("Workout", workbook.getSheet("Tasks").getRow(1).getCell(1).stringCellValue)
        }
    }

    @Test fun supportsEmptyCollectionsAndHeaders() {
        val empty = JSONObject(snapshot()).apply {
            put("tasks", JSONArray()); put("downtime", JSONArray()); put("autoLog", JSONArray())
            put("library", JSONObject().put("movies", JSONArray()).put("books", JSONArray()))
        }
        XSSFWorkbook().use { workbook ->
            SheetSync.populateWorkbook(workbook, ProductivitySnapshot.parseAndValidate(empty.toString()))
            assertEquals(0, workbook.getSheet("Movies & Shows").lastRowNum)
            assertEquals("Full record JSON", workbook.getSheet("Books").getRow(0).getCell(8).stringCellValue)
        }
    }

    @Test fun rejectsMissingRequiredCollections() {
        val invalid = JSONObject().put("tasks", JSONArray())
        val error = assertThrows(IllegalArgumentException::class.java) {
            ProductivitySnapshot.parseAndValidate(invalid.toString())
        }
        assertTrue(error.message!!.contains("library"))
    }

    @Test fun rejectsNonObjectRecords() {
        val invalid = JSONObject(snapshot()).apply { put("tasks", JSONArray().put("not-an-object")) }
        val error = assertThrows(IllegalArgumentException::class.java) {
            ProductivitySnapshot.parseAndValidate(invalid.toString())
        }
        assertTrue(error.message!!.contains("tasks"))
    }

    @Test fun rejectsWorkbookWithoutAppData() {
        XSSFWorkbook().use { workbook ->
            val error = assertThrows(IllegalStateException::class.java) { SheetSync.readWorkbook(workbook) }
            assertTrue(error.message!!.contains("App Data"))
        }
    }

    @Test fun handlesSnapshotsLargerThanSingleExcelCell() {
        val large = JSONObject(snapshot()).apply { put("largeText", "x".repeat(70000)) }
        XSSFWorkbook().use { workbook ->
            SheetSync.populateWorkbook(workbook, ProductivitySnapshot.parseAndValidate(large.toString()))
            assertEquals(70000, JSONObject(SheetSync.readWorkbook(workbook)).getString("largeText").length)
        }
    }
}
