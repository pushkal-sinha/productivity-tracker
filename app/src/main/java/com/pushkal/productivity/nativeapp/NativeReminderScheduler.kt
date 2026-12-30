package com.pushkal.productivity.nativeapp

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.pushkal.productivity.ReminderReceiver
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

/** Schedules task, recurring-task, event and daily reminders from the Room-backed snapshot. */
object NativeReminderScheduler {
    private const val PREFS = "myday_notifications"

    fun schedule(context: Context, payload: String) {
        val root = runCatching { JSONObject(payload) }.getOrNull() ?: return
        val tasks = root.optJSONArray("tasks") ?: JSONArray()
        val events = root.optJSONArray("events") ?: JSONArray()
        val settings = root.optJSONObject("settings") ?: JSONObject()
        val alarm = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        prefs.getStringSet("request_ids", emptySet()).orEmpty().forEach { raw ->
            val requestId = raw.toIntOrNull() ?: return@forEach
            val old = PendingIntent.getBroadcast(context, requestId, Intent(context, ReminderReceiver::class.java),
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE)
            old?.let { alarm.cancel(it); it.cancel() }
        }
        if (Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            prefs.edit().putStringSet("request_ids", emptySet()).apply()
            return
        }
        val newIds = mutableSetOf<String>()
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        fun schedule(title: String, triggerAt: Long, unique: String, body: String = "Your scheduled task is coming up.") {
            if (triggerAt <= System.currentTimeMillis() + 5_000L) return
            val requestId = (unique.hashCode() and 0x7fffffff).let { if (it == 0) 1 else it }
            val intent = Intent(context, ReminderReceiver::class.java).putExtra("title", title).putExtra("body", body)
            val pending = PendingIntent.getBroadcast(context, requestId, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            alarm.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pending)
            newIds += requestId.toString()
        }
        for (index in 0 until tasks.length()) {
            val task = tasks.optJSONObject(index) ?: continue
            val baseDate = runCatching { LocalDate.parse(task.optString("date")) }.getOrNull() ?: continue
            val days = task.optJSONArray("days") ?: JSONArray()
            val until = runCatching { LocalDate.parse(task.optString("until")) }.getOrNull()
            val done = task.optJSONArray("done") ?: JSONArray()
            val remind = task.optJSONArray("remind") ?: JSONArray()
            if (remind.length() == 0) continue
            val recurring = days.length() > 0
            if (if (recurring) !settings.optBoolean("habitRem", true) else !settings.optBoolean("taskRem", true)) continue
            for (offset in 0..30) {
                val date = today.plusDays(offset.toLong())
                if (date.isBefore(baseDate) || (until != null && date.isAfter(until))) continue
                val applies = if (recurring) (0 until days.length()).any { days.optInt(it, -1) == date.dayOfWeek.value % 7 } else date == baseDate
                if (!applies || (0 until done.length()).any { done.optString(it) == date.toString() }) continue
                val start = runCatching { LocalTime.parse(task.optString("start", "09:00")) }.getOrNull() ?: continue
                val title = task.optString("title", "Task").ifBlank { "Task reminder" }
                for (reminderIndex in 0 until remind.length()) {
                    val minutes = remind.optInt(reminderIndex, -1)
                    if (minutes < 0) continue
                    val fireAt = LocalDateTime.of(date, start).atZone(zone).toInstant().toEpochMilli() - minutes * 60_000L
                    schedule(title, fireAt, "${task.optString("id", index.toString())}|${date}|${minutes}")
                }
            }
        }
        for (index in 0 until events.length()) {
            val event = events.optJSONObject(index) ?: continue
            if (!event.optBoolean("notify", false)) continue
            val original = runCatching { LocalDate.parse(event.optString("date")) }.getOrNull() ?: continue
            val title = event.optString("name", "Special date").ifBlank { "Special date" }
            val type = event.optString("type", "Event")
            for (yearOffset in 0..1) {
                val year = today.year + yearOffset
                val day = minOf(original.dayOfMonth, LocalDate.of(year, original.monthValue, 1).lengthOfMonth())
                val occurrence = LocalDate.of(year, original.monthValue, day)
                if (occurrence.isBefore(today)) continue
                val time = runCatching { LocalTime.parse(settings.optString("eventTime", "09:00")) }.getOrDefault(LocalTime.of(9, 0))
                schedule("$type: $title", LocalDateTime.of(occurrence, time).atZone(zone).toInstant().toEpochMilli(),
                    "special|${event.optString("id", index.toString())}|${occurrence}", "Today is $title's $type.")
            }
        }
        val daily = settings.optString("daily", "")
        if (daily.matches(Regex("\\d{2}:\\d{2}"))) {
            val time = runCatching { LocalTime.parse(daily) }.getOrNull()
            if (time != null) for (offset in 0..7) {
                val day = today.plusDays(offset.toLong())
                schedule("Daily plan reminder", LocalDateTime.of(day, time).atZone(zone).toInstant().toEpochMilli(), "daily|$day")
            }
        }
        prefs.edit().putStringSet("request_ids", newIds).apply()
    }
}
