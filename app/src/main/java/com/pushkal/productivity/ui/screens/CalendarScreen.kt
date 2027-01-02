package com.pushkal.productivity.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pushkal.productivity.ui.components.categoryColor
import com.pushkal.productivity.ui.model.EventItem
import com.pushkal.productivity.ui.model.HolidayItem
import com.pushkal.productivity.ui.model.TaskItem
import com.pushkal.productivity.ui.theme.LocalMyDayColors
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.abs

@Composable
fun CalendarScreen(
    selectedDateIso: String,
    dayNote: String = "",
    onDayNoteChange: (String) -> Unit = {},
    tasksForDate: (String) -> List<TaskItem>,
    holidayItems: List<HolidayItem>,
    events: List<EventItem>,
    onSelectDate: (String) -> Unit,
    onOpenDay: (String) -> Unit,
    onOpenTask: (TaskItem) -> Unit,
    onRequestDeleteTask: (TaskItem) -> Unit,
    onOpenMarkHolidays: () -> Unit
) {
    val c = LocalMyDayColors.current
    var mode by remember { mutableStateOf("Month") }
    val selectedDate = remember(selectedDateIso) { LocalDate.parse(selectedDateIso) }
    var currentMonth by remember { mutableStateOf(YearMonth.from(LocalDate.now())) }
    val displayMonth = if (mode == "Month") currentMonth else YearMonth.from(selectedDate)
    var dragTotal by remember { mutableFloatStateOf(0f) }
    val selectedDayTasks = remember(selectedDateIso, tasksForDate) { tasksForDate(selectedDateIso) }
    val tasksForMonth = remember(displayMonth, tasksForDate) {
        val first = displayMonth.atDay(1)
        val gridStart = first.minusDays((first.dayOfWeek.value - 1).toLong())
        (0 until 42).flatMap { offset -> tasksForDate(gridStart.plusDays(offset.toLong()).toString()) }
    }
    val weekStart = remember(selectedDate) {
        selectedDate.minusDays((selectedDate.dayOfWeek.value - 1).toLong())
    }
    val tasksForWeek = remember(weekStart, tasksForDate) {
        (0..6).flatMap { offset -> tasksForDate(weekStart.plusDays(offset.toLong()).toString()) }
    }
    val holidayDates = remember(holidayItems) { holidayItems.map { it.dateIso }.toSet() }
    val eventDatesMmDd = remember(events, displayMonth) { events.filter { event -> event.dateIso.length >= 10 && (event.annual || event.dateIso.substring(0, 7) == displayMonth.toString()) }.map { it.dateIso.substring(5, 10) }.toSet() }
    val selectedDayHolidays = remember(holidayItems, selectedDateIso) {
        holidayItems.filter { it.dateIso == selectedDateIso }
    }
    val selectedDayEvents = remember(events, selectedDateIso) {
        val mmdd = if (selectedDateIso.length >= 10) selectedDateIso.substring(5, 10) else ""
        events.filter { event -> event.dateIso.length >= 10 && if (event.annual) event.dateIso.substring(5, 10) == mmdd else event.dateIso == selectedDateIso }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(mode, currentMonth, selectedDateIso) {
                detectHorizontalDragGestures(
                    onDragStart = { dragTotal = 0f },
                    onHorizontalDrag = { ch, amt -> ch.consume(); dragTotal += amt },
                    onDragEnd = {
                        if (abs(dragTotal) > 70f) {
                            val direction = if (dragTotal > 0f) -1L else 1L
                            if (mode == "Month") {
                                currentMonth = currentMonth.plusMonths(direction)
                            } else {
                                onSelectDate(selectedDate.plusWeeks(direction).toString())
                            }
                        }
                        dragTotal = 0f
                    }
                )
            },
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 120.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(displayMonth.format(DateTimeFormatter.ofPattern("MMMM", Locale.getDefault())), color = c.ink, fontSize = 27.sp, fontWeight = FontWeight.ExtraBold)
                        Text("${displayMonth.year}  ·  Your schedule at a glance", color = c.mute, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(modifier = Modifier.size(40.dp).clip(CircleShape).background(c.card).clickable {
                            if (mode == "Month") currentMonth = currentMonth.minusMonths(1) else onSelectDate(selectedDate.minusWeeks(1).toString())
                        }, contentAlignment = Alignment.Center) { Icon(Icons.Rounded.ChevronLeft, null, tint = c.ink) }
                        Box(modifier = Modifier.size(40.dp).clip(CircleShape).background(c.card).clickable {
                            if (mode == "Month") currentMonth = currentMonth.plusMonths(1) else onSelectDate(selectedDate.plusWeeks(1).toString())
                        }, contentAlignment = Alignment.Center) { Icon(Icons.Rounded.ChevronRight, null, tint = c.ink) }
                    }
                }
                Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Row(modifier = Modifier.clip(RoundedCornerShape(14.dp)).background(c.card).padding(3.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        listOf("Week", "Month").forEach { m ->
                            val active = mode == m
                            Box(modifier = Modifier.clip(RoundedCornerShape(11.dp)).background(if (active) c.forest else Color.Transparent).clickable { mode = m }.padding(horizontal = 14.dp, vertical = 9.dp)) {
                                Text(m, color = if (active) Color.White else c.mute, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }
                        }
                    }
                    Box(modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(c.card).clickable {
                        val today = LocalDate.now()
                        currentMonth = YearMonth.from(today)
                        onSelectDate(today.toString())
                    }.padding(horizontal = 14.dp, vertical = 10.dp)) {
                        Text("Today", color = c.ink, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                    Box(modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(c.card).clickable(onClick = onOpenMarkHolidays).padding(horizontal = 14.dp, vertical = 10.dp)) {
                        Text("Holidays", color = c.ink, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                }
            }
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    LegendDot("Holiday", Color(0xFFFA5252))
                    LegendDot("Done", Color(0xFF2F9E44))
                    LegendDot("Work", Color(0xFF1C7ED6))
                    LegendDot("Learning", Color(0xFF8E44D6))
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    LegendDot("Health", Color(0xFF0C9B9B))
                    LegendDot("Birthday / Event", Color(0xFFF06595))
                    LegendDot("Overdue", Color(0xFFF08C00))
                }
            }
        }

        item {
            AnimatedContent(
                targetState = mode,
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                label = "calMode"
            ) { currentMode ->
                if (currentMode == "Month") {
                    AnimatedContent(
                        targetState = currentMonth,
                        transitionSpec = {
                            val forward = targetState.isAfter(initialState)
                            (slideInHorizontally(spring(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessMediumLow)) {
                                if (forward) it / 3 else -it / 3
                            } + fadeIn(tween(220)))
                                .togetherWith(
                                    slideOutHorizontally(tween(180)) {
                                        if (forward) -it / 3 else it / 3
                                    } + fadeOut(tween(160))
                                )
                        },
                        label = "monthSlide"
                    ) { monthTarget ->
                        MonthGridView(
                            month = monthTarget,
                            selectedDateIso = selectedDateIso,
                            tasks = tasksForMonth,
                            holidays = holidayDates,
                            eventDatesMmDd = eventDatesMmDd,
                            onSelectDate = { iso -> currentMonth = YearMonth.from(LocalDate.parse(iso)); onSelectDate(iso) }
                        )
                    }
                } else {
                    WeekScheduleListView(
                        startDate = weekStart,
                        tasks = tasksForWeek,
                        onOpenDay = onOpenDay,
                        onOpenTask = onOpenTask,
                        onRequestDeleteTask = onRequestDeleteTask
                    )
                }
            }
        }

        if (mode == "Month") {
            item {
                AnimatedContent(
                    targetState = selectedDateIso,
                    transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(150)) },
                    label = "selectedDateCardAnim"
                ) { _ ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(c.card)
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text("Selected date", color = c.second, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Text(
                        selectedDate.format(DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy")),
                        color = c.ink,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        "${selectedDayTasks.size} tasks · ${selectedDayTasks.count { it.isDone }} completed",
                        color = c.mute,
                        fontSize = 13.sp
                    )
                    OutlinedTextField(
                        value = dayNote,
                        onValueChange = onDayNoteChange,
                        modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                        placeholder = { Text("Add notes for this day…") },
                        minLines = 3,
                        maxLines = 6,
                        shape = RoundedCornerShape(14.dp)
                    )
                    if (selectedDayHolidays.isNotEmpty() || selectedDayEvents.isNotEmpty()) {
                        Spacer(Modifier.height(6.dp))
                        selectedDayHolidays.forEach { hol ->
                            Text(
                                "● Holiday: ${hol.name} (${hol.kind})",
                                color = Color(0xFFFA5252),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                        selectedDayEvents.forEach { ev ->
                            val isBday = ev.kind == "Birthday"
                            Text(
                                "${if (isBday) "🎂" else "💍"} ${ev.name}'s ${ev.kind}",
                                color = if (isBday) Color(0xFFD6336C) else Color(0xFFD9480F),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                    }
                }
                }
            }

            items(selectedDayTasks) { task ->
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp).clickable { onOpenTask(task) },
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(task.title, color = c.ink, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                        Text(task.start, color = c.mute, fontSize = 12.sp)
                    }
                    Icon(
                        Icons.Rounded.DeleteOutline,
                        contentDescription = "Delete task",
                        tint = Color(0xFFE05252),
                        modifier = Modifier.size(30.dp).clickable { onRequestDeleteTask(task) }.padding(5.dp)
                    )
                }
                HorizontalDivider(color = c.card)
            }

            item {
                Text(
                    "Open day",
                    color = c.second,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 15.sp,
                    modifier = Modifier.clickable { onOpenDay(selectedDateIso) }.padding(vertical = 10.dp)
                )
            }
        }
    }
}

@Composable
private fun MonthGridView(
    month: YearMonth,
    selectedDateIso: String,
    tasks: List<TaskItem>,
    holidays: Set<String>,
    eventDatesMmDd: Set<String>,
    onSelectDate: (String) -> Unit
) {
    val c = LocalMyDayColors.current
    val headers = listOf("M", "T", "W", "T", "F", "S", "S")
    val firstDay = month.atDay(1)
    val startOffset = firstDay.dayOfWeek.value - 1
    val gridStart = firstDay.minusDays(startOffset.toLong())

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(modifier = Modifier.fillMaxWidth()) {
            headers.forEach { h ->
                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    Text(h, color = c.mute, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
        repeat(6) { week ->
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                repeat(7) { dayIdx ->
                    val d = gridStart.plusDays((week * 7 + dayIdx).toLong())
                    val inMonth = YearMonth.from(d) == month
                    val iso = d.toString()
                    val selected = iso == selectedDateIso
                    val isHoliday = iso in holidays || (d.monthValue == 1 && d.dayOfMonth == 26)
                    val hasEvent = iso.length >= 10 && iso.substring(5, 10) in eventDatesMmDd
                    val dayTasks = tasks.filter { it.dateIso == iso }
                    val hasTasks = dayTasks.isNotEmpty()
                    val progressFraction = if (hasTasks) {
                        dayTasks.count { it.isDone }.toFloat() / dayTasks.size.toFloat()
                    } else {
                        0f
                    }
                    val targetSweep by animateFloatAsState(
                        targetValue = (progressFraction * 360f).coerceIn(0f, 360f),
                        animationSpec = tween(durationMillis = 480),
                        label = "calRadialSweep"
                    )
                    val calScale by animateFloatAsState(
                        targetValue = if (selected) 1.0f else 1f,
                        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
                        label = "calDayScale"
                    )
                    val ringColor = when {
                        isHoliday -> Color(0xFFFA5252)
                        hasTasks && progressFraction >= 0.999f -> Color(0xFF2F9E44)
                        hasTasks -> c.forest
                        else -> c.mute.copy(alpha = 0.25f)
                    }
                    val trackColor = when {
                        !inMonth -> c.card.copy(alpha = 0.45f)
                        isHoliday -> Color(0xFFFA5252).copy(alpha = 0.16f)
                        else -> c.forest.copy(alpha = 0.18f)
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .aspectRatio(1f)
                            .graphicsLayer {
                                scaleX = calScale
                                scaleY = calScale
                            }
                            .clip(CircleShape)
                            .clickable { onSelectDate(iso) },
                        contentAlignment = Alignment.Center
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize().padding(2.dp)) {
                            val strokeW = if (selected) 3.6.dp.toPx() else 2.8.dp.toPx()
                            drawArc(
                                color = trackColor,
                                startAngle = 0f,
                                sweepAngle = 360f,
                                useCenter = false,
                                style = Stroke(width = strokeW, cap = StrokeCap.Round)
                            )
                            if (targetSweep > 0.5f) {
                                drawArc(
                                    color = ringColor,
                                    startAngle = -90f,
                                    sweepAngle = targetSweep,
                                    useCenter = false,
                                    style = Stroke(width = strokeW, cap = StrokeCap.Round)
                                )
                            }
                        }
                        if (selected) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(7.dp)
                                    .clip(CircleShape)
                                    .background(if (isHoliday) Color(0xFFFA5252) else c.forest)
                            )
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = d.dayOfMonth.toString(),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = when {
                                    selected -> Color.White
                                    isHoliday -> Color(0xFFFA5252)
                                    inMonth -> c.ink
                                    else -> c.mute.copy(alpha = 0.4f)
                                }
                            )
                            if (hasEvent) {
                                Box(
                                    modifier = Modifier
                                        .size(5.dp)
                                        .clip(CircleShape)
                                        .background(if (selected) Color.White else Color(0xFFF06595))
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WeekScheduleListView(
    startDate: LocalDate,
    tasks: List<TaskItem>,
    onOpenDay: (String) -> Unit,
    onOpenTask: (TaskItem) -> Unit,
    onRequestDeleteTask: (TaskItem) -> Unit
) {
    val c = LocalMyDayColors.current
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        repeat(7) { offset ->
            val d = startDate.plusDays(offset.toLong())
            val iso = d.toString()
            val label = "${d.dayOfMonth} ${d.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.ENGLISH)}"
            val dayTasks = tasks.filter { it.dateIso == iso }
            Row(
                modifier = Modifier.fillMaxWidth().clickable { onOpenDay(iso) },
                verticalAlignment = Alignment.Top
            ) {
                Text(label, color = c.ink, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp, modifier = Modifier.width(68.dp).padding(top = 8.dp))
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (dayTasks.isEmpty()) {
                        Spacer(Modifier.height(16.dp))
                    } else {
                        dayTasks.forEach { t ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(c.card)
                                    .clickable { onOpenTask(t) },
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(modifier = Modifier.width(4.dp).height(38.dp).background(categoryColor(t.category)))
                                Text(
                                    "${t.start} ${t.title}",
                                    color = c.ink,
                                    fontSize = 13.sp,
                                    modifier = Modifier.weight(1f).padding(horizontal = 10.dp, vertical = 8.dp)
                                )
                                Icon(
                                    Icons.Rounded.DeleteOutline,
                                    contentDescription = "Delete task",
                                    tint = Color(0xFFE05252),
                                    modifier = Modifier.size(30.dp).clickable { onRequestDeleteTask(t) }.padding(5.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LegendDot(label: String, color: Color) {
    val c = LocalMyDayColors.current
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(color))
        Text(label, color = c.mute, fontSize = 11.sp)
    }
}
