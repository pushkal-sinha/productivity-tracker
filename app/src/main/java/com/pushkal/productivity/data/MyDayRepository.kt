package com.pushkal.productivity.data

import com.pushkal.productivity.ui.model.AppPreferences
import com.pushkal.productivity.ui.model.AutomationLogEntry
import com.pushkal.productivity.ui.model.BookItem
import com.pushkal.productivity.ui.model.DowntimeItem
import com.pushkal.productivity.ui.model.EditScope
import com.pushkal.productivity.ui.model.EventItem
import com.pushkal.productivity.ui.model.GoalItem
import com.pushkal.productivity.ui.model.HolidayItem
import com.pushkal.productivity.ui.model.MyDayStoreState
import com.pushkal.productivity.ui.model.OccurrenceOverride
import com.pushkal.productivity.ui.model.RecurrenceRule
import com.pushkal.productivity.ui.model.RecurrenceType
import com.pushkal.productivity.ui.model.StoreStatus
import com.pushkal.productivity.ui.model.SyncQueueItem
import com.pushkal.productivity.ui.model.TaskItem
import com.pushkal.productivity.ui.model.WatchlistItem
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.YearMonth
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.util.Locale
import java.util.UUID

data class TaskValidationErrors(
    val titleError: String? = null,
    val dateError: String? = null,
    val timeError: String? = null,
    val recurrenceError: String? = null,
    val automationError: String? = null
) {
    val isValid: Boolean
        get() = titleError == null && dateError == null && timeError == null && recurrenceError == null && automationError == null
}

data class ReminderScheduleEntry(
    val id: String,
    val ownerType: String, // TASK, EVENT, DOWNTIME
    val ownerId: String,
    val triggerIso: String,
    val zoneId: String
)

object MyDayStoreEngine {
    fun occurrenceKey(seriesId: String, dateIso: String): String = "${seriesId}__${dateIso}"

    fun nowIso(): String = Instant.now().toString()

    fun newId(prefix: String): String = "${prefix}_${UUID.randomUUID()}"

    fun initialEmptyState(): MyDayStoreState = MyDayStoreState(
        status = StoreStatus.READY,
        preferences = AppPreferences(),
        tasks = emptyList(),
        holidays = emptyList(),
        events = emptyList(),
        goals = emptyList(),
        downtime = emptyList(),
        movies = emptyList(),
        books = emptyList()
    )

    /**
     * Records every user-visible data mutation in the workbook outbox.
     * Replaces an older pending operation for the same record so an edit
     * followed by a delete cannot leave a stale UPSERT as the latest action.
     */
    fun trackSyncChanges(previous: MyDayStoreState, next: MyDayStoreState): MyDayStoreState {
        val queue = next.syncQueue.toMutableList()

        fun enqueue(type: String, id: String, operation: String, version: Int) {
            queue.removeAll { it.entityType == type && it.entityId == id }
            queue.add(
                SyncQueueItem(
                    id = newId("sync"),
                    entityType = type,
                    entityId = id,
                    operation = operation,
                    version = version.coerceAtLeast(1),
                    queuedAtIso = nowIso()
                )
            )
        }

        fun <T> trackList(
            type: String,
            before: List<T>,
            after: List<T>,
            key: (T) -> String,
            version: (T) -> Int
        ) {
            val oldById = before.associateBy(key)
            val newById = after.associateBy(key)
            after.forEach { item ->
                val id = key(item)
                if (oldById[id] != item) enqueue(type, id, "UPSERT", version(item))
            }
            before.forEach { item ->
                val id = key(item)
                if (!newById.containsKey(id)) enqueue(type, id, "DELETE", version(item) + 1)
            }
        }

        trackList("TASK", previous.tasks, next.tasks, { it.id }, { it.version })
        trackList("EVENT", previous.events, next.events, { it.id }, { it.version })
        trackList("GOAL", previous.goals, next.goals, { it.id }, { it.version })
        trackList("DOWNTIME", previous.downtime, next.downtime, { it.id }, { it.version })
        trackList("MOVIE", previous.movies, next.movies, { it.id }, { it.version })
        trackList("BOOK", previous.books, next.books, { it.id }, { it.version })
        trackList(
            "HOLIDAY",
            previous.holidays,
            next.holidays,
            { "${it.regionCode}|${it.dateIso}|${it.name}" },
            { 1 }
        )
        trackList("FOCUS_SESSION", previous.focusSessions.orEmpty(), next.focusSessions.orEmpty(), { it.id }, { 1 })

        val overrideKeys = previous.occurrenceOverrides.keys + next.occurrenceOverrides.keys
        overrideKeys.forEach { key ->
            val oldValue = previous.occurrenceOverrides[key]
            val newValue = next.occurrenceOverrides[key]
            if (oldValue != newValue) {
                enqueue("OCCURRENCE_OVERRIDE", key, if (newValue == null) "DELETE" else "UPSERT", 1)
            }
        }
        if (previous.preferences != next.preferences) {
            enqueue("PREFERENCES", "app", "UPSERT", 1)
        }
        if (previous.activeFocusTimer != next.activeFocusTimer) {
            enqueue("ACTIVE_TIMER", "focus_timer", if (next.activeFocusTimer == null) "DELETE" else "UPSERT", 1)
        }

        return next.copy(syncQueue = queue.distinctBy { it.id })
    }

    fun validateTaskStep1(
        title: String,
        dateIso: String,
        startTime24: String,
        endTime24: String,
        allowOvernight: Boolean = false
    ): TaskValidationErrors {
        val trimmed = title.trim()
        val titleError = if (trimmed.isEmpty()) "Task name is required." else null
        val parsedDate = runCatching { LocalDate.parse(dateIso) }.getOrNull()
        val dateError = if (parsedDate == null) "Enter a valid calendar date (YYYY-MM-DD)." else null

        val s = parseTime24(startTime24)
        val e = parseTime24(endTime24)
        val timeError = when {
            s == null || e == null -> "Enter valid start and end times."
            e == s -> "Start and end times must be different."
            !allowOvernight && !e.isAfter(s) -> "End time must be after start time (or enable overnight)."
            else -> null
        }
        return TaskValidationErrors(titleError = titleError, dateError = dateError, timeError = timeError)
    }

