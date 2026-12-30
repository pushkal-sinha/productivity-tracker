package com.pushkal.productivity

import org.json.JSONArray
import org.json.JSONObject

/**
 * Validates the stable JSON contract exchanged between the WebView and workbook.
 * Unknown fields are deliberately retained so future UI fields survive a sync cycle.
 */
internal object ProductivitySnapshot {
    fun parseAndValidate(raw: String): JSONObject {
        val root = JSONObject(raw)
        require(root.opt("tasks") is JSONArray) { "Snapshot must contain a tasks array." }
        val library = root.optJSONObject("library")
            ?: throw IllegalArgumentException("Snapshot must contain a library object.")
        require(library.opt("movies") is JSONArray) { "Library must contain a movies array." }
        require(library.opt("books") is JSONArray) { "Library must contain a books array." }
        require(root.opt("downtime") is JSONArray) { "Snapshot must contain a downtime array." }
        require(root.opt("autoLog") is JSONArray) { "Snapshot must contain an autoLog array." }

        validateRecords(root.getJSONArray("tasks"), "tasks")
        validateRecords(library.getJSONArray("movies"), "movies")
        validateRecords(library.getJSONArray("books"), "books")
        validateRecords(root.getJSONArray("downtime"), "downtime")
        validateRecords(root.getJSONArray("autoLog"), "autoLog")
        return root
    }

    private fun validateRecords(items: JSONArray, name: String) {
        for (index in 0 until items.length()) {
            require(items.opt(index) is JSONObject) {
                "Every $name entry must be an object (entry ${index + 1})."
            }
        }
    }
}
