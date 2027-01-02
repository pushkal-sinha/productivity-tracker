package com.pushkal.productivity

import com.pushkal.productivity.data.MyDayStoreEngine
import com.pushkal.productivity.ui.model.AutomationRule
import com.pushkal.productivity.ui.model.BookItem
import com.pushkal.productivity.ui.model.EditScope
import com.pushkal.productivity.ui.model.DowntimeItem
import com.pushkal.productivity.ui.model.RecurrenceRule
import com.pushkal.productivity.ui.model.RecurrenceType
import com.pushkal.productivity.ui.model.TaskItem
import com.pushkal.productivity.ui.model.WatchlistItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class MyDayStoreEngineTest {
    @Test
    fun recurringDowntimeCreatesIndependentWeeklySessions() {
        val plan = DowntimeItem(
            id = "reading-series",
            kind = "Reading",
            name = "Read Dune",
            dateIso = "2027-01-04",
            startTime = "20:00",
            durationLabel = "1 h",
            recurrence = RecurrenceRule(
                type = RecurrenceType.WEEKLY,
                interval = 1,
                endDateIso = "2027-01-25"
            )
        )
        val created = MyDayStoreEngine.upsertDowntime(MyDayStoreEngine.initialEmptyState(), plan).getOrThrow()
        assertEquals(listOf("2027-01-04", "2027-01-11", "2027-01-18", "2027-01-25"), created.downtime.map { it.dateIso }.sorted())

        val nextSession = created.downtime.first { it.dateIso == "2027-01-11" }
        val completed = MyDayStoreEngine.toggleDowntimeDone(created, nextSession.id)
        assertTrue(completed.downtime.first { it.id == nextSession.id }.isDone)
        assertFalse(completed.downtime.first { it.id == plan.id }.isDone)

        val deletedOne = MyDayStoreEngine.deleteDowntime(completed, nextSession.id)
        assertEquals(3, deletedOne.downtime.size)
        val deletedSeries = MyDayStoreEngine.deleteDowntime(deletedOne, plan.id)
        assertTrue(deletedSeries.downtime.isEmpty())
    }

    @Test
    fun recurringDowntimeSupportsDailyAndMonthlyIntervals() {
        val daily = DowntimeItem(
            id = "daily-read",
            kind = "Reading",
            name = "Daily reading",
            dateIso = "2027-01-01",
            recurrence = RecurrenceRule(type = RecurrenceType.DAILY, interval = 2, endDateIso = "2027-01-06")
        )
        val dailyState = MyDayStoreEngine.upsertDowntime(MyDayStoreEngine.initialEmptyState(), daily).getOrThrow()
        assertEquals(listOf("2027-01-01", "2027-01-03", "2027-01-05"), dailyState.downtime.map { it.dateIso }.sorted())

        val monthly = daily.copy(
            id = "monthly-watch",
            kind = "Movie or show",
            name = "Monthly episode",
            dateIso = "2027-01-31",
            recurrence = RecurrenceRule(type = RecurrenceType.MONTHLY, endDateIso = "2027-03-31")
        )
        val monthlyState = MyDayStoreEngine.upsertDowntime(MyDayStoreEngine.initialEmptyState(), monthly).getOrThrow()
        assertEquals(listOf("2027-01-31", "2027-02-28", "2027-03-31"), monthlyState.downtime.map { it.dateIso }.sorted())
    }

    @Test
    fun monthlyRecurrenceClampsFebAndLeapYear() {
        val task = TaskItem(
            id = "t_m",
            title = "Monthly review",
            dateIso = "2027-01-31",
            start = "09:00",
            end = "10:00",
            durationLabel = "1 h",
            category = "Work",
            recurrence = RecurrenceRule(type = RecurrenceType.MONTHLY, clampMonthlyToLastDay = true)
        )
        val state = MyDayStoreEngine.initialEmptyState().copy(tasks = listOf(task))
        assertEquals(1, MyDayStoreEngine.tasksForDate(state, "2027-02-28").size)
        assertEquals(1, MyDayStoreEngine.tasksForDate(state, "2028-02-29").size)
    }

    @Test
    fun occurrenceOverridePreservesSeriesId() {
        val task = TaskItem(
            id = "t_r",
            title = "Standup",
            dateIso = "2027-01-01",
            start = "09:00",
            end = "09:15",
            durationLabel = "15 min",
            category = "Team",
            recurrence = RecurrenceRule(type = RecurrenceType.DAILY)
        )
        val s0 = MyDayStoreEngine.initialEmptyState().copy(tasks = listOf(task))
        val s1 = MyDayStoreEngine.upsertTask(s0, task.copy(title = "Special standup", dateIso = "2027-01-03"), EditScope.THIS_OCCURRENCE).getOrThrow()
        assertEquals("Standup", MyDayStoreEngine.tasksForDate(s1, "2027-01-02").first().title)
        assertEquals("Special standup", MyDayStoreEngine.tasksForDate(s1, "2027-01-03").first().title)
    }

    @Test
    fun editingThisAndFutureSplitsRecurringSeriesAndKeepsPastHistory() {
        val task = TaskItem(
            id = "series-split",
            title = "Daily review",
            dateIso = "2027-01-01",
            start = "09:00",
            end = "09:30",
            durationLabel = "30 min",
            category = "Work",
            recurrence = RecurrenceRule(type = RecurrenceType.DAILY)
        )
        val completedPast = com.pushkal.productivity.ui.model.OccurrenceOverride(
            seriesId = task.id,
            dateIso = "2027-01-02",
            completed = true
        )
        val goal = com.pushkal.productivity.ui.model.GoalItem(
            id = "goal-series",
            title = "Daily habit",
            bucket = "Personal",
            scope = "Month",
            linkedTaskIds = setOf(task.id)
        )
        val state = MyDayStoreEngine.initialEmptyState().copy(
            tasks = listOf(task),
            occurrenceOverrides = mapOf(MyDayStoreEngine.occurrenceKey(task.id, completedPast.dateIso) to completedPast),
            goals = listOf(goal)
        )
        val edited = MyDayStoreEngine.upsertTask(
            state,
            task.copy(title = "Updated review", dateIso = "2027-01-03"),
            EditScope.THIS_AND_FUTURE
        ).getOrThrow()

        assertEquals(2, edited.tasks.size)
        val pastSeries = edited.tasks.single { it.id == task.id }
        val futureSeries = edited.tasks.single { it.id != task.id }
        assertEquals("2027-01-02", pastSeries.recurrence.endDateIso)
        assertEquals("2027-01-03", futureSeries.dateIso)
        assertEquals("Daily review", MyDayStoreEngine.tasksForDate(edited, "2027-01-02").single().title)
        assertEquals("Updated review", MyDayStoreEngine.tasksForDate(edited, "2027-01-03").single().title)
        assertTrue(MyDayStoreEngine.tasksForDate(edited, "2027-01-04").isNotEmpty())
        assertTrue(edited.occurrenceOverrides.containsKey(MyDayStoreEngine.occurrenceKey(task.id, "2027-01-02")))
        assertEquals(2, edited.goals.single().linkedTaskIds.size)
    }

    @Test
    fun editingSeriesKeepsRecurrenceEndDateAndFutureOccurrences() {
        val task = TaskItem(
            id = "series-cutoff",
            title = "Daily review",
            dateIso = "2027-01-01",
            start = "09:00",
            end = "09:30",
            durationLabel = "30 min",
            category = "Work",
            recurrence = RecurrenceRule(type = RecurrenceType.DAILY, endDateIso = "2027-01-10")
        )
        val state = MyDayStoreEngine.initialEmptyState().copy(tasks = listOf(task))
        val edited = MyDayStoreEngine.upsertTask(
            state,
            task.copy(title = "Updated review", dateIso = "2027-01-03"),
            EditScope.ENTIRE_SERIES
        ).getOrThrow()

        assertEquals("2027-01-10", edited.tasks.single().recurrence.endDateIso)
        assertTrue(MyDayStoreEngine.tasksForDate(edited, "2027-01-04").isNotEmpty())
        assertTrue(MyDayStoreEngine.tasksForDate(edited, "2027-01-11").isEmpty())
    }

    @Test
    fun thisOccurrenceEditPersistsOccursOnHolidayWithoutChangingSeries() {
        val task = TaskItem(
            id = "holiday-occurrence",
            title = "Maintenance",
            dateIso = "2027-01-01",
            start = "09:00",
            end = "10:00",
            durationLabel = "1 h",
            category = "Work",
            recurrence = RecurrenceRule(type = RecurrenceType.DAILY)
        )
        val state = MyDayStoreEngine.initialEmptyState().copy(
            tasks = listOf(task),
            holidays = listOf(com.pushkal.productivity.ui.model.HolidayItem("2027-01-03", "Public Holiday", "Public"))
        )
        assertTrue(MyDayStoreEngine.tasksForDate(state, "2027-01-03").isEmpty())
        val edited = MyDayStoreEngine.upsertTask(
            state,
            task.copy(dateIso = "2027-01-03", occursOnHoliday = true),
            EditScope.THIS_OCCURRENCE
        ).getOrThrow()

        assertTrue(MyDayStoreEngine.tasksForDate(edited, "2027-01-03").single().occursOnHoliday)
        assertFalse(MyDayStoreEngine.tasksForDate(edited, "2027-01-02").single().occursOnHoliday)
    }

    @Test
    fun deletingRecurringTaskFromThisDatePreservesPastAndStopsFutureOccurrences() {
        val task = TaskItem(
            id = "series-delete",
            title = "Daily review",
            dateIso = "2027-01-01",
            start = "09:00",
            end = "09:30",
            durationLabel = "30 min",
            category = "Work",
            recurrence = RecurrenceRule(type = RecurrenceType.DAILY)
        )
        val state = MyDayStoreEngine.initialEmptyState().copy(tasks = listOf(task))
        val updated = MyDayStoreEngine.deleteTask(state, task.id, "2027-01-03", EditScope.THIS_AND_FUTURE)
        assertEquals(1, MyDayStoreEngine.tasksForDate(updated, "2027-01-02").size)
        assertTrue(MyDayStoreEngine.tasksForDate(updated, "2027-01-03").isEmpty())
        assertTrue(MyDayStoreEngine.tasksForDate(updated, "2027-01-04").isEmpty())
        assertEquals("2027-01-02", updated.tasks.single().recurrence.endDateIso)
    }

    @Test
    fun deletingEntireRecurringSeriesRemovesPastAndFuture() {
        val task = TaskItem(
            id = "series-all",
            title = "Daily review",
            dateIso = "2027-01-01",
            start = "09:00",
            end = "09:30",
            durationLabel = "30 min",
            category = "Work",
            recurrence = RecurrenceRule(type = RecurrenceType.DAILY)
        )
        val state = MyDayStoreEngine.initialEmptyState().copy(tasks = listOf(task))
        val updated = MyDayStoreEngine.deleteTask(state, task.id, "2027-01-03", EditScope.ENTIRE_SERIES)
        assertTrue(updated.tasks.isEmpty())
    }

    @Test
    fun editingEntireSeriesKeepsOriginalStartDate() {
        val task = TaskItem(
            id = "series-edit",
            title = "Daily review",
            dateIso = "2027-01-01",
            start = "09:00",
            end = "09:30",
            durationLabel = "30 min",
            category = "Work",
            recurrence = RecurrenceRule(type = RecurrenceType.DAILY)
        )
        val state = MyDayStoreEngine.initialEmptyState().copy(tasks = listOf(task))
        val edited = MyDayStoreEngine.upsertTask(
            state,
            task.copy(title = "Updated review", dateIso = "2027-01-03"),
            EditScope.ENTIRE_SERIES
        ).getOrThrow()
        assertEquals("2027-01-01", edited.tasks.single().dateIso)
        assertEquals("Updated review", edited.tasks.single().title)
        assertTrue(MyDayStoreEngine.tasksForDate(edited, "2027-01-02").isNotEmpty())
    }

    @Test
    fun thisOccurrenceEditPersistsCategoryPriorityNotesAndSubtasks() {
        val task = TaskItem(
            id = "occurrence-edit",
            title = "Original",
            dateIso = "2027-01-01",
            start = "09:00",
            end = "10:00",
            durationLabel = "1 h",
            category = "Work",
            recurrence = RecurrenceRule(type = RecurrenceType.DAILY)
        )
        val state = MyDayStoreEngine.initialEmptyState().copy(tasks = listOf(task))
        val edited = MyDayStoreEngine.upsertTask(
            state,
            task.copy(
                dateIso = "2027-01-03",
                title = "Special",
                category = "Personal",
                highPriority = true,
                notes = "Occurrence-only note",
                subtasks = listOf("One", "Two"),
                completedSubtaskIndexes = setOf(1)
            ),
            EditScope.THIS_OCCURRENCE
        ).getOrThrow()
        val occurrence = MyDayStoreEngine.tasksForDate(edited, "2027-01-03").single()
        val otherDay = MyDayStoreEngine.tasksForDate(edited, "2027-01-02").single()

        assertEquals("Special", occurrence.title)
        assertEquals("Personal", occurrence.category)
        assertTrue(occurrence.highPriority)
        assertEquals("Occurrence-only note", occurrence.notes)
        assertEquals(listOf("One", "Two"), occurrence.subtasks)
        assertEquals(setOf(1), occurrence.completedSubtaskIndexes)
        assertEquals("Original", otherDay.title)
        assertEquals("Work", otherDay.category)
    }

    @Test
    fun automationApprovalIsIdempotent() {
        val parent = TaskItem(id = "p1", title = "Parent", dateIso = "2027-01-02", start = "09:00", end = "10:00", durationLabel = "1 h", category = "Work", isDone = false)
        val child = TaskItem(
            id = "c1",
            title = "Child",
            dateIso = "2027-01-02",
            start = "10:00",
            end = "11:00",
            durationLabel = "1 h",
            category = "Work",
            autoComplete = true,
            automationRule = AutomationRule("r1", "c1", enabled = true, referencedId = "p1", requiresApproval = true)
        )
        val s0 = MyDayStoreEngine.initialEmptyState().copy(tasks = listOf(parent, child))
        val s1 = MyDayStoreEngine.toggleTaskOccurrence(s0, "p1", "2027-01-02")
        val s2 = MyDayStoreEngine.evaluateAutomations(s1, "TASK_TOGGLE:p1__2027-01-02")
        assertEquals(1, s2.automationLogs.size)
        assertFalse(s2.tasks.first { it.id == "c1" }.isDone)
    }

    @Test
    fun movieDeletePreservesDowntimeSnapshot() {
        val movie = WatchlistItem("m1", "Arrival", "Movie", "Sci-Fi", "2016", "", "Watched")
        val dt = com.pushkal.productivity.ui.model.DowntimeItem("d1", "Movie or show", "Arrival", "2027-01-02", linkedItemId = "m1", linkedItemSnapshotTitle = "Arrival")
        val s0 = MyDayStoreEngine.initialEmptyState().copy(movies = listOf(movie), downtime = listOf(dt))
        val s1 = MyDayStoreEngine.deleteMoviePreserveSnapshots(s0, "m1")
        assertTrue(s1.movies.isEmpty())
        assertNull(s1.downtime.first().linkedItemId)
        assertEquals("Arrival", s1.downtime.first().linkedItemSnapshotTitle)
    }

    @Test
    fun workbookMergeWorkbookWinsOnMatchingId() {
        val local = TaskItem(id = "1", title = "Local", dateIso = "2027-01-02", start = "09:00", end = "10:00", durationLabel = "1 h", category = "Work", isDone = false)
        val wb = TaskItem(id = "1", title = "Workbook Title", dateIso = "2027-01-02", start = "09:00", end = "10:00", durationLabel = "1 h", category = "Work", isDone = true)
        val s0 = MyDayStoreEngine.initialEmptyState().copy(tasks = listOf(local))
        val s1 = MyDayStoreEngine.mergeWorkbookSnapshot(s0, listOf(wb), emptyList(), emptyList()).getOrThrow()
        assertEquals("Workbook Title", s1.tasks.first().title)
        assertTrue(s1.tasks.first().isDone)
    }

    @Test
    fun syncQueueTracksMutationsAcrossAllWorkbookEntities() {
        val base = MyDayStoreEngine.initialEmptyState()
        val changed = base.copy(
            events = listOf(com.pushkal.productivity.ui.model.EventItem("e1", "Birthday", "A", "2027-02-01")),
            goals = listOf(com.pushkal.productivity.ui.model.GoalItem("g1", "Read", "Personal", "Year")),
            downtime = listOf(com.pushkal.productivity.ui.model.DowntimeItem("d1", "Reading", "Book", "2027-02-02")),
            movies = listOf(WatchlistItem("m1", "Arrival", "Movie", "Sci-Fi", "2016", "", "To Watch")),
            books = listOf(BookItem("b1", "Dune", "Frank Herbert", "Sci-Fi", "To Read")),
            holidays = listOf(com.pushkal.productivity.ui.model.HolidayItem("2027-01-26", "Republic Day", "National"))
        )
        val tracked = MyDayStoreEngine.trackSyncChanges(base, changed)
        assertEquals(
            setOf("EVENT", "GOAL", "DOWNTIME", "MOVIE", "BOOK", "HOLIDAY"),
            tracked.syncQueue.map { it.entityType }.toSet()
        )
        assertTrue(tracked.syncQueue.all { it.operation == "UPSERT" })

        val deleted = MyDayStoreEngine.trackSyncChanges(tracked, tracked.copy(events = emptyList()))
        val eventOperation = deleted.syncQueue.last { it.entityType == "EVENT" && it.entityId == "e1" }
        assertEquals("DELETE", eventOperation.operation)
    }

    @Test
    fun syncQueueReplacesStaleOperationForSameRecord() {
        val base = MyDayStoreEngine.initialEmptyState()
        val withEvent = base.copy(events = listOf(
            com.pushkal.productivity.ui.model.EventItem("e1", "Birthday", "A", "2027-02-01")
        ))
        val first = MyDayStoreEngine.trackSyncChanges(base, withEvent)
        val deleted = MyDayStoreEngine.trackSyncChanges(first, withEvent.copy(events = emptyList()))
        val operations = deleted.syncQueue.filter { it.entityType == "EVENT" && it.entityId == "e1" }
        assertEquals(1, operations.size)
        assertEquals("DELETE", operations.single().operation)
    }

    @Test
    fun feb29AnnualOccurrenceFallsBackToFeb28InNonLeapYear() {
        val next = MyDayStoreEngine.nextAnnualOccurrence("2024-02-29", LocalDate.of(2027, 1, 1))
        assertNotNull(next)
        assertEquals(LocalDate.of(2027, 2, 28), next)
    }

    @Test
    fun weeklyAndMonthlyRecurrenceRespectIntervals() {
        val weekly = TaskItem(
            id = "weekly", title = "Weekly", dateIso = "2027-01-04",
            start = "09:00", end = "10:00", durationLabel = "1 h", category = "Work",
            recurrence = RecurrenceRule(type = RecurrenceType.WEEKLY, interval = 2, weekdays = setOf("Mon"))
        )
        val monthly = TaskItem(
            id = "monthly", title = "Monthly", dateIso = "2027-01-15",
            start = "09:00", end = "10:00", durationLabel = "1 h", category = "Work",
            recurrence = RecurrenceRule(type = RecurrenceType.MONTHLY, interval = 2)
        )
        assertTrue(MyDayStoreEngine.isTaskScheduledOn(weekly, "2027-01-18", emptyMap()))
        assertFalse(MyDayStoreEngine.isTaskScheduledOn(weekly, "2027-01-11", emptyMap()))
        assertTrue(MyDayStoreEngine.isTaskScheduledOn(monthly, "2027-03-15", emptyMap()))
        assertFalse(MyDayStoreEngine.isTaskScheduledOn(monthly, "2027-02-15", emptyMap()))
    }

    @Test
    fun csvWorkbookRoundTripsCommasQuotesAndNewlines() {
        val task = TaskItem(
            id = "csv-1", title = "Review, phase \"two\"\ncontinued",
            dateIso = "2027-01-02", start = "09:00", end = "10:00",
            durationLabel = "1 h", category = "Work, personal",
            notes = "Line one, \"quoted\"\nline two"
        )
        val csv = MyDayStoreEngine.exportWorkbookCsv(MyDayStoreEngine.initialEmptyState().copy(tasks = listOf(task)))
        val parsed = MyDayStoreEngine.parseWorkbookRows(csv).getOrThrow()
        assertEquals(task.title, parsed.single().title)
        assertEquals(task.category, parsed.single().category)
        assertEquals(task.notes, parsed.single().notes)
    }

    @Test
    fun oneTimeEventReminderDoesNotRepeatAndAnnualEventDoes() {
        val today = LocalDate.now()
        val oneTimeDate = today.plusDays(2)
        val oneTime = com.pushkal.productivity.ui.model.EventItem(
            "one-time", "Appointment", "Dentist", oneTimeDate.toString(),
            reminderEnabled = true, annual = false
        )
        val annual = com.pushkal.productivity.ui.model.EventItem(
            "annual", "Birthday", "A", today.minusYears(2).toString(),
            reminderEnabled = true, annual = true
        )
        val schedules = MyDayStoreEngine.buildReminderSchedules(
            MyDayStoreEngine.initialEmptyState().copy(events = listOf(oneTime, annual)),
            "Asia/Kolkata"
        )
        assertTrue(schedules.any { it.id == "rem_ev_one-time" && it.triggerIso.startsWith(oneTimeDate.toString()) })
        assertTrue(schedules.any { it.id == "rem_ev_annual" })
    }

    @Test
    fun taskReminderUsesConfiguredLeadTime() {
        val task = TaskItem(
            id = "reminder-1", title = "Reminder", dateIso = "2027-01-02",
            start = "09:00", end = "10:00", durationLabel = "1 h", category = "Work",
            reminderEnabled = true, reminderLabel = "10 min before"
        )
        val schedules = MyDayStoreEngine.buildReminderSchedules(
            MyDayStoreEngine.initialEmptyState().copy(tasks = listOf(task)),
            "Asia/Kolkata"
        )
        assertEquals("2027-01-02T08:50", schedules.single().triggerIso)
    }

    @Test
    fun editingOneRecurringOccurrenceKeepsItsOwnStartAndEndDates() {
        val task = TaskItem(
            id = "multi-day-series", title = "Conference",
            dateIso = "2027-01-01", endDateIso = "2027-01-02",
            start = "09:00", end = "18:00", durationLabel = "2 days",
            category = "Work",
            recurrence = RecurrenceRule(type = RecurrenceType.DAILY, endDateIso = "2027-01-10")
        )
        val state = MyDayStoreEngine.initialEmptyState().copy(tasks = listOf(task))
        val edited = MyDayStoreEngine.upsertTask(
            state,
            task.copy(dateIso = "2027-01-03", endDateIso = "2027-01-04", title = "Special conference"),
            EditScope.THIS_OCCURRENCE
        ).getOrThrow()

        val firstDay = MyDayStoreEngine.tasksForDate(edited, "2027-01-03")
            .single { it.timelineOccurrenceDateIso == "2027-01-03" }
        val secondDay = MyDayStoreEngine.tasksForDate(edited, "2027-01-04")
            .single { it.timelineOccurrenceDateIso == "2027-01-03" }

        assertEquals("Special conference", firstDay.title)
        assertEquals("Special conference", secondDay.title)
        assertTrue(MyDayStoreEngine.tasksForDate(edited, "2027-01-05")
            .none { it.timelineOccurrenceDateIso == "2027-01-03" })
        assertEquals("2027-01-03", edited.occurrenceOverrides.values.single().startDateOverride)
        assertEquals("2027-01-04", edited.occurrenceOverrides.values.single().endDateOverride)
    }

    @Test
    fun editingEntireSeriesFromFutureOccurrencePreservesItsMultiDayDuration() {
        val task = TaskItem(
            id = "multi-day-series-all", title = "Conference",
            dateIso = "2027-01-01", endDateIso = "2027-01-02",
            start = "09:00", end = "18:00", durationLabel = "2 days",
            category = "Work",
            recurrence = RecurrenceRule(type = RecurrenceType.DAILY, endDateIso = "2027-01-10")
        )
        val state = MyDayStoreEngine.initialEmptyState().copy(tasks = listOf(task))
        val edited = MyDayStoreEngine.upsertTask(
            state,
            task.copy(dateIso = "2027-01-03", endDateIso = "2027-01-04", title = "Updated conference"),
            EditScope.ENTIRE_SERIES
        ).getOrThrow()

        assertEquals("2027-01-01", edited.tasks.single().dateIso)
        assertEquals("2027-01-02", edited.tasks.single().endDateIso)
        assertEquals("Updated conference", MyDayStoreEngine.tasksForDate(edited, "2027-01-02").single().title)
    }


}