    fun validateTaskStep2(
        state: MyDayStoreState,
        taskId: String,
        recurrenceType: RecurrenceType,
        interval: Int,
        weekdays: Set<String>,
        startDateIso: String,
        endDateIso: String,
        autoComplete: Boolean,
        referencedId: String
    ): TaskValidationErrors {
        var recErr: String? = null
        if (recurrenceType != RecurrenceType.NONE) {
            if (interval <= 0) recErr = "Repeat interval must be greater than 0."
            if (recurrenceType == RecurrenceType.WEEKLY && weekdays.isEmpty()) {
                recErr = "Select at least one weekday for weekly recurrence."
            }
            val startD = runCatching { LocalDate.parse(startDateIso) }.getOrNull()
            val endD = if (endDateIso.isBlank()) null else runCatching { LocalDate.parse(endDateIso) }.getOrNull()
            if (endDateIso.isNotBlank() && endD == null) {
                recErr = "End date must be YYYY-MM-DD."
            } else if (startD != null && endD != null && endD.isBefore(startD)) {
                recErr = "End date cannot be before start date."
            }
        }

        var autoErr: String? = null
        if (autoComplete && referencedId.isNotBlank()) {
            if (referencedId == taskId) {
                autoErr = "Circular dependency is not allowed."
            } else {
                val exists = state.tasks.any { it.id == referencedId } ||
                    state.movies.any { it.id == referencedId } ||
                    state.books.any { it.id == referencedId } ||
                    state.downtime.any { it.id == referencedId }
                if (!exists) autoErr = "Referenced item does not exist."
            }
        }
        return TaskValidationErrors(recurrenceError = recErr, automationError = autoErr)
    }

    fun parseTime24(value: String): LocalTime? {
        val parts = value.trim().split(":")
        if (parts.size != 2) return null
        val h = parts[0].toIntOrNull()?.takeIf { it in 0..23 } ?: return null
        val m = parts[1].toIntOrNull()?.takeIf { it in 0..59 } ?: return null
        return LocalTime.of(h, m)
    }

