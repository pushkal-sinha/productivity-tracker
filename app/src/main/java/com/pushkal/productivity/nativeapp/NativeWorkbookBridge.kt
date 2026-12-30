package com.pushkal.productivity.nativeapp

import android.content.Context
import android.net.Uri
import com.pushkal.productivity.SheetSync
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/** Native SAF bridge for the existing .xlsx format. The workbook remains compatible with the legacy app. */
object NativeWorkbookBridge {
    private const val PREFS = "workbook_sync"
    private const val URI_KEY = "workbook_uri"
    private const val BASELINE_KEY = "last_synced_tasks"

    fun savedWorkbook(context: Context): Uri? =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(URI_KEY, null)?.let(Uri::parse)

    fun snapshot(tasks: List<TaskRecord>): String {
        val array = JSONArray()
        tasks.forEach { task ->
            val item = runCatching { JSONObject(task.payloadJson) }.getOrElse { JSONObject() }
            item.put("id", task.id)
            item.put("title", task.title)
            item.put("date", task.date)
            item.put("start", task.startTime)
            item.put("end", task.endTime)
            item.put("cat", task.category)
            item.put("high", task.priority.equals("high", true))
            item.put("notes", task.notes)
            item.put("onHoliday", task.occursOnHoliday)
            if (task.recurrenceJson.isNotBlank()) item.put("days", runCatching { JSONArray(task.recurrenceJson) }.getOrElse { JSONArray() })
            if (task.reminderJson.isNotBlank()) item.put("remind", runCatching { JSONArray(task.reminderJson) }.getOrElse { JSONArray() })
            val done = item.optJSONArray("done") ?: JSONArray()
            val indices = (0 until done.length()).filter { done.optString(it) == task.date }
            if (task.completed && indices.isEmpty()) done.put(task.date)
            if (!task.completed) indices.asReversed().forEach { done.remove(it) }
            item.put("done", done)
            array.put(item)
        }
        return JSONObject().put("tasks", array).toString()
    }

    suspend fun create(context: Context, uri: Uri, tasks: List<TaskRecord>) = withContext(Dispatchers.IO) {
        val json = snapshot(tasks)
        SheetSync.write(context, uri, json, existingFile = false)
        saveState(context, uri, json)
    }

    suspend fun sync(context: Context, uri: Uri, dao: ProductivityDao, tasks: List<TaskRecord>): Int = withContext(Dispatchers.IO) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val current = snapshot(tasks)
        val baseline = prefs.getString(BASELINE_KEY, "[]") ?: "[]"
        val merged = SheetSync.sync(context, uri, current, baseline)
        dao.deleteAllTasks()
        for (index in 0 until merged.length()) {
            val item = merged.optJSONObject(index) ?: continue
            val date = item.optString("date")
            val done = item.optJSONArray("done") ?: JSONArray()
            val completed = (0 until done.length()).any { done.optString(it) == date }
            val days = item.optJSONArray("days")?.toString().orEmpty()
            val reminders = item.optJSONArray("remind")?.toString().orEmpty()
            dao.insertTask(TaskRecord(
                id = item.optString("id").ifBlank { java.util.UUID.randomUUID().toString() },
                title = item.optString("title"),
                date = date,
                startTime = item.optString("start", "09:00"),
                endTime = item.optString("end", "09:30"),
                category = item.optString("cat", "Work"),
                priority = if (item.optBoolean("high")) "high" else "normal",
                completed = completed,
                occursOnHoliday = item.optBoolean("onHoliday"),
                recurrenceJson = days,
                reminderJson = reminders,
                notes = item.optString("notes"),
                payloadJson = item.toString()
            ))
        }
        prefs.edit().putString(URI_KEY, uri.toString()).putString(BASELINE_KEY, merged.toString()).apply()
        merged.length()
    }

    private fun saveState(context: Context, uri: Uri, snapshot: String) {
        val tasks = JSONObject(snapshot).optJSONArray("tasks") ?: JSONArray()
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(URI_KEY, uri.toString())
            .putString(BASELINE_KEY, tasks.toString())
            .putBoolean("setup_prompt_completed", true)
            .apply()
    }
}
