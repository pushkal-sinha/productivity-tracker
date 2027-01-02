package com.pushkal.productivity.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.TrackChanges
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.pushkal.productivity.ui.model.AppRoute
import com.pushkal.productivity.ui.model.DowntimeItem
import com.pushkal.productivity.ui.model.TaskItem
import com.pushkal.productivity.ui.model.RecurrenceRule
import com.pushkal.productivity.ui.model.RecurrenceType
import com.pushkal.productivity.ui.model.WatchlistItem
import com.pushkal.productivity.ui.theme.LocalMyDayColors

/**
 * Floating Quick-Add popover anchored directly above the center '+' button
 * Matches shared screenshot: New task / Task with reminder / Plan downtime / Start a focus session
 */
@Composable
fun FloatingAddPopover(
    onDismiss: () -> Unit,
    onNewTask: () -> Unit,
    onTaskWithReminder: () -> Unit,
    onPlanDowntime: () -> Unit,
    onStartFocus: () -> Unit
) {
    val c = LocalMyDayColors.current
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.28f))
            .clickable(onClick = onDismiss)
    ) {
        Surface(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 104.dp, start = 48.dp, end = 48.dp)
                .fillMaxWidth()
                .shadow(16.dp, RoundedCornerShape(24.dp))
                .clickable(enabled = false) {},
            shape = RoundedCornerShape(24.dp),
            color = c.paper
        ) {
            Column(modifier = Modifier.padding(vertical = 8.dp)) {
                PopoverTextRow("New task") { onDismiss(); onNewTask() }
                HorizontalDivider(color = c.card, thickness = 0.8.dp)
                PopoverTextRow("Task with reminder") { onDismiss(); onTaskWithReminder() }
                HorizontalDivider(color = c.card, thickness = 0.8.dp)
                PopoverTextRow("Plan downtime") { onDismiss(); onPlanDowntime() }
                HorizontalDivider(color = c.card, thickness = 0.8.dp)
                PopoverTextRow("Start a focus session") { onDismiss(); onStartFocus() }
            }
        }
    }
}

@Composable
private fun PopoverTextRow(label: String, onClick: () -> Unit) {
    val c = LocalMyDayColors.current
    Text(
        text = label,
        color = c.ink,
        fontSize = 15.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 14.dp)
    )
}

/**
 * Floating More popover anchored above the bottom-right 'More' dock button
 * Matches shared screenshot: Settings / Timer / Plan overview / Leisure / Events with leading icons
 */
@Composable
fun FloatingMorePopover(
    onDismiss: () -> Unit,
    onSelectRoute: (AppRoute) -> Unit
) {
    val c = LocalMyDayColors.current
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.28f))
            .clickable(onClick = onDismiss)
    ) {
        Surface(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(bottom = 104.dp, end = 16.dp)
                .width(210.dp)
                .shadow(16.dp, RoundedCornerShape(24.dp))
                .then(
                    if (c.isDark) Modifier.border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(24.dp))
                    else Modifier
                )
                .clickable(enabled = false) {},
            shape = RoundedCornerShape(24.dp),
            color = if (c.isDark) c.paper else c.forest,
            contentColor = if (c.isDark) Color.White else c.onAccent
        ) {
            Column(modifier = Modifier.padding(vertical = 8.dp)) {
                MorePopoverRow(Icons.Rounded.Settings, "Settings", if (c.isDark) Color.White else c.onAccent) { onDismiss(); onSelectRoute(AppRoute.SETTINGS) }
                MorePopoverRow(Icons.Rounded.Timer, "Timer", if (c.isDark) Color.White else c.onAccent) { onDismiss(); onSelectRoute(AppRoute.POMODORO) }
                MorePopoverRow(Icons.Rounded.TrackChanges, "Plan overview", if (c.isDark) Color.White else c.onAccent) { onDismiss(); onSelectRoute(AppRoute.PLAN) }
                MorePopoverRow(Icons.Rounded.MenuBook, "Leisure", if (c.isDark) Color.White else c.onAccent) { onDismiss(); onSelectRoute(AppRoute.DOWNTIME) }
                MorePopoverRow(Icons.Rounded.CalendarMonth, "Events", if (c.isDark) Color.White else c.onAccent) { onDismiss(); onSelectRoute(AppRoute.EVENTS) }
            }
        }
    }
}

