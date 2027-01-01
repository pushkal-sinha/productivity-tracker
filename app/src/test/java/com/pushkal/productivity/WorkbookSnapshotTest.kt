package com.pushkal.productivity

import com.pushkal.productivity.data.WorkbookSyncManager
import com.pushkal.productivity.ui.model.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkbookSnapshotTest {
    @Test
    fun snapshotRoundTripsAllMajorCollectionsAndPreferences() {
        val task = TaskItem(
            id = "task-1", title = "Design review, phase 2", dateIso = "2027-01-02",
            start = "09:00", end = "10:00", durationLabel = "1 h", category = "Work",
            highPriority = true, notes = "Keep commas, quotes, and newlines safe",
            subtasks = listOf("Prepare deck", "Review notes"),
            recurrence = RecurrenceRule(type = RecurrenceType.WEEKLY, interval = 2, weekdays = setOf("Mon", "Wed"))
        )
        val state = MyDayStoreState(
            preferences = AppPreferences(themeIndex = 4, colourMode = "dark", regionCode = "IN"),
            tasks = listOf(task),
            occurrenceOverrides = mapOf("task-1__2027-01-09" to OccurrenceOverride("task-1", "2027-01-09", deleted = true)),
            holidays = listOf(HolidayItem("2027-01-26", "Republic Day", "National")),
            events = listOf(EventItem("event-1", "Birthday", "Alex", "1990-02-01")),
            goals = listOf(GoalItem("goal-1", "Learn Compose", "Personal", "Quarterly", progressPercent = 45)),
            downtime = listOf(DowntimeItem("down-1", "Reading", "Read", "2027-01-02")),
            movies = listOf(WatchlistItem("movie-1", "Arrival", "Movie", "Sci-Fi", "2016", "", "Watched")),
            books = listOf(BookItem("book-1", "Dune", "Frank Herbert", "Sci-Fi", "Completed")),
            automationLogs = listOf(AutomationLogEntry("log-1", "rule-1", "task-1__2027-01-02", "complete", "EXECUTED", "2027-01-01T00:00:00Z")),
            syncQueue = listOf(SyncQueueItem("sync-1", "TASK", "task-1", "DELETE", 3, "2027-01-01T00:00:00Z")),
            focusSessions = listOf(FocusSession("focus-1", "2027-01-01T10:00:00Z", 1500, "2027-01-01T10:25:00Z"))
        )

        val restored = WorkbookSyncManager.decodeSnapshot(WorkbookSyncManager.encodeSnapshot(state)).getOrThrow()

        assertEquals(state.tasks, restored.tasks)
        assertEquals(state.preferences, restored.preferences)
        assertEquals(state.occurrenceOverrides, restored.occurrenceOverrides)
        assertEquals(state.holidays, restored.holidays)
        assertEquals(state.events, restored.events)
        assertEquals(state.goals, restored.goals)
        assertEquals(state.downtime, restored.downtime)
        assertEquals(state.movies, restored.movies)
        assertEquals(state.books, restored.books)
        assertEquals(state.automationLogs, restored.automationLogs)
        assertEquals(state.syncQueue, restored.syncQueue)
        assertEquals(state.focusSessions, restored.focusSessions)
        assertTrue(restored.lastWorkbookSyncIso != null)
    }

    @Test
    fun snapshotRejectsDuplicateEntityIds() {
        val task = TaskItem("same", "A", "2027-01-02", start = "09:00", end = "10:00", durationLabel = "1 h", category = "Work")
        val state = MyDayStoreState(tasks = listOf(task, task))
        assertTrue(WorkbookSyncManager.decodeSnapshot(WorkbookSyncManager.encodeSnapshot(state)).isFailure)
    }
}
