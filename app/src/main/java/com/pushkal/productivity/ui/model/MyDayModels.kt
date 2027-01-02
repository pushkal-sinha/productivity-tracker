package com.pushkal.productivity.ui.model

import androidx.compose.ui.graphics.Color

enum class AppRoute(val title: String) {
    HOME("My Day"),
    CALENDAR("Calendar"),
    INSIGHTS("Insights"),
    POMODORO("Focus Timer"),
    PLAN("Plan Overview"),
    DOWNTIME("Downtime"),
    EVENTS("Special Dates"),
    NOTIFICATIONS("Notifications"),
    SETTINGS("Settings")
}

enum class LeisureTab(val label: String) {
    DOWNTIME("Downtime"),
    MOVIES("Movies"),
    BOOKS("Books")
}

enum class EditScope {
    THIS_OCCURRENCE,
    THIS_AND_FUTURE,
    ENTIRE_SERIES
}

enum class RecurrenceType {
    NONE,
    DAILY,
    WEEKLY,
    MONTHLY
}

enum class StoreStatus {
    LOADING,
    READY,
    ERROR
}

data class RecurrenceRule(
    val type: RecurrenceType = RecurrenceType.NONE,
    val interval: Int = 1,
    val weekdays: Set<String> = emptySet(),
    val endDateIso: String = "",
    val clampMonthlyToLastDay: Boolean = true
)

data class AutomationRule(
    val id: String,
    val taskId: String,
    val enabled: Boolean = true,
    val conditionSummary: String = "When referenced item completes",
    val referencedId: String = "",
    val requiresApproval: Boolean = false,
    val invalidReferenceWarning: String? = null
)

data class AutomationLogEntry(
    val id: String,
    val ruleId: String,
    val occurrenceKey: String,
    val trigger: String,
    val status: String, // PENDING_APPROVAL, APPROVED, REJECTED, EXECUTED, REVERTED
    val createdAtIso: String,
    val decidedAtIso: String? = null
)

data class OccurrenceOverride(
    val seriesId: String,
    val dateIso: String,
    val completed: Boolean = false,
    val completedAtIso: String? = null,
    val titleOverride: String? = null,
    val startDateOverride: String? = null,
    val endDateOverride: String? = null,
    val startOverride: String? = null,
    val endOverride: String? = null,
    val categoryOverride: String? = null,
    val highPriorityOverride: Boolean? = null,
    val notesOverride: String? = null,
    val subtasksOverride: List<String>? = null,
    val completedSubtaskIndexesOverride: Set<Int>? = null,
    val reminderLabelOverride: String? = null,
    val reminderEnabledOverride: Boolean? = null,
    val occursOnHolidayOverride: Boolean? = null,
    val deleted: Boolean = false
)

data class TaskItem(
    val id: String,
    val title: String,
    val dateIso: String,
    val endDateIso: String = "",
    val timelineOccurrenceDateIso: String = "",
    val start: String,
    val end: String,
    val durationLabel: String,
    val category: String,
    val highPriority: Boolean = false,
    val isOverdue: Boolean = false,
    val isDone: Boolean = false,
    val occursOnHoliday: Boolean = false,
    val notes: String = "",
    val subtasks: List<String> = emptyList(),
    val completedSubtaskIndexes: Set<Int> = emptySet(),
    val repeatRule: String = "Never",
    val repeatDays: Set<String> = emptySet(),
    val recurrence: RecurrenceRule = RecurrenceRule(),
    val reminderLabel: String = "Off",
    val reminderEnabled: Boolean = false,
    val autoComplete: Boolean = false,
    val automationRule: AutomationRule? = null,
    val completedAtIso: String? = null,
    val createdAtIso: String = java.time.Instant.now().toString(),
    val updatedAtIso: String = java.time.Instant.now().toString(),
    val version: Int = 1
)

data class HolidayItem(
    val dateIso: String,
    val name: String,
    val kind: String,
    val regionCode: String = "IN",
    val source: String = "PERSONAL"
)

data class EventItem(
    val id: String,
    val kind: String, // Birthday, Anniversary
    val name: String,
    val dateIso: String,
    val reminderEnabled: Boolean = true,
    val reminderTime24: String = "09:00",
    val annual: Boolean = true,
    val createdAtIso: String = java.time.Instant.now().toString(),
    val updatedAtIso: String = java.time.Instant.now().toString(),
    val version: Int = 1
)

data class GoalItem(
    val id: String,
    val title: String,
    val bucket: String,
    val scope: String,
    val progressPercent: Int = 0,
    val linkedTaskIds: Set<String> = emptySet(),
    val createdAtIso: String = java.time.Instant.now().toString(),
    val updatedAtIso: String = java.time.Instant.now().toString(),
    val version: Int = 1
)