@Composable
private fun MorePopoverRow(icon: ImageVector, label: String, menuContent: Color, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = menuContent, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(14.dp))
        Text(label, color = menuContent, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TaskEditorDialog(
    initialDateIso: String,
    initialStartTime: String = "09:00",
    editingTask: TaskItem? = null,
    allCategories: List<String>,
    onAddCategory: (String) -> Unit,
    onDismiss: () -> Unit,
    onDelete: (TaskItem) -> Unit = {},
    onSave: (TaskItem) -> Unit
) {
    val c = LocalMyDayColors.current
    var step by remember { mutableIntStateOf(1) }
    var title by remember(editingTask) { mutableStateOf(editingTask?.title ?: "") }
    var startDate by remember(editingTask, initialDateIso) { mutableStateOf(editingTask?.dateIso ?: initialDateIso) }
    var endDate by remember(editingTask) { mutableStateOf(editingTask?.endDateIso ?: "") }
    var startTime by remember(editingTask, initialStartTime) { mutableStateOf(editingTask?.start ?: initialStartTime) }
    var endTime by remember(editingTask) { mutableStateOf(editingTask?.end ?: "09:30") }
    var scheduleError by remember { mutableStateOf<String?>(null) }
    var category by remember(editingTask) { mutableStateOf(editingTask?.category ?: "Work") }
    var highPriority by remember(editingTask) { mutableStateOf(editingTask?.highPriority ?: false) }
    var occursOnHoliday by remember(editingTask) { mutableStateOf(editingTask?.occursOnHoliday ?: false) }
    var newCategory by remember { mutableStateOf("") }
    var notes by remember(editingTask) { mutableStateOf(editingTask?.notes ?: "") }
    var subtasksText by remember(editingTask) { mutableStateOf(editingTask?.subtasks?.joinToString("\n") ?: "") }
    var completedSubtaskIndexes by remember(editingTask) { mutableStateOf(editingTask?.completedSubtaskIndexes ?: emptySet()) }
    var repeatRule by remember(editingTask) {
        mutableStateOf(editingTask?.let { task ->
            val rule = task.recurrence
            when (rule.type) {
                RecurrenceType.NONE -> "Never"
                RecurrenceType.DAILY -> "Every day"
                RecurrenceType.WEEKLY -> when {
                    rule.interval == 2 -> "Every 2 weeks"
                    rule.interval == 3 -> "Every 3 weeks"
                    rule.weekdays == setOf("Mon", "Tue", "Wed", "Thu", "Fri") -> "Weekdays"
                    rule.weekdays == setOf("Sat", "Sun") -> "Weekends"
                    else -> "Every week"
                }
                RecurrenceType.MONTHLY -> when (rule.interval) {
                    2 -> "Every 2 months"
                    3 -> "Every 3 months"
                    else -> "Every month"
                }
            }
        } ?: "Never")
    }
    var repeatDays by remember(editingTask) {
        mutableStateOf(editingTask?.recurrence?.weekdays?.takeIf { it.isNotEmpty() }
            ?: editingTask?.repeatDays ?: emptySet())
    }
    var reminder by remember(editingTask) { mutableStateOf(editingTask?.reminderLabel ?: "Off") }
    var customReminderMin by remember { mutableStateOf("") }
    var autoComplete by remember(editingTask) { mutableStateOf(editingTask?.autoComplete ?: false) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = RoundedCornerShape(24.dp), color = c.paper) {
            Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column {
                        Text(if (editingTask == null) "New task" else "Edit task", color = c.ink, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
                        Text("Step $step of 3 · " + when (step) { 1 -> "Task details"; 2 -> "Schedule"; else -> "Repetition & notifications" }, color = c.mute, fontSize = 12.sp)
                    }
                    Icon(Icons.Rounded.Close, null, tint = c.ink, modifier = Modifier.clickable(onClick = onDismiss))
                }

                if (editingTask != null) {
                    Text("Delete task", color = Color(0xFFE05252), fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clickable { onDelete(editingTask) }.padding(vertical = 8.dp))
                }

                AnimatedContent(
                    targetState = step,
                    transitionSpec = {
                        (slideInHorizontally { if (targetState > initialState) it / 2 else -it / 2 } + fadeIn())
                            .togetherWith(slideOutHorizontally { if (targetState > initialState) -it / 2 else it / 2 } + fadeOut())
                    },
                    label = "taskStep"
                ) { currentStep ->
                    Column(
                        modifier = Modifier.verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (currentStep == 1) {
                            OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Task title") }, placeholder = { Text("What needs doing?") }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp))
                            var pickingStartDate by remember { mutableStateOf(false) }
                            var pickingEndDate by remember { mutableStateOf(false) }
                            Box(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(c.card).clickable { pickingStartDate = true }.padding(14.dp)) {
                                Text("Start date: $startDate", color = c.ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            }
                            Box(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(c.card).clickable { pickingEndDate = true }.padding(14.dp)) {
                                Text(if (endDate.isBlank()) "End date (optional)" else "End date: $endDate", color = if (endDate.isBlank()) c.mute else c.ink, fontSize = 14.sp)
                            }
                            if (pickingStartDate) {
                                StartDatePickerDialog(initialDateIso = startDate, onDismiss = { pickingStartDate = false }, onSelectDate = { startDate = it; pickingStartDate = false })
                            }
                            if (pickingEndDate) {
                                StartDatePickerDialog(initialDateIso = endDate.ifBlank { startDate }, onDismiss = { pickingEndDate = false }, onSelectDate = { endDate = it; pickingEndDate = false })
                            }
                            if (scheduleError != null) Text(scheduleError!!, color = Color(0xFFD9480F), fontSize = 12.sp)
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(if (title.isNotBlank()) c.forest else c.forest.copy(alpha = 0.45f))
                                    .clickable(enabled = title.isNotBlank()) {
                                        val start = runCatching { java.time.LocalDate.parse(startDate) }.getOrNull()
                                        val end = runCatching { java.time.LocalDate.parse(endDate) }.getOrNull()
                                        scheduleError = when {
                                            start == null -> "Enter a valid start date."
                                            endDate.isNotBlank() && end == null -> "Enter a valid end date."
                                            end != null && end.isBefore(start) -> "End date cannot be before start date."
                                            else -> null
                                        }
                                        if (scheduleError == null) step = 2
                                    }
                                    .padding(vertical = 14.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("Continue", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                            }
                        } else if (currentStep == 2) {
                            var pickingStartTime by remember { mutableStateOf(false) }
                            var pickingEndTime by remember { mutableStateOf(false) }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Box(modifier = Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(c.card).clickable { pickingStartTime = true }.padding(14.dp)) {
                                    Text("Start: $startTime", color = c.ink, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                }
                                Box(modifier = Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(c.card).clickable { pickingEndTime = true }.padding(14.dp)) {
                                    Text("End: $endTime", color = c.ink, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                            if (pickingStartTime) {
                                StartTimePickerDialog(title = "Start time", initialTime24 = startTime, onDismiss = { pickingStartTime = false }, onSelectTime24 = { startTime = it; pickingStartTime = false })
                            }
                            if (pickingEndTime) {
                                StartTimePickerDialog(title = "End time", initialTime24 = endTime, onDismiss = { pickingEndTime = false }, onSelectTime24 = { endTime = it; pickingEndTime = false })
                            }
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                allCategories.take(6).forEach { cat ->
                                    Text(
                                        cat,
                                        color = if (category == cat) Color.White else c.ink,
                                        fontSize = 11.sp,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(if (category == cat) c.forest else c.card)
                                            .clickable { category = cat }
                                            .padding(horizontal = 10.dp, vertical = 6.dp)
                                    )
                                }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(value = newCategory, onValueChange = { newCategory = it }, placeholder = { Text("New category name") }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(12.dp))
                                Text("+ Add", color = c.forest, fontWeight = FontWeight.ExtraBold, modifier = Modifier.clickable {
                                    if (newCategory.isNotBlank()) {
                                        onAddCategory(newCategory.trim())
                                        category = newCategory.trim()
                                        newCategory = ""
                                    }
                                })
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(checked = highPriority, onCheckedChange = { highPriority = it })
                                Text("High priority", color = c.ink, fontSize = 13.sp)
                                Checkbox(checked = occursOnHoliday, onCheckedChange = { occursOnHoliday = it })
                                Text("Occurs on holidays", color = c.ink, fontSize = 13.sp)
                            }
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text("Subtasks", color = c.ink, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                OutlinedTextField(
                                    value = subtasksText,
                                    onValueChange = { updatedText ->
                                        val oldLines = subtasksText.lines().map { it.trim() }.filter { it.isNotEmpty() }
                                        val newLines = updatedText.lines().map { it.trim() }.filter { it.isNotEmpty() }
                                        val completedLabels = completedSubtaskIndexes.mapNotNull { oldLines.getOrNull(it) }
                                        val usedIndexes = mutableSetOf<Int>()
                                        completedSubtaskIndexes = completedLabels.mapNotNull { label ->
                                            newLines.indices.firstOrNull { index -> index !in usedIndexes && newLines[index] == label }
                                                ?.also { usedIndexes.add(it) }
                                        }.toSet()
                                        subtasksText = updatedText
                                    },
                                    placeholder = { Text("One subtask per line") },
                                    minLines = 2,
                                    maxLines = 4,
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(12.dp)
                                )
                                val subtaskLines = subtasksText.lines().map { it.trim() }.filter { it.isNotEmpty() }
                                subtaskLines.forEachIndexed { index, subtask ->
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Checkbox(
                                            checked = index in completedSubtaskIndexes,
                                            onCheckedChange = { checked ->
                                                completedSubtaskIndexes = if (checked) completedSubtaskIndexes + index else completedSubtaskIndexes - index
                                            }
                                        )
                                        Text(subtask, color = if (index in completedSubtaskIndexes) c.mute else c.ink, fontSize = 12.sp)
                                    }
                                }
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Box(modifier = Modifier.clip(RoundedCornerShape(14.dp)).background(c.card).clickable { scheduleError = null; step = 1 }.padding(horizontal = 20.dp, vertical = 14.dp)) {
                                        Text("Back", color = c.ink, fontWeight = FontWeight.Bold)
                                    }
                                    Box(modifier = Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(c.forest).clickable {
                                        val start = runCatching { java.time.LocalTime.parse(startTime) }.getOrNull()
                                        val end = runCatching { java.time.LocalTime.parse(endTime) }.getOrNull()
                                        if (start == null || end == null || start == end) {
                                            scheduleError = "Select valid, different start and end times."
                                        } else {
                                            val parsedStartDate = runCatching { java.time.LocalDate.parse(startDate) }.getOrNull()
                                            val parsedEndDate = if (endDate.isBlank()) {
                                                if (!end.isAfter(start)) parsedStartDate?.plusDays(1) else parsedStartDate
                                            } else runCatching { java.time.LocalDate.parse(endDate) }.getOrNull()
                                            val duration = if (parsedStartDate != null && parsedEndDate != null) {
                                                java.time.Duration.between(parsedStartDate.atTime(start), parsedEndDate.atTime(end)).toMinutes()
                                            } else -1L
                                            if (duration <= 0L) {
                                                scheduleError = "End date and time must be after the start."
                                            } else if (duration > 12L * 60L) {
                                                scheduleError = "A task cannot exceed 12 hours."
                                            } else {
                                                if (endDate.isBlank() && parsedEndDate != parsedStartDate) endDate = parsedEndDate.toString()
                                                scheduleError = null
                                                step = 3
                                            }
                                        }
                                    }.padding(vertical = 14.dp), contentAlignment = Alignment.Center) {
                                        Text("Continue", color = Color.White, fontWeight = FontWeight.ExtraBold)
                                    }
                                }
                                if (scheduleError != null) Text(scheduleError!!, color = Color(0xFFD9480F), fontSize = 12.sp)

                            }
                        } else {
                                Text("Schedule and reminders", color = c.ink, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
                                Text("Repeat", color = c.mute, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    listOf("Never", "Weekdays", "Weekends", "Every day", "Every week", "Every 2 weeks", "Every 3 weeks", "Every month", "Every 2 months", "Every 3 months", "Custom").forEach { r ->
                                        val active = repeatRule == r
                                        Text(
                                            r,
                                            color = if (active) c.onAccent else c.ink,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(if (active) c.lime else c.card)
                                                .clickable { repeatRule = r }
                                                .padding(horizontal = 10.dp, vertical = 6.dp)
                                        )
                                    }
                                }
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat").forEach { day ->
                                        val active = day in repeatDays
                                        Text(
                                            day,
                                            color = if (active) c.onAccent else c.mute,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(if (active) c.lime else Color.Transparent)
                                                .clickable {
                                                    repeatDays = if (active) repeatDays - day else repeatDays + day
                                                }
                                                .padding(horizontal = 6.dp, vertical = 5.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = "Notify me (${reminder.lowercase()})",
                                    color = c.mute,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    listOf("Off", "At task time", "5 min before", "15 min before", "30 min before", "60 min before", "Custom").forEach { opt ->
                                        val active = reminder == opt
                                        Text(
                                            opt,
                                            color = if (active) c.onAccent else c.ink,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(if (active) c.lime else c.card)
                                                .clickable { reminder = opt }
                                                .padding(horizontal = 10.dp, vertical = 6.dp)
                                        )
                                    }
                                }
                                if (reminder == "Custom") {
                                    Text("Custom reminder (minutes before)", color = c.mute, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    OutlinedTextField(
                                    value = customReminderMin,
                                    onValueChange = { customReminderMin = it.filter(Char::isDigit) },
                                    placeholder = { Text("Enter minutes and press Enter") },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                                    keyboardActions = KeyboardActions(onDone = {
                                        if (customReminderMin.isNotBlank()) {
                                            reminder = "Custom"
                                        }
                                    }),
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(12.dp)
                                    )
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .border(1.dp, c.card, RoundedCornerShape(14.dp))
                                        .clickable { autoComplete = !autoComplete }
                                        .padding(horizontal = 14.dp, vertical = 6.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("Complete automatically", color = c.ink, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                    Checkbox(checked = autoComplete, onCheckedChange = { autoComplete = it })
                                }

                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Box(
                                        modifier = Modifier.clip(RoundedCornerShape(14.dp)).background(c.card).clickable { scheduleError = null; step = 2 }.padding(horizontal = 20.dp, vertical = 14.dp)
                                    ) { Text("Back", color = c.ink, fontWeight = FontWeight.Bold) }
                                    Box(
                                        modifier = Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(c.forest).clickable {
                                            val start = runCatching { java.time.LocalTime.parse(startTime) }.getOrNull()
                                            val end = runCatching { java.time.LocalTime.parse(endTime) }.getOrNull()
                                            if (start == null || end == null || start == end) {
                                                scheduleError = "Select valid, different start and end times."
                                                return@clickable
                                            }
                                            val parsedStartDate = runCatching { java.time.LocalDate.parse(startDate) }.getOrNull()
                                            val parsedEndDate = if (endDate.isBlank()) {
                                                if (!end.isAfter(start)) parsedStartDate?.plusDays(1) else parsedStartDate
                                            } else runCatching { java.time.LocalDate.parse(endDate) }.getOrNull()
                                            val durationMinutes = if (parsedStartDate != null && parsedEndDate != null) {
                                                java.time.Duration.between(parsedStartDate.atTime(start), parsedEndDate.atTime(end)).toMinutes()
                                            } else -1L
                                            if (durationMinutes <= 0L || durationMinutes > 12L * 60L) {
                                                scheduleError = if (durationMinutes > 12L * 60L) "A task cannot exceed 12 hours." else "End date and time must be after the start."
                                                return@clickable
                                            }
                                            if (reminder == "Custom" && customReminderMin.toIntOrNull()?.let { it > 0 } != true) {
                                                scheduleError = "Enter a custom reminder greater than 0 minutes."
                                                return@clickable
                                            }
                                            if (repeatRule == "Custom" && repeatDays.isEmpty()) {
                                                scheduleError = "Select at least one weekday for a custom repetition."
                                                return@clickable
                                            }
                                            scheduleError = null
                                            val parsedSubtasks = subtasksText
                                                .lines()
                                                .map { it.trim() }
                                                .filter { it.isNotEmpty() }
                                            val finalReminder = if (customReminderMin.isNotBlank() && reminder == "Custom") {
                                                "${customReminderMin} min before"
                                            } else {
                                                reminder
                                            }
                                            val recurrenceType = when (repeatRule) {
                                                "Every day" -> RecurrenceType.DAILY
                                                "Weekdays", "Weekends", "Every week", "Every 2 weeks", "Every 3 weeks", "Custom" -> RecurrenceType.WEEKLY
                                                "Every month", "Every 2 months", "Every 3 months" -> RecurrenceType.MONTHLY
                                                else -> RecurrenceType.NONE
                                            }
                                            val recurrenceWeekdays = when (repeatRule) {
                                                "Weekdays" -> setOf("Mon", "Tue", "Wed", "Thu", "Fri")
                                                "Weekends" -> setOf("Sat", "Sun")
                                                "Every week", "Every 2 weeks", "Every 3 weeks", "Custom" -> repeatDays.ifEmpty {
                                                    setOf(java.time.LocalDate.parse(startDate).dayOfWeek.getDisplayName(java.time.format.TextStyle.SHORT, java.util.Locale.ENGLISH))
                                                }
                                                else -> emptySet()
                                            }
                                            val recurrence = RecurrenceRule(
                                                type = recurrenceType,
                                                interval = when (repeatRule) {
                                                    "Every 2 weeks", "Every 2 months" -> 2
                                                    "Every 3 weeks", "Every 3 months" -> 3
                                                    else -> 1
                                                },
                                                weekdays = recurrenceWeekdays,
                                                // The task end date is for multi-day scheduling; do not
                                                // overwrite the independent recurrence cutoff while editing.
                                                endDateIso = editingTask?.recurrence?.endDateIso.orEmpty()
                                            )
                                            onSave(
                                                TaskItem(
                                                    id = editingTask?.id ?: System.currentTimeMillis().toString(),
                                                    title = title.trim(),
                                                    dateIso = startDate,
                                                    endDateIso = parsedEndDate?.toString().orEmpty(),
                                                    start = startTime,
                                                    end = endTime,
                                                    durationLabel = "30 min",
                                                    category = category,
                                                    highPriority = highPriority,
                                                    occursOnHoliday = occursOnHoliday,
                                                    notes = notes,
                                                    subtasks = parsedSubtasks,
                                                    completedSubtaskIndexes = completedSubtaskIndexes.filter { it in parsedSubtasks.indices }.toSet(),
                                                    repeatRule = repeatRule,
                                                    repeatDays = repeatDays,
                                                    recurrence = recurrence,
                                                    reminderLabel = finalReminder,
                                                    reminderEnabled = finalReminder != "Off",
                                                    autoComplete = autoComplete,
                                                    isDone = editingTask?.isDone ?: false,
                                                    completedAtIso = editingTask?.completedAtIso,
                                                    automationRule = editingTask?.automationRule
                                                )
                                            )
                                        }.padding(vertical = 14.dp),
                                        contentAlignment = Alignment.Center
                                    ) { Text("Save task", color = Color.White, fontWeight = FontWeight.ExtraBold) }
                                }
                        }
 }
    }
}

    }
    }
    }
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MarkHolidaysDialog(
    initialDateIso: String,
    categories: List<String>,
    onDismiss: () -> Unit,
    onConfirm: (String, String, Set<String>) -> Unit
) {
    val c = LocalMyDayColors.current
    var from by remember { mutableStateOf(runCatching { java.time.LocalDate.parse(initialDateIso) }.getOrDefault(java.time.LocalDate.now())) }
    var to by remember { mutableStateOf(from) }
    var pickingFrom by remember { mutableStateOf(false) }
    var pickingTo by remember { mutableStateOf(false) }
    var selectedCategories by remember(categories) { mutableStateOf(emptySet<String>()) }
    var dateError by remember { mutableStateOf<String?>(null) }

    fun showDatePicker(isStart: Boolean) {
        if (isStart) pickingFrom = true else pickingTo = true
    }
    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = RoundedCornerShape(24.dp), color = c.paper) {
            Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Mark Holidays", color = c.ink, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
                Text("Choose the dates and task categories to remove from those dates.", color = c.mute, fontSize = 13.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text("From", color = c.mute, fontSize = 12.sp)
                        Text(from.toString(), color = c.ink, modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(c.card).clickable { showDatePicker(true) }.padding(12.dp))
                    }
                    Column(Modifier.weight(1f)) {
                        Text("To", color = c.mute, fontSize = 12.sp)
                        Text(to.toString(), color = c.ink, modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(c.card).clickable { showDatePicker(false) }.padding(12.dp))
                    }
                }
                Text("Task categories to remove", color = c.ink, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                Column(Modifier.height(180.dp).verticalScroll(rememberScrollState())) {
                    categories.forEach { category ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = category in selectedCategories, onCheckedChange = { checked ->
                                selectedCategories = if (checked) selectedCategories + category else selectedCategories - category
                            })
                            Text(category, color = c.ink, fontSize = 13.sp)
                        }
                    }
                }
                if (dateError != null) Text(dateError!!, color = Color(0xFFD9480F), fontSize = 12.sp)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(modifier = Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(c.card).clickable(onClick = onDismiss).padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
                        Text("Cancel", color = c.ink, fontWeight = FontWeight.Bold)
                    }
                    Box(modifier = Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(c.forest).clickable {
                        dateError = when {
                            to.isBefore(from) -> "End date cannot be before start date."
                            else -> null
                        }
                        if (dateError == null) onConfirm(from.toString(), to.toString(), selectedCategories)
                    }.padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
                        Text("Mark dates", color = Color.White, fontWeight = FontWeight.ExtraBold)
                    }
                }
            }
        }
    }
    if (pickingFrom || pickingTo) {
        val isStart = pickingFrom
        val current = if (isStart) from else to
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = current.atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli())
        DatePickerDialog(
            onDismissRequest = { pickingFrom = false; pickingTo = false },
            confirmButton = {
                TextButton(onClick = {
                    pickerState.selectedDateMillis?.let { millis ->
                        val picked = java.time.Instant.ofEpochMilli(millis).atZone(java.time.ZoneOffset.UTC).toLocalDate()
                        if (isStart) { from = picked; if (to.isBefore(picked)) to = picked } else to = picked
                    }
                    pickingFrom = false; pickingTo = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { pickingFrom = false; pickingTo = false }) { Text("Cancel") } }
        ) { DatePicker(state = pickerState) }
    }
}

