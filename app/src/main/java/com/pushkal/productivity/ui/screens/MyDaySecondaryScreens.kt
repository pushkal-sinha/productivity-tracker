package com.pushkal.productivity.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material3.Checkbox
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.TextButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pushkal.productivity.ui.components.ConicProgressRing
import com.pushkal.productivity.ui.model.AppPreferences
import com.pushkal.productivity.ui.model.AutomationLogEntry
import com.pushkal.productivity.ui.model.BookItem
import com.pushkal.productivity.ui.model.DowntimeItem
import com.pushkal.productivity.ui.model.EventItem
import com.pushkal.productivity.ui.model.GoalItem
import com.pushkal.productivity.ui.model.HolidayItem
import com.pushkal.productivity.ui.model.LeisureTab
import com.pushkal.productivity.ui.model.RecurrenceType
import com.pushkal.productivity.ui.model.TaskItem
import com.pushkal.productivity.ui.model.WatchlistItem
import com.pushkal.productivity.ui.components.SwipeToDeleteRow
import com.pushkal.productivity.ui.theme.LocalMyDayColors
import com.pushkal.productivity.ui.theme.MyDayThemes
import kotlinx.coroutines.delay
import java.time.LocalDate

@Composable
fun InsightsScreen(
    tasks: List<TaskItem>,
    automationLogs: List<AutomationLogEntry> = emptyList(),
    onDecideLog: (String, Boolean) -> Unit = { _, _ -> },
    onToggleRuleEnabled: (String, Boolean) -> Unit = { _, _ -> }
) {
    val c = LocalMyDayColors.current
    var selectedCategory by remember { mutableStateOf("All") }
    var selectedPeriod by remember { mutableStateOf("Current Month") }
    val today = LocalDate.now()
    val periodStart = when (selectedPeriod) {
        "Today" -> today
        "Year" -> today.withDayOfYear(1)
        else -> today.withDayOfMonth(1)
    }
    val periodEnd = when (selectedPeriod) {
        "Today" -> today
        "Year" -> today.withDayOfYear(1).plusYears(1).minusDays(1)
        else -> today.withDayOfMonth(1).plusMonths(1).minusDays(1)
    }
    val periodTasks = remember(tasks, selectedPeriod, today) {
        tasks.filter { task ->
            val date = runCatching { LocalDate.parse(task.dateIso) }.getOrNull()
            date != null && !date.isBefore(periodStart) && !date.isAfter(periodEnd)
        }.distinctBy { task ->
            "${task.id}__${task.timelineOccurrenceDateIso.ifBlank { task.dateIso }}"
        }
    }
    val categories = remember(periodTasks) { listOf("All") + periodTasks.map { it.category }.distinct() }
    val filtered = remember(periodTasks, selectedCategory) {
        if (selectedCategory == "All") periodTasks else periodTasks.filter { it.category == selectedCategory }
    }
    val completed = filtered.count { it.isDone }
    val total = filtered.size
    val rate = if (total == 0) 0f else (completed.toFloat() / total) * 100f

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(c.paper),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("PERIOD", color = c.mute, fontWeight = FontWeight.Bold, fontSize = 10.sp, letterSpacing = 1.sp)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("Today", "Current Month", "Year").forEach { period ->
                        val active = selectedPeriod == period
                        Box(Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
                            .background(if (active) c.forest else c.card)
                            .clickable { selectedPeriod = period; selectedCategory = "All" }
                            .padding(vertical = 11.dp), contentAlignment = Alignment.Center) {
                            Text(period, color = if (active) Color.White else c.ink, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                Text(
                    if (selectedPeriod == "Today") today.toString() else "$periodStart – $periodEnd",
                    color = c.mute, fontSize = 11.sp
                )
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                categories.take(5).forEach { cat ->
                    val active = cat == selectedCategory
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (active) c.forest else c.card)
                            .clickable { selectedCategory = cat }
                            .padding(horizontal = 12.dp, vertical = 7.dp)
                    ) {
                        Text(cat, color = if (active) Color.White else c.ink, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
        item {
            Surface(shape = RoundedCornerShape(24.dp), color = c.card, modifier = Modifier.fillMaxWidth().border(1.dp, c.ink.copy(alpha = 0.06f), RoundedCornerShape(24.dp))) {
                Row(
                    modifier = Modifier.padding(18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    ConicProgressRing(percent = rate, color = c.forest, size = 76.dp, strokeWidth = 8.dp) {
                        Text("${rate.toInt()}%", color = c.ink, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Completion rate · $selectedCategory", color = c.ink, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
                        Text("$completed completed · ${(total - completed).coerceAtLeast(0)} pending", color = c.mute, fontSize = 13.sp)
                    }
                }
            }
        }
        item {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = c.card,
                modifier = Modifier.fillMaxWidth().border(1.dp, c.ink.copy(alpha = 0.06f), RoundedCornerShape(22.dp))
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("At a glance", color = c.ink, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            Triple(total.toString(), "Total", c.second),
                            Triple(completed.toString(), "Completed", c.forest),
                            Triple((total - completed).coerceAtLeast(0).toString(), "Pending", Color(0xFFD18A36))
                        ).forEach { (value, label, accent) ->
                            Column(
                                modifier = Modifier.weight(1f).clip(RoundedCornerShape(15.dp)).background(c.paper).padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(value, color = accent, fontWeight = FontWeight.ExtraBold, fontSize = 22.sp)
                                Text(label, color = c.mute, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }
        }
        item {
            val trend = if (selectedPeriod == "Year") {
                (1..12).map { month ->
                    val monthTasks = periodTasks.filter { runCatching { LocalDate.parse(it.dateIso).monthValue }.getOrNull() == month }
                    Triple(java.time.Month.of(month).name.take(3), monthTasks.size, monthTasks.count { it.isDone })
                }
            } else if (selectedPeriod == "Current Month") {
                (0 until java.time.temporal.ChronoUnit.DAYS.between(periodStart, periodEnd).toInt() + 1).map { offset ->
                    val date = periodStart.plusDays(offset.toLong())
                    val dayTasks = periodTasks.filter { it.dateIso == date.toString() }
                    Triple(date.dayOfMonth.toString(), dayTasks.size, dayTasks.count { it.isDone })
                }
            } else {
                listOf(Triple("Today", periodTasks.size, periodTasks.count { it.isDone }))
            }
            val weekly = trend
            val maxCount = weekly.maxOfOrNull { it.second }?.coerceAtLeast(1) ?: 1
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = c.card,
                modifier = Modifier.fillMaxWidth().border(1.dp, c.ink.copy(alpha = 0.06f), RoundedCornerShape(22.dp))
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(11.dp)) {
                    Text(if (selectedPeriod == "Today") "Today" else "Activity trend", color = c.ink, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                    Text("Completed tasks across the selected period", color = c.mute, fontSize = 11.sp)
                    weekly.forEachIndexed { index, day ->
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                            Text(day.first, color = c.mute, fontSize = 10.sp, modifier = Modifier.width(30.dp))
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Box(Modifier.fillMaxWidth().height(9.dp).clip(CircleShape).background(c.paper)) {
                                    Box(Modifier.fillMaxWidth(day.second.toFloat() / maxCount).height(9.dp).clip(CircleShape).background(
                                        listOf(Color(0xFF0F9D8A), Color(0xFF4C6EF5), Color(0xFFE09B16), Color(0xFF9B5DE5), Color(0xFFE64980), Color(0xFF0891B2), Color(0xFF65A30D))[index % 7]
                                    ))
                                }
                            }
                            Text("${day.third}/${day.second}", color = c.ink, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
        if (selectedPeriod != "Today") {
            item {
            val firstMonday = periodStart.with(java.time.DayOfWeek.MONDAY)
            val lastSunday = periodEnd.with(java.time.DayOfWeek.SUNDAY)
            val weeks = ((java.time.temporal.ChronoUnit.DAYS.between(firstMonday, lastSunday) + 1) / 7).toInt()
            // Heatmap intensity represents completed tasks, not merely scheduled tasks.
            val activity = filtered.filter { it.isDone }.groupingBy { it.dateIso }.eachCount()
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = c.card,
                modifier = Modifier.fillMaxWidth().border(1.dp, c.ink.copy(alpha = 0.06f), RoundedCornerShape(22.dp))
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Activity heatmap", color = c.ink, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                    Text("Completed tasks per day.", color = c.mute, fontSize = 11.sp)
                    if (selectedPeriod == "Year") {
                        Row(
                            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            (0 until weeks).forEach { week ->
                                Column(
                                    modifier = Modifier.width(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    (0..6).forEach { day ->
                                        val date = firstMonday.plusDays((week * 7L) + day)
                                        val count = if (!date.isBefore(periodStart) && !date.isAfter(periodEnd)) activity[date.toString()] ?: 0 else 0
                                        val shade = when {
                                            count == 0 -> c.paper
                                            count == 1 -> c.lime.copy(alpha = 0.38f)
                                            count <= 3 -> c.lime.copy(alpha = 0.72f)
                                            else -> c.forest
                                        }
                                        Box(Modifier.size(14.dp).clip(CircleShape).background(shade))
                                    }
                                }
                            }
                        }
                    } else {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            (0 until weeks).forEach { week ->
                                Row(modifier = Modifier.fillMaxWidth()) {
                                    (0..6).forEach { day ->
                                        val date = firstMonday.plusDays((week * 7L) + day)
                                        val inPeriod = !date.isBefore(periodStart) && !date.isAfter(periodEnd)
                                        val count = if (inPeriod) activity[date.toString()] ?: 0 else 0
                                        val shade = when {
                                            !inPeriod -> Color.Transparent
                                            count == 0 -> c.paper
                                            count == 1 -> c.lime.copy(alpha = 0.38f)
                                            count <= 3 -> c.lime.copy(alpha = 0.72f)
                                            else -> c.forest
                                        }
                                        Box(
                                            modifier = Modifier.weight(1f).height(30.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Box(Modifier.size(22.dp).clip(CircleShape).background(shade))
                                        }
                                    }
                                }
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("Less", color = c.mute, fontSize = 10.sp)
                        listOf(c.paper, c.lime.copy(alpha = 0.38f), c.lime.copy(alpha = 0.72f), c.forest).forEach { shade ->
                            Box(Modifier.size(11.dp).clip(CircleShape).background(shade))
                        }
                        Text("More completed", color = c.mute, fontSize = 10.sp)
                    }
                }
            }
        }
        }
        if (selectedCategory == "All" && categories.size > 1) {
            item {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = c.card,
                    modifier = Modifier.fillMaxWidth().border(1.dp, c.ink.copy(alpha = 0.06f), RoundedCornerShape(22.dp))
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Progress by category", color = c.ink, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                        categories.drop(1).take(6).forEach { category ->
                            val categoryTasks = periodTasks.filter { it.category == category }
                            val categoryDone = categoryTasks.count { it.isDone }
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                    Text(category, color = c.ink, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                    Text("$categoryDone/${categoryTasks.size}", color = c.mute, fontSize = 11.sp)
                                }
                                LinearProgressIndicator(
                                    progress = { if (categoryTasks.isEmpty()) 0f else categoryDone.toFloat() / categoryTasks.size },
                                    modifier = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape),
                                    color = c.second,
                                    trackColor = c.paper
                                )
                            }
                        }
                    }
                }
            }
        }
        val pendingLogs = automationLogs.filter { it.status == "PENDING_APPROVAL" }
        if (pendingLogs.isNotEmpty()) {
            item {
                Text("Pending automation approvals", color = c.ink, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
            }
            items(pendingLogs, key = { it.id }) { log ->
                Surface(shape = RoundedCornerShape(18.dp), color = c.card, modifier = Modifier.fillMaxWidth().border(1.dp, c.ink.copy(alpha = 0.06f), RoundedCornerShape(18.dp))) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Rule ${log.ruleId}", color = c.ink, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            Text("Occurrence ${log.occurrenceKey}", color = c.mute, fontSize = 11.sp)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Reject", color = c.mute, fontWeight = FontWeight.Bold, modifier = Modifier.clickable { onDecideLog(log.id, false) })
                            Box(
                                modifier = Modifier.clip(CircleShape).background(c.forest).clickable { onDecideLog(log.id, true) }.padding(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Text("Approve", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
        }
        val ruleTasks = tasks.filter { it.automationRule != null }
        if (ruleTasks.isNotEmpty()) {
            item { Text("Automation rules", color = c.ink, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp) }
            items(ruleTasks, key = { it.id }) { t ->
                val rule = t.automationRule!!
                Surface(shape = RoundedCornerShape(18.dp), color = c.card, modifier = Modifier.fillMaxWidth().border(1.dp, c.ink.copy(alpha = 0.06f), RoundedCornerShape(18.dp))) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(t.title, color = c.ink, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            Text(rule.conditionSummary, color = c.mute, fontSize = 12.sp)
                            if (rule.invalidReferenceWarning != null) {
                                Text(rule.invalidReferenceWarning, color = Color(0xFFD9480F), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                        Switch(checked = rule.enabled, onCheckedChange = { onToggleRuleEnabled(t.id, it) })
                    }
                }
            }
        }
        if (filtered.isEmpty()) {
            item {
                Surface(shape = RoundedCornerShape(18.dp), color = c.card, modifier = Modifier.fillMaxWidth()) {
                    Text("No task occurrences for this filter.", color = c.mute, modifier = Modifier.padding(18.dp))
                }
            }
        }
    }
}

@Composable
fun PomodoroScreen(
    sessions: List<com.pushkal.productivity.ui.model.FocusSession> = emptyList(),
    activeTimer: com.pushkal.productivity.ui.model.ActiveFocusTimer? = null,
    onActiveTimerChange: (com.pushkal.productivity.ui.model.ActiveFocusTimer?) -> Unit = {},
    onSessionComplete: (com.pushkal.productivity.ui.model.FocusSession) -> Unit = {}
) {
    val c = LocalMyDayColors.current
    var tick by remember { mutableIntStateOf(0) }
    val timer = activeTimer ?: com.pushkal.productivity.ui.model.ActiveFocusTimer()
    val running = timer.isRunning && timer.endsAtEpochMillis != null
    val secondsLeft = if (running) {
        ((((timer.endsAtEpochMillis!! - System.currentTimeMillis()) / 1000L).toInt()) + (tick * 0)).coerceAtLeast(0)
    } else timer.remainingSeconds.coerceAtLeast(0)

    LaunchedEffect(running, timer.endsAtEpochMillis) {
        while (running) {
            delay(1000L)
            tick++
            val remaining = (((timer.endsAtEpochMillis!! - System.currentTimeMillis()) / 1000L).toInt()).coerceAtLeast(0)
            if (remaining == 0) {
                onSessionComplete(
                    com.pushkal.productivity.ui.model.FocusSession(
                        id = com.pushkal.productivity.data.MyDayStoreEngine.newId("focus"),
                        startedAtIso = timer.startedAtIso ?: com.pushkal.productivity.data.MyDayStoreEngine.nowIso(),
                        durationSeconds = timer.durationSeconds,
                        completedAtIso = com.pushkal.productivity.data.MyDayStoreEngine.nowIso()
                    )
                )
                break
            }
        }
    }

    val mins = secondsLeft / 60
    val secs = secondsLeft % 60
    val pct = ((timer.durationSeconds - secondsLeft).toFloat() / timer.durationSeconds.coerceAtLeast(1)) * 100f
    Column(
        modifier = Modifier.fillMaxSize().background(c.paper).padding(horizontal = 22.dp, vertical = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        Text("Focus timer", color = c.ink, fontSize = 25.sp, fontWeight = FontWeight.ExtraBold)
        Text("Protect a block of time for one thing at a time.", color = c.mute, fontSize = 13.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(15, 25, 45, 60).forEach { minutes ->
                val active = timer.durationSeconds == minutes * 60
                Box(modifier = Modifier.clip(CircleShape).background(if (active) c.forest else c.card)
                    .clickable(enabled = !running) {
                        onActiveTimerChange(com.pushkal.productivity.ui.model.ActiveFocusTimer(durationSeconds = minutes * 60, remainingSeconds = minutes * 60))
                    }.padding(horizontal = 14.dp, vertical = 9.dp)) {
                    Text("$minutes min", color = if (active) Color.White else c.ink, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
            }
        }
        Surface(shape = RoundedCornerShape(34.dp), color = c.card, modifier = Modifier.fillMaxWidth().border(1.dp, c.ink.copy(alpha = 0.06f), RoundedCornerShape(34.dp))) {
            Column(modifier = Modifier.padding(vertical = 26.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ConicProgressRing(percent = pct, color = c.lime, size = 210.dp, strokeWidth = 12.dp) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(String.format("%02d:%02d", mins, secs), color = c.ink, fontSize = 38.sp, fontWeight = FontWeight.ExtraBold)
                        Text(if (running) "FOCUS IN PROGRESS" else if (timer.startedAtIso != null) "PAUSED" else "READY WHEN YOU ARE", color = c.mute, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(modifier = Modifier.clip(CircleShape).background(c.forest).clickable {
                        if (running) {
                            val remaining = (((timer.endsAtEpochMillis!! - System.currentTimeMillis()) / 1000L).toInt()).coerceAtLeast(0)
                            onActiveTimerChange(timer.copy(isRunning = false, remainingSeconds = remaining, endsAtEpochMillis = null))
                        } else {
                            val start = timer.startedAtIso ?: com.pushkal.productivity.data.MyDayStoreEngine.nowIso()
                            onActiveTimerChange(timer.copy(
                                startedAtIso = start,
                                isRunning = true,
                                endsAtEpochMillis = System.currentTimeMillis() + timer.remainingSeconds.coerceAtLeast(0) * 1000L
                            ))
                        }
                    }.padding(horizontal = 26.dp, vertical = 13.dp)) {
                        Text(if (running) "Pause" else if (timer.startedAtIso != null) "Resume" else "Start focus", color = Color.White, fontWeight = FontWeight.ExtraBold)
                    }
                    Box(modifier = Modifier.clip(CircleShape).background(c.paper).clickable {
                        onActiveTimerChange(com.pushkal.productivity.ui.model.ActiveFocusTimer(durationSeconds = timer.durationSeconds, remainingSeconds = timer.durationSeconds))
                    }.padding(horizontal = 22.dp, vertical = 13.dp)) {
                        Text("Reset", color = c.ink, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column {
                Text("Focus history", color = c.ink, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold)
                Text("${sessions.size} completed sessions", color = c.mute, fontSize = 12.sp)
            }
            Text("${sessions.sumOf { it.durationSeconds } / 3600}h total", color = c.forest, fontWeight = FontWeight.Bold, fontSize = 13.sp)
        }
        if (sessions.isEmpty()) {
            Surface(shape = RoundedCornerShape(18.dp), color = c.card, modifier = Modifier.fillMaxWidth()) {
                Text("Your completed focus sessions will appear here.", color = c.mute, modifier = Modifier.padding(18.dp), fontSize = 13.sp)
            }
        } else sessions.takeLast(5).reversed().forEach { session ->
            Surface(shape = RoundedCornerShape(16.dp), color = c.card, modifier = Modifier.fillMaxWidth()) {
                Row(modifier = Modifier.padding(14.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column {
                        Text("${session.durationSeconds / 60} minute focus", color = c.ink, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                        Text(session.startedAtIso.take(16).replace("T", " "), color = c.mute, fontSize = 11.sp)
                    }
                    Text("Completed", color = c.second, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
fun PlanScreen(
    tasks: List<TaskItem>,
    goals: List<GoalItem>,
    occurrenceOverrides: Map<String, com.pushkal.productivity.ui.model.OccurrenceOverride> = emptyMap(),
    onAddGoal: (String, String, String) -> Unit,
    onUpdateGoal: (GoalItem) -> Unit = {},
    onDeleteGoal: (String) -> Unit = {}
) {
    val c = LocalMyDayColors.current
    fun isGoalTaskComplete(task: TaskItem): Boolean =
        task.isDone || occurrenceOverrides.values.any { it.seriesId == task.id && it.completed }
    var goalTitle by remember { mutableStateOf("") }
    var goalBucket by remember { mutableStateOf("Personal") }
    var period by remember { mutableStateOf("Weekly") }
    var goalScope by remember { mutableStateOf("Weekly") }
    val today = java.time.LocalDate.now()
    val periodStart = when (period) {
        "Weekly" -> today.minusDays((today.dayOfWeek.value - 1).toLong())
        "Monthly" -> today.withDayOfMonth(1)
        else -> today.withDayOfYear(1)
    }
    val periodEnd = when (period) {
        "Weekly" -> periodStart.plusDays(6)
        "Monthly" -> periodStart.plusMonths(1).minusDays(1)
        else -> periodStart.plusYears(1).minusDays(1)
    }
    val periodTasks = (0L..java.time.temporal.ChronoUnit.DAYS.between(periodStart, periodEnd)).flatMap { offset ->
        com.pushkal.productivity.data.MyDayStoreEngine.tasksForDate(
            com.pushkal.productivity.ui.model.MyDayStoreState(tasks = tasks, occurrenceOverrides = occurrenceOverrides),
            periodStart.plusDays(offset).toString()
        )
    }
    val periodGoals = goals.filter {
        when (period) {
            "Weekly" -> it.scope.equals("Weekly", true)
            "Monthly" -> it.scope.equals("Monthly", true)
            else -> it.scope.equals("Annual", true) || it.scope.equals("Yearly", true)
        }
    }
    var editingGoal by remember { mutableStateOf<GoalItem?>(null) }
    var deletingGoal by remember { mutableStateOf<GoalItem?>(null) }
    LazyColumn(
        modifier = Modifier.fillMaxSize().background(c.paper),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Surface(shape = RoundedCornerShape(26.dp), color = c.forest, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Text("Make progress visible", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp)
                    Text("Connect everyday tasks to the outcomes you care about.", color = Color.White.copy(alpha = 0.78f), fontSize = 12.sp)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column {
                            Text("${periodGoals.size}", color = c.lime, fontSize = 25.sp, fontWeight = FontWeight.ExtraBold)
                            Text("Goals", color = Color.White.copy(alpha = 0.8f), fontSize = 11.sp)
                        }
                        Column {
                            Text("${periodTasks.size}", color = c.lime, fontSize = 25.sp, fontWeight = FontWeight.ExtraBold)
                            Text("Tasks", color = Color.White.copy(alpha = 0.8f), fontSize = 11.sp)
                        }
                        Column {
                            Text("${periodTasks.count { it.isDone }}", color = c.lime, fontSize = 25.sp, fontWeight = FontWeight.ExtraBold)
                            Text("Completed", color = Color.White.copy(alpha = 0.8f), fontSize = 11.sp)
                        }
                    }
                }
            }
        }
        item {
            Surface(shape = RoundedCornerShape(22.dp), color = c.card, modifier = Modifier.fillMaxWidth().border(1.dp, c.ink.copy(alpha = 0.06f), RoundedCornerShape(22.dp))) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Add goal", color = c.ink, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                    OutlinedTextField(
                        value = goalTitle,
                        onValueChange = { goalTitle = it },
                        label = { Text("Goal title") },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = goalBucket, onValueChange = { goalBucket = it },
                            label = { Text("Category") }, modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp), singleLine = true
                        )
                        Column(modifier = Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(c.paper).padding(horizontal = 12.dp, vertical = 10.dp)) {
                            Text("Timeframe", color = c.mute, fontSize = 10.sp)
                            Text(goalScope, color = c.ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    Box(
                        modifier = Modifier.clip(CircleShape).background(c.forest).clickable {
                            if (goalTitle.isNotBlank() && goalBucket.isNotBlank() && goalScope.isNotBlank()) {
                                onAddGoal(goalTitle.trim(), goalBucket.trim(), goalScope.trim())
                                goalTitle = ""
                            }
                        }.padding(horizontal = 16.dp, vertical = 10.dp)
                    ) {
                        Text("Save goal", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                }
            }
        }
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("Weekly", "Monthly", "Yearly").forEach { label ->
                    val active = period == label
                    Box(Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
                        .background(if (active) c.forest else c.card)
                        .clickable { period = label; goalScope = if (label == "Yearly") "Annual" else label }
                        .padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
                        Text(label, color = if (active) Color.White else c.ink, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                }
            }
            Text("$periodStart – $periodEnd", color = c.mute, fontSize = 12.sp)
        }
        item {
            Column(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Scheduled this period", color = c.ink, fontWeight = FontWeight.ExtraBold, fontSize = 17.sp)
                if (periodTasks.isEmpty()) {
                    Text("No scheduled tasks in this period.", color = c.mute, fontSize = 12.sp)
                } else {
                    periodTasks.groupBy { it.dateIso }.toSortedMap().forEach { (date, entries) ->
                        Text(date, color = c.forest, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        entries.sortedBy { it.start }.forEach { task ->
                            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.width(4.dp).height(30.dp).background(if (task.isDone) Color(0xFF16A34A) else Color(0xFF6366F1), CircleShape))
                                Text("  ${task.title}", color = c.ink, modifier = Modifier.weight(1f), fontSize = 13.sp)
                                Text(if (task.isDone) "Done" else task.start, color = c.mute, fontSize = 11.sp)
                            }
                        }
                    }
                }
            }
        }
        if (periodGoals.isEmpty()) {
            item {
                Text("No goals for this period. Add one above.", color = c.mute, fontSize = 13.sp)
            }
        } else {
            items(periodGoals, key = { it.id }) { g ->
                SwipeToDeleteRow(modifier = Modifier.fillMaxWidth(), onDeleteRequested = { deletingGoal = g }) {
                Surface(shape = RoundedCornerShape(18.dp), color = c.card, modifier = Modifier.fillMaxWidth().border(1.dp, c.ink.copy(alpha = 0.06f), RoundedCornerShape(18.dp))) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(g.title, color = c.ink, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        Text("${g.bucket} · ${g.scope}", color = c.mute, fontSize = 12.sp)
                        val linkedTasks = tasks.filter { it.id in g.linkedTaskIds }
                        val displayedProgress = if (linkedTasks.isNotEmpty()) {
                            (linkedTasks.count(::isGoalTaskComplete) * 100 / linkedTasks.size)
                        } else g.progressPercent.coerceIn(0, 100)
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(if (linkedTasks.isNotEmpty()) "Linked tasks · ${linkedTasks.count(::isGoalTaskComplete)}/${linkedTasks.size}" else "Manual progress", color = c.mute, fontSize = 11.sp)
                            Text("$displayedProgress%", color = c.ink, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                        }
                        LinearProgressIndicator(
                            progress = { displayedProgress / 100f },
                            modifier = Modifier.fillMaxWidth().height(8.dp).clip(CircleShape),
                            color = c.second,
                            trackColor = c.paper
                        )
                        if (linkedTasks.isNotEmpty()) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                linkedTasks.take(2).forEach { linkedTask ->
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                                        Box(Modifier.size(6.dp).clip(CircleShape).background(if (linkedTask.isDone) c.second else c.mute.copy(alpha = 0.55f)))
                                        Text(
                                            linkedTask.title,
                                            color = if (linkedTask.isDone) c.mute else c.ink,
                                            fontSize = 11.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Text(if (linkedTask.isDone) "Done" else "Open", color = c.mute, fontSize = 10.sp)
                                    }
                                }
                                if (linkedTasks.size > 2) {
                                    Text("+${linkedTasks.size - 2} more linked tasks", color = c.mute, fontSize = 10.sp)
                                }
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                            Text("Edit", color = c.ink, modifier = Modifier.clickable { editingGoal = g }.padding(8.dp))
                            Text("Delete", color = c.ink, modifier = Modifier.clickable { deletingGoal = g }.padding(8.dp))
                        }
                    }
                }
                }
            }
        }
    }
    editingGoal?.let { goal ->
        var title by remember(goal.id) { mutableStateOf(goal.title) }
        var bucket by remember(goal.id) { mutableStateOf(goal.bucket) }
        var scope by remember(goal.id) { mutableStateOf(goal.scope) }
        var progress by remember(goal.id) { mutableIntStateOf(goal.progressPercent.coerceIn(0, 100)) }
        var linkedTaskIds by remember(goal.id) { mutableStateOf(goal.linkedTaskIds) }
        androidx.compose.material3.AlertDialog(
            shape = RoundedCornerShape(24.dp),
            containerColor = c.paper,
            titleContentColor = c.ink,
            textContentColor = c.mute,
            tonalElevation = 8.dp,
            onDismissRequest = { editingGoal = null },
            title = { Text("Edit goal") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(title, { title = it }, label = { Text("Title") })
                    OutlinedTextField(bucket, { bucket = it }, label = { Text("Bucket") })
                    OutlinedTextField(value = scope, onValueChange = {}, enabled = false, label = { Text("Timeframe") })
                    Text("Link tasks to calculate progress automatically", color = c.ink, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    if (tasks.isEmpty()) {
                        Text("Create tasks first, then link them to this goal.", color = c.mute, fontSize = 11.sp)
                    } else {
                        Column(modifier = Modifier.heightIn(max = 210.dp).verticalScroll(rememberScrollState())) {
                            tasks.forEach { task ->
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Checkbox(
                                        checked = task.id in linkedTaskIds,
                                        onCheckedChange = { checked ->
                                            linkedTaskIds = if (checked) linkedTaskIds + task.id else linkedTaskIds - task.id
                                        }
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(task.title, color = c.ink, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(if (task.isDone) "Completed" else task.dateIso, color = c.mute, fontSize = 10.sp)
                                    }
                                }
                            }
                        }
                    }
                    if (linkedTaskIds.isEmpty()) {
                        Text("Manual progress · $progress%", color = c.mute, fontSize = 12.sp)
                        Slider(value = progress.toFloat(), onValueChange = { progress = it.toInt() }, valueRange = 0f..100f)
                    } else {
                        val selectedTasks = tasks.filter { it.id in linkedTaskIds }
                        val automaticProgress = if (selectedTasks.isEmpty()) 0 else selectedTasks.count(::isGoalTaskComplete) * 100 / selectedTasks.size
                        Text("Automatic progress · $automaticProgress%", color = c.second, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            },
            confirmButton = { androidx.compose.material3.TextButton(enabled = title.isNotBlank(), onClick = {
                val linked = tasks.filter { it.id in linkedTaskIds }
                val resolvedProgress = if (linked.isEmpty()) progress else linked.count(::isGoalTaskComplete) * 100 / linked.size
                onUpdateGoal(goal.copy(title = title.trim(), bucket = bucket.trim(), scope = scope.trim(), progressPercent = resolvedProgress, linkedTaskIds = linkedTaskIds,
                    updatedAtIso = java.time.Instant.now().toString(), version = goal.version + 1))
                editingGoal = null
            }) { Text("Save") } },
            dismissButton = { androidx.compose.material3.TextButton(onClick = { editingGoal = null }) { Text("Cancel") } }
        )
    }
    deletingGoal?.let { goal ->
        androidx.compose.material3.AlertDialog(
            shape = RoundedCornerShape(24.dp),
            containerColor = c.paper,
            titleContentColor = c.ink,
            textContentColor = c.mute,
            tonalElevation = 8.dp,
            onDismissRequest = { deletingGoal = null },
            title = { Text("Delete goal?") },
            text = { Text(goal.title) },
            confirmButton = { androidx.compose.material3.TextButton(onClick = { onDeleteGoal(goal.id); deletingGoal = null }) { Text("Delete") } },
            dismissButton = { androidx.compose.material3.TextButton(onClick = { deletingGoal = null }) { Text("Cancel") } }
        )
    }
}
@Composable
fun DowntimeScreen(
    downtime: List<DowntimeItem>,
    movies: List<WatchlistItem>,
    books: List<BookItem>,
    onOpenPlanSheet: () -> Unit,
    onOpenMovieSheet: () -> Unit,
    onOpenBookSheet: () -> Unit,
    onToggleDowntimeDone: (String) -> Unit = {},
    onEditDowntime: (DowntimeItem) -> Unit = {},
    onCycleMovieStatus: (String) -> Unit = {},
    onCycleBookStatus: (String) -> Unit = {},
    onEditMovie: (WatchlistItem) -> Unit = {},
    onEditBook: (BookItem) -> Unit = {},
    onDeleteMovie: (String) -> Unit = {},
    onDeleteBook: (String) -> Unit = {},
    onDeleteDowntime: (String) -> Unit = {},
    onDeleteDowntimeGroup: (String, String) -> Unit = { _, _ -> }
) {
    val c = LocalMyDayColors.current
    var tab by remember { mutableStateOf(LeisureTab.DOWNTIME) }
    var search by remember { mutableStateOf("") }
    var favouritesOnly by remember { mutableStateOf(false) }
    var deleteDowntime by remember { mutableStateOf<DowntimeItem?>(null) }
    var deleteDowntimeGroup by remember { mutableStateOf<Pair<String, String>?>(null) }
    var expandedGroups by remember { mutableStateOf(emptySet<Pair<String, String>>()) }

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(c.paper),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LeisureTab.entries.forEach { t ->
                    val active = tab == t
                    Box(
                        modifier = Modifier.clip(CircleShape)
                            .background(if (active) c.forest else c.card)
                            .clickable { tab = t }
                            .padding(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        Text(t.label, color = if (active) Color.White else c.ink, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                }
            }
        }
        if (tab != LeisureTab.DOWNTIME) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = search,
                        onValueChange = { search = it },
                        label = { Text("Search") },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp)
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = favouritesOnly, onCheckedChange = { favouritesOnly = it })
                        Text("Fav", color = c.ink, fontSize = 12.sp)
                    }
                }
            }
        }
        when (tab) {
            LeisureTab.DOWNTIME -> {
                item {
                    Box(modifier = Modifier.clip(CircleShape).background(c.forest).clickable(onClick = onOpenPlanSheet).padding(horizontal = 16.dp, vertical = 10.dp)) {
                        Text("+ Plan downtime", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                }
                if (downtime.isEmpty()) {
                    item { Text("No downtime plans scheduled yet.", color = c.mute, fontSize = 13.sp) }
                } else {
                    val groups = downtime.groupBy { d ->
                        d.kind to d.name.ifBlank { d.linkedItemSnapshotTitle ?: d.kind }
                    }.toList().sortedBy { it.first.second.lowercase() }
                    items(groups, key = { (key, _) -> "${key.first}::${key.second.lowercase()}" }) { (groupKey, occurrences) ->
                        val groupTitle = groupKey.second
                        val expanded = groupKey in expandedGroups
                        val ordered = occurrences.sortedWith(compareBy<DowntimeItem> { it.dateIso }.thenBy { it.startTime })
                        val groupRoot = ordered.firstOrNull { it.recurrenceSeriesId == null && it.recurrence.type != RecurrenceType.NONE }
                            ?: ordered.first()
                        Surface(shape = RoundedCornerShape(18.dp), color = c.card, modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().clickable {
                                        expandedGroups = if (expanded) expandedGroups - groupKey else expandedGroups + groupKey
                                    },
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(groupTitle, color = c.ink, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                        Text("${occurrences.size} occurrence${if (occurrences.size == 1) "" else "s"} · ${groupKey.first}", color = c.mute, fontSize = 12.sp)
                                    }
                                    Text(if (expanded) "▴" else "▾", color = c.ink, fontSize = 20.sp)
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    TextButton(onClick = { onEditDowntime(groupRoot) }) {
                                        Text("Edit", color = c.ink, fontWeight = FontWeight.Bold)
                                    }
                                    TextButton(onClick = { deleteDowntimeGroup = groupKey }) {
                                        Text("Delete all", color = Color(0xFFE05252), fontWeight = FontWeight.Bold)
                                    }
                                }
                                if (expanded) ordered.forEach { d ->
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("${d.dateIso} · ${if (d.fullDay) "All day" else d.startTime}", color = c.ink, fontSize = 12.sp)
                                            if (d.recurrenceSeriesId != null || d.recurrence.type != RecurrenceType.NONE) {
                                                Text("Repeating session", color = c.mute, fontSize = 10.sp)
                                            }
                                        }
                                        TextButton(onClick = { onEditDowntime(d) }) { Text("Edit", color = c.ink) }
                                        Checkbox(checked = d.isDone, onCheckedChange = { onToggleDowntimeDone(d.id) })
                                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete occurrence", tint = c.mute, modifier = Modifier.clickable { deleteDowntime = d }.padding(start = 4.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
            LeisureTab.MOVIES -> {
                item {
                    Box(modifier = Modifier.clip(CircleShape).background(c.forest).clickable(onClick = onOpenMovieSheet).padding(horizontal = 16.dp, vertical = 10.dp)) {
                        Text("+ Add movie or show", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                }
                val q = search.trim().lowercase()
                val filtered = movies.filter { m ->
                    (!favouritesOnly || m.favourite) &&
                        (q.isBlank() || listOf(m.title, m.genre, m.year, m.notes).any { it.lowercase().contains(q) })
                }
                if (filtered.isEmpty()) {
                    item { Text("No movies match your filters.", color = c.mute, fontSize = 13.sp) }
                } else {
                    items(filtered, key = { it.id }) { m ->
                        SwipeToDeleteRow(modifier = Modifier.fillMaxWidth(), onDeleteRequested = { onDeleteMovie(m.id) }) {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = c.card,
                                modifier = Modifier.fillMaxWidth().clickable { onCycleMovieStatus(m.id) }
                            ) {
                                Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(m.title, color = c.ink, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                        Text("${m.mediaType} · ${m.status}${if (m.finishedAtIso != null) " · Finished" else ""}", color = c.mute, fontSize = 12.sp)
                                    }
                                    Text("Edit", color = c.second, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clickable { onEditMovie(m) }.padding(horizontal = 6.dp))
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete", tint = c.mute, modifier = Modifier.clickable { onDeleteMovie(m.id) })
                                }
                            }
                        }
                    }
                }
            }
            LeisureTab.BOOKS -> {
                item {
                    Box(modifier = Modifier.clip(CircleShape).background(c.forest).clickable(onClick = onOpenBookSheet).padding(horizontal = 16.dp, vertical = 10.dp)) {
                        Text("+ Add book", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                }
                val q = search.trim().lowercase()
                val filtered = books.filter { b ->
                    (!favouritesOnly || b.favourite) &&
                        (q.isBlank() || listOf(b.title, b.author, b.genre, b.year, b.notes).any { it.lowercase().contains(q) })
                }
                if (filtered.isEmpty()) {
                    item { Text("No books match your filters.", color = c.mute, fontSize = 13.sp) }
                } else {
                    items(filtered, key = { it.id }) { b ->
                        SwipeToDeleteRow(modifier = Modifier.fillMaxWidth(), onDeleteRequested = { onDeleteBook(b.id) }) {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = c.card,
                                modifier = Modifier.fillMaxWidth().clickable { onCycleBookStatus(b.id) }
                            ) {
                                Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(b.title, color = c.ink, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                        Text("${b.author.ifBlank { "Author" }} · ${b.status}${if (b.finishedAtIso != null) " · Finished" else ""}", color = c.mute, fontSize = 12.sp)
                                    }
                                    Text("Edit", color = c.second, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clickable { onEditBook(b) }.padding(horizontal = 6.dp))
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete", tint = c.mute, modifier = Modifier.clickable { onDeleteBook(b.id) })
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    deleteDowntime?.let { item ->
        AlertDialog(
            shape = RoundedCornerShape(24.dp),
            containerColor = c.paper,
            titleContentColor = c.ink,
            textContentColor = c.mute,
            tonalElevation = 8.dp,
            onDismissRequest = { deleteDowntime = null },
            title = { Text("Delete downtime plan?") },
            text = { Text(item.name.ifBlank { item.kind }) },
            confirmButton = { TextButton(onClick = { onDeleteDowntime(item.id); deleteDowntime = null }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { deleteDowntime = null }) { Text("Cancel") } }
        )
    }
    deleteDowntimeGroup?.let { (kind, name) ->
        AlertDialog(
            shape = RoundedCornerShape(24.dp),
            containerColor = c.paper,
            titleContentColor = c.ink,
            textContentColor = c.mute,
            tonalElevation = 8.dp,
            onDismissRequest = { deleteDowntimeGroup = null },
            title = { Text("Delete all occurrences?") },
            text = { Text("This will permanently delete every downtime entry grouped under \"$name\". This cannot be undone.") },
            confirmButton = {
                TextButton(onClick = { onDeleteDowntimeGroup(kind, name); deleteDowntimeGroup = null }) {
                    Text("Delete all", color = Color(0xFFE05252))
                }
            },
            dismissButton = { TextButton(onClick = { deleteDowntimeGroup = null }) { Text("Cancel") } }
        )
    }
}

@Composable
fun EventsScreen(
    events: List<EventItem>,
    onAddEvent: (String, String, String, Boolean) -> Unit,
    onUpdateEvent: (EventItem) -> Unit = {},
    onDeleteEvent: (String) -> Unit = {}
) {
    val c = LocalMyDayColors.current
    var kind by remember { mutableStateOf("Birthday") }
    var name by remember { mutableStateOf("") }
    var date by remember { mutableStateOf(java.time.LocalDate.now().toString()) }
    var annual by remember { mutableStateOf(true) }
    var editingEvent by remember { mutableStateOf<EventItem?>(null) }
    var editReminderEnabled by remember(editingEvent?.id) { mutableStateOf(editingEvent?.reminderEnabled ?: true) }
    var editReminderTime by remember(editingEvent?.id) { mutableStateOf(editingEvent?.reminderTime24 ?: "09:00") }
    var pickingEventTime by remember(editingEvent?.id) { mutableStateOf(false) }
    var editAnnual by remember(editingEvent?.id) { mutableStateOf(editingEvent?.annual ?: true) }
    var editName by remember(editingEvent?.id) { mutableStateOf(editingEvent?.name.orEmpty()) }
    var editDate by remember(editingEvent?.id) { mutableStateOf(editingEvent?.dateIso.orEmpty()) }
    var deleteEvent by remember { mutableStateOf<EventItem?>(null) }

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(c.paper),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Surface(shape = RoundedCornerShape(22.dp), color = c.card, modifier = Modifier.fillMaxWidth().border(1.dp, c.ink.copy(alpha = 0.06f), RoundedCornerShape(22.dp))) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Add special date", color = c.ink, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("Birthday", "Anniversary").forEach { k ->
                            val active = kind == k
                            Box(modifier = Modifier.clip(CircleShape).background(if (active) c.forest else c.paper).clickable { kind = k }.padding(horizontal = 12.dp, vertical = 6.dp)) {
                                Text(k, color = if (active) Color.White else c.ink, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Person or event name") }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp))
                    OutlinedTextField(value = date, onValueChange = { date = it }, label = { Text("Date (YYYY-MM-DD)") }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = annual, onCheckedChange = { annual = it })
                        Text("Repeat every year", color = c.ink, fontSize = 13.sp)
                    }
                    Box(modifier = Modifier.clip(CircleShape).background(c.forest).clickable {
                        if (name.isNotBlank() && runCatching { java.time.LocalDate.parse(date.trim()) }.isSuccess) {
                            onAddEvent(kind, name.trim(), date.trim(), annual)
                            name = ""
                        }
                    }.padding(horizontal = 16.dp, vertical = 10.dp)) {
                        Text("Save event", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                }
            }
        }
        if (events.isEmpty()) item { Text("No special dates saved.", color = c.mute, fontSize = 13.sp) }
        else items(events, key = { it.id }) { ev ->
            SwipeToDeleteRow(modifier = Modifier.fillMaxWidth(), onDeleteRequested = { deleteEvent = ev }) {
            Surface(shape = RoundedCornerShape(18.dp), color = c.card, modifier = Modifier.fillMaxWidth().border(1.dp, c.ink.copy(alpha = 0.06f), RoundedCornerShape(18.dp))) {
                Row(modifier = Modifier.padding(14.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("${ev.name}'s ${ev.kind}", color = c.ink, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        Text("${ev.dateIso} · ${if (ev.annual) "Every year" else "One-time"} · Reminder ${ev.reminderTime24}", color = c.mute, fontSize = 12.sp)
                    }
                    TextButton(onClick = { editingEvent = ev; editName = ev.name; editDate = ev.dateIso; editAnnual = ev.annual }) { Text("Edit") }
                    TextButton(onClick = { deleteEvent = ev }) { Text("Delete", color = c.mute) }
                }
            }
            }
        }
    }
    if (pickingEventTime) {
        com.pushkal.productivity.ui.components.StartTimePickerDialog(
            title = "Event notification time", initialTime24 = editReminderTime,
            onDismiss = { pickingEventTime = false },
            onSelectTime24 = { editReminderTime = it; pickingEventTime = false }
        )
    }
    editingEvent?.let { target ->
        AlertDialog(
            shape = RoundedCornerShape(24.dp),
            containerColor = c.paper,
            titleContentColor = c.ink,
            textContentColor = c.mute,
            tonalElevation = 8.dp,
            onDismissRequest = { editingEvent = null },
            title = { Text("Edit special date") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = editName, onValueChange = { editName = it }, label = { Text("Name") })
                    OutlinedTextField(value = editDate, onValueChange = { editDate = it }, label = { Text("Date (YYYY-MM-DD)") })
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = editReminderEnabled, onCheckedChange = { editReminderEnabled = it })
                        Text("Notify me", color = c.ink)
                    }
                    if (editReminderEnabled) {
                        TextButton(onClick = { pickingEventTime = true }) { Text("Notification time · $editReminderTime", color = c.forest) }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = editAnnual, onCheckedChange = { editAnnual = it })
                        Text("Repeat every year", color = c.ink, fontSize = 13.sp)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (editName.isNotBlank() && runCatching { java.time.LocalDate.parse(editDate.trim()) }.isSuccess) {
                        onUpdateEvent(target.copy(name = editName.trim(), dateIso = editDate.trim(), annual = editAnnual, reminderEnabled = editReminderEnabled, reminderTime24 = editReminderTime, updatedAtIso = com.pushkal.productivity.data.MyDayStoreEngine.nowIso(), version = target.version + 1))
                        editingEvent = null
                    }
                }) { Text("Save", color = c.forest) }
            },
            dismissButton = { TextButton(onClick = { editingEvent = null }) { Text("Cancel", color = c.mute) } }
        )
    }
    deleteEvent?.let { target ->
        AlertDialog(
            shape = RoundedCornerShape(24.dp),
            containerColor = c.paper,
            titleContentColor = c.ink,
            textContentColor = c.mute,
            tonalElevation = 8.dp,
            onDismissRequest = { deleteEvent = null },
            title = { Text("Delete special date?") },
            text = { Text("This will also remove its scheduled reminder.") },
            confirmButton = { TextButton(onClick = { onDeleteEvent(target.id); deleteEvent = null }) { Text("Delete", color = Color(0xFFE05252)) } },
            dismissButton = { TextButton(onClick = { deleteEvent = null }) { Text("Cancel", color = c.mute) } }
        )
    }
}

@Composable
fun SettingsScreen(
    lightThemeIndex: Int,
    darkThemeIndex: Int,
    colourMode: String,
    userName: String,
    preferences: AppPreferences = AppPreferences(),
    pendingSyncCount: Int = 0,
    onSelectLightTheme: (Int) -> Unit,
    onSelectDarkTheme: (Int) -> Unit,
    onChangeColourMode: (String) -> Unit,
    onChangeUserName: (String) -> Unit,
    onDefaultEventReminderTime: (String) -> Unit = {},
    onDayScheduleChange: (String, String) -> Unit = { _, _ -> },
    onSelectHolidayRegion: (String) -> Unit = {},
    onSelectHolidayRegions: (List<String>) -> Unit = {},
    onAddCustomHoliday: (String, String) -> Unit,
    onToggleAppLock: (Boolean) -> Unit = {},
    onImportWorkbookDemo: () -> Unit = {},
    onPickImportWorkbook: () -> Unit = {},
    onPickExportWorkbook: () -> Unit = {},
    onChooseSyncWorkbook: () -> Unit = {},
    onToggleWorkbookAutoSync: (Boolean) -> Unit = {},
    onSyncWorkbookNow: () -> Unit = {}
) {
    val c = LocalMyDayColors.current
    var holDate by remember { mutableStateOf(java.time.LocalDate.now().toString()) }
    var holName by remember { mutableStateOf("") }
    var selectedRegions by remember(preferences.regionCodes, preferences.regionCode) {
        mutableStateOf(preferences.regionCodes.orEmpty().ifEmpty { listOf(preferences.regionCode) })
    }

    var pickingSchedule by remember { mutableStateOf(false) }
    var pickingScheduleStart by remember { mutableStateOf(false) }
    var pickingScheduleEnd by remember { mutableStateOf(false) }
    var scheduleStart by remember { mutableStateOf(preferences.dayStartTime) }
    var scheduleEnd by remember { mutableStateOf(preferences.dayEndTime) }
    if (pickingSchedule) {
        AlertDialog(
            onDismissRequest = { pickingSchedule = false },
            containerColor = c.paper, titleContentColor = c.ink, textContentColor = c.mute,
            shape = RoundedCornerShape(24.dp),
            title = { Text("Daily time schedule", fontWeight = FontWeight.ExtraBold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Set the visible timeline window. An end earlier than the start continues into the next day.", color = c.mute)
                    Text("Day starts · $scheduleStart", color = c.ink, modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(c.card).clickable { pickingScheduleStart = true }.padding(14.dp))
                    Text("Day ends · $scheduleEnd", color = c.ink, modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(c.card).clickable { pickingScheduleEnd = true }.padding(14.dp))
                }
            },
            confirmButton = { TextButton(onClick = { onDayScheduleChange(scheduleStart, scheduleEnd); pickingSchedule = false }) { Text("Save", color = c.forest) } },
            dismissButton = { TextButton(onClick = { pickingSchedule = false }) { Text("Cancel", color = c.mute) } }
        )
        if (pickingScheduleStart) com.pushkal.productivity.ui.components.StartTimePickerDialog(title = "Day starts", initialTime24 = scheduleStart, onDismiss = { pickingScheduleStart = false }, onSelectTime24 = { scheduleStart = it; pickingScheduleStart = false })
        if (pickingScheduleEnd) com.pushkal.productivity.ui.components.StartTimePickerDialog(title = "Day ends", initialTime24 = scheduleEnd, onDismiss = { pickingScheduleEnd = false }, onSelectTime24 = { scheduleEnd = it; pickingScheduleEnd = false })
    }
    var pickingReminderTime by remember { mutableStateOf(false) }
    if (pickingReminderTime) {
        com.pushkal.productivity.ui.components.StartTimePickerDialog(
            title = "Default event notification time",
            initialTime24 = preferences.defaultEventReminderTime,
            onDismiss = { pickingReminderTime = false },
            onSelectTime24 = { onDefaultEventReminderTime(it); pickingReminderTime = false }
        )
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize().background(c.paper),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(c.card)
                    .clickable { scheduleStart = preferences.dayStartTime; scheduleEnd = preferences.dayEndTime; pickingSchedule = true }.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("Daily time schedule", color = c.ink, fontWeight = FontWeight.Bold)
                    Text("${preferences.dayStartTime} – ${preferences.dayEndTime}", color = c.mute, fontSize = 12.sp)
                }
            }
        }
        item {
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(c.card)
                    .clickable { pickingReminderTime = true }.padding(16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("Event notification time", color = c.ink, fontWeight = FontWeight.Bold)
                    Text("Default for newly created events", color = c.mute, fontSize = 12.sp)
                }
                Text(preferences.defaultEventReminderTime, color = c.forest, fontWeight = FontWeight.ExtraBold)
            }
        }
        item {
            Surface(shape = RoundedCornerShape(22.dp), color = c.card, modifier = Modifier.fillMaxWidth().border(1.dp, c.ink.copy(alpha = 0.06f), RoundedCornerShape(22.dp))) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Appearance & theme", color = c.ink, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                    Text("Light mode theme", color = c.ink, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(MyDayThemes.size) { idx ->
                            val preset = MyDayThemes[idx]
                            val active = idx == lightThemeIndex
                            val presetColor = remember(preset.primaryHex) { Color(android.graphics.Color.parseColor(preset.primaryHex)) }
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(5.dp),
                                modifier = Modifier.clip(RoundedCornerShape(14.dp))
                                    .background(if (active) c.forest.copy(alpha = 0.10f) else c.card)
                                    .border(if (active) 2.dp else 1.dp, if (active) c.forest else c.ink.copy(alpha = 0.08f), RoundedCornerShape(14.dp))
                                    .clickable { onSelectLightTheme(idx) }
                                    .padding(horizontal = 11.dp, vertical = 9.dp)
                            ) {
                                Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                    listOf(presetColor, Color(android.graphics.Color.parseColor(preset.secondaryHex)), Color(android.graphics.Color.parseColor(preset.accentHex))).forEach { swatch ->
                                        Box(Modifier.size(13.dp).clip(CircleShape).background(swatch))
                                    }
                                }
                                Text(preset.name, color = c.ink, fontSize = 11.sp, fontWeight = if (active) FontWeight.ExtraBold else FontWeight.Medium)
                            }
                        }
                    }
                    Text("Dark mode theme", color = c.ink, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(MyDayThemes.size) { idx ->
                            val preset = MyDayThemes[idx]
                            val active = idx == darkThemeIndex
                            val presetColor = remember(preset.primaryHex) { Color(android.graphics.Color.parseColor(preset.primaryHex)) }
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(5.dp),
                                modifier = Modifier.clip(RoundedCornerShape(14.dp))
                                    .background(if (active) c.forest.copy(alpha = 0.10f) else c.card)
                                    .border(if (active) 2.dp else 1.dp, if (active) c.forest else c.ink.copy(alpha = 0.08f), RoundedCornerShape(14.dp))
                                    .clickable { onSelectDarkTheme(idx) }
                                    .padding(horizontal = 11.dp, vertical = 9.dp)
                            ) {
                                Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                    listOf(presetColor, Color(android.graphics.Color.parseColor(preset.secondaryHex)), Color(android.graphics.Color.parseColor(preset.accentHex))).forEach { swatch ->
                                        Box(Modifier.size(13.dp).clip(CircleShape).background(swatch))
                                    }
                                }
                                Text(preset.name, color = c.ink, fontSize = 11.sp, fontWeight = if (active) FontWeight.ExtraBold else FontWeight.Medium)
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("system" to "System", "light" to "Light", "dark" to "Dark").forEach { (mode, label) ->
                            val active = colourMode == mode
                            Box(modifier = Modifier.clip(CircleShape).background(if (active) c.forest else c.card)
                                .border(1.dp, if (active) c.forest else c.ink.copy(alpha = 0.08f), CircleShape)
                                .clickable { onChangeColourMode(mode) }.padding(horizontal = 14.dp, vertical = 8.dp)) {
                                Text(label, color = if (active) Color.White else c.ink, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                    OutlinedTextField(value = userName, onValueChange = onChangeUserName, label = { Text("Display name") }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp))
                }
            }
        }
        item {
            Surface(shape = RoundedCornerShape(22.dp), color = c.card, modifier = Modifier.fillMaxWidth().border(1.dp, c.ink.copy(alpha = 0.06f), RoundedCornerShape(22.dp))) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.Lock, contentDescription = null, tint = c.forest)
                            Text("Biometric app lock", color = c.ink, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        }
                        Switch(checked = preferences.appLockEnabled, onCheckedChange = onToggleAppLock)
                    }
                    HorizontalDivider(color = c.paper)
                    Text("Workbook: ${preferences.workbookName}", color = c.ink, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    Text("Queued sync changes: $pendingSyncCount", color = c.mute, fontSize = 12.sp)
                    Text(
                        if (preferences.workbookUri.isNullOrBlank()) "No Excel workbook selected."
                        else if (preferences.workbookAutoSyncEnabled) "Excel file selected. Changes are written automatically; periodic backup is also enabled."
                        else "Excel file selected. Automatic writing is paused.",
                        color = c.mute,
                        fontSize = 11.sp
                    )
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Text("Automatically save changes to Excel", color = c.ink, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        Switch(
                            checked = preferences.workbookAutoSyncEnabled,
                            enabled = !preferences.workbookUri.isNullOrBlank(),
                            onCheckedChange = onToggleWorkbookAutoSync
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(modifier = Modifier.clip(CircleShape).background(c.forest).clickable(onClick = onChooseSyncWorkbook).padding(horizontal = 14.dp, vertical = 10.dp)) {
                            Text("Select local Excel file", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                        Box(modifier = Modifier.clip(CircleShape).background(c.paper).clickable(onClick = onSyncWorkbookNow).padding(horizontal = 14.dp, vertical = 10.dp)) {
                            Text("Sync now", color = c.ink, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                    }
                    Text("This uses an .xlsx workbook selected from device storage; there is no Google Drive integration. App changes are saved to the workbook automatically. After editing the workbook in Excel, import it before making more app changes so the next auto-save does not replace those Excel edits. Keep edited dates in YYYY-MM-DD format.", color = c.mute, fontSize = 11.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(modifier = Modifier.clip(CircleShape).background(c.forest).clickable(onClick = onPickImportWorkbook).padding(horizontal = 14.dp, vertical = 10.dp)) {
                            Text("Import .xlsx/.csv", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                        Box(modifier = Modifier.clip(CircleShape).background(c.paper).clickable(onClick = onPickExportWorkbook).padding(horizontal = 14.dp, vertical = 10.dp)) {
                            Text("Export workbook", color = c.ink, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                    }
                }
            }
        }
        item {
            Surface(shape = RoundedCornerShape(22.dp), color = c.card, modifier = Modifier.fillMaxWidth().border(1.dp, c.ink.copy(alpha = 0.06f), RoundedCornerShape(22.dp))) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Holiday region (auto-sync)", color = c.ink, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                    Text(
                        text = "Selecting a region automatically adds public & national holidays for that region while keeping your personal holidays.",
                        color = c.mute,
                        fontSize = 12.sp
                    )
                    Text("Select one or more countries", color = c.mute, fontSize = 11.sp)
                    androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(com.pushkal.productivity.data.RegionHolidays.SupportedRegions.size) { idx ->
                            val reg = com.pushkal.productivity.data.RegionHolidays.SupportedRegions[idx]
                            val active = reg.code in selectedRegions
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(if (active) c.forest else c.paper)
                                    .border(1.dp, if (active) c.forest else c.ink.copy(alpha = 0.12f), CircleShape)
                                    .clickable {
                                        selectedRegions = if (active) {
                                            (selectedRegions - reg.code).ifEmpty { listOf(reg.code) }
                                        } else selectedRegions + reg.code
                                        onSelectHolidayRegions(selectedRegions)
                                    }
                                    .padding(horizontal = 12.dp, vertical = 7.dp)
                            ) {
                                Text(
                                    text = "${if (active) "✓ " else ""}${reg.code} · ${reg.label}",
                                    color = if (active) Color.White else c.ink,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        }
        item {
            Surface(shape = RoundedCornerShape(22.dp), color = c.card, modifier = Modifier.fillMaxWidth().border(1.dp, c.ink.copy(alpha = 0.06f), RoundedCornerShape(22.dp))) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Add personal holiday", color = c.ink, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                    OutlinedTextField(value = holDate, onValueChange = { holDate = it }, label = { Text("Date (YYYY-MM-DD)") }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp))
                    OutlinedTextField(value = holName, onValueChange = { holName = it }, label = { Text("Holiday name") }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp))
                    Box(modifier = Modifier.clip(CircleShape).background(c.forest).clickable {
                        if (holName.isNotBlank() && holDate.length >= 10) {
                            onAddCustomHoliday(holDate.trim(), holName.trim())
                            holName = ""
                        }
                    }.padding(horizontal = 16.dp, vertical = 10.dp)) {
                        Text("Add holiday", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                }
            }
        }
    }
}

@Composable
fun AddBookDialog(
    onDismiss: () -> Unit,
    onSave: (BookItem) -> Unit
) {
    val c = LocalMyDayColors.current
    var title by remember { mutableStateOf("") }
    var author by remember { mutableStateOf("") }
    var genre by remember { mutableStateOf("Fiction") }
    var year by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("To Read") }
    var favourite by remember { mutableStateOf(false) }
    var notes by remember { mutableStateOf("") }
    var titleError by remember { mutableStateOf<String?>(null) }

    val statuses = listOf("To Read", "Currently Reading", "Completed")

    AlertDialog(
            shape = RoundedCornerShape(24.dp),
            containerColor = c.paper,
            titleContentColor = c.ink,
            textContentColor = c.mute,
            tonalElevation = 8.dp,
        onDismissRequest = onDismiss,
        title = { Text("Add book", fontWeight = FontWeight.ExtraBold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it; titleError = null },
                    label = { Text("Title *") },
                    isError = titleError != null,
                    supportingText = { if (titleError != null) Text(titleError!!) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = author,
                    onValueChange = { author = it },
                    label = { Text("Author") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = genre,
                        onValueChange = { genre = it },
                        label = { Text("Genre") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = year,
                        onValueChange = { year = it },
                        label = { Text("Year") },
                        singleLine = true,
                        modifier = Modifier.weight(0.7f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    statuses.forEach { st ->
                        val active = status == st
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(if (active) c.forest else c.paper)
                                .clickable { status = st }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text(st, color = if (active) Color.White else c.ink, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = favourite, onCheckedChange = { favourite = it })
                    Text("Favourite", color = c.ink, fontSize = 13.sp)
                }
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Notes") },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val trimmed = title.trim()
                if (trimmed.isEmpty()) {
                    titleError = "Book title is required."
                    return@TextButton
                }
                onSave(
                    BookItem(
                        id = com.pushkal.productivity.data.MyDayStoreEngine.newId("book"),
                        title = trimmed,
                        author = author.trim(),
                        genre = genre.trim().ifBlank { "General" },
                        status = status,
                        favourite = favourite,
                        year = year.trim(),
                        notes = notes.trim()
                    )
                )
            }) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun EditMovieDialog(
    movie: WatchlistItem,
    onDismiss: () -> Unit,
    onSave: (WatchlistItem) -> Unit
) {
    val c = LocalMyDayColors.current
    var title by remember(movie) { mutableStateOf(movie.title) }
    var genre by remember(movie) { mutableStateOf(movie.genre) }
    var year by remember(movie) { mutableStateOf(movie.year) }
    var mediaType by remember(movie) { mutableStateOf(movie.mediaType) }
    var status by remember(movie) { mutableStateOf(movie.status) }
    var favourite by remember(movie) { mutableStateOf(movie.favourite) }
    var notes by remember(movie) { mutableStateOf(movie.notes) }
    val statuses = listOf("To Watch", "Watching", "Watched")

    AlertDialog(
            shape = RoundedCornerShape(24.dp),
            containerColor = c.paper,
            titleContentColor = c.ink,
            textContentColor = c.mute,
            tonalElevation = 8.dp,
        onDismissRequest = onDismiss,
        title = { Text("Edit movie or show", fontWeight = FontWeight.ExtraBold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Title *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = genre, onValueChange = { genre = it }, label = { Text("Genre") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = year, onValueChange = { year = it }, label = { Text("Year") }, singleLine = true, modifier = Modifier.weight(0.7f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("Movie", "TV show").forEach { type ->
                        val active = mediaType == type
                        Box(
                            modifier = Modifier.clip(CircleShape).background(if (active) c.forest else c.paper)
                                .clickable { mediaType = type }.padding(horizontal = 12.dp, vertical = 7.dp)
                        ) { Text(type, color = if (active) Color.White else c.ink, fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    statuses.forEach { st ->
                        val active = status == st
                        Box(
                            modifier = Modifier.clip(CircleShape).background(if (active) c.forest else c.paper).clickable { status = st }.padding(horizontal = 10.dp, vertical = 6.dp)
                        ) { Text(st, color = if (active) Color.White else c.ink, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = favourite, onCheckedChange = { favourite = it })
                    Text("Favourite", color = c.ink, fontSize = 13.sp)
                }
                OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Notes") }, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (title.isNotBlank()) {
                    onSave(movie.copy(title = title.trim(), mediaType = mediaType, genre = genre.trim(), year = year.trim(), status = status, favourite = favourite, notes = notes.trim()))
                }
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
fun EditBookDialog(
    book: BookItem,
    onDismiss: () -> Unit,
    onSave: (BookItem) -> Unit
) {
    val c = LocalMyDayColors.current
    var title by remember(book) { mutableStateOf(book.title) }
    var author by remember(book) { mutableStateOf(book.author) }
    var genre by remember(book) { mutableStateOf(book.genre) }
    var year by remember(book) { mutableStateOf(book.year) }
    var status by remember(book) { mutableStateOf(book.status) }
    var favourite by remember(book) { mutableStateOf(book.favourite) }
    var notes by remember(book) { mutableStateOf(book.notes) }
    val statuses = listOf("To Read", "Currently Reading", "Completed")

    AlertDialog(
            shape = RoundedCornerShape(24.dp),
            containerColor = c.paper,
            titleContentColor = c.ink,
            textContentColor = c.mute,
            tonalElevation = 8.dp,
        onDismissRequest = onDismiss,
        title = { Text("Edit book", fontWeight = FontWeight.ExtraBold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Title *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = author, onValueChange = { author = it }, label = { Text("Author") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = genre, onValueChange = { genre = it }, label = { Text("Genre") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = year, onValueChange = { year = it }, label = { Text("Year") }, singleLine = true, modifier = Modifier.weight(0.7f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    statuses.forEach { st ->
                        val active = status == st
                        Box(
                            modifier = Modifier.clip(CircleShape).background(if (active) c.forest else c.paper).clickable { status = st }.padding(horizontal = 10.dp, vertical = 6.dp)
                        ) { Text(st, color = if (active) Color.White else c.ink, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = favourite, onCheckedChange = { favourite = it })
                    Text("Favourite", color = c.ink, fontSize = 13.sp)
                }
                OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Notes") }, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (title.isNotBlank()) {
                    onSave(book.copy(title = title.trim(), author = author.trim(), genre = genre.trim(), year = year.trim(), status = status, favourite = favourite, notes = notes.trim()))
                }
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
fun NotificationsScreen(
    tasks: List<TaskItem>,
    events: List<EventItem>,
    automationLogs: List<AutomationLogEntry>,
    preferences: AppPreferences,
    onRequestPermission: () -> Unit,
    onToggleTaskReminder: (String, Boolean) -> Unit,
    onToggleEventReminder: (String, Boolean) -> Unit,
    onDecideAutomationLog: (String, Boolean) -> Unit,
    onOpenTaskById: (String) -> Unit
) {
    val c = LocalMyDayColors.current
    val reminderTasks = tasks.filter { it.reminderEnabled || it.reminderLabel != "Off" }
    val pendingApprovals = automationLogs.filter { it.status == "PENDING_APPROVAL" }

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(c.paper),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Surface(shape = RoundedCornerShape(22.dp), color = c.card, modifier = Modifier.fillMaxWidth().border(1.dp, c.ink.copy(alpha = 0.06f), RoundedCornerShape(22.dp))) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Notification permission", color = c.ink, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                            Text(
                                text = if (preferences.notificationsPermissionGranted) "Allowed · Reminders active" else "Not granted · Local schedules still saved",
                                color = c.mute,
                                fontSize = 12.sp
                            )
                        }
                        if (!preferences.notificationsPermissionGranted) {
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(c.forest)
                                    .clickable(onClick = onRequestPermission)
                                    .padding(horizontal = 14.dp, vertical = 8.dp)
                            ) {
                                Text("Enable", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
        }

        if (pendingApprovals.isNotEmpty()) {
            item { Text("Pending automation approvals", color = c.ink, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp) }
            items(pendingApprovals, key = { it.id }) { log ->
                Surface(shape = RoundedCornerShape(18.dp), color = c.card, modifier = Modifier.fillMaxWidth().border(1.dp, c.ink.copy(alpha = 0.06f), RoundedCornerShape(18.dp))) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Rule ${log.ruleId}", color = c.ink, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            Text("Occurrence ${log.occurrenceKey}", color = c.mute, fontSize = 11.sp)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Reject", color = c.mute, fontWeight = FontWeight.Bold, modifier = Modifier.clickable { onDecideAutomationLog(log.id, false) })
                            Box(
                                modifier = Modifier.clip(CircleShape).background(c.forest).clickable { onDecideAutomationLog(log.id, true) }.padding(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Text("Approve", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
        }

        item { Text("Scheduled task reminders", color = c.ink, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp) }
        if (reminderTasks.isEmpty()) {
            item {
                Surface(shape = RoundedCornerShape(18.dp), color = c.card, modifier = Modifier.fillMaxWidth().border(1.dp, c.ink.copy(alpha = 0.06f), RoundedCornerShape(18.dp))) {
                    Text("No task reminders configured yet.", color = c.mute, fontSize = 13.sp, modifier = Modifier.padding(14.dp))
                }
            }
        } else {
            items(reminderTasks, key = { it.id }) { task ->
                Surface(shape = RoundedCornerShape(18.dp), color = c.card, modifier = Modifier.fillMaxWidth().border(1.dp, c.ink.copy(alpha = 0.06f), RoundedCornerShape(18.dp))) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).clickable { onOpenTaskById(task.id) }) {
                            Text(task.title, color = c.ink, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            Text("${task.dateIso} · ${task.start} · ${task.reminderLabel}", color = c.mute, fontSize = 12.sp)
                        }
                        Switch(
                            checked = task.reminderEnabled,
                            onCheckedChange = { onToggleTaskReminder(task.id, it) }
                        )
                    }
                }
            }
        }

        item { Text("Special date reminders", color = c.ink, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp) }
        if (events.isEmpty()) {
            item {
                Surface(shape = RoundedCornerShape(18.dp), color = c.card, modifier = Modifier.fillMaxWidth().border(1.dp, c.ink.copy(alpha = 0.06f), RoundedCornerShape(18.dp))) {
                    Text("No special dates with reminders.", color = c.mute, fontSize = 13.sp, modifier = Modifier.padding(14.dp))
                }
            }
        } else {
            items(events, key = { it.id }) { ev ->
                Surface(shape = RoundedCornerShape(18.dp), color = c.card, modifier = Modifier.fillMaxWidth().border(1.dp, c.ink.copy(alpha = 0.06f), RoundedCornerShape(18.dp))) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${ev.name}'s ${ev.kind}", color = c.ink, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            Text("${ev.dateIso} · ${ev.reminderTime24}", color = c.mute, fontSize = 12.sp)
                        }
                        Switch(
                            checked = ev.reminderEnabled,
                            onCheckedChange = { onToggleEventReminder(ev.id, it) }
                        )
                    }
                }
            }
        }
    }
}