data class DowntimeItem(
    val id: String,
    val kind: String, // Movie or show, Reading, Lazy day, Sleep, Travel, etc.
    val name: String,
    val dateIso: String,
    val fullDay: Boolean = false,
    val startTime: String = "20:00",
    val durationLabel: String = "1 h",
    val notes: String = "",
    val linkedItemId: String? = null,
    val linkedItemSnapshotTitle: String? = null,
    val recurrence: RecurrenceRule = RecurrenceRule(),
    val recurrenceSeriesId: String? = null,
    val isDone: Boolean = false,
    val doneAtIso: String? = null,
    val createdAtIso: String = java.time.Instant.now().toString(),
    val updatedAtIso: String = java.time.Instant.now().toString(),
    val version: Int = 1
)

data class WatchlistItem(
    val id: String,
    val title: String,
    val mediaType: String, // Movie, TV show
    val genre: String,
    val year: String,
    val notes: String,
    val status: String, // To Watch, Watching, Watched
    val favourite: Boolean = false,
    val finishedAtIso: String? = null,
    val createdAtIso: String = java.time.Instant.now().toString(),
    val updatedAtIso: String = java.time.Instant.now().toString(),
    val version: Int = 1
)

data class BookItem(
    val id: String,
    val title: String,
    val author: String,
    val genre: String,
    val status: String, // To Read, Currently Reading, Completed
    val favourite: Boolean = false,
    val year: String = "",
    val notes: String = "",
    val finishedAtIso: String? = null,
    val createdAtIso: String = java.time.Instant.now().toString(),
    val updatedAtIso: String = java.time.Instant.now().toString(),
    val version: Int = 1
)

data class FocusSession(
    val id: String,
    val startedAtIso: String,
    val durationSeconds: Int,
    val completedAtIso: String,
    val status: String = "COMPLETED"
)

data class ActiveFocusTimer(
    val durationSeconds: Int = 25 * 60,
    val remainingSeconds: Int = 25 * 60,
    val startedAtIso: String? = null,
    val endsAtEpochMillis: Long? = null,
    val isRunning: Boolean = false
)

data class SyncQueueItem(
    val id: String,
    val entityType: String,
    val entityId: String,
    val operation: String, // UPSERT, DELETE
    val version: Int,
    val queuedAtIso: String,
    val hasConflict: Boolean = false,
    val conflictSummary: String? = null
)

data class AppPreferences(
    val themeIndex: Int = 14,
    val lightThemeIndex: Int = 14,
    val darkThemeIndex: Int = 14,
    val colourMode: String = "light",
    val userName: String = "Pushkal",
    val regionCode: String = "IN",
    val regionCodes: List<String> = listOf("IN"),
    val onboardingComplete: Boolean = false,
    val use24HourClock: Boolean = true,
    val defaultEventReminderTime: String = "09:00",
    val notificationsExplanationShown: Boolean = false,
    val notificationsPermissionGranted: Boolean = false,
    val appLockEnabled: Boolean = false,
    val biometricAuthEnabled: Boolean = true,
    val workbookName: String = "Productivity Tracker.xlsx",
    val workbookUri: String? = null,
    val workbookAutoSyncEnabled: Boolean = false,
    val customCategories: List<String> = emptyList(),
    val dayStartTime: String = "00:00",
    val dayEndTime: String = "23:59"
)

data class MyDayStoreState(
    val status: StoreStatus = StoreStatus.READY,
    val errorMessage: String? = null,
    val preferences: AppPreferences = AppPreferences(),
    val tasks: List<TaskItem> = emptyList(),
    val occurrenceOverrides: Map<String, OccurrenceOverride> = emptyMap(),
    val holidays: List<HolidayItem> = emptyList(),
    val events: List<EventItem> = emptyList(),
    val goals: List<GoalItem> = emptyList(),
    val downtime: List<DowntimeItem> = emptyList(),
    val movies: List<WatchlistItem> = emptyList(),
    val books: List<BookItem> = emptyList(),
    val automationLogs: List<AutomationLogEntry> = emptyList(),
    val syncQueue: List<SyncQueueItem> = emptyList(),
    val focusSessions: List<FocusSession> = emptyList(),
    val activeFocusTimer: ActiveFocusTimer? = null,
    val lastWorkbookSyncIso: String? = null,
    val dayNotes: Map<String, String> = emptyMap()
)

data class UiDayItem(
    val isoDate: String,
    val weekday: String,
    val dayNumber: String,
    val isSelected: Boolean,
    val isToday: Boolean,
    val dotColors: List<Color>
)

data class UiDowntimePreview(
    val id: String,
    val title: String,
    val subtitle: String,
    val isBook: Boolean,
    val kind: String = if (isBook) "Reading" else "Movie or show",
    val start: String = "00:00"
)

data class UiCategoryBar(
    val name: String,
    val label: String,
    val fraction: Float,
    val color: Color
)

data class UiDeadlineRow(
    val id: String,
    val title: String,
    val dueLabel: String,
    val color: Color
)
