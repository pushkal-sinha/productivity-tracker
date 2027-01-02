package com.pushkal.productivity.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.sp
import com.pushkal.productivity.ui.components.SwipeToDeleteRow
import com.pushkal.productivity.ui.components.ConicProgressRing
import com.pushkal.productivity.ui.components.categoryColor
import com.pushkal.productivity.ui.components.categoryIcon
import com.pushkal.productivity.ui.model.EventItem
import com.pushkal.productivity.ui.model.HolidayItem
import com.pushkal.productivity.ui.model.TaskItem
import com.pushkal.productivity.ui.model.UiCategoryBar
import com.pushkal.productivity.ui.model.UiDayItem
import com.pushkal.productivity.ui.model.UiDeadlineRow
import com.pushkal.productivity.ui.model.UiDowntimePreview
import com.pushkal.productivity.ui.theme.LocalMyDayColors
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import java.time.LocalTime
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlin.math.roundToInt

private data class HeaderBadge(val text: String, val accent: Color, val icon: androidx.compose.ui.graphics.vector.ImageVector)

private enum class TaskArtBucket { WORK, GYM, STUDY, RUN, COOK, GENERAL }

private fun resolveTaskArtBucket(title: String, category: String): TaskArtBucket {
    val v = "$title $category".lowercase()
    return when {
        Regex("gym|workout|fitness|exercise|strength|dumbbell|yoga").containsMatchIn(v) -> TaskArtBucket.GYM
        Regex("read|book|study|learn|course|revision|research").containsMatchIn(v) -> TaskArtBucket.STUDY
        Regex("work|office|meeting|coding|code|project|email|design|api|fix").containsMatchIn(v) -> TaskArtBucket.WORK
        Regex("run|walk|jog|cycling|sport").containsMatchIn(v) -> TaskArtBucket.RUN
        Regex("cook|meal|kitchen|baking").containsMatchIn(v) -> TaskArtBucket.COOK
        else -> TaskArtBucket.GENERAL
    }
}