private val DowntimeCategories = listOf(
    "Movie or show",
    "Reading",
    "Lazy day",
    "Sleep",
    "Relax",
    "Travel",
    "Nature",
    "Social",
    "Hobby",
    "Wellness",
    "Food",
    "Other"
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PlanDowntimeDialog(
    initialDateIso: String,
    editingItem: DowntimeItem? = null,
    movies: List<com.pushkal.productivity.ui.model.WatchlistItem> = emptyList(),
    books: List<com.pushkal.productivity.ui.model.BookItem> = emptyList(),
    onRequestAddMovie: () -> Unit = {},
    onRequestAddBook: () -> Unit = {},
    onDismiss: () -> Unit,
    onSave: (DowntimeItem) -> Unit
) {
    val c = LocalMyDayColors.current
    var kind by remember(editingItem) { mutableStateOf(editingItem?.kind ?: "Movie or show") }
    var name by remember(editingItem) { mutableStateOf(editingItem?.name ?: "") }
    var dateIso by remember(editingItem, initialDateIso) { mutableStateOf(editingItem?.dateIso ?: initialDateIso) }
    var fullDay by remember(editingItem) { mutableStateOf(editingItem?.fullDay ?: false) }
    var startTime by remember(editingItem) { mutableStateOf(editingItem?.startTime ?: "20:00") }
    var endTime by remember(editingItem) {
        mutableStateOf(
            editingItem?.let { item ->
                val start = runCatching { java.time.LocalTime.parse(item.startTime) }.getOrNull()
                val minutes = item.durationLabel.let { label ->
                    val hours = Regex("(\\d+)\\s*h", RegexOption.IGNORE_CASE).find(label)?.groupValues?.get(1)?.toIntOrNull() ?: 0
                    val mins = Regex("(\\d+)\\s*m", RegexOption.IGNORE_CASE).find(label)?.groupValues?.get(1)?.toIntOrNull() ?: 0
                    val plain = label.trim().toIntOrNull() ?: 0
                    hours * 60 + mins + plain
                }.coerceAtLeast(1)
                start?.plusMinutes(minutes.toLong())?.format(java.time.format.DateTimeFormatter.ofPattern("HH:mm")) ?: "21:00"
            } ?: "21:00"
        )
    }
    var notes by remember(editingItem) { mutableStateOf(editingItem?.notes ?: "") }
    var linkedItemId by remember(editingItem) { mutableStateOf(editingItem?.linkedItemId) }
    var linkedItemSnapshotTitle by remember(editingItem) { mutableStateOf(editingItem?.linkedItemSnapshotTitle) }
    var errorText by remember { mutableStateOf<String?>(null) }
    var step by remember(editingItem) { mutableIntStateOf(1) }
    var repeatType by remember(editingItem) { mutableStateOf(editingItem?.recurrence?.type ?: RecurrenceType.NONE) }
    var repeatInterval by remember(editingItem) { mutableStateOf((editingItem?.recurrence?.interval ?: 1).toString()) }
    val weekdayOptions = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
    var repeatPattern by remember(editingItem) {
        mutableStateOf(
            when {
                editingItem?.recurrence?.type != RecurrenceType.WEEKLY -> "Custom"
                editingItem.recurrence.weekdays == setOf("Mon", "Tue", "Wed", "Thu", "Fri") -> "Weekdays"
                editingItem.recurrence.weekdays == setOf("Sat", "Sun") -> "Weekends"
                editingItem.recurrence.weekdays.isNotEmpty() -> "Custom"
                else -> "Weekly"
            }
        )
    }
    var repeatWeekdays by remember(editingItem) {
        mutableStateOf(editingItem?.recurrence?.weekdays?.takeIf { it.isNotEmpty() }
            ?: setOf(java.time.LocalDate.parse(editingItem?.dateIso ?: initialDateIso).dayOfWeek.getDisplayName(java.time.format.TextStyle.SHORT, java.util.Locale.ENGLISH)))
    }
    var repeatEndDate by remember(editingItem, initialDateIso) { mutableStateOf(editingItem?.recurrence?.endDateIso.orEmpty()) }
    var pickingRepeatEndDate by remember { mutableStateOf(false) }
    var pickingDate by remember { mutableStateOf(false) }
    var pickingTime by remember { mutableStateOf(false) }
    var pickingEndTime by remember { mutableStateOf(false) }
    if (pickingDate) StartDatePickerDialog(initialDateIso = dateIso, onDismiss = { pickingDate = false }, onSelectDate = { dateIso = it; pickingDate = false; errorText = null })
    if (pickingTime) StartTimePickerDialog(title = "Downtime start", initialTime24 = startTime, onDismiss = { pickingTime = false }, onSelectTime24 = { startTime = it; pickingTime = false; errorText = null })
    if (pickingEndTime) StartTimePickerDialog(title = "Downtime end", initialTime24 = endTime, onDismiss = { pickingEndTime = false }, onSelectTime24 = { endTime = it; pickingEndTime = false; errorText = null })
    if (pickingRepeatEndDate) StartDatePickerDialog(initialDateIso = repeatEndDate.ifBlank { dateIso }, onDismiss = { pickingRepeatEndDate = false }, onSelectDate = { repeatEndDate = it; pickingRepeatEndDate = false; errorText = null })

    val isMovieKind = kind == "Movie or show"
    val isBookKind = kind == "Reading"
    val isLinkedKind = isMovieKind || isBookKind

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = c.paper,
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, c.ink.copy(alpha = 0.08f), RoundedCornerShape(28.dp))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = if (editingItem == null) "Plan downtime" else "Edit downtime",
                            color = c.ink,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 19.sp
                        )
                        Text(
                            text = if (isLinkedKind) "Linked to your saved list" else "Protected rest block",
                            color = c.mute,
                            fontSize = 12.sp
                        )
                    }
                    Surface(
                        modifier = Modifier.size(34.dp).clickable(onClick = onDismiss),
                        shape = CircleShape,
                        color = c.card
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.Close, contentDescription = "Close", tint = c.ink, modifier = Modifier.size(18.dp))
                        }
                    }
                }

                if (step == 1) {
                                Text("TYPE", color = c.mute, fontWeight = FontWeight.Bold, fontSize = 11.sp, letterSpacing = 1.sp)
                androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(DowntimeCategories.size) { idx ->
                        val cat = DowntimeCategories[idx]
                        val active = cat == kind
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(if (active) c.forest else c.card)
                                .border(1.dp, if (active) Color.Transparent else c.ink.copy(alpha = 0.07f), CircleShape)
                                .clickable {
                                    kind = cat
                                    linkedItemId = null
                                    linkedItemSnapshotTitle = null
                                    name = ""
                                    errorText = null
                                    when (cat) {
                                        "Lazy day" -> fullDay = true
                                        "Sleep" -> fullDay = false
                                    }
                                }
                                .padding(horizontal = 13.dp, vertical = 7.dp)
                        ) {
                            Text(
                                text = cat,
                                color = if (active) Color.White else c.ink,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }

                if (isMovieKind) {
                    Text("MOVIES & SHOWS", color = c.mute, fontWeight = FontWeight.Bold, fontSize = 11.sp, letterSpacing = 1.sp)
                    if (movies.isEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = c.card,
                            modifier = Modifier.fillMaxWidth().border(1.dp, c.ink.copy(alpha = 0.06f), RoundedCornerShape(16.dp))
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("No movies in your list yet.", color = c.mute, fontSize = 12.sp, modifier = Modifier.weight(1f))
                                Box(
                                    modifier = Modifier.clip(CircleShape).background(c.lime).clickable(onClick = onRequestAddMovie).padding(horizontal = 12.dp, vertical = 6.dp)
                                ) {
                                    Text("Add movie", color = c.onAccent, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                                }
                            }
                        }
                    } else {
                        androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(movies.size) { idx ->
                                val m = movies[idx]
                                val selected = linkedItemId == m.id
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(if (selected) c.lime else c.card)
                                        .border(1.dp, if (selected) Color.Transparent else c.ink.copy(alpha = 0.07f), CircleShape)
                                        .clickable {
                                            linkedItemId = m.id
                                            linkedItemSnapshotTitle = m.title
                                            name = m.title
                                            errorText = null
                                        }
                                        .padding(horizontal = 12.dp, vertical = 7.dp)
                                ) {
                                    Text(
                                        text = m.title,
                                        color = if (selected) c.onAccent else c.ink,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }

                if (isBookKind) {
                    Text("BOOKS SHELF", color = c.mute, fontWeight = FontWeight.Bold, fontSize = 11.sp, letterSpacing = 1.sp)
                    if (books.isEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = c.card,
                            modifier = Modifier.fillMaxWidth().border(1.dp, c.ink.copy(alpha = 0.06f), RoundedCornerShape(16.dp))
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("No books in your list yet.", color = c.mute, fontSize = 12.sp, modifier = Modifier.weight(1f))
                                Box(
                                    modifier = Modifier.clip(CircleShape).background(c.lime).clickable(onClick = onRequestAddBook).padding(horizontal = 12.dp, vertical = 6.dp)
                                ) {
                                    Text("Add book", color = c.onAccent, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                                }
                            }
                        }
                    } else {
                        androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(books.size) { idx ->
                                val b = books[idx]
                                val selected = linkedItemId == b.id
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(if (selected) c.lime else c.card)
                                        .border(1.dp, if (selected) Color.Transparent else c.ink.copy(alpha = 0.07f), CircleShape)
                                        .clickable {
                                            linkedItemId = b.id
                                            linkedItemSnapshotTitle = b.title
                                            name = b.title
                                            errorText = null
                                        }
                                        .padding(horizontal = 12.dp, vertical = 7.dp)
                                ) {
                                    Text(
                                        text = b.title,
                                        color = if (selected) c.onAccent else c.ink,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it; errorText = null },
                    label = { Text(if (isLinkedKind) "Title (auto-filled)" else "Plan title *") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Date · $dateIso", color = c.ink, fontWeight = FontWeight.Bold,
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(c.card)
                        .clickable { pickingDate = true }.padding(16.dp))
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = c.card,
                    modifier = Modifier.fillMaxWidth().clickable { fullDay = !fullDay }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("All-day block", color = c.ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        Checkbox(checked = fullDay, onCheckedChange = { fullDay = it })
                    }
                }
                if (!fullDay) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Column(Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(c.card)
                            .clickable { pickingTime = true }.padding(14.dp)) {
                            Text("START TIME", color = c.mute, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            Text(startTime, color = c.ink, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        }
                        Column(Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(c.card)
                            .clickable { pickingEndTime = true }.padding(14.dp)) {
                            Text("END TIME", color = c.mute, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            Text(endTime, color = c.ink, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        }
                    }
                    val parsedStart = runCatching { java.time.LocalTime.parse(startTime) }.getOrNull()
                    val parsedEnd = runCatching { java.time.LocalTime.parse(endTime) }.getOrNull()
                    val durationMinutes = if (parsedStart != null && parsedEnd != null && parsedEnd.isAfter(parsedStart))
                        java.time.Duration.between(parsedStart, parsedEnd).toMinutes() else 0L
                    Text(
                        if (durationMinutes > 0) "Duration · ${durationMinutes / 60}h ${durationMinutes % 60}m" else "End time must be after start time",
                        color = if (durationMinutes > 0) c.mute else Color(0xFFD9480F),
                        fontSize = 11.sp
                    )
                }
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Notes") },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                } else {
                    Text("REPEAT", color = c.mute, fontWeight = FontWeight.Bold, fontSize = 11.sp, letterSpacing = 1.sp)
                    Text("Choose how often this downtime plan should appear.", color = c.mute, fontSize = 12.sp)
                    androidx.compose.foundation.layout.FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(
                            "Never" to RecurrenceType.NONE,
                            "Daily" to RecurrenceType.DAILY,
                            "Weekly" to RecurrenceType.WEEKLY,
                            "Weekdays" to RecurrenceType.WEEKLY,
                            "Weekends" to RecurrenceType.WEEKLY,
                            "Custom" to RecurrenceType.WEEKLY,
                            "Monthly" to RecurrenceType.MONTHLY
                        ).forEach { (label, type) ->
                            val active = repeatType == type && (label !in listOf("Weekdays", "Weekends", "Custom", "Weekly") || repeatPattern == label)
                            Box(
                                modifier = Modifier.clip(CircleShape)
                                    .background(if (active) c.forest else c.card)
                                    .clickable {
                                        repeatType = type
                                        repeatPattern = label
                                        when (label) {
                                            "Weekdays" -> repeatWeekdays = setOf("Mon", "Tue", "Wed", "Thu", "Fri")
                                            "Weekends" -> repeatWeekdays = setOf("Sat", "Sun")
                                            "Weekly" -> repeatWeekdays = setOf(java.time.LocalDate.parse(dateIso).dayOfWeek.getDisplayName(java.time.format.TextStyle.SHORT, java.util.Locale.ENGLISH))
                                            "Custom" -> if (repeatWeekdays.isEmpty()) repeatWeekdays = setOf(java.time.LocalDate.parse(dateIso).dayOfWeek.getDisplayName(java.time.format.TextStyle.SHORT, java.util.Locale.ENGLISH))
                                        }
                                        errorText = null
                                    }
                                    .padding(horizontal = 12.dp, vertical = 9.dp)
                            ) {
                                Text(label, color = if (active) Color.White else c.ink, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                    if (repeatType != RecurrenceType.NONE) {
                        if (repeatType == RecurrenceType.WEEKLY) {
                            Text("REPEAT ON", color = c.mute, fontWeight = FontWeight.Bold, fontSize = 10.sp, letterSpacing = 1.sp)
                            if (repeatPattern == "Custom" || repeatPattern == "Weekly") {
                                androidx.compose.foundation.layout.FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    weekdayOptions.forEach { day ->
                                        val selected = day in repeatWeekdays
                                        Box(
                                            Modifier.clip(CircleShape)
                                                .background(if (selected) c.lime else c.card)
                                                .clickable {
                                                    repeatWeekdays = if (selected) repeatWeekdays - day else repeatWeekdays + day
                                                    repeatPattern = "Custom"
                                                    errorText = null
                                                }
                                                .padding(horizontal = 11.dp, vertical = 8.dp)
                                        ) {
                                            Text(day, color = if (selected) c.onAccent else c.ink, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            } else {
                                Text(repeatWeekdays.sortedBy { weekdayOptions.indexOf(it) }.joinToString(" · "), color = c.ink, fontSize = 12.sp)
                            }
                        }
                        OutlinedTextField(
                            value = repeatInterval,
                            onValueChange = { repeatInterval = it.filter(Char::isDigit).take(2); errorText = null },
                            label = { Text("Repeat every") },
                            supportingText = { Text(when (repeatType) {
                                RecurrenceType.DAILY -> "Number of days"
                                RecurrenceType.WEEKLY -> "Number of weeks"
                                RecurrenceType.MONTHLY -> "Number of months"
                                else -> ""
                            }) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text(
                            "Repeat until · ${repeatEndDate.ifBlank { "Choose end date" }}",
                            color = c.ink,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                                .background(c.card).clickable { pickingRepeatEndDate = true }.padding(16.dp)
                        )
                    } else {
                        Text("This plan will be scheduled once.", color = c.mute, fontSize = 12.sp)
                    }
                }
                if (errorText != null) {
                    Text(errorText!!, color = Color(0xFFD9480F), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }

                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(16.dp))
                            .background(c.card)
                            .clickable { if (step == 2) { step = 1; errorText = null } else onDismiss() }
                            .padding(vertical = 13.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(if (step == 2) "Back" else "Cancel", color = c.ink, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    }
                    Box(
                        modifier = Modifier
                            .weight(1.3f)
                            .clip(RoundedCornerShape(16.dp))
                            .background(c.forest)
                            .clickable {
                                if (step == 1) {
                                    val effectiveTitle = name.trim().ifBlank { linkedItemSnapshotTitle.orEmpty() }
                                    if (effectiveTitle.isBlank()) {
                                        errorText = if (isLinkedKind) "Select a movie/book or enter a title." else "Plan title is required."
                                        return@clickable
                                    }
                                    val validationError = com.pushkal.productivity.data.MyDayStoreEngine.validateDowntimeDateTime(dateIso, fullDay, startTime, run { val mins = java.time.Duration.between(java.time.LocalTime.parse(startTime), java.time.LocalTime.parse(endTime)).toMinutes(); "${mins / 60} h ${mins % 60} min" })
                                    if (validationError != null) { errorText = validationError; return@clickable }
                                    step = 2
                                    errorText = null
                                    return@clickable
                                }
                                val effectiveTitle = name.trim().ifBlank { linkedItemSnapshotTitle.orEmpty() }
                                val interval = repeatInterval.toIntOrNull()?.coerceAtLeast(1) ?: 1
                                if (repeatType == RecurrenceType.WEEKLY && repeatWeekdays.isEmpty()) {
                                    errorText = "Select at least one weekday."
                                    return@clickable
                                }
                                if (repeatType != RecurrenceType.NONE && repeatEndDate.isBlank()) {
                                    errorText = "Choose when this repeating plan should end."
                                    return@clickable
                                }
                                if (repeatType != RecurrenceType.NONE && runCatching { java.time.LocalDate.parse(repeatEndDate).isBefore(java.time.LocalDate.parse(dateIso)) }.getOrDefault(true)) {
                                    errorText = "Repeat end date must be on or after the start date."
                                    return@clickable
                                }
                                if (effectiveTitle.isBlank()) {
                                    errorText = if (isLinkedKind) "Select a movie/book or enter a title." else "Plan title is required."
                                    return@clickable
                                }
                                val validationError = com.pushkal.productivity.data.MyDayStoreEngine.validateDowntimeDateTime(
                                    dateIso, fullDay, startTime, run { val mins = java.time.Duration.between(java.time.LocalTime.parse(startTime), java.time.LocalTime.parse(endTime)).toMinutes(); "${mins / 60} h ${mins % 60} min" }
                                )
                                if (validationError != null) { errorText = validationError; return@clickable }
                                errorText = null
                                onSave(
                                    DowntimeItem(
                                        id = editingItem?.id ?: com.pushkal.productivity.data.MyDayStoreEngine.newId("dt"),
                                        recurrenceSeriesId = editingItem?.recurrenceSeriesId,
                                        isDone = editingItem?.isDone ?: false,
                                        doneAtIso = editingItem?.doneAtIso,
                                        kind = kind,
                                        name = effectiveTitle,
                                        dateIso = dateIso.trim(),
                                        fullDay = fullDay,
                                        startTime = if (fullDay) "00:00" else startTime.trim().ifBlank { "20:00" },
                                        durationLabel = if (fullDay) "24 h" else run { val mins = java.time.Duration.between(java.time.LocalTime.parse(startTime), java.time.LocalTime.parse(endTime)).toMinutes(); "${mins / 60} h ${mins % 60} min" },
                                        notes = notes.trim(),
                                        linkedItemId = if (isLinkedKind) linkedItemId else null,
                                        linkedItemSnapshotTitle = if (isLinkedKind) effectiveTitle else null,
                                        recurrence = RecurrenceRule(
                                            type = repeatType,
                                            interval = interval,
                                            weekdays = if (repeatType == RecurrenceType.WEEKLY) repeatWeekdays else emptySet(),
                                            endDateIso = if (repeatType != RecurrenceType.NONE) repeatEndDate else ""
                                        )
                                    )
                                )
                            }
                            .padding(vertical = 13.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(if (step == 1) "Continue" else "Save plan", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
                    }
                }
            }
        }
    }
}

@Composable
fun AddMovieDialog(onDismiss: () -> Unit, onSave: (WatchlistItem) -> Unit) {
    val c = LocalMyDayColors.current
    var title by remember { mutableStateOf("") }
    var genre by remember { mutableStateOf("") }
    var year by remember { mutableStateOf("") }
    var fav by remember { mutableStateOf(false) }
    var mediaType by remember { mutableStateOf("Movie") }
    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = RoundedCornerShape(24.dp), color = c.paper) {
            Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Add movie or show", color = c.ink, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Title") }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = genre, onValueChange = { genre = it }, label = { Text("Genre") }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(12.dp))
                    OutlinedTextField(value = year, onValueChange = { year = it }, label = { Text("Year") }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(12.dp))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("Movie", "TV show").forEach { type ->
                        val active = mediaType == type
                        Box(modifier = Modifier.clip(CircleShape).background(if (active) c.forest else c.card)
                            .clickable { mediaType = type }.padding(horizontal = 12.dp, vertical = 7.dp)) {
                            Text(type, color = if (active) Color.White else c.ink, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = fav, onCheckedChange = { fav = it })
                    Text("Favourite", color = c.ink)
                }
                Box(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(if (title.isNotBlank()) c.forest else c.forest.copy(alpha = 0.45f)).clickable(enabled = title.isNotBlank()) {
                    onSave(WatchlistItem(System.currentTimeMillis().toString(), title.trim(), mediaType, genre, year, "", "To Watch", fav))
                }.padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
                    Text("Save", color = Color.White, fontWeight = FontWeight.ExtraBold)
                }
            }
        }
    }
}


@Composable
fun StartDatePickerDialog(
    initialDateIso: String,
    onDismiss: () -> Unit,
    onSelectDate: (String) -> Unit
) {
    val c = LocalMyDayColors.current
    val initial = runCatching { java.time.LocalDate.parse(initialDateIso) }.getOrElse { java.time.LocalDate.now() }
    var yearMonth by remember { mutableStateOf(java.time.YearMonth.from(initial)) }
    var selected by remember { mutableStateOf(initial) }
    val today = java.time.LocalDate.now()

    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = RoundedCornerShape(26.dp), color = c.paper) {
            Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column {
                        Text("Start date", color = c.ink, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
                        Text("Select a date", color = c.mute, fontSize = 12.sp)
                    }
                    Surface(modifier = Modifier.size(34.dp).clickable(onClick = onDismiss), shape = RoundedCornerShape(10.dp), color = c.card) {
                        Box(contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Close, null, tint = c.ink, modifier = Modifier.size(18.dp)) }
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Surface(modifier = Modifier.size(36.dp).clickable { yearMonth = yearMonth.minusMonths(1) }, shape = RoundedCornerShape(10.dp), color = c.card) {
                        Box(contentAlignment = Alignment.Center) { Text("‹", color = c.ink, fontSize = 18.sp, fontWeight = FontWeight.Bold) }
                    }
                    Text(
                        yearMonth.format(java.time.format.DateTimeFormatter.ofPattern("MMMM yyyy")),
                        color = c.ink,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 15.sp
                    )
                    Surface(modifier = Modifier.size(36.dp).clickable { yearMonth = yearMonth.plusMonths(1) }, shape = RoundedCornerShape(10.dp), color = c.card) {
                        Box(contentAlignment = Alignment.Center) { Text("›", color = c.ink, fontSize = 18.sp, fontWeight = FontWeight.Bold) }
                    }
                }
                val headers = listOf("S", "M", "T", "W", "T", "F", "S")
                Row(modifier = Modifier.fillMaxWidth()) {
                    headers.forEach { h ->
                        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                            Text(h, color = c.mute, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                val firstDay = yearMonth.atDay(1)
                val startOffset = firstDay.dayOfWeek.value % 7
                val daysInMonth = yearMonth.lengthOfMonth()
                val totalCells = ((startOffset + daysInMonth + 6) / 7) * 7
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    for (row in 0 until totalCells / 7) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                            for (col in 0 until 7) {
                                val dayNum = row * 7 + col - startOffset + 1
                                if (dayNum in 1..daysInMonth) {
                                    val d = yearMonth.atDay(dayNum)
                                    val isSel = d == selected
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(38.dp)
                                            .clip(androidx.compose.foundation.shape.CircleShape)
                                            .background(if (isSel) c.forest else Color.Transparent)
                                            .clickable { selected = d },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = dayNum.toString(),
                                            color = if (isSel) Color.White else c.ink,
                                            fontWeight = if (isSel) FontWeight.ExtraBold else FontWeight.SemiBold,
                                            fontSize = 13.sp
                                        )
                                    }
                                } else {
                                    Spacer(modifier = Modifier.weight(1f).height(38.dp))
                                }
                            }
                        }
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(
                        modifier = Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(c.card).clickable {
                            yearMonth = java.time.YearMonth.from(today)
                            selected = today
                        }.padding(vertical = 12.dp),
                        contentAlignment = Alignment.Center
                    ) { Text("Today", color = c.ink, fontWeight = FontWeight.Bold) }
                    Box(
                        modifier = Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(c.card).clickable(onClick = onDismiss).padding(vertical = 12.dp),
                        contentAlignment = Alignment.Center
                    ) { Text("Cancel", color = c.ink, fontWeight = FontWeight.Bold) }
                    Box(
                        modifier = Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(c.forest).clickable {
                            onSelectDate(selected.toString())
                        }.padding(vertical = 12.dp),
                        contentAlignment = Alignment.Center
                    ) { Text("Done", color = Color.White, fontWeight = FontWeight.ExtraBold) }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StartTimePickerDialog(
    title: String = "Start time",
    initialTime24: String,
    onDismiss: () -> Unit,
    onSelectTime24: (String) -> Unit
) {
    val c = LocalMyDayColors.current
    val parts = initialTime24.split(":")
    val initHour24 = parts.getOrNull(0)?.toIntOrNull()?.coerceIn(0, 23) ?: 9
    val initMin = parts.getOrNull(1)?.toIntOrNull()?.coerceIn(0, 59) ?: 0

    var isPm by remember { mutableStateOf(initHour24 >= 12) }
    var hour12 by remember { mutableIntStateOf(when { initHour24 % 12 == 0 -> 12; else -> initHour24 % 12 }) }
    var minute by remember { mutableIntStateOf(initMin) }

    val hoursList = (1..12).toList()
    val minutesList = listOf(0, 5, 10, 15, 20, 25, 30, 35, 40, 45, 50, 55)

    fun to24(h12: Int, pm: Boolean, min: Int): String {
        val h24 = when {
            pm && h12 < 12 -> h12 + 12
            !pm && h12 == 12 -> 0
            else -> h12
        }
        return String.format("%02d:%02d", h24, min)
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = RoundedCornerShape(26.dp), color = c.paper) {
            Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column {
                        Text(title, color = c.ink, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
                        Text("12-hour clock · saved in 24-hour format", color = c.mute, fontSize = 12.sp)
                    }
                    Surface(modifier = Modifier.size(34.dp).clickable(onClick = onDismiss), shape = RoundedCornerShape(10.dp), color = c.card) {
                        Box(contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Close, null, tint = c.ink, modifier = Modifier.size(18.dp)) }
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Top) {
                    LazyColumn(modifier = Modifier.weight(1f).height(180.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        items(hoursList.size) { idx ->
                            val h = hoursList[idx]
                            val active = h == hour12
                            Box(
                                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(if (active) c.forest else c.card).clickable { hour12 = h }.padding(vertical = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(String.format("%02d", h), color = if (active) Color.White else c.ink, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                            }
                        }
                    }
                    LazyColumn(modifier = Modifier.weight(1f).height(180.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        items(minutesList.size) { idx ->
                            val m = minutesList[idx]
                            val active = m == minute
                            Box(
                                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(if (active) c.forest else c.card).clickable { minute = m }.padding(vertical = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(String.format("%02d", m), color = if (active) Color.White else c.ink, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                            }
                        }
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(false to "AM", true to "PM").forEach { (pmVal, label) ->
                            val active = isPm == pmVal
                            Box(
                                modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(if (active) c.forest else c.card).clickable { isPm = pmVal }.padding(horizontal = 14.dp, vertical = 12.dp),
                                contentAlignment = Alignment.Center
                            ) { Text(label, color = if (active) Color.White else c.ink, fontWeight = FontWeight.ExtraBold) }
                        }
                    }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(
                        "Morning · 09:00" to "09:00",
                        "Lunch · 12:00" to "12:00",
                        "Afternoon · 03:00" to "15:00",
                        "Evening · 06:00" to "18:00",
                        "Night · 09:00" to "21:00"
                    ).forEach { (label, t24) ->
                        Box(
                            modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(c.card).clickable { onSelectTime24(t24) }.padding(horizontal = 10.dp, vertical = 7.dp)
                        ) { Text(label, color = c.ink, fontSize = 11.sp, fontWeight = FontWeight.SemiBold) }
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(modifier = Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(c.card).clickable(onClick = onDismiss).padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
                        Text("Cancel", color = c.ink, fontWeight = FontWeight.Bold)
                    }
                    Box(modifier = Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(c.forest).clickable {
                        onSelectTime24(to24(hour12, isPm, minute))
                    }.padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
                        Text("Done", color = Color.White, fontWeight = FontWeight.ExtraBold)
                    }
                }
            }
        }
    }
}
