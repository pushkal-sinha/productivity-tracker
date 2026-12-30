package com.pushkal.productivity.nativeapp

import androidx.room.Entity
import androidx.room.PrimaryKey
import java.util.UUID

/** Structured fields serve queries; payloadJson preserves legacy fields during staged migration. */
@Entity(tableName = "tasks")
data class TaskRecord(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val title: String, val date: String, val startTime: String = "09:00", val endTime: String = "10:00",
    val category: String = "Personal", val priority: String = "normal", val completed: Boolean = false,
    val occursOnHoliday: Boolean = false, val recurrenceJson: String = "", val reminderJson: String = "",
    val notes: String = "", val payloadJson: String = "{}", val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)
@Entity(tableName = "downtime")
data class DowntimeRecord(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val title: String, val kind: String = "other", val date: String, val startTime: String = "",
    val endTime: String = "", val notes: String = "", val payloadJson: String = "{}"
)
@Entity(tableName = "events")
data class EventRecord(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val title: String, val eventType: String, val date: String, val notificationEnabled: Boolean = true,
    val reminderTime: String = "09:00", val payloadJson: String = "{}"
)
@Entity(tableName = "holidays")
data class HolidayRecord(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val date: String, val title: String, val region: String = "", val isMarkedByUser: Boolean = false,
    val markedCategoriesJson: String = "[]", val payloadJson: String = "{}"
)
@Entity(tableName = "categories")
data class CategoryRecord(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val name: String, val color: String = "", val icon: String = "", val isDowntime: Boolean = false,
    val payloadJson: String = "{}"
)
@Entity(tableName = "library_items")
data class LibraryRecord(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val title: String, val itemType: String, val genre: String = "", val notes: String = "",
    val payloadJson: String = "{}"
)
@Entity(tableName = "habits")
data class HabitRecord(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val title: String, val scheduleJson: String = "{}", val historyJson: String = "{}",
    val payloadJson: String = "{}"
)
@Entity(tableName = "app_settings")
data class AppSettingRecord(@PrimaryKey val key: String, val value: String)
@Entity(tableName = "notification_rules")
data class NotificationRuleRecord(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val ruleType: String, val enabled: Boolean = true, val configurationJson: String = "{}"
)
@Entity(tableName = "focus_sessions")
data class FocusSessionRecord(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val startedAt: Long, val durationMinutes: Int, val linkedTaskId: String? = null, val completed: Boolean = false
)
