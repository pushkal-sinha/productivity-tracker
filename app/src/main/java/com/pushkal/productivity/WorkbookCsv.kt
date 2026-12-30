package com.pushkal.productivity

import java.io.InputStream
import java.io.OutputStream

/**
 * Portable first-version workbook format. A single CSV sheet can be opened in
 * Excel or Google Sheets and stored in a Drive location selected by the user.
 */
object WorkbookCsv {
    private val headers = listOf("ID", "Date", "Task", "Start", "End", "Category", "Priority", "Notes", "Completed")

    fun write(tasks: List<TaskItem>, output: OutputStream) {
        output.bufferedWriter(Charsets.UTF_8).use { writer ->
            writer.write(headers.joinToString(",") { cell(it) })
            writer.newLine()
            tasks.sortedWith(compareBy<TaskItem> { it.date }.thenBy { it.start }).forEach { task ->
                val values = listOf(
                    task.id.toString(), task.date, task.title, task.start, task.end,
                    task.category, if (task.high) "High" else "Normal", task.notes,
                    if (task.done) "TRUE" else "FALSE"
                )
                writer.write(values.joinToString(",") { cell(it) })
                writer.newLine()
            }
        }
    }

    fun read(input: InputStream): List<TaskItem> {
        val rows = parse(input.bufferedReader(Charsets.UTF_8).readText())
        if (rows.isEmpty()) return emptyList()
        val columns = rows.first().map { it.trim().lowercase() }
        fun value(row: List<String>, name: String, fallback: String = ""): String {
            val index = columns.indexOf(name.lowercase())
            return if (index >= 0) row.getOrNull(index).orEmpty().ifBlank { fallback } else fallback
        }
        return rows.drop(1).mapNotNull { row ->
            val title = value(row, "Task").ifBlank { value(row, "Title") }
            val date = value(row, "Date")
            if (title.isBlank() || date.isBlank()) return@mapNotNull null
            val rawId = value(row, "ID")
            val id = rawId.toLongOrNull() ?: (title + date + value(row, "Start")).hashCode().toLong()
            TaskItem(
                id = id,
                title = title,
                date = date,
                start = value(row, "Start", "09:00"),
                end = value(row, "End", "10:00"),
                category = value(row, "Category", "Personal"),
                high = value(row, "Priority").equals("High", true),
                notes = value(row, "Notes"),
                done = value(row, "Completed").equals("TRUE", true) || value(row, "Completed").equals("Yes", true)
            )
        }
    }

    private fun cell(value: String): String = "\"" + value.replace("\"", "\"\"") + "\""

    private fun parse(csv: String): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        var row = mutableListOf<String>()
        val field = StringBuilder()
        var quoted = false
        var i = 0
        while (i < csv.length) {
            val c = csv[i]
            when {
                c == '"' && quoted && i + 1 < csv.length && csv[i + 1] == '"' -> {
                    field.append('"'); i++
                }
                c == '"' -> quoted = !quoted
                c == ',' && !quoted -> {
                    row.add(field.toString()); field.setLength(0)
                }
                (c == '\n' || c == '\r') && !quoted -> {
                    if (c == '\r' && i + 1 < csv.length && csv[i + 1] == '\n') i++
                    row.add(field.toString()); field.setLength(0)
                    if (row.any { it.isNotEmpty() }) rows.add(row)
                    row = mutableListOf()
                }
                else -> field.append(c)
            }
            i++
        }
        if (field.isNotEmpty() || row.isNotEmpty()) {
            row.add(field.toString())
            if (row.any { it.isNotEmpty() }) rows.add(row)
        }
        return rows
    }
}
