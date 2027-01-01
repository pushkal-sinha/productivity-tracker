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
            occurrenceOverrides = mapOf(
                "task-1__2027-01-09" to OccurrenceOverride(
                    "task-1", "2027-01-09", deleted = true,
                    titleOverride = "One-off title",
                    categoryOverride = "Personal",
                    highPriorityOverride = true,
                    notesOverride = "Occurrence notes",
                    subtasksOverride = listOf("A", "B"),
                    completedSubtaskIndexesOverride = setOf(1),
                    reminderLabelOverride = "15 min before",
                    reminderEnabledOverride = true
                )
            ),
            holidays = listOf(HolidayItem("2027-01-26", "Republic Day", "National")),
            events = listOf(EventItem("event-1", "Birthday", "Alex", "1990-02-01")),
            goals = listOf(GoalItem("goal-1", "Learn Compose", "Personal", "Quarterly", progressPercent = 45)),
            downtime = listOf(DowntimeItem("down-1", "Reading", "Read", "2027-01-02")),
            movies = listOf(WatchlistItem("movie-1", "Arrival", "Movie", "Sci-Fi", "2016", "", "Watched")),
            books = listOf(BookItem("book-1", "Dune", "Frank Herbert", "Sci-Fi", "Completed")),
            automationLogs = listOf(AutomationLogEntry("log-1", "rule-1", "task-1__2027-01-02", "complete", "EXECUTED", "2027-01-01T00:00:00Z")),
            syncQueue = listOf(SyncQueueItem("sync-1", "TASK", "task-1", "DELETE", 3, "2027-01-01T00:00:00Z")),
            focusSessions = listOf(FocusSession("focus-1", "2027-01-01T10:00:00Z", 1500, "2027-01-01T10:25:00Z")),
            activeFocusTimer = ActiveFocusTimer(
                durationSeconds = 1500,
                remainingSeconds = 620,
                startedAtIso = "2027-01-01T10:00:00Z",
                endsAtEpochMillis = 1798800020000L,
                isRunning = true
            )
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
        assertTrue(restored.syncQueue.isEmpty())
        assertEquals(state.focusSessions, restored.focusSessions)
        assertEquals(state.activeFocusTimer, restored.activeFocusTimer)
        assertTrue(restored.lastWorkbookSyncIso != null)
    }

    @Test
    fun editedExcelTablesImportChangesAndDeletionsByStableId() {
        val originalTask = TaskItem(
            id = "t1", title = "Old title", dateIso = "2027-01-02",
            start = "09:00", end = "10:00", durationLabel = "1 h", category = "Work"
        )
        val originalEvent = EventItem("e1", "Birthday", "Alex", "1990-02-01")
        val originalGoal = GoalItem("g1", "Read", "Personal", "Year")
        val original = MyDayStoreState(
            tasks = listOf(originalTask),
            events = listOf(originalEvent),
            goals = listOf(originalGoal)
        )
        val sheets = mapOf(
            "Tasks" to listOf(
                listOf("ID","Title","Date","End date","Start","End","Category","Priority","Completed","Notes","Subtasks","Completed subtask indexes","Recurrence","Reminder enabled","Reminder label"),
                listOf("t1","Updated title","2027-01-03","","10:00","11:00","Study","High","true","Edited in Excel","Read chapter","0","NONE","false","Off"),
                listOf("","New task","2027-01-04","","12:00","12:30","Personal","Normal","false","","","","NONE","false","Off")
            ),
            "Events" to listOf(
                listOf("ID","Type","Name","Date","Annual","Reminder","Reminder time"),
                listOf("e1","Anniversary","Alex","1990-02-02","true","true","08:30")
            ),
            "Goals" to listOf(
                listOf("ID","Title","Bucket","Scope","Progress percent","Linked task IDs"),
                listOf("g1","Read 12 books","Personal","Annual","65","")
            )
        )
        val imported = WorkbookSyncManager.applyEditableSheets(original, sheets)
        assertEquals(2, imported.tasks.size)
        assertEquals("Updated title", imported.tasks.first { it.id == "t1" }.title)
        assertTrue(imported.tasks.first { it.id == "t1" }.isDone)
        assertEquals("Alex", imported.events.single().name)
        assertEquals("1990-02-02", imported.events.single().dateIso)
        assertEquals("Read 12 books", imported.goals.single().title)
        assertEquals(65, imported.goals.single().progressPercent)
    }

    @Test
    fun removingRowsFromEditableExcelSheetDeletesThoseRecords() {
        val original = MyDayStoreState(
            tasks = listOf(
                TaskItem("t1", "Keep", "2027-01-02", start = "09:00", end = "10:00", durationLabel = "1 h", category = "Work"),
                TaskItem("t2", "Delete", "2027-01-03", start = "10:00", end = "11:00", durationLabel = "1 h", category = "Work")
            )
        )
        val sheets = mapOf(
            "Tasks" to listOf(
                listOf("ID","Title","Date","End date","Start","End","Category","Priority","Completed","Notes","Subtasks","Completed subtask indexes","Recurrence","Reminder enabled","Reminder label"),
                listOf("t1","Keep","2027-01-02","","09:00","10:00","Work","Normal","false","","","","NONE","false","Off")
            )
        )
        val imported = WorkbookSyncManager.applyEditableSheets(original, sheets)
        assertEquals(listOf("t1"), imported.tasks.map { it.id })
    }

    @Test
    fun editableOccurrenceOverrideSheetRoundTripsFullTaskDetails() {
        val base = MyDayStoreState(tasks = listOf(
            TaskItem("t1", "Series", "2027-01-01", start = "09:00", end = "10:00", durationLabel = "1 h", category = "Work",
                recurrence = RecurrenceRule(type = RecurrenceType.DAILY))
        ))
        val rows = listOf(
            listOf("Key","Series ID","Date","Completed","Deleted","Title","Start","End","Category","High priority","Notes","Subtasks","Completed subtask indexes","Reminder label","Reminder enabled"),
            listOf("t1__2027-01-03","t1","2027-01-03","true","false","Special","10:00","11:00","Personal","true","Note","A|B","1","15 min before","true")
        )
        val imported = WorkbookSyncManager.applyEditableSheets(base, mapOf("Occurrence Overrides" to rows))
        val override = imported.occurrenceOverrides.getValue("t1__2027-01-03")
        assertEquals("Special", override.titleOverride)
        assertEquals("Personal", override.categoryOverride)
        assertEquals(true, override.highPriorityOverride)
        assertEquals("Note", override.notesOverride)
        assertEquals(listOf("A", "B"), override.subtasksOverride)
        assertEquals(setOf(1), override.completedSubtaskIndexesOverride)
        assertEquals(true, override.reminderEnabledOverride)
    }

    @Test
    fun invalidExcelTaskRowsAreRejectedWithoutProducingPartialState() {
        val base = MyDayStoreState()
        val sheets = mapOf(
            "Tasks" to listOf(
                listOf("ID","Title","Date","End date","Start","End","Category","Priority","Completed","Notes","Subtasks","Completed subtask indexes","Recurrence","Reminder enabled","Reminder label"),
                listOf("bad-date","Task","not-a-date","","09:00","10:00","Work","Normal","false","","","","NONE","false","Off")
            )
        )
        val rejected = runCatching { WorkbookSyncManager.applyEditableSheets(base, sheets) }
        assertTrue(rejected.isFailure)
    }

    @Test
    fun snapshotRejectsDuplicateEntityIds() {
        val task = TaskItem("same", "A", "2027-01-02", start = "09:00", end = "10:00", durationLabel = "1 h", category = "Work")
        val state = MyDayStoreState(tasks = listOf(task, task))
        assertTrue(WorkbookSyncManager.decodeSnapshot(WorkbookSyncManager.encodeSnapshot(state)).isFailure)
    }
}