@Composable
fun MyDayHomeScreen(
    days: List<UiDayItem>,
    selectedDateIso: String,
    dayNote: String = "",
    onDayNoteChange: (String) -> Unit = {},
    holidaysForDay: List<HolidayItem>,
    eventsForDay: List<EventItem>,
    holidayDates: Set<String>,
    eventDatesMmDd: Set<String>,
    focusTask: TaskItem?,
    focusCarryOver: String?,
    doneCount: Int,
    totalCount: Int,
    upcomingDowntime: List<UiDowntimePreview>,
    scheduleStartTime: String = "00:00",
    tasks: List<TaskItem>,
    scoreText: String,
    scorePercent: Float,
    tasksRingText: String,
    tasksRingPercent: Float,
    last7Summary: String,
    hoursSummary: String,
    hoursFraction: Float,
    categoryBars: List<UiCategoryBar>,
    deadlines: List<UiDeadlineRow>,
    showJumpLeft: Boolean,
    showJumpRight: Boolean,
    onOpenNotifications: () -> Unit,
    onSync: () -> Unit,
    onSelectDay: (String) -> Unit,
    onShiftWeek: (Int) -> Unit,
    onJumpToday: () -> Unit,
    onSeeAllDowntime: () -> Unit,
    onToggleTask: (TaskItem) -> Unit,
    onMoveTask: (Int, Int) -> Unit,
    onAddInGap: (String) -> Unit,
    focusTaskId: String? = null,
    focusTaskRequest: Int = 0,
    onOpenTask: (TaskItem) -> Unit,
    onEditTask: (TaskItem) -> Unit = onOpenTask,
    onRequestDeleteTask: (TaskItem) -> Unit = {}
) {
    val c = LocalMyDayColors.current
    fun scheduleMinute(time: String): Int {
        val parts = time.split(":")
        val minute = (parts.getOrNull(0)?.toIntOrNull() ?: 0) * 60 +
            (parts.getOrNull(1)?.toIntOrNull() ?: 0)
        val startParts = scheduleStartTime.split(":")
        val scheduleStart = (startParts.getOrNull(0)?.toIntOrNull() ?: 0) * 60 +
            (startParts.getOrNull(1)?.toIntOrNull() ?: 0)
        return if (minute < scheduleStart) minute + 1440 - scheduleStart else minute - scheduleStart
    }
    val overdueAmber = Color(0xFFF08C00)
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    var glowingTaskId by remember { mutableStateOf<String?>(null) }
    var focusCardTransitionDirection by remember { mutableStateOf(1) }
    val density = LocalDensity.current
    // The caller supplies tasks in the configured schedule's chronological order.
    val orderedFocusTasks = remember(tasks) { tasks }
    var focusCardTaskId by remember(selectedDateIso) { mutableStateOf(focusTask?.id) }
    val focusCardIndex = orderedFocusTasks.indexOfFirst { it.id == focusCardTaskId }
        .takeIf { it >= 0 } ?: orderedFocusTasks.indexOfFirst { it.id == focusTask?.id }.coerceAtLeast(0)
    val displayedFocusTask = orderedFocusTasks.getOrNull(focusCardIndex) ?: focusTask

    LaunchedEffect(focusTaskId, focusTaskRequest, tasks, upcomingDowntime.size) {
        val targetIndex = tasks.indexOfFirst { it.id == focusTaskId }
        if (focusTaskId != null && targetIndex >= 0) {
            val headerItems = 0
            listState.animateScrollToItem(targetIndex + headerItems)
            glowingTaskId = focusTaskId
            delay(1_000)
            if (glowingTaskId == focusTaskId) glowingTaskId = null
        } else {
            glowingTaskId = null
        }
    }

    val maxCollapsePx = with(density) { 180.dp.toPx() }
    var collapseOffsetPx by remember { mutableFloatStateOf(0f) }

    val nestedScrollConnection = remember(maxCollapsePx) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                val delta = available.y
                if (delta < 0f && collapseOffsetPx < maxCollapsePx) {
                    val consumed = delta.coerceAtLeast(collapseOffsetPx - maxCollapsePx)
                    collapseOffsetPx = (collapseOffsetPx - consumed).coerceIn(0f, maxCollapsePx)
                    return Offset(0f, consumed)
                }
                return Offset.Zero
            }

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                val delta = available.y
                if (
                    delta > 0f &&
                    collapseOffsetPx > 0f &&
                    listState.firstVisibleItemIndex == 0 &&
                    listState.firstVisibleItemScrollOffset == 0
                ) {
                    val take = delta.coerceAtMost(collapseOffsetPx)
                    collapseOffsetPx = (collapseOffsetPx - take).coerceIn(0f, maxCollapsePx)
                    return Offset(0f, take)
                }
                return Offset.Zero
            }
        }
    }

    val collapseFraction = (collapseOffsetPx / maxCollapsePx).coerceIn(0f, 1f)
    val bottomRadius = lerp(32.dp, 22.dp, collapseFraction)
    val summaryScale = 1f - collapseFraction

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(c.forest)
            .pointerInput(selectedDateIso) {
                var drag = 0f
                detectHorizontalDragGestures(
                    onHorizontalDrag = { _, amount -> drag += amount },
                    onDragEnd = {
                        if (drag <= -72f) onSelectDay(java.time.LocalDate.parse(selectedDateIso).plusDays(1).toString())
                        else if (drag >= 72f) onSelectDay(java.time.LocalDate.parse(selectedDateIso).minusDays(1).toString())
                        drag = 0f
                    },
                    onDragCancel = { drag = 0f }
                )
            }
            .nestedScroll(nestedScrollConnection)
    ) {
        // Collapsible top section directly under the date strip: max 2 compact lines when collapsed
        val labelEntries = remember(holidaysForDay, eventsForDay) {
            holidaysForDay.map { LabelBadgeEntry(true, it.name, Color(0xFFE09B16)) } +
                eventsForDay.mapIndexed { index, event ->
                    val accent = if (index % 2 == 0) Color(0xFFE64980) else Color(0xFF4C6EF5)
                    LabelBadgeEntry(false, "${event.name}'s ${event.kind}", accent)
                }
        }

        // Keep the three homepage bands distinct; the accent canvas shows through the rounded black surfaces.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(bottomStart = bottomRadius, bottomEnd = bottomRadius))
                .background(c.paper)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(bottom = lerp(16.dp, 10.dp, collapseFraction))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = lerp(12.dp, 6.dp, collapseFraction)),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    val actionSize = lerp(42.dp, 36.dp, collapseFraction)
                    Surface(
                        modifier = Modifier.size(actionSize).clickable(onClick = onOpenNotifications),
                        shape = CircleShape,
                        color = c.card
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.Notifications, contentDescription = "Notifications", tint = c.ink, modifier = Modifier.size(20.dp))
                        }
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "My Day",
                            color = c.ink,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = if (collapseFraction > 0.72f) 15.sp else 18.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = remember(selectedDateIso) {
                                java.time.LocalDate.parse(selectedDateIso).format(
                                    java.time.format.DateTimeFormatter.ofPattern("d MMMM uuuu", java.util.Locale.ENGLISH)
                                )
                            },
                            color = c.ink.copy(alpha = 0.78f),
                            fontWeight = FontWeight.Medium,
                            fontSize = lerp(12.sp, 10.sp, collapseFraction),
                            maxLines = 1
                        )
                    }
                    Surface(
                        modifier = Modifier.size(actionSize).clickable(onClick = onSync),
                        shape = CircleShape,
                        color = c.card
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.Sync, contentDescription = "Sync", tint = c.ink, modifier = Modifier.size(20.dp))
                        }
                    }
                }

                SwipeableDateStrip(
                    days = days,
                    holidayDates = holidayDates,
                    eventDatesMmDd = eventDatesMmDd,
                    showJumpLeft = showJumpLeft,
                    showJumpRight = showJumpRight,
                    collapseFraction = collapseFraction,
                    onSelectDay = onSelectDay,
                    onShiftWeek = onShiftWeek,
                    onJumpToday = onJumpToday,
                    onHeroGradient = false
                )
                // Holiday and event badges use the same icon-led pill design as downtime.
                if (labelEntries.isNotEmpty()) {
                    val badges = labelEntries.map { entry ->
                        HeaderBadge(entry.text, entry.accent,
                            if (entry.isHoliday) Icons.Rounded.WbSunny else Icons.Rounded.Event)
                    }
                    if (badges.size <= 3) {
                        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            badges.forEach { badge ->
                                Row(
                                    modifier = Modifier.weight(1f).clip(CircleShape)
                                        .background(if (c.isDark) Color(0xFF303030) else Color(0xFFF2F2F2))
                                        .border(1.dp, if (c.isDark) Color(0xFF505050) else Color(0xFFD0D0D0), CircleShape)
                                        .padding(horizontal = lerp(9.dp, 7.dp, collapseFraction), vertical = lerp(5.dp, 3.dp, collapseFraction)),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(lerp(7.dp, 5.dp, collapseFraction))
                                ) {
                                    Icon(badge.icon, contentDescription = null, tint = if (badge.accent == Color(0xFFE09B16)) (if (c.isDark) Color(0xFFFF8585) else Color(0xFFB4233A)) else (if (c.isDark) Color(0xFF9CB7FF) else Color(0xFF2855B5)), modifier = Modifier.size(lerp(14.dp, 12.dp, collapseFraction)))
                                    Text(badge.text, color = if (badge.accent == Color(0xFFE09B16)) (if (c.isDark) Color(0xFFFF8585) else Color(0xFFB4233A)) else (if (c.isDark) Color(0xFF9CB7FF) else Color(0xFF2855B5)), fontSize = lerp(10.sp, 9.sp, collapseFraction), fontWeight = FontWeight.Bold,
                                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    } else {
                        LazyRow(Modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = 14.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(badges.size) { index ->
                                val badge = badges[index]
                                Row(
                                    modifier = Modifier.width(lerp(156.dp, 140.dp, collapseFraction)).clip(CircleShape)
                                        .background(if (c.isDark) Color(0xFF303030) else Color(0xFFF2F2F2))
                                        .border(1.dp, if (c.isDark) Color(0xFF505050) else Color(0xFFD0D0D0), CircleShape)
                                        .padding(horizontal = lerp(9.dp, 7.dp, collapseFraction), vertical = lerp(5.dp, 3.dp, collapseFraction)),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(lerp(7.dp, 5.dp, collapseFraction))
                                ) {
                                    Icon(badge.icon, contentDescription = null, tint = if (badge.accent == Color(0xFFE09B16)) (if (c.isDark) Color(0xFFFF8585) else Color(0xFFB4233A)) else (if (c.isDark) Color(0xFF9CB7FF) else Color(0xFF2855B5)), modifier = Modifier.size(lerp(14.dp, 12.dp, collapseFraction)))
                                    Text(badge.text, color = if (badge.accent == Color(0xFFE09B16)) (if (c.isDark) Color(0xFFFF8585) else Color(0xFFB4233A)) else (if (c.isDark) Color(0xFF9CB7FF) else Color(0xFF2855B5)), fontSize = lerp(10.sp, 9.sp, collapseFraction), fontWeight = FontWeight.Bold,
                                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }

            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 0.dp)
                .background(c.forest)
                .padding(top = 10.dp, bottom = 12.dp)
                .clipToBounds()
        ) {
            // Expanded block (collapses to 0 height on scroll)
            if (summaryScale > 0.02f) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .layout { measurable, constraints ->
                            val placeable = measurable.measure(constraints)
                            val h = (placeable.height * summaryScale).roundToInt()
                            layout(placeable.width, h) {
                                placeable.placeRelative(0, 0)
                            }
                        }
                        .graphicsLayer {
                            alpha = (1f - collapseFraction * 1.4f).coerceIn(0f, 1f)
                            translationY = -16f * collapseFraction
                        },
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // A full-width focus section, separated from the date header and agenda.
                    if (totalCount > 0 && doneCount >= totalCount) {
                        Column(
                            modifier = Modifier.fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 5.dp)
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Box(Modifier.size(52.dp).clip(CircleShape).background(c.forest),
                                    contentAlignment = Alignment.Center) {
                                    Icon(Icons.Rounded.Check, contentDescription = null,
                                        tint = c.onAccent, modifier = Modifier.size(28.dp))
                                }
                                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text("All tasks complete!", color = c.onAccent, fontSize = 21.sp,
                                        fontWeight = FontWeight.ExtraBold)
                                    Text("$doneCount of $totalCount tasks done · Enjoy your downtime",
                                        color = c.onAccent, fontSize = 12.sp)
                                }
                            }
                        }
                    } else if (displayedFocusTask != null) {
                        AnimatedContent(
                            targetState = displayedFocusTask,
                            transitionSpec = {
                                val forward = focusCardTransitionDirection > 0
                                (slideInHorizontally(
                                    animationSpec = tween(300, easing = FastOutSlowInEasing)
                                ) { width -> if (forward) width else -width } + fadeIn(tween(220)))
                                    .togetherWith(
                                        slideOutHorizontally(
                                            animationSpec = tween(300, easing = FastOutSlowInEasing)
                                        ) { width -> if (forward) -width else width } + fadeOut(tween(180))
                                    )
                            },
                            modifier = Modifier.fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 5.dp)
                                .pointerInput(displayedFocusTask.id, orderedFocusTasks.size) {
                                    var drag = 0f
                                    detectHorizontalDragGestures(
                                        onDragStart = { drag = 0f },
                                        onHorizontalDrag = { change, amount ->
                                            change.consume()
                                            drag += amount
                                        },
                                        onDragEnd = {
                                            val threshold = size.width * 0.20f
                                            val direction = when {
                                                drag <= -threshold && focusCardIndex < orderedFocusTasks.lastIndex -> 1
                                                drag >= threshold && focusCardIndex > 0 -> -1
                                                else -> 0
                                            }
                                            if (direction != 0) {
                                                focusCardTransitionDirection = direction
                                                focusCardTaskId = orderedFocusTasks[focusCardIndex + direction].id
                                            }
                                            drag = 0f
                                        },
                                        onDragCancel = { drag = 0f }
                                    )
                                },
                            label = "focusTaskCarousel"
                        ) { cardTask ->
                        Column(
                            modifier = Modifier.fillMaxWidth()
                                .clickable { onOpenTask(cardTask) }
                                .padding(horizontal = 16.dp, vertical = 9.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically) {
                                Text("●  FOCUS NOW", color = c.onAccent, fontSize = 12.sp,
                                    fontWeight = FontWeight.ExtraBold)
                                Text("$doneCount of $totalCount done", color = c.onAccent, fontSize = 12.sp)
                            }
                            Row(
                                Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                AnimatedFocusTaskArt(cardTask.title, cardTask.category,
                                    Modifier.size(width = 84.dp, height = 60.dp)
                                        .clip(RoundedCornerShape(14.dp)).background(c.forest))
                                Text(cardTask.title, modifier = Modifier.weight(1f), color = c.onAccent, fontSize = 21.sp,
                                    fontWeight = FontWeight.ExtraBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                Box(
                                    Modifier.size(40.dp).clip(CircleShape)
                                        .background(if (cardTask.isDone) c.lime else c.onAccent.copy(alpha = 0.10f))
                                        .border(1.dp, c.onAccent.copy(alpha = 0.65f), CircleShape)
                                        .clickable {
                                            if (!cardTask.isDone) {
                                                val currentIndex = orderedFocusTasks.indexOfFirst { it.id == cardTask.id }
                                                val nextTask = orderedFocusTasks
                                                    .drop((currentIndex + 1).coerceAtLeast(0))
                                                    .firstOrNull { !it.isDone }
                                                    ?: orderedFocusTasks.take((currentIndex).coerceAtLeast(0)).firstOrNull { !it.isDone }
                                                onToggleTask(cardTask)
                                                if (nextTask != null) {
                                                    focusCardTransitionDirection = 1
                                                    focusCardTaskId = nextTask.id
                                                }
                                            } else {
                                                onToggleTask(cardTask)
                                            }
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (cardTask.isDone) {
                                        Icon(Icons.Rounded.Check, contentDescription = "Mark incomplete",
                                            tint = c.onAccent, modifier = Modifier.size(22.dp))
                                    }
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                PillTag(if (cardTask.isDone) "Completed" else "Pending",
                                    bg = c.lime, fg = c.onAccent, bold = true)
                                PillTag("${cardTask.start} – ${cardTask.end}",
                                    bg = c.onAccent.copy(alpha = 0.16f), fg = c.onAccent)
                                PillTag(cardTask.category, bg = c.onAccent.copy(alpha = 0.16f), fg = c.onAccent)
                            }
                        }
                        }
                    }


                }
            }

            // Collapsed compact summary (strictly <= 2 lines under the date strip)
            if (collapseFraction > 0.45f) {
                val compactAlpha = ((collapseFraction - 0.45f) / 0.55f).coerceIn(0f, 1f)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 4.dp)
                        .graphicsLayer { alpha = compactAlpha }
                        .clickable {
                            collapseOffsetPx = 0f
                            scope.launch { listState.animateScrollToItem(0) }
                        },
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    // Line 1: Focus task + completion count (high-contrast theme ink)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (totalCount > 0 && doneCount >= totalCount) "All tasks complete!" else if (displayedFocusTask != null) "Focus · ${displayedFocusTask.title} (${displayedFocusTask.start})" else "My Day",
                            color = Color.White,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 0.1.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "$doneCount/$totalCount done",
                            color = Color.White.copy(alpha = 0.82f),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }

                }
            }
        }

        @androidx.compose.runtime.Composable
        fun DowntimeRow(entry: UiDowntimePreview) {
            val accent = when (entry.kind.trim().lowercase()) {
                "reading", "book" -> Color(0xFF8B65C7)
                "movie", "movie or show", "show", "tv" -> Color(0xFF2589CB)
                "sleep", "nap" -> Color(0xFF5367B8)
                "travel", "trip", "holiday" -> Color(0xFF1B9A8A)
                "lazy day", "rest", "relaxation" -> Color(0xFFE09A42)
                "gaming", "games" -> Color(0xFFB45BC2)
                "exercise", "workout", "fitness" -> Color(0xFF3C9B63)
                else -> {
                    val palette = listOf(
                        Color(0xFFCA6B55), Color(0xFF398CA6), Color(0xFF9870B8),
                        Color(0xFFB18435), Color(0xFF4E987D), Color(0xFFB65F88)
                    )
                    palette[kotlin.math.abs(entry.kind.trim().lowercase().hashCode()) % palette.size]
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 2.dp)
                    .clickable(onClick = onSeeAllDowntime),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(entry.start, color = c.mute, fontSize = 12.sp, fontWeight = FontWeight.Medium,
                    modifier = Modifier.width(44.dp))
                Box(
                    modifier = Modifier.width(34.dp).height(58.dp).clip(CircleShape)
                        .background(accent.copy(alpha = 0.14f))
                        .border(2.dp, accent.copy(alpha = 0.85f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(if (entry.isBook) Icons.Rounded.MenuBook else Icons.Rounded.Movie,
                        contentDescription = if (entry.isBook) "Reading downtime" else "Movie downtime",
                        tint = accent, modifier = Modifier.size(16.dp))
                }
                Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                    Text(entry.title, color = c.ink, fontSize = 15.sp, fontWeight = FontWeight.Bold,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(if (entry.isBook) "Reading break" else "Watch time",
                        color = accent, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                }
            }
        }

        // Scrollable task timeline
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clip(RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp))
                .background(c.paper)
                .clipToBounds(),
            contentPadding = PaddingValues(top = 16.dp, bottom = 152.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item(key = "day_note_$selectedDateIso") {
                Surface(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 2.dp),
                    shape = RoundedCornerShape(22.dp),
                    color = c.card,
                    tonalElevation = 1.dp
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("Notes for the day", color = c.ink, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                        OutlinedTextField(
                            value = dayNote,
                            onValueChange = onDayNoteChange,
                            modifier = Modifier.fillMaxWidth(),
                            placeholder = { Text("Capture thoughts, reminders, or anything you want to remember…") },
                            minLines = 3,
                            maxLines = 6,
                            shape = RoundedCornerShape(14.dp)
                        )
                    }
                }
            }
            // Restore the original compact downtime badge strip above the timeline.
            // The same downtime entries also appear at their scheduled positions below.
            val sortedDowntime = upcomingDowntime.sortedBy { scheduleMinute(it.start) }
            val timelineDowntime = sortedDowntime
            if (sortedDowntime.isNotEmpty()) {
                item(key = "downtime_badges") {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 2.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Coming up: downtime",
                                color = c.ink,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 14.sp
                            )
                            Text(
                                text = "See all",
                                color = c.ink,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                textDecoration = TextDecoration.Underline,
                                modifier = Modifier.clickable(onClick = onSeeAllDowntime)
                            )
                        }
                        if (sortedDowntime.size <= 3) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                sortedDowntime.forEach { entry ->
                                    Row(
                                        modifier = Modifier.weight(1f)
                                            .clip(CircleShape)
                                            .background(if (c.isDark) Color(0xFF303030) else Color(0xFFE2E2E2))
                                            .border(1.dp, if (c.isDark) Color(0xFF505050) else Color(0xFFCCCCCC), CircleShape)
                                            .clickable(onClick = onSeeAllDowntime)
                                            .padding(horizontal = 9.dp, vertical = 5.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (entry.isBook) Icons.Rounded.MenuBook else Icons.Rounded.Movie,
                                            contentDescription = null,
                                            tint = if (c.isDark) Color(0xFFE0E0E0) else Color(0xFF444444),
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Text(
                                            text = "${entry.title} · ${entry.subtitle.substringAfter(", ", entry.subtitle)}",
                                            color = if (c.isDark) Color(0xFFE0E0E0) else Color(0xFF333333),
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 10.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        } else {
                            LazyRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                itemsIndexed(sortedDowntime, key = { _, entry -> "downtime_badge_${entry.id}" }) { _, entry ->
                                    Row(
                                        modifier = Modifier.width(156.dp)
                                            .clip(CircleShape)
                                            .background(if (c.isDark) Color(0xFF303030) else Color(0xFFE2E2E2))
                                            .border(1.dp, if (c.isDark) Color(0xFF505050) else Color(0xFFCCCCCC), CircleShape)
                                            .clickable(onClick = onSeeAllDowntime)
                                            .padding(horizontal = 9.dp, vertical = 5.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (entry.isBook) Icons.Rounded.MenuBook else Icons.Rounded.Movie,
                                            contentDescription = null,
                                            tint = if (c.isDark) Color(0xFFE0E0E0) else Color(0xFF444444),
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Text(
                                            text = "${entry.title} · ${entry.subtitle.substringAfter(", ", entry.subtitle)}",
                                            color = if (c.isDark) Color(0xFFE0E0E0) else Color(0xFF333333),
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 10.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
            if (tasks.isEmpty()) {
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                        shape = RoundedCornerShape(28.dp),
                        color = c.card,
                        tonalElevation = 2.dp
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(22.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Box(Modifier.size(38.dp).clip(CircleShape).background(Color(0xFF202833)), contentAlignment = Alignment.Center) {
                                    Text("✦", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
                                }
                                Text("A fresh start", color = c.second, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
                            }
                            Text("Your day is open.", color = c.ink, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
                            Text(
                                "Add a task, plan a focus block, or leave some space for yourself. Your schedule will take shape here.",
                                color = c.mute, fontSize = 14.sp, lineHeight = 21.sp
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                                    .background(c.forest).clickable { onAddInGap("09:00") }
                                    .padding(horizontal = 16.dp, vertical = 13.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("Add your first task", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                Text("＋", color = c.lime, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf("Plan one priority", "Take a break", "Stay flexible").forEach { tip ->
                                    Box(Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(c.paper).padding(horizontal = 8.dp, vertical = 9.dp)) {
                                        Text(tip, color = c.mute, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, maxLines = 2)
                                    }
                                }
                            }
                        }
                    }
                }
                // With no tasks, keep downtime visible in chronological order in the timeline.
                itemsIndexed(sortedDowntime, key = { index, entry -> "downtime_timeline_empty_${entry.id}_$index" }) { _, entry ->
                    DowntimeRow(entry)
                }
            }
            itemsIndexed(tasks, key = { index, t -> "${t.id}__${t.timelineOccurrenceDateIso.ifBlank { t.dateIso }}__${t.dateIso}__$index" }) { index, row ->
                val previousStart = tasks.getOrNull(index - 1)?.start
                timelineDowntime.filter { d ->
                    scheduleMinute(d.start) <= scheduleMinute(row.start) &&
                        (previousStart == null || scheduleMinute(d.start) > scheduleMinute(previousStart))
                }.sortedBy { scheduleMinute(it.start) }.forEach { DowntimeRow(it) }
                if (index > 0) {
                    val prevTask = tasks[index - 1]
                    val gapMin = gapMinutesBetween(prevTask.end, row.start)
                    if (gapMin >= 10) {
                        val gapHeight = (gapMin.coerceIn(15, 120) * 0.65f).dp.coerceIn(40.dp, 72.dp)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(gapHeight)
                                .padding(horizontal = 14.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onAddInGap(prevTask.end) },
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Spacer(Modifier.width(44.dp))
                            val dashColor = categoryColor(prevTask.category)
                            Canvas(modifier = Modifier.width(34.dp).fillMaxHeight()) {
                                drawLine(
                                    color = dashColor.copy(alpha = 0.65f),
                                    start = Offset(size.width / 2f, 2.dp.toPx()),
                                    end = Offset(size.width / 2f, size.height - 2.dp.toPx()),
                                    strokeWidth = 2.dp.toPx(),
                                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f)
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Text(
                                text = "+ ${formatGap(gapMin)} free",
                                color = c.mute,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium
                            )
                            Spacer(Modifier.width(10.dp))
                            Canvas(modifier = Modifier.weight(1f).height(1.dp)) {
                                drawLine(
                                    color = c.mute.copy(alpha = 0.35f),
                                    start = Offset(0f, size.height / 2f),
                                    end = Offset(size.width, size.height / 2f),
                                    strokeWidth = 1.dp.toPx(),
                                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
                                )
                            }
                        }
                    }
                }

                val accent by animateColorAsState(
                    targetValue = when {
                        row.isDone -> c.forest
                        row.isOverdue -> overdueAmber
                        else -> categoryColor(row.category)
                    },
                    animationSpec = tween(250),
                    label = "taskAccent"
                )

                SwipeToDeleteRow(
                    modifier = Modifier.fillMaxWidth().animateItem().padding(horizontal = 14.dp, vertical = 2.dp),
                    onDeleteRequested = { onRequestDeleteTask(row) }
                ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = row.start,
                        color = c.mute,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.width(44.dp)
                    )

                    val fillTarget = if (selectedDateIso == java.time.LocalDate.now().toString()) {
                        elapsedFillFraction(row.start, row.end, row.isDone)
                    } else if (row.isDone) 1f else 0f
                    val animatedFill by animateFloatAsState(
                        targetValue = fillTarget,
                        animationSpec = tween(durationMillis = 420),
                        label = "capsuleElapsedFill"
                    )
                    val isHighlighted = glowingTaskId == row.id
                    Box(
                        modifier = Modifier
                            .width(34.dp)
                            .height(58.dp)
                            .then(
                                if (isHighlighted) Modifier.shadow(
                                    14.dp,
                                    CircleShape,
                                    ambientColor = accent.copy(alpha = 0.82f),
                                    spotColor = accent.copy(alpha = 0.82f)
                                ) else Modifier
                            )
                            .clip(CircleShape)
                            .background(accent.copy(alpha = if (isHighlighted) 0.42f else 0.14f))
                            .border(if (isHighlighted) 3.dp else 2.dp, accent.copy(alpha = if (isHighlighted) 1f else 0.9f), CircleShape)
                            .clickable { onEditTask(row) },
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .fillMaxHeight(animatedFill)
                                .background(accent.copy(alpha = if (row.isDone) 1f else 0.85f))
                        )
                        if (row.isDone) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(16.dp)
                            )
                        } else {
                            Icon(
                                imageVector = categoryIcon(row.category),
                                contentDescription = null,
                                tint = if (animatedFill > 0.48f) Color.White else accent,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clickable { onEditTask(row) }
                            .padding(horizontal = 14.dp)
                    ) {
                        Text(
                            text = row.title,
                            color = c.ink.copy(alpha = if (row.isDone) 0.78f else 1f),
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            textDecoration = if (row.isDone) TextDecoration.LineThrough else TextDecoration.None,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (row.isOverdue && !row.isDone) "Overdue · ${row.category}" else row.category,
                            color = if (row.isOverdue && !row.isDone) overdueAmber else c.mute,
                            fontSize = 12.sp
                        )
                    }

                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        if (index > 0) {
                            Icon(
                                imageVector = Icons.Rounded.KeyboardArrowUp,
                                contentDescription = "Move up",
                                tint = c.mute.copy(alpha = 0.5f),
                                modifier = Modifier.size(16.dp).clickable { onMoveTask(index, -1) }
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(if (row.isDone) c.forest else Color.Transparent)
                                .border(2.dp, if (row.isDone) c.forest else c.mute.copy(alpha = 0.45f), CircleShape)
                                .clickable { onToggleTask(row) },
                            contentAlignment = Alignment.Center
                        ) {
                            androidx.compose.animation.AnimatedVisibility(
                                visible = row.isDone,
                                enter = fadeIn(tween(150)),
                                exit = fadeOut(tween(120))
                            ) {
                                Icon(Icons.Rounded.Check, contentDescription = "Done", tint = Color.White, modifier = Modifier.size(16.dp))
                            }
                        }
                        if (index < tasks.lastIndex) {
                            Icon(
                                imageVector = Icons.Rounded.KeyboardArrowDown,
                                contentDescription = "Move down",
                                tint = c.mute.copy(alpha = 0.5f),
                                modifier = Modifier.size(16.dp).clickable { onMoveTask(index, 1) }
                            )
                        }
                    }
                }
                }
                if (index == tasks.lastIndex) {
                    timelineDowntime.filter { scheduleMinute(it.start) > scheduleMinute(row.start) }.sortedBy { scheduleMinute(it.start) }.forEach { DowntimeRow(it) }
                }
            }

            item(key = "stats_rings") {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    BareRingStat(scoreText, "Score", scorePercent, c.second)
                    BareRingStat(tasksRingText, "Tasks", tasksRingPercent, c.forest)
                }
            }

            item(key = "summary_card") {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp),
                    shape = RoundedCornerShape(22.dp),
                    color = c.card
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(last7Summary, color = c.ink, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                        Text(hoursSummary, color = c.mute, fontSize = 12.sp)
                        LinearProgressIndicator(
                            progress = { hoursFraction.coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth().height(8.dp).clip(CircleShape),
                            color = c.forest,
                            trackColor = c.paper
                        )
                        categoryBars.forEach { bar ->
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(bar.name, color = c.ink, fontSize = 12.sp)
                                Text(bar.label, color = c.ink, fontSize = 12.sp)
                            }
                            LinearProgressIndicator(
                                progress = { bar.fraction.coerceIn(0f, 1f) },
                                modifier = Modifier.fillMaxWidth().height(8.dp).clip(CircleShape),
                                color = bar.color,
                                trackColor = c.paper
                            )
                        }
                    }
                }
            }

            item(key = "deadlines_section") {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Deadlines", color = c.ink, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
                    deadlines.forEach { item ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Box(modifier = Modifier.width(3.dp).height(24.dp).background(item.color, RoundedCornerShape(2.dp)))
                                Text(item.title, color = c.ink, fontSize = 14.sp)
                            }
                            Text(item.dueLabel, color = c.mute, fontSize = 13.sp)
                        }
                    }
                }
            }
        }
    }
}

private data class LabelBadgeEntry(
    val isHoliday: Boolean,
    val text: String,
    val accent: Color
)

@Composable
private fun SwipeableDateStrip(
    days: List<UiDayItem>,
    holidayDates: Set<String>,
    eventDatesMmDd: Set<String>,
    showJumpLeft: Boolean,
    showJumpRight: Boolean,
    collapseFraction: Float,
    onSelectDay: (String) -> Unit,
    onShiftWeek: (Int) -> Unit,
    onJumpToday: () -> Unit,
    onHeroGradient: Boolean
) {
    var dragAccumulated by remember { mutableFloatStateOf(0f) }
    val weekKey = days.firstOrNull()?.isoDate ?: ""

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = lerp(6.dp, 2.dp, collapseFraction))
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { dragAccumulated = 0f },
                    onHorizontalDrag = { change, dragAmount ->
                        change.consume()
                        dragAccumulated += dragAmount
                    },
                    onDragEnd = {
                        if (abs(dragAccumulated) > 70f) {
                            onShiftWeek(if (dragAccumulated > 0f) -1 else 1)
                        }
                        dragAccumulated = 0f
                    }
                )
            },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        AnimatedVisibility(
            visible = showJumpLeft,
            enter = fadeIn(tween(180)) + expandVertically(),
            exit = fadeOut(tween(150)) + shrinkVertically()
        ) {
            JumpTodayPill("←", onJumpToday, onHeroGradient)
        }

        AnimatedContent(
            targetState = weekKey to days,
            transitionSpec = {
                val forward = targetState.first >= initialState.first
                (slideInHorizontally(spring(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessMediumLow)) {
                    if (forward) it / 3 else -it / 3
                } + fadeIn(tween(200)))
                    .togetherWith(
                        slideOutHorizontally(tween(180)) {
                            if (forward) -it / 3 else it / 3
                        } + fadeOut(tween(150))
                    )
            },
            modifier = Modifier.weight(1f),
            label = "dateStripWeekSlide"
        ) { (_, weekDays) ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                weekDays.forEach { day ->
                    val isHol = day.isoDate in holidayDates || day.isoDate.endsWith("-01-26")
                    val hasEv = day.isoDate.length >= 10 && day.isoDate.substring(5, 10) in eventDatesMmDd
                    PinnedDayCell(
                        day = day,
                        isHoliday = isHol,
                        hasEvent = hasEv,
                        collapseFraction = collapseFraction,
                        onClick = { onSelectDay(day.isoDate) },
                        onHeroGradient = onHeroGradient,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = showJumpRight,
            enter = fadeIn(tween(180)) + expandVertically(),
            exit = fadeOut(tween(150)) + shrinkVertically()
        ) {
            JumpTodayPill("→", onJumpToday, onHeroGradient)
        }
    }
}

