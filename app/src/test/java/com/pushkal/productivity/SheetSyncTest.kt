package com.pushkal.productivity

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

    @Test fun createsTabularDataForAllFiveAppSheets() {
        val tables = SheetSync.buildTables(ProductivitySnapshot.parseAndValidate(snapshot()))
        assertEquals(listOf("Tasks", "Movies & Shows", "Books", "Downtime", "Automation"), tables.map { it.name })
        assertEquals("Workout", tables[0].rows[0][1])
        assertEquals("Arrival", tables[1].rows[0][1])
        assertEquals("To Watch", tables[1].rows[0][5])
        assertEquals("Project Hail Mary", tables[2].rows[0][1])
        assertEquals("120", tables[2].rows[0][5])
        assertEquals("movie", tables[3].rows[0][2])
        assertEquals("movie-1", JSONObject(tables[3].fullRecords[0]).getString("ref"))
        assertEquals("pending", tables[4].rows[0][5])
    }

    @Test fun preservesCompleteRecordsAndUnknownFieldsForImport() {
        val original = ProductivitySnapshot.parseAndValidate(snapshot())
        val movieRecord = SheetSync.buildTables(original)[1].fullRecords.single()
        assertEquals("preserve me", JSONObject(movieRecord).getString("customField"))
        val restored = JSONObject(SheetSync.decodeSnapshot(SheetSync.encodeSnapshot(original)))
        assertEquals("Workout", restored.getJSONArray("tasks").getJSONObject(0).getString("title"))
        assertTrue(restored.getJSONObject("futureData").getJSONObject("nested").getBoolean("enabled"))
        assertEquals("movie-1", restored.getJSONArray("downtime").getJSONObject(0).getString("ref"))
    }

    @Test fun createsHeadersForEmptyCollections() {
        val empty = JSONObject(snapshot()).apply {
            put("tasks", JSONArray()); put("downtime", JSONArray()); put("autoLog", JSONArray())
            put("library", JSONObject().put("movies", JSONArray()).put("books", JSONArray()))
        }
        val tables = SheetSync.buildTables(ProductivitySnapshot.parseAndValidate(empty.toString()))
        assertTrue(tables.all { it.rows.isEmpty() })
        assertEquals("Title", tables.first().columns[1])
        assertEquals("Author", tables[2].columns[2])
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

    @Test fun rejectsMalformedJson() {
        assertThrows(org.json.JSONException::class.java) {
            ProductivitySnapshot.parseAndValidate("{invalid")
        }
    }

    @Test fun rejectsInvalidImportPayload() {
        val error = assertThrows(IllegalArgumentException::class.java) {
            SheetSync.decodeSnapshot(listOf("{\"tasks\":[]}"))
        }
        assertTrue(error.message!!.contains("library"))
    }

    @Test fun splitsLargeSnapshotsAndRestoresThemWithoutLoss() {
        val large = JSONObject(snapshot()).apply { put("largeText", "x".repeat(70000)) }
        val chunks = SheetSync.encodeSnapshot(large)
        assertTrue(chunks.size > 1)
        assertEquals(70000, JSONObject(SheetSync.decodeSnapshot(chunks)).getString("largeText").length)
    }
}