    fun isTaskScheduledOn(task: TaskItem, dateIso: String, overrides: Map<String, OccurrenceOverride>): Boolean {
        val ov = overrides[occurrenceKey(task.id, dateIso)]
        if (ov?.deleted == true) return false
        val target = runCatching { LocalDate.parse(dateIso) }.getOrNull() ?: return false
        val start = runCatching { LocalDate.parse(task.dateIso) }.getOrNull() ?: return false
        if (target.isBefore(start)) return false

        val rec = task.recurrence
        if (rec.endDateIso.isNotBlank()) {
            val end = runCatching { LocalDate.parse(rec.endDateIso) }.getOrNull()
            if (end != null && target.isAfter(end)) return false
        }

        return when (rec.type) {
            RecurrenceType.NONE -> task.dateIso == dateIso
            RecurrenceType.DAILY -> {
                val interval = rec.interval.coerceAtLeast(1)
                val daysDiff = ChronoUnit.DAYS.between(start, target)
                daysDiff >= 0 && daysDiff % interval == 0L
            }
            RecurrenceType.WEEKLY -> {
                val startWeek = start.with(java.time.DayOfWeek.MONDAY)
                val targetWeek = target.with(java.time.DayOfWeek.MONDAY)
                val weeksDiff = ChronoUnit.WEEKS.between(startWeek, targetWeek)
                val weekdayLabel = target.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.ENGLISH)
                val allowed = if (rec.weekdays.isEmpty()) {
                    setOf(start.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.ENGLISH))
                } else rec.weekdays
                weeksDiff >= 0 && weeksDiff % rec.interval.coerceAtLeast(1) == 0L && weekdayLabel in allowed
            }
            RecurrenceType.MONTHLY -> {
                val monthsDiff = ChronoUnit.MONTHS.between(YearMonth.from(start), YearMonth.from(target))
                val requestedDay = start.dayOfMonth
                val ym = YearMonth.from(target)
                val effectiveDay = if (rec.clampMonthlyToLastDay) requestedDay.coerceAtMost(ym.lengthOfMonth()) else requestedDay
                monthsDiff >= 0 && monthsDiff % rec.interval.coerceAtLeast(1) == 0L && target.dayOfMonth == effectiveDay
            }
        }
    }

    fun tasksForDate(state: MyDayStoreState, dateIso: String): List<TaskItem> {
        val day = runCatching { LocalDate.parse(dateIso) }.getOrNull() ?: return emptyList()
        return state.tasks.flatMap { base ->
            val baseStartDate = runCatching { LocalDate.parse(base.dateIso) }.getOrNull()
                ?: return@flatMap emptyList()
            val baseStartTime = parseTime24(base.start) ?: return@flatMap emptyList()
            val baseEndTime = parseTime24(base.end) ?: return@flatMap emptyList()
            val baseEndDate = base.endDateIso.takeIf { it.isNotBlank() }?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
                ?: if (!baseEndTime.isAfter(baseStartTime)) baseStartDate.plusDays(1) else baseStartDate
            val endDayOffset = ChronoUnit.DAYS.between(baseStartDate, baseEndDate).coerceAtLeast(0L)
            val maxOverrideSpan = state.occurrenceOverrides.values.asSequence()
                .filter { it.seriesId == base.id }
                .mapNotNull { override ->
                    val start = override.startDateOverride?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
                        ?: runCatching { LocalDate.parse(override.dateIso) }.getOrNull()
                    val end = override.endDateOverride?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
                        ?: start?.plusDays(endDayOffset)
                    if (start != null && end != null) ChronoUnit.DAYS.between(start, end).coerceAtLeast(0L) else null
                }.maxOrNull() ?: 0L
            val lookbackDays = maxOf(endDayOffset, maxOverrideSpan).coerceAtMost(3660L)
            val candidateOccurrences = (0L..lookbackDays).map { day.minusDays(it) }.filter { occurrenceDate ->
                val occurrenceIso = occurrenceDate.toString()
                val ov = state.occurrenceOverrides[occurrenceKey(base.id, occurrenceIso)]
                val effectiveOccurrenceStart = ov?.startDateOverride?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: occurrenceDate
                val effectiveOccurrenceEnd = ov?.endDateOverride?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
                    ?: effectiveOccurrenceStart.plusDays(endDayOffset)
                !day.isBefore(effectiveOccurrenceStart) && !day.isAfter(effectiveOccurrenceEnd) &&
                    isTaskScheduledOn(base, occurrenceIso, state.occurrenceOverrides)
            }

            candidateOccurrences.mapNotNull { occurrenceDate ->
                val occurrenceIso = occurrenceDate.toString()
                val ov = state.occurrenceOverrides[occurrenceKey(base.id, occurrenceIso)]
                val effectiveOccurrenceStart = ov?.startDateOverride?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: occurrenceDate
                val occurrenceEndDate = ov?.endDateOverride?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
                    ?: effectiveOccurrenceStart.plusDays(endDayOffset)
                if (ov?.deleted == true) return@mapNotNull null
                val occursOnHoliday = ov?.occursOnHolidayOverride ?: base.occursOnHoliday
                if (!occursOnHoliday && state.holidays.any { it.dateIso == occurrenceIso }) {
                    return@mapNotNull null
                }
                val effectiveStart = parseTime24(ov?.startOverride ?: base.start) ?: return@mapNotNull null
                val effectiveEnd = parseTime24(ov?.endOverride ?: base.end) ?: return@mapNotNull null
                val isCarryOver = effectiveOccurrenceStart.isBefore(day)
                base.copy(
                    dateIso = dateIso,
                    endDateIso = occurrenceEndDate.toString(),
                    timelineOccurrenceDateIso = occurrenceIso,
                    start = if (isCarryOver) "00:00" else effectiveStart.toString(),
                    end = if (occurrenceEndDate.isAfter(day)) "23:59" else effectiveEnd.toString(),
                    title = ov?.titleOverride ?: base.title,
                    category = ov?.categoryOverride ?: base.category,
                    highPriority = ov?.highPriorityOverride ?: base.highPriority,
                    notes = ov?.notesOverride ?: base.notes,
                    subtasks = ov?.subtasksOverride ?: base.subtasks,
                    completedSubtaskIndexes = ov?.completedSubtaskIndexesOverride ?: base.completedSubtaskIndexes,
                    reminderLabel = ov?.reminderLabelOverride ?: base.reminderLabel,
                    reminderEnabled = ov?.reminderEnabledOverride ?: base.reminderEnabled,
                    occursOnHoliday = ov?.occursOnHolidayOverride ?: base.occursOnHoliday,
                    isDone = ov?.completed ?: base.isDone,
                    completedAtIso = ov?.completedAtIso ?: base.completedAtIso
                )
            }
        }.sortedWith(compareBy<TaskItem> { it.start }.thenBy { it.title })
    }

    fun nextAnnualOccurrence(dateIso: String, referenceDate: LocalDate = LocalDate.now()): LocalDate? {
        val orig = runCatching { LocalDate.parse(dateIso) }.getOrNull() ?: return null
        fun forYear(year: Int): LocalDate {
            val month = orig.monthValue
            val day = if (month == 2 && orig.dayOfMonth == 29 && !java.time.Year.isLeap(year.toLong())) {
                28
            } else {
                orig.dayOfMonth.coerceAtMost(YearMonth.of(year, month).lengthOfMonth())
            }
            return LocalDate.of(year, month, day)
        }
        val candidate = forYear(referenceDate.year)
        return if (candidate.isBefore(referenceDate)) forYear(referenceDate.year + 1) else candidate
    }

    fun downtimeForDate(state: MyDayStoreState, dateIso: String): List<DowntimeItem> {
        return state.downtime
            .filter { it.dateIso == dateIso }
            .sortedWith(compareBy<DowntimeItem> { if (it.fullDay) "00:00" else it.startTime }.thenBy { it.name })
    }

    fun upcomingDowntimePreview(state: MyDayStoreState, dateIso: String): List<DowntimeItem> {
        val exactDay = state.downtime
            .filter { !it.isDone && it.dateIso == dateIso }
            .sortedWith(compareBy<DowntimeItem> { if (it.fullDay) "00:00" else it.startTime }.thenBy { it.name })
        return if (exactDay.isNotEmpty()) {
            exactDay.take(3)
        } else {
            emptyList()
        }
    }

    fun upsertTask(
        state: MyDayStoreState,
        incoming: TaskItem,
        editScope: EditScope = EditScope.THIS_AND_FUTURE
    ): Result<MyDayStoreState> {
        val errors = validateTaskStep1(incoming.title, incoming.dateIso, incoming.start, incoming.end, allowOvernight = true)
        if (errors.titleError != null) return Result.failure(IllegalArgumentException(errors.titleError))
        if (errors.dateError != null) return Result.failure(IllegalArgumentException(errors.dateError))
        if (errors.timeError != null) return Result.failure(IllegalArgumentException(errors.timeError))
        val endDate = incoming.endDateIso.takeIf { it.isNotBlank() }
        if (endDate != null) {
            val start = runCatching { LocalDate.parse(incoming.dateIso) }.getOrNull()
            val end = runCatching { LocalDate.parse(endDate) }.getOrNull()
            if (start == null || end == null || end.isBefore(start)) {
                return Result.failure(IllegalArgumentException("End date must be on or after the start date."))
            }
        }
        val recurrenceErrors = validateTaskStep2(
            state = state,
            taskId = incoming.id,
            recurrenceType = incoming.recurrence.type,
            interval = incoming.recurrence.interval,
            weekdays = incoming.recurrence.weekdays,
            startDateIso = incoming.dateIso,
            endDateIso = incoming.recurrence.endDateIso,
            autoComplete = incoming.autoComplete,
            referencedId = incoming.automationRule?.referencedId.orEmpty()
        )
        val recurrenceError = recurrenceErrors.recurrenceError ?: recurrenceErrors.automationError
        if (recurrenceError != null) return Result.failure(IllegalArgumentException(recurrenceError))

        val now = nowIso()
        val existing = state.tasks.firstOrNull { it.id == incoming.id }

        if (existing != null && existing.recurrence.type != RecurrenceType.NONE && editScope == EditScope.THIS_OCCURRENCE) {
            val key = occurrenceKey(existing.id, incoming.dateIso)
            val previousOverride = state.occurrenceOverrides[key] ?: OccurrenceOverride(existing.id, incoming.dateIso)
            val updatedOv = previousOverride.copy(
                completed = incoming.isDone,
                completedAtIso = if (incoming.isDone) (incoming.completedAtIso ?: now) else null,
                titleOverride = incoming.title.trim(),
                startDateOverride = incoming.dateIso,
                endDateOverride = incoming.endDateIso.ifBlank { incoming.dateIso },
                startOverride = incoming.start,
                endOverride = incoming.end,
                categoryOverride = incoming.category,
                highPriorityOverride = incoming.highPriority,
                notesOverride = incoming.notes,
                subtasksOverride = incoming.subtasks,
                completedSubtaskIndexesOverride = incoming.completedSubtaskIndexes,
                reminderLabelOverride = incoming.reminderLabel,
                reminderEnabledOverride = incoming.reminderEnabled,
                occursOnHolidayOverride = incoming.occursOnHoliday,
                deleted = false
            )
            val nextQueue = state.syncQueue + SyncQueueItem(
                id = newId("sync"),
                entityType = "OCCURRENCE_OVERRIDE",
                entityId = key,
                operation = "UPSERT",
                version = existing.version + 1,
                queuedAtIso = now
            )
            return Result.success(
                state.copy(
                    occurrenceOverrides = state.occurrenceOverrides + (key to updatedOv),
                    syncQueue = nextQueue
                )
            )
        }

        if (existing != null && existing.recurrence.type != RecurrenceType.NONE &&
            editScope == EditScope.THIS_AND_FUTURE
        ) {
            val selectedDate = LocalDate.parse(incoming.dateIso)
            val seriesStart = LocalDate.parse(existing.dateIso)
            if (selectedDate.isAfter(seriesStart)) {
                val newSeriesId = newId("task")
                val previousSeries = existing.copy(
                    recurrence = existing.recurrence.copy(endDateIso = selectedDate.minusDays(1).toString()),
                    updatedAtIso = now,
                    version = existing.version + 1
                )
                val futureOverrides = state.occurrenceOverrides.filterValues { override ->
                    override.seriesId == existing.id &&
                        LocalDate.parse(override.dateIso).isAfter(selectedDate)
                }
                val retainedOverrides = state.occurrenceOverrides.filterKeys { key -> key !in futureOverrides.keys }
                val movedOverrides = futureOverrides.values.associate { override ->
                    val moved = override.copy(seriesId = newSeriesId)
                    occurrenceKey(newSeriesId, moved.dateIso) to moved
                }.toMutableMap()
                if (occurrenceKey(existing.id, incoming.dateIso) !in futureOverrides) {
                    if (incoming.isDone) {
                        movedOverrides[occurrenceKey(newSeriesId, incoming.dateIso)] = OccurrenceOverride(
                            seriesId = newSeriesId,
                            dateIso = incoming.dateIso,
                            completed = true,
                            completedAtIso = incoming.completedAtIso ?: now
                        )
                    }
                }
                val futureSeries = incoming.copy(
                    id = newSeriesId,
                    isDone = false,
                    completedAtIso = null,
                    createdAtIso = now,
                    updatedAtIso = now,
                    version = 1
                )
                val updatedGoals = state.goals.map { goal ->
                    if (existing.id in goal.linkedTaskIds) {
                        goal.copy(
                            linkedTaskIds = goal.linkedTaskIds + newSeriesId,
                            updatedAtIso = now,
                            version = goal.version + 1
                        )
                    } else goal
                }
                val splitState = state.copy(
                    tasks = state.tasks.map { if (it.id == existing.id) previousSeries else it } + futureSeries,
                    occurrenceOverrides = retainedOverrides + movedOverrides,
                    goals = updatedGoals
                )
                return Result.success(
                    evaluateAutomations(
                        splitState,
                        trigger = "TASK_SERIES_SPLIT:${existing.id}:$newSeriesId"
                    )
                )
            }
        }

        val saved = incoming.copy(
            id = existing?.id ?: incoming.id.ifBlank { newId("task") },
            title = incoming.title.trim(),
            // Editing the whole series keeps its original anchor; "this and future"
            // intentionally moves the series anchor to the selected occurrence.
            dateIso = if (existing != null && editScope == EditScope.ENTIRE_SERIES) existing.dateIso else incoming.dateIso,
            endDateIso = if (existing != null && editScope == EditScope.ENTIRE_SERIES) {
                val incomingStart = LocalDate.parse(incoming.dateIso)
                val incomingEnd = incoming.endDateIso.takeIf { it.isNotBlank() }?.let { LocalDate.parse(it) } ?: incomingStart
                LocalDate.parse(existing.dateIso).plusDays(ChronoUnit.DAYS.between(incomingStart, incomingEnd)).toString()
            } else incoming.endDateIso,
            createdAtIso = existing?.createdAtIso ?: now,
            updatedAtIso = now,
            version = (existing?.version ?: 0) + 1
        )
        val nextTasks = if (existing != null) {
            state.tasks.map { if (it.id == saved.id) saved else it }
        } else {
            state.tasks + saved
        }
        val nextQueue = state.syncQueue + SyncQueueItem(
            id = newId("sync"),
            entityType = "TASK",
            entityId = saved.id,
            operation = "UPSERT",
            version = saved.version,
            queuedAtIso = now
        )
        return Result.success(
            evaluateAutomations(
                state.copy(tasks = nextTasks, syncQueue = nextQueue),
                trigger = "TASK_UPSERT:${saved.id}"
            )
        )
    }

    fun toggleTaskOccurrence(
        state: MyDayStoreState,
        taskId: String,
        dateIso: String
    ): MyDayStoreState {
        val task = state.tasks.firstOrNull { it.id == taskId } ?: return state
        val now = nowIso()
        val key = occurrenceKey(taskId, dateIso)

        val updatedState = if (task.recurrence.type == RecurrenceType.NONE && task.dateIso == dateIso) {
            val nextDone = !task.isDone
            val updated = task.copy(
                isDone = nextDone,
                completedAtIso = if (nextDone) now else null,
                updatedAtIso = now,
                version = task.version + 1
            )
            state.copy(tasks = state.tasks.map { if (it.id == taskId) updated else it })
        } else {
            val currentOv = state.occurrenceOverrides[key]
            val nextDone = !(currentOv?.completed ?: task.isDone)
            val nextOv = OccurrenceOverride(
                seriesId = taskId,
                dateIso = dateIso,
                completed = nextDone,
                completedAtIso = if (nextDone) now else null,
                titleOverride = currentOv?.titleOverride,
                startOverride = currentOv?.startOverride,
                endOverride = currentOv?.endOverride,
                categoryOverride = currentOv?.categoryOverride,
                highPriorityOverride = currentOv?.highPriorityOverride,
                notesOverride = currentOv?.notesOverride,
                subtasksOverride = currentOv?.subtasksOverride,
                completedSubtaskIndexesOverride = currentOv?.completedSubtaskIndexesOverride,
                reminderLabelOverride = currentOv?.reminderLabelOverride,
                reminderEnabledOverride = currentOv?.reminderEnabledOverride,
                occursOnHolidayOverride = currentOv?.occursOnHolidayOverride,
                deleted = false
            )
            state.copy(occurrenceOverrides = state.occurrenceOverrides + (key to nextOv))
        }

        val reconciledLogs = updatedState.automationLogs.map { log ->
            if (log.occurrenceKey == key && log.status == "PENDING_APPROVAL") {
                log.copy(status = "REVERTED", decidedAtIso = now)
            } else {
                log
            }
        }
        return evaluateAutomations(
            updatedState.copy(automationLogs = reconciledLogs),
            trigger = "TASK_TOGGLE:$key"
        )
    }

    fun deleteTask(
        state: MyDayStoreState,
        taskId: String,
        dateIso: String,
        scope: EditScope = EditScope.THIS_AND_FUTURE
    ): MyDayStoreState {
        val task = state.tasks.firstOrNull { it.id == taskId } ?: return state
        val now = nowIso()
        if (task.recurrence.type != RecurrenceType.NONE && scope == EditScope.THIS_OCCURRENCE) {
            val key = occurrenceKey(taskId, dateIso)
            val ov = (state.occurrenceOverrides[key] ?: OccurrenceOverride(taskId, dateIso)).copy(deleted = true)
            return state.copy(occurrenceOverrides = state.occurrenceOverrides + (key to ov))
        }
        if (task.recurrence.type != RecurrenceType.NONE && scope == EditScope.THIS_AND_FUTURE) {
            val occurrenceDate = runCatching { LocalDate.parse(dateIso) }.getOrNull() ?: return state
            val seriesStart = runCatching { LocalDate.parse(task.dateIso) }.getOrNull() ?: return state
            if (occurrenceDate.isAfter(seriesStart)) {
                val cutoff = occurrenceDate.minusDays(1).toString()
                val shortened = task.copy(
                    recurrence = task.recurrence.copy(endDateIso = cutoff),
                    updatedAtIso = now,
                    version = task.version + 1
                )
                return state.copy(tasks = state.tasks.map { if (it.id == taskId) shortened else it })
            }
        }
        val remainingTasks = state.tasks.filterNot { it.id == taskId }
        val remainingOverrides = state.occurrenceOverrides.filterValues { it.seriesId != taskId }
        val queue = state.syncQueue + SyncQueueItem(
            id = newId("sync"),
            entityType = "TASK",
            entityId = taskId,
            operation = "DELETE",
            version = task.version + 1,
            queuedAtIso = now
        )
        return state.copy(
            tasks = remainingTasks,
            occurrenceOverrides = remainingOverrides,
            syncQueue = queue
        )
    }

    fun evaluateAutomations(state: MyDayStoreState, trigger: String): MyDayStoreState {
        val now = nowIso()
        val taskById = state.tasks.associateBy { it.id }
        val movieIds = state.movies.map { it.id }.toSet()
        val bookIds = state.books.map { it.id }.toSet()
        val downtimeIds = state.downtime.map { it.id }.toSet()
        val existingKeys = state.automationLogs.map { "${it.ruleId}|${it.occurrenceKey}|${it.trigger}" }.toSet()

        val newLogs = mutableListOf<AutomationLogEntry>()
        val updatedTasks = state.tasks.map { task ->
            val rule = task.automationRule ?: return@map task
            if (!rule.enabled || !task.autoComplete) return@map task

            val refId = rule.referencedId
            val refValid = refId.isBlank() || refId in taskById || refId in movieIds || refId in bookIds || refId in downtimeIds
            val circular = refId == task.id
            if (!refValid || circular) {
                return@map task.copy(
                    automationRule = rule.copy(
                        invalidReferenceWarning = if (circular) "Circular dependency detected." else "Referenced record missing."
                    )
                )
            }

            val refTask = taskById[refId]
            val shouldFire = refTask?.isDone == true && !task.isDone
            if (!shouldFire) return@map task.copy(automationRule = rule.copy(invalidReferenceWarning = null))

            val occKey = occurrenceKey(task.id, task.dateIso)
            val idempotencyKey = "${rule.id}|$occKey|$trigger"
            if (idempotencyKey in existingKeys) return@map task

            if (rule.requiresApproval) {
                newLogs += AutomationLogEntry(
                    id = newId("alog"),
                    ruleId = rule.id,
                    occurrenceKey = occKey,
                    trigger = trigger,
                    status = "PENDING_APPROVAL",
                    createdAtIso = now
                )
                task.copy(automationRule = rule.copy(invalidReferenceWarning = null))
            } else {
                newLogs += AutomationLogEntry(
                    id = newId("alog"),
                    ruleId = rule.id,
                    occurrenceKey = occKey,
                    trigger = trigger,
                    status = "EXECUTED",
                    createdAtIso = now,
                    decidedAtIso = now
                )
                task.copy(
                    isDone = true,
                    completedAtIso = now,
                    automationRule = rule.copy(invalidReferenceWarning = null)
                )
            }
        }

        return state.copy(
            tasks = updatedTasks,
            automationLogs = state.automationLogs + newLogs
        )
    }

    fun setAutomationRuleEnabled(state: MyDayStoreState, taskId: String, enabled: Boolean): MyDayStoreState {
        val now = nowIso()
        val nextTasks = state.tasks.map { t ->
            if (t.id == taskId && t.automationRule != null) {
                t.copy(
                    automationRule = t.automationRule.copy(enabled = enabled),
                    updatedAtIso = now,
                    version = t.version + 1
                )
            } else {
                t
            }
        }
        val nextState = state.copy(tasks = nextTasks)
        return if (enabled) evaluateAutomations(nextState, trigger = "RULE_ENABLED:$taskId") else nextState
    }

    fun decideAutomationLog(state: MyDayStoreState, logId: String, approve: Boolean): MyDayStoreState {
        val log = state.automationLogs.firstOrNull { it.id == logId } ?: return state
        val now = nowIso()
        val nextStatus = if (approve) "APPROVED" else "REJECTED"
        val nextLogs = state.automationLogs.map {
            if (it.id == logId) it.copy(status = nextStatus, decidedAtIso = now) else it
        }
        val nextTasks = if (!approve) {
            state.tasks
        } else {
            val taskId = log.occurrenceKey.split("__").firstOrNull()
            state.tasks.map { t ->
                if (t.id == taskId && !t.isDone) t.copy(isDone = true, completedAtIso = now) else t
            }
        }
        return state.copy(tasks = nextTasks, automationLogs = nextLogs)
    }

    fun upsertMovie(state: MyDayStoreState, item: WatchlistItem): Result<MyDayStoreState> {
        if (item.title.trim().isEmpty()) {
            return Result.failure(IllegalArgumentException("Movie or show title is required."))
        }
        val now = nowIso()
        val existing = state.movies.firstOrNull { it.id == item.id }
        val finishedAt = if (item.status == "Watched") {
            existing?.finishedAtIso ?: item.finishedAtIso ?: now
        } else {
            null
        }
        val saved = item.copy(
            title = item.title.trim(),
            finishedAtIso = finishedAt,
            createdAtIso = existing?.createdAtIso ?: now,
            updatedAtIso = now,
            version = (existing?.version ?: 0) + 1
        )
        val nextMovies = if (existing != null) state.movies.map { if (it.id == saved.id) saved else it } else state.movies + saved
        return Result.success(state.copy(movies = nextMovies))
    }

    fun deleteMoviePreserveSnapshots(state: MyDayStoreState, movieId: String): MyDayStoreState {
        val target = state.movies.firstOrNull { it.id == movieId }
        val nextDowntime = state.downtime.map { plan ->
            if (plan.linkedItemId == movieId) {
                plan.copy(
                    linkedItemId = null,
                    linkedItemSnapshotTitle = plan.linkedItemSnapshotTitle ?: target?.title,
                    updatedAtIso = nowIso(),
                    version = plan.version + 1
                )
            } else {
                plan
            }
        }
        return state.copy(
            movies = state.movies.filterNot { it.id == movieId },
            downtime = nextDowntime
        )
    }

    fun upsertBook(state: MyDayStoreState, item: BookItem): Result<MyDayStoreState> {
        if (item.title.trim().isEmpty()) {
            return Result.failure(IllegalArgumentException("Book title is required."))
        }
        val now = nowIso()
        val existing = state.books.firstOrNull { it.id == item.id }
        val finishedAt = if (item.status == "Completed") {
            existing?.finishedAtIso ?: item.finishedAtIso ?: now
        } else {
            null
        }
        val saved = item.copy(
            title = item.title.trim(),
            finishedAtIso = finishedAt,
            createdAtIso = existing?.createdAtIso ?: now,
            updatedAtIso = now,
            version = (existing?.version ?: 0) + 1
        )
        val nextBooks = if (existing != null) state.books.map { if (it.id == saved.id) saved else it } else state.books + saved
        return Result.success(state.copy(books = nextBooks))
    }

    fun deleteBookPreserveSnapshots(state: MyDayStoreState, bookId: String): MyDayStoreState {
        val target = state.books.firstOrNull { it.id == bookId }
        val nextDowntime = state.downtime.map { plan ->
            if (plan.linkedItemId == bookId) {
                plan.copy(
                    linkedItemId = null,
                    linkedItemSnapshotTitle = plan.linkedItemSnapshotTitle ?: target?.title,
                    updatedAtIso = nowIso(),
                    version = plan.version + 1
                )
            } else {
                plan
            }
        }
        return state.copy(
            books = state.books.filterNot { it.id == bookId },
            downtime = nextDowntime
        )
    }

    fun validateDowntimeDateTime(dateIso: String, fullDay: Boolean, startTime: String, duration: String): String? {
        if (runCatching { LocalDate.parse(dateIso.trim()) }.isFailure) return "Enter a valid downtime date."
        if (fullDay) return null
        if (parseTime24(startTime) == null) return "Enter a valid downtime start time."
        val match = Regex("""(?i)^\s*(?:(\d+)\s*h(?:ours?)?)?\s*(?:(\d+)\s*m(?:in(?:utes?)?)?)?\s*$""").matchEntire(duration)
            ?: return "Enter a valid duration, e.g. 1 h or 30 min."
        val hours = match.groupValues[1].ifEmpty { "0" }.toIntOrNull() ?: return "Invalid duration."
        val minutes = match.groupValues[2].ifEmpty { "0" }.toIntOrNull() ?: return "Invalid duration."
        if (hours > 24 || minutes > 1440 || hours * 60 + minutes !in 1..1440) return "Duration must be between 1 minute and 24 hours."
        return null
    }

    fun upsertDowntime(originalState: MyDayStoreState, item: DowntimeItem): Result<MyDayStoreState> {
        validateDowntimeDateTime(item.dateIso, item.fullDay, item.startTime, item.durationLabel)?.let {
            return Result.failure(IllegalArgumentException(it))
        }
        val isLinkedCategory = item.kind == "Movie or show" || item.kind == "Reading"
        val effectiveTitle = item.name.trim().ifBlank { item.linkedItemSnapshotTitle.orEmpty() }
        if (effectiveTitle.isBlank()) return Result.failure(IllegalArgumentException("Downtime title or linked item is required."))

        val startDate = runCatching { LocalDate.parse(item.dateIso) }.getOrNull()
            ?: return Result.failure(IllegalArgumentException("Enter a valid date."))
        val recurrence = item.recurrence
        val endDate = if (recurrence.type == RecurrenceType.NONE) startDate else
            runCatching { LocalDate.parse(recurrence.endDateIso) }.getOrNull()
                ?: return Result.failure(IllegalArgumentException("Choose an end date for the repeating plan."))
        if (endDate.isBefore(startDate)) return Result.failure(IllegalArgumentException("Repeat end date must be on or after the start date."))
        if (java.time.temporal.ChronoUnit.DAYS.between(startDate, endDate) > 730L) {
            return Result.failure(IllegalArgumentException("A repeating downtime plan can span up to 2 years."))
        }

        val now = nowIso()
        // A typed media title is also added to its library, unless it already exists.
        val movie = if (item.kind == "Movie or show") {
            originalState.movies.firstOrNull { it.id == item.linkedItemId }
                ?: originalState.movies.firstOrNull { it.title.trim().equals(effectiveTitle, ignoreCase = true) }
                ?: WatchlistItem(
                    id = newId("movie"), title = effectiveTitle, mediaType = "Movie",
                    genre = "", year = "", notes = "", status = "To Watch"
                )
        } else null
        val book = if (item.kind == "Reading") {
            originalState.books.firstOrNull { it.id == item.linkedItemId }
                ?: originalState.books.firstOrNull { it.title.trim().equals(effectiveTitle, ignoreCase = true) }
                ?: BookItem(id = newId("book"), title = effectiveTitle, author = "", genre = "", status = "To Read")
        } else null
        val state = originalState.copy(
            movies = if (movie != null && originalState.movies.none { it.id == movie.id }) originalState.movies + movie else originalState.movies,
            books = if (book != null && originalState.books.none { it.id == book.id }) originalState.books + book else originalState.books
        )
        val existing = state.downtime.firstOrNull { it.id == item.id }
        val movedToFuture = existing != null && existing.dateIso < item.dateIso
        val saved = item.copy(
            name = effectiveTitle,
            linkedItemId = movie?.id ?: book?.id,
            linkedItemSnapshotTitle = if (isLinkedCategory) effectiveTitle else null,
            isDone = if (movedToFuture) false else item.isDone,
            doneAtIso = if (movedToFuture) null else if (item.isDone) (existing?.doneAtIso ?: now) else null,
            createdAtIso = existing?.createdAtIso ?: now,
            updatedAtIso = now,
            version = (existing?.version ?: 0) + 1
        )
        if (existing != null && existing.recurrenceSeriesId == null &&
            (existing.recurrence.type != RecurrenceType.NONE || saved.recurrence.type != RecurrenceType.NONE) &&
            (existing.dateIso != saved.dateIso || existing.recurrence != saved.recurrence)
        ) {
            // Rebuild the schedule when the series dates or recurrence change.
            // Retain occurrence identities and completion state on matching dates.
            val children = state.downtime.filter { it.recurrenceSeriesId == existing.id }
            val remaining = state.downtime.filterNot { it.id == existing.id || it.recurrenceSeriesId == existing.id }
            val rebuilt = upsertDowntime(state.copy(downtime = remaining), saved).getOrElse {
                return Result.failure(it)
            }
            val generated = rebuilt.downtime.filter { it.id == saved.id || it.recurrenceSeriesId == saved.id }
            val previousByDate = children.associateBy { it.dateIso }
            val restored = generated.map { occurrence ->
                if (occurrence.id == saved.id) saved else {
                    val previous = previousByDate[occurrence.dateIso]
                    if (previous == null) occurrence else occurrence.copy(
                        id = previous.id,
                        isDone = previous.isDone,
                        doneAtIso = previous.doneAtIso,
                        createdAtIso = previous.createdAtIso,
                        updatedAtIso = now,
                        version = previous.version + 1
                    )
                }
            }
            return Result.success(state.copy(downtime = remaining + restored))
        }
        if (existing != null) {
            val updated = state.downtime.map { current ->
                when {
                    current.id == saved.id -> saved
                    current.recurrenceSeriesId == saved.id -> current.copy(
                        kind = saved.kind,
                        name = saved.name,
                        fullDay = saved.fullDay,
                        startTime = saved.startTime,
                        durationLabel = saved.durationLabel,
                        notes = saved.notes,
                        linkedItemId = saved.linkedItemId,
                        linkedItemSnapshotTitle = saved.linkedItemSnapshotTitle,
                        updatedAtIso = now,
                        version = current.version + 1
                    )
                    else -> current
                }
            }
            return Result.success(state.copy(downtime = updated))
        }

        val occurrences = mutableListOf(saved)
        if (recurrence.type != RecurrenceType.NONE) {
            var date = startDate.plusDays(1)
            while (!date.isAfter(endDate)) {
                val days = java.time.temporal.ChronoUnit.DAYS.between(startDate, date)
                val months = java.time.temporal.ChronoUnit.MONTHS.between(java.time.YearMonth.from(startDate), java.time.YearMonth.from(date))
                val occurs = when (recurrence.type) {
                    RecurrenceType.NONE -> false
                    RecurrenceType.DAILY -> days % recurrence.interval.coerceAtLeast(1) == 0L
                    RecurrenceType.WEEKLY -> {
                        val weeks = java.time.temporal.ChronoUnit.WEEKS.between(startDate.with(java.time.DayOfWeek.MONDAY), date.with(java.time.DayOfWeek.MONDAY))
                        val dayLabel = date.dayOfWeek.getDisplayName(java.time.format.TextStyle.SHORT, java.util.Locale.ENGLISH)
                        val selectedDays = recurrence.weekdays.ifEmpty {
                            setOf(startDate.dayOfWeek.getDisplayName(java.time.format.TextStyle.SHORT, java.util.Locale.ENGLISH))
                        }
                        weeks >= 0 && weeks % recurrence.interval.coerceAtLeast(1) == 0L && dayLabel in selectedDays
                    }
                    RecurrenceType.MONTHLY -> months >= 0 && months % recurrence.interval.coerceAtLeast(1) == 0L &&
                        date.dayOfMonth == startDate.dayOfMonth.coerceAtMost(java.time.YearMonth.from(date).lengthOfMonth())
                }
                if (occurs) occurrences += saved.copy(
                    id = newId("dt"),
                    dateIso = date.toString(),
                    recurrence = RecurrenceRule(),
                    recurrenceSeriesId = saved.id,
                    isDone = false,
                    doneAtIso = null,
                    createdAtIso = now,
                    updatedAtIso = now,
                    version = 1
                )
                date = date.plusDays(1)
            }
        }
        return Result.success(state.copy(downtime = state.downtime + occurrences))
    }

    fun toggleDowntimeDone(state: MyDayStoreState, downtimeId: String): MyDayStoreState {
        val now = nowIso()
        return state.copy(
            downtime = state.downtime.map { d ->
                if (d.id == downtimeId) {
                    val nextDone = !d.isDone
                    d.copy(isDone = nextDone, doneAtIso = if (nextDone) now else null, updatedAtIso = now, version = d.version + 1)
                } else {
                    d
                }
            }
        )
    }

    fun deleteDowntime(state: MyDayStoreState, downtimeId: String): MyDayStoreState {
        val selected = state.downtime.firstOrNull { it.id == downtimeId }
            ?: return state
        val isSeriesRoot = selected.recurrence.type != RecurrenceType.NONE
        return state.copy(
            downtime = state.downtime.filterNot { item ->
                item.id == downtimeId || (isSeriesRoot && item.recurrenceSeriesId == downtimeId)
            }
        )
    }

    fun deleteDowntimeGroup(state: MyDayStoreState, kind: String, name: String): MyDayStoreState {
        val groupKey = name.trim().lowercase()
        if (groupKey.isBlank()) return state
        val ids = state.downtime.filter {
            it.kind.equals(kind, ignoreCase = true) &&
                (it.name.ifBlank { it.linkedItemSnapshotTitle ?: it.kind }).trim().lowercase() == groupKey
        }.map { it.id }.toSet()
        if (ids.isEmpty()) return state
        return state.copy(downtime = state.downtime.filterNot { it.id in ids })
    }

    fun mergeWorkbookSnapshot(
        state: MyDayStoreState,
        importedTasks: List<TaskItem>,
        importedHolidays: List<HolidayItem>,
        importedEvents: List<EventItem>
    ): Result<MyDayStoreState> {
        if (importedTasks.any { it.title.isBlank() || runCatching { LocalDate.parse(it.dateIso) }.isFailure }) {
            return Result.failure(IllegalArgumentException("Invalid workbook snapshot: missing task title or date."))
        }
        val taskMap = state.tasks.associateBy { it.id }.toMutableMap()
        importedTasks.forEach { wbTask ->
            val current = taskMap[wbTask.id]
            taskMap[wbTask.id] = wbTask.copy(
                createdAtIso = current?.createdAtIso ?: wbTask.createdAtIso,
                updatedAtIso = nowIso(),
                version = (current?.version ?: 0) + 1
            )
        }
        val mergedHolidays = (state.holidays + importedHolidays).distinctBy { "${it.dateIso}|${it.name.lowercase()}" }
        val mergedEvents = (state.events + importedEvents).distinctBy { it.id }
        return Result.success(
            state.copy(
                tasks = taskMap.values.toList(),
                holidays = mergedHolidays,
                events = mergedEvents,
                lastWorkbookSyncIso = nowIso()
            )
        )
    }

    fun buildReminderSchedules(state: MyDayStoreState, zoneId: String): List<ReminderScheduleEntry> {
        val today = LocalDate.now()
        val horizon = today.plusDays(30)
        val taskReminders = state.tasks
            .flatMap { task ->
                val taskStart = runCatching { LocalDate.parse(task.dateIso) }.getOrNull()
                    ?: return@flatMap emptyList()
                val from = if (taskStart.isAfter(today)) taskStart else today
                val recurrenceEnd = task.recurrence.endDateIso.takeIf { it.isNotBlank() }
                    ?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
                val until = recurrenceEnd?.let { minOf(it, horizon) } ?: horizon
                if (from.isAfter(until)) return@flatMap emptyList()
                generateSequence(from) { date -> if (date.isBefore(until)) date.plusDays(1) else null }
                    .filter { date -> isTaskScheduledOn(task, date.toString(), state.occurrenceOverrides) }
                    .mapNotNull { date ->
                        val key = occurrenceKey(task.id, date.toString())
                        val override = state.occurrenceOverrides[key]
                        if (override?.deleted == true || override?.completed == true || (override == null && task.isDone)) return@mapNotNull null
                        val enabled = override?.reminderEnabledOverride ?: task.reminderEnabled
                        val label = override?.reminderLabelOverride ?: task.reminderLabel
                        if (!enabled || label == "Off") return@mapNotNull null
                        val leadMinutes = Regex("""(\d+)\s*min""").find(label)
                            ?.groupValues?.getOrNull(1)?.toLongOrNull() ?: 0L
                        val start = override?.startOverride ?: task.start
                        val trigger = runCatching {
                            LocalDateTime.of(date, java.time.LocalTime.parse(start)).minusMinutes(leadMinutes)
                        }.getOrNull() ?: return@mapNotNull null
                        ReminderScheduleEntry(
                            id = "rem_task_" + task.id + "_" + date,
                            ownerType = "TASK",
                            ownerId = task.id,
                            triggerIso = trigger.toString(),
                            zoneId = zoneId
                        )
                    }.toList()
            }
        val eventReminders = state.events
            .filter { it.reminderEnabled }
            .mapNotNull { event ->
                val next = if (event.annual) {
                    nextAnnualOccurrence(event.dateIso)
                } else {
                    runCatching { LocalDate.parse(event.dateIso) }.getOrNull()
                        ?.takeIf { !it.isBefore(today) }
                } ?: return@mapNotNull null
                ReminderScheduleEntry(
                    id = "rem_ev_" + event.id,
                    ownerType = "EVENT",
                    ownerId = event.id,
                    triggerIso = next.toString() + "T" + event.reminderTime24 + ":00",
                    zoneId = zoneId
                )
            }
        return (taskReminders + eventReminders).distinctBy { it.id }
    }

    private fun isDowntimeOccurrenceOn(candidate: DowntimeItem, dateIso: String): Boolean {
        val target = runCatching { LocalDate.parse(dateIso) }.getOrNull() ?: return false
        val start = runCatching { LocalDate.parse(candidate.dateIso) }.getOrNull() ?: return false
        if (target.isBefore(start)) return false
        val rule = candidate.recurrence
        if (rule.type == RecurrenceType.NONE) return target == start
        val end = runCatching { LocalDate.parse(rule.endDateIso) }.getOrNull() ?: return false
        if (target.isAfter(end)) return false
        return when (rule.type) {
            RecurrenceType.NONE -> target == start
            RecurrenceType.DAILY -> java.time.temporal.ChronoUnit.DAYS.between(start, target) % rule.interval.coerceAtLeast(1) == 0L
            RecurrenceType.WEEKLY -> {
                val weeks = java.time.temporal.ChronoUnit.WEEKS.between(start.with(java.time.DayOfWeek.MONDAY), target.with(java.time.DayOfWeek.MONDAY))
                weeks % rule.interval.coerceAtLeast(1) == 0L && target.dayOfWeek == start.dayOfWeek
            }
            RecurrenceType.MONTHLY -> {
                val months = java.time.temporal.ChronoUnit.MONTHS.between(java.time.YearMonth.from(start), java.time.YearMonth.from(target))
                months % rule.interval.coerceAtLeast(1) == 0L &&
                    target.dayOfMonth == start.dayOfMonth.coerceAtMost(java.time.YearMonth.from(target).lengthOfMonth())
            }
        }
    }

    fun detectDowntimeOverlaps(state: MyDayStoreState, candidate: DowntimeItem): List<DowntimeItem> {
        if (candidate.fullDay) {
            return state.downtime.filter { it.id != candidate.id && isDowntimeOccurrenceOn(candidate, it.dateIso) }
        }
        val cStart = parseTime24(candidate.startTime) ?: return emptyList()
        val cDur = parseDurationMinutes(candidate.durationLabel).coerceAtLeast(30)
        val cEnd = cStart.plusMinutes(cDur.toLong())
        return state.downtime.filter { existing ->
            if (existing.id == candidate.id || !isDowntimeOccurrenceOn(candidate, existing.dateIso)) return@filter false
            if (existing.fullDay) return@filter true
            val eStart = parseTime24(existing.startTime) ?: return@filter false
            val eDur = parseDurationMinutes(existing.durationLabel).coerceAtLeast(30)
            val eEnd = eStart.plusMinutes(eDur.toLong())
            cStart.isBefore(eEnd) && eStart.isBefore(cEnd)
        }
    }

    fun parseDurationMinutes(label: String): Int {
        val lower = label.lowercase()
        val hours = Regex("""(\d+)\s*h""").find(lower)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
        val mins = Regex("""(\d+)\s*m""").find(lower)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
        return hours * 60 + mins
    }

    private fun parseDelimitedRows(input: String): List<List<String>> {
        val firstLine = input.lineSequence().firstOrNull().orEmpty()
        val delimiter = if (firstLine.count { it == '\t' } > firstLine.count { it == ',' }) '\t' else ','
        val rows = mutableListOf<List<String>>()
        var row = mutableListOf<String>()
        val field = StringBuilder()
        var quoted = false
        var i = 0
        while (i < input.length) {
            val ch = input[i]
            when {
                ch == '"' && quoted && i + 1 < input.length && input[i + 1] == '"' -> {
                    field.append('"')
                    i++
                }
                ch == '"' -> quoted = !quoted
                ch == delimiter && !quoted -> {
                    row.add(field.toString())
                    field.setLength(0)
                }
                (ch == '\n' || ch == '\r') && !quoted -> {
                    if (ch == '\r' && i + 1 < input.length && input[i + 1] == '\n') i++
                    row.add(field.toString())
                    field.setLength(0)
                    if (row.any { it.isNotBlank() }) rows.add(row)
                    row = mutableListOf()
                }
                else -> field.append(ch)
            }
            i++
        }
        row.add(field.toString())
        if (row.any { it.isNotBlank() }) rows.add(row)
        require(!quoted) { "CSV contains an unterminated quoted field." }
        return rows
    }

    fun parseWorkbookRows(csvOrTsv: String): Result<List<TaskItem>> = runCatching {
        val rows = parseDelimitedRows(csvOrTsv)
        require(rows.isNotEmpty()) { "Workbook is empty." }
        val hasHeader = rows.first().firstOrNull()?.trim()?.equals("ID", ignoreCase = true) == true
        val dataRows = if (hasHeader) rows.drop(1) else rows
        dataRows.mapIndexed { index, cols ->
            val rowNumber = index + if (hasHeader) 2 else 1
            require(cols.size >= 3) { "Row $rowNumber is missing required columns." }
            val id = cols[0].trim()
            require(id.isNotBlank()) { "Row $rowNumber is missing ID." }
            val dateIso = cols[1].trim()
            require(runCatching { LocalDate.parse(dateIso) }.isSuccess) { "Row $rowNumber has invalid date '$dateIso'." }
            val title = cols[2].trim()
            require(title.isNotBlank()) { "Row $rowNumber is missing task title." }
            val start = cols.getOrNull(3)?.trim().orEmpty().ifBlank { "09:00" }
            val end = cols.getOrNull(4)?.trim().orEmpty().ifBlank { "09:30" }
            val category = cols.getOrNull(5)?.trim().orEmpty().ifBlank { "Work" }
            val priority = cols.getOrNull(6)?.trim().orEmpty()
            val notes = cols.getOrNull(7).orEmpty()
            val completed = cols.getOrNull(8)?.trim().orEmpty()
            TaskItem(
                id = id,
                title = title,
                dateIso = dateIso,
                start = start,
                end = end,
                durationLabel = "30 min",
                category = category,
                highPriority = priority.equals("high", ignoreCase = true),
                isDone = completed.equals("true", ignoreCase = true) || completed == "1",
                notes = notes
            )
        }
    }

    fun exportWorkbookCsv(state: MyDayStoreState): String {
        fun quote(value: String): String = "\"" + value.replace("\"", "\"\"") + "\""
        val header = listOf("ID", "Date", "Task", "Start", "End", "Category", "Priority", "Notes", "Completed")
        val rows = state.tasks.map { task ->
            listOf(
                task.id, task.dateIso, task.title, task.start, task.end, task.category,
                if (task.highPriority) "High" else "Normal", task.notes, task.isDone.toString()
            )
        }
        return (listOf(header) + rows).joinToString("\n") { row -> row.joinToString(",") { quote(it) } }
    }
}