@Composable
private fun JumpTodayPill(label: String, onClick: () -> Unit, onHeroGradient: Boolean) {
    val c = LocalMyDayColors.current
    Box(
        modifier = Modifier
            .size(28.dp)
            .clip(CircleShape)
            .background(if (onHeroGradient) Color.White.copy(alpha = 0.18f) else c.card)
            .border(1.dp, if (onHeroGradient) Color.White.copy(alpha = 0.45f) else c.second.copy(alpha = 0.5f), CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = if (onHeroGradient) Color.White else c.second, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold)
    }
}

@Composable
private fun AnimatedFocusTaskArt(title: String, category: String, modifier: Modifier = Modifier) {
    val c = LocalMyDayColors.current
    val bucket = resolveTaskArtBucket(title, category)
    val transition = rememberInfiniteTransition(label = "focusArt")
    val bobY by transition.animateFloat(0f, -3f, infiniteRepeatable(tween(1000, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "bobY")
    val lift by transition.animateFloat(0f, 1f, infiniteRepeatable(tween(800, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "lift")
    val blink by transition.animateFloat(1f, 0.12f, infiniteRepeatable(tween(450, easing = LinearEasing), RepeatMode.Reverse), label = "blink")
    val steam by transition.animateFloat(0f, 1f, infiniteRepeatable(tween(1400, easing = LinearOutSlowInEasing), RepeatMode.Restart), label = "steam")

    val skin = Color(0xFFFFD5AD)
    val slate = if (c.isDark) Color.White.copy(alpha = 0.78f) else Color(0xFF344054).copy(alpha = 0.72f)
    val personOutline = if (c.isDark) Color(0xFF101820) else Color(0xFF263238)
    val screen = if (c.isDark) Color(0xFF17212B) else Color(0xFFE8EEF4)
    val accent = c.lime

    Canvas(modifier = modifier) {
        val sx = size.width / 120f
        val sy = size.height / 84f
        when (bucket) {
            TaskArtBucket.WORK -> {
                drawCircle(skin, radius = 7f * sx, center = Offset(35f * sx, (20f + bobY) * sy))
                val torso = Path().apply {
                    moveTo(27f * sx, (29f + bobY) * sy); lineTo(43f * sx, (29f + bobY) * sy)
                    lineTo(49f * sx, 47f * sy); lineTo(22f * sx, 47f * sy); close()
                }
                drawPath(torso, personOutline)
                val torsoInner = Path().apply {
                    moveTo(28.5f * sx, (30.5f + bobY) * sy); lineTo(41.5f * sx, (30.5f + bobY) * sy)
                    lineTo(46f * sx, 45f * sy); lineTo(25f * sx, 45f * sy); close()
                }
                drawPath(torsoInner, accent)
                val laptop = Path().apply {
                    moveTo(18f * sx, 46f * sy); lineTo(103f * sx, 46f * sy)
                    lineTo(95f * sx, 69f * sy); lineTo(26f * sx, 69f * sy); close()
                }
                drawPath(laptop, slate); drawPath(laptop, Color.White, style = Stroke(2f * sx))
                val inner = Path().apply {
                    moveTo(24f * sx, 50f * sy); lineTo(97f * sx, 50f * sy)
                    lineTo(92f * sx, 64f * sy); lineTo(29f * sx, 64f * sy); close()
                }
                drawPath(inner, screen)
                drawLine(Color.White, Offset(54f * sx, 69f * sy), Offset(77f * sx, 73f * sy), 3f * sx, StrokeCap.Round)
                val shift = (lift - 0.5f) * 3f
                drawLine(skin, Offset(43f * sx, (39f + bobY) * sy), Offset(59f * sx, (52f + shift) * sy), 4f * sx, StrokeCap.Round)
                drawLine(skin, Offset(49f * sx, (38f + bobY) * sy), Offset(65f * sx, (51f - shift) * sy), 4f * sx, StrokeCap.Round)
                drawLine(accent.copy(alpha = blink), Offset(73f * sx, 54f * sy), Offset(73f * sx, 62f * sy), 2.5f * sx, StrokeCap.Round)
            }
            TaskArtBucket.GYM -> {
                val liftY = -10f * lift
                drawCircle(skin, 8f * sx, Offset(60f * sx, (17f + bobY * 0.6f) * sy))
                drawRoundRect(accent, Offset(45f * sx, 26f * sy), Size(30f * sx, 26f * sy), CornerRadius(10f * sx, 10f * sy))
                drawLine(skin, Offset(49f * sx, 32f * sy), Offset(31f * sx, (19f + liftY) * sy), 5f * sx, StrokeCap.Round)
                drawLine(skin, Offset(71f * sx, 32f * sy), Offset(89f * sx, (19f + liftY) * sy), 5f * sx, StrokeCap.Round)
                drawLine(Color.White, Offset(22f * sx, (17f + liftY) * sy), Offset(98f * sx, (17f + liftY) * sy), 4f * sx, StrokeCap.Round)
                drawLine(Color.White, Offset(27f * sx, (10f + liftY) * sy), Offset(27f * sx, (24f + liftY) * sy), 4f * sx, StrokeCap.Round)
                drawLine(Color.White, Offset(93f * sx, (10f + liftY) * sy), Offset(93f * sx, (24f + liftY) * sy), 4f * sx, StrokeCap.Round)
                drawLine(slate, Offset(49f * sx, 51f * sy), Offset(45f * sx, 72f * sy), 6f * sx, StrokeCap.Round)
                drawLine(slate, Offset(71f * sx, 51f * sy), Offset(75f * sx, 72f * sy), 6f * sx, StrokeCap.Round)
            }
            TaskArtBucket.STUDY -> {
                drawCircle(skin, 7f * sx, Offset(60f * sx, (16f + bobY) * sy))
                drawRoundRect(accent, Offset(49f * sx, (24f + bobY) * sy), Size(22f * sx, 22f * sy), CornerRadius(6f * sx, 6f * sy))
                rotate((lift - 0.5f) * 6f, Offset(60f * sx, 56f * sy)) {
                    drawRoundRect(Color.White, Offset(18f * sx, 44f * sy), Size(84f * sx, 28f * sy), CornerRadius(6f * sx, 6f * sy))
                    drawLine(c.forest, Offset(60f * sx, 46f * sy), Offset(60f * sx, 72f * sy), 2.5f * sx)
                }
            }
            TaskArtBucket.RUN -> {
                val stride = (lift - 0.5f) * 26f
                drawCircle(skin, 7f * sx, Offset(59f * sx, (14f + bobY) * sy))
                drawLine(accent, Offset(56f * sx, (23f + bobY) * sy), Offset(53f * sx, (44f + bobY) * sy), 11f * sx, StrokeCap.Round)
                drawLine(slate, Offset(54f * sx, (44f + bobY) * sy), Offset((42f - stride) * sx, 68f * sy), 6f * sx, StrokeCap.Round)
                drawLine(slate, Offset(54f * sx, (44f + bobY) * sy), Offset((70f + stride) * sx, 66f * sy), 6f * sx, StrokeCap.Round)
                drawLine(skin, Offset(55f * sx, (29f + bobY) * sy), Offset((40f + stride * 0.6f) * sx, 38f * sy), 4.5f * sx, StrokeCap.Round)
                drawLine(skin, Offset(55f * sx, (29f + bobY) * sy), Offset((74f - stride * 0.6f) * sx, 26f * sy), 4.5f * sx, StrokeCap.Round)
            }
            TaskArtBucket.COOK -> {
                val pot = Path().apply {
                    moveTo(27f * sx, 43f * sy); lineTo(93f * sx, 43f * sy)
                    lineTo(87f * sx, 67f * sy); lineTo(33f * sx, 67f * sy); close()
                }
                drawPath(pot, slate); drawPath(pot, Color.White, style = Stroke(2f * sx))
                drawLine(Color.White, Offset(21f * sx, 42f * sy), Offset(99f * sx, 42f * sy), 5f * sx, StrokeCap.Round)
                val rise = steam * 12f
                val alpha = 1f - steam
                listOf(43f, 60f, 77f).forEach { x ->
                    drawLine(accent.copy(alpha = alpha), Offset(x * sx, (38f - rise) * sy), Offset(x * sx, (30f - rise) * sy), 3f * sx, StrokeCap.Round)
                }
            }
            TaskArtBucket.GENERAL -> {
                drawCircle(Color.White.copy(alpha = 0.16f), (24f + lift * 4f) * sx, Offset(size.width / 2f, size.height / 2f + bobY * sy))
                drawCircle(accent.copy(alpha = 0.45f + blink * 0.3f), 18f * sx, Offset(size.width / 2f, size.height / 2f + bobY * sy), style = Stroke(2.5f * sx))
                drawCircle(Color.White, 5f * sx, Offset(size.width / 2f + (lift - 0.5f) * 28f * sx, 16f * sy))
            }
        }
    }
}

@Composable
private fun PinnedDayCell(
    day: UiDayItem,
    isHoliday: Boolean,
    hasEvent: Boolean,
    collapseFraction: Float,
    onClick: () -> Unit,
    onHeroGradient: Boolean,
    modifier: Modifier = Modifier
) {
    val c = LocalMyDayColors.current
    val holidayTone = if (c.isDark) Color(0xFFFFA8A8) else Color(0xFFB42340)
    val weekdayColor = when {
        day.isSelected -> Color.White
        isHoliday -> holidayTone
        onHeroGradient -> Color.White.copy(alpha = 0.85f)
        else -> c.mute
    }
    val dayNumColor = when {
        day.isSelected && isHoliday -> c.ink
        day.isSelected -> c.ink
        isHoliday -> holidayTone
        onHeroGradient -> Color.White
        else -> c.ink
    }
    val selectedCardBg = c.card
    val cellScale by animateFloatAsState(
        targetValue = if (day.isSelected) 1.05f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "dayCellScale"
    )
    val animatedHeaderBg by animateColorAsState(
        targetValue = if (day.isSelected) c.forest else Color.Transparent,
        animationSpec = tween(220),
        label = "dayHeaderBg"
    )
    val animatedNumColor by animateColorAsState(
        targetValue = dayNumColor,
        animationSpec = tween(220),
        label = "dayNumColor"
    )

    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = cellScale
                scaleY = cellScale
            }
            .clickable(onClick = onClick),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = if (day.isSelected) lerp(4.dp, 2.dp, collapseFraction) else 0.dp)
                .then(if (day.isSelected) Modifier.clip(RoundedCornerShape(12.dp)).background(selectedCardBg, RoundedCornerShape(12.dp)) else Modifier)
                .padding(bottom = lerp(6.dp, 3.dp, collapseFraction)),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(animatedHeaderBg, RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp))
                    .padding(vertical = lerp(4.dp, 2.dp, collapseFraction)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = day.weekday,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = weekdayColor,
                    textDecoration = if (day.isToday && !day.isSelected) TextDecoration.Underline else TextDecoration.None
                )
            }
            Text(
                day.dayNumber,
                fontSize = if (collapseFraction > 0.65f) 14.sp else 16.sp,
                fontWeight = FontWeight.ExtraBold,
                color = animatedNumColor,
                modifier = Modifier.padding(top = lerp(4.dp, 2.dp, collapseFraction))
            )
            if (collapseFraction < 0.85f) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                    modifier = Modifier
                        .graphicsLayer { alpha = (1f - collapseFraction * 1.2f).coerceIn(0f, 1f) }
                        .padding(top = 4.dp)
                ) {
                    if (isHoliday) {
                        Box(modifier = Modifier.size(5.dp).clip(CircleShape).background(c.lime))
                    }
                    if (hasEvent) {
                        Box(modifier = Modifier.size(5.dp).clip(CircleShape).background(Color.White))
                    }
                    day.dotColors.take(if (isHoliday || hasEvent) 2 else 3).forEach { dot ->
                        Box(modifier = Modifier.size(5.dp).clip(CircleShape).background(dot.copy(alpha = 0.85f)))
                    }
                }
            }
        }
        if (day.isSelected && collapseFraction < 0.7f) {
            Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                Box(modifier = Modifier.size(4.dp, 9.dp).background(c.forest, CircleShape))
                Box(modifier = Modifier.size(4.dp, 9.dp).background(c.forest, CircleShape))
            }
        }
    }
}

@Composable
private fun PillTag(text: String, bg: Color, fg: Color, bold: Boolean = false) {
    Text(
        text = text,
        color = fg,
        fontSize = 11.sp,
        fontWeight = if (bold) FontWeight.ExtraBold else FontWeight.SemiBold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.clip(RoundedCornerShape(9.dp)).background(bg).padding(horizontal = 10.dp, vertical = 5.dp)
    )
}

@Composable
private fun BareRingStat(value: String, label: String, percent: Float, ringColor: Color) {
    val c = LocalMyDayColors.current
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        ConicProgressRing(percent = percent, color = ringColor, size = 72.dp, strokeWidth = 7.dp) {
            Text(value, color = c.ink, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
        }
        Text(label, color = c.mute, fontSize = 12.sp)
    }
}

private fun parseHhMm(value: String): LocalTime? {
    val parts = value.trim().split(":")
    if (parts.size != 2) return null
    val h = parts[0].toIntOrNull()?.coerceIn(0, 23) ?: return null
    val m = parts[1].toIntOrNull()?.coerceIn(0, 59) ?: return null
    return LocalTime.of(h, m)
}

private fun gapMinutesBetween(prevEnd: String, nextStart: String): Int {
    val endT = parseHhMm(prevEnd) ?: return 0
    val startT = parseHhMm(nextStart) ?: return 0
    val diff = ChronoUnit.MINUTES.between(endT, startT).toInt()
    return if (diff >= 0) diff else if (endT.hour == 23 && endT.minute == 59) startT.toSecondOfDay() / 60 + 1 else 0
}

private fun elapsedFillFraction(start: String, end: String, isDone: Boolean, now: LocalTime = LocalTime.now()): Float {
    if (isDone) return 1f
    val s = parseHhMm(start) ?: return 0f
    val e = parseHhMm(end) ?: return 0f
    val totalMin = ChronoUnit.MINUTES.between(s, e).coerceAtLeast(1L).toFloat()
    if (now.isBefore(s)) return 0f
    if (!now.isBefore(e)) return 1f
    val elapsed = ChronoUnit.MINUTES.between(s, now).toFloat()
    return (elapsed / totalMin).coerceIn(0f, 1f)
}

private fun formatGap(minutes: Int): String =
    if (minutes < 60) "$minutes min" else "${minutes / 60} h" + if (minutes % 60 > 0) " ${minutes % 60} min" else ""

