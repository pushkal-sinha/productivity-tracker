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
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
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
import java.time.LocalTime
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlin.math.roundToInt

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
    holidaysForDay: List<HolidayItem>,
    eventsForDay: List<EventItem>,
    holidayDates: Set<String>,
    eventDatesMmDd: Set<String>,
    focusTask: TaskItem?,
    focusCarryOver: String?,
    doneCount: Int,
    totalCount: Int,
    upcomingDowntime: List<UiDowntimePreview>,
    tasks: List<TaskItem>,
    scoreText: String,
    scorePercent: Float,
    tasksRingText: String,
    tasksRingPercent: Float,
    habitsRingText: String,
    habitsRingPercent: Float,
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
    onToggleTask: (String) -> Unit,
    onMoveTask: (Int, Int) -> Unit,
    onAddInGap: (String) -> Unit,
    onOpenTask: (TaskItem) -> Unit
) {
    val c = LocalMyDayColors.current
    val overdueAmber = Color(0xFFF08C00)
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current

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
            .background(c.paper)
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
        // U-shaped pinned header stopping right after the date strip (no background graphics)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(bottomStart = bottomRadius, bottomEnd = bottomRadius))
                .background(
                    Brush.verticalGradient(
                        if (c.isDark) {
                            // Keep the dark header lifted from the page canvas instead of crushing it to black.
                            listOf(c.forest, c.second)
                        } else {
                            listOf(
                                Color(
                                    red = (c.forest.red * 0.78f).coerceIn(0f, 1f),
                                    green = (c.forest.green * 0.78f).coerceIn(0f, 1f),
                                    blue = (c.forest.blue * 0.78f).coerceIn(0f, 1f),
                                    alpha = 1f
                                ),
                                Color(
                                    red = (c.second.red * 0.68f).coerceIn(0f, 1f),
                                    green = (c.second.green * 0.68f).coerceIn(0f, 1f),
                                    blue = (c.second.blue * 0.68f).coerceIn(0f, 1f),
                                    alpha = 1f
                                )
                            )
                        }
                    )
                )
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
                        color = Color.White.copy(alpha = 0.14f)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.Notifications, contentDescription = "Notifications", tint = Color.White, modifier = Modifier.size(20.dp))
                        }
                    }
                    Text(
                        text = if (collapseFraction > 0.72f && focusTask != null) "My Day · ${focusTask.start}" else "My Day",
                        color = Color.White,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = if (collapseFraction > 0.72f) 15.sp else 18.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Surface(
                        modifier = Modifier.size(actionSize).clickable(onClick = onSync),
                        shape = CircleShape,
                        color = Color.White.copy(alpha = 0.14f)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.Sync, contentDescription = "Sync", tint = Color.White, modifier = Modifier.size(20.dp))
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
                    onHeroGradient = true
                )
            }
        }

        // Collapsible top section directly under the date strip: max 2 compact lines when collapsed
        val labelEntries = remember(holidaysForDay, eventsForDay) {
            holidaysForDay.map { LabelBadgeEntry(true, "☀ ${it.name}", Color(0xFFE09B16)) } +
                eventsForDay.mapIndexed { index, event ->
                    val emoji = if (event.kind == "Birthday") "🎂" else "💍"
                    val accent = if (index % 2 == 0) Color(0xFFE64980) else Color(0xFF4C6EF5)
                    LabelBadgeEntry(false, "$emoji ${event.name}'s ${event.kind}", accent)
                }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 10.dp)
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
                    // Full-width equal-width holiday/event badges (<=3) or horizontal LazyRow (>3)
                    if (labelEntries.isNotEmpty()) {
                        if (labelEntries.size <= 3) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                labelEntries.forEach { entry ->
                                    Row(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(CircleShape)
                                            .background(c.card)
                                            .border(1.dp, entry.accent.copy(alpha = 0.35f), CircleShape)
                                            .padding(horizontal = 12.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(7.dp)
                                                .clip(CircleShape)
                                                .background(entry.accent)
                                        )
                                        Text(
                                            text = entry.text,
                                            color = entry.accent,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        } else {
                            LazyRow(
                                modifier = Modifier.fillMaxWidth(),
                                contentPadding = PaddingValues(horizontal = 14.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                items(labelEntries.size) { idx ->
                                    val entry = labelEntries[idx]
                                    Row(
                                        modifier = Modifier
                                            .width(178.dp)
                                            .clip(CircleShape)
                                            .background(c.card)
                                            .border(1.dp, entry.accent.copy(alpha = 0.35f), CircleShape)
                                            .padding(horizontal = 12.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(7.dp)
                                                .clip(CircleShape)
                                                .background(entry.accent)
                                        )
                                        Text(
                                            text = entry.text,
                                            color = entry.accent,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Theme-accented standalone focus task card
                    if (focusTask != null) {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp)
                                .shadow(6.dp, RoundedCornerShape(22.dp))
                                .clickable { onOpenTask(focusTask) },
                            shape = RoundedCornerShape(22.dp),
                            color = c.forest
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(1.dp, c.lime.copy(alpha = 0.35f), RoundedCornerShape(22.dp))
                                    .padding(16.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(9.dp)
                                                .clip(CircleShape)
                                                .background(c.lime)
                                        )
                                        Text(
                                            text = if (focusTask.isDone) "DONE" else "PENDING",
                                            color = c.lime,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.ExtraBold
                                        )
                                    }
                                    Text(
                                        text = "$doneCount of $totalCount done",
                                        color = Color.White.copy(alpha = 0.85f),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                                Spacer(Modifier.height(12.dp))
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                                ) {
                                    AnimatedFocusTaskArt(
                                        title = focusTask.title,
                                        category = focusTask.category,
                                        modifier = Modifier.size(84.dp, 68.dp)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = focusTask.title,
                                            color = Color.White,
                                            fontSize = 18.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Spacer(Modifier.height(10.dp))
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            PillTag(
                                                text = if (focusTask.isDone) "Completed" else "Not done yet",
                                                bg = c.lime,
                                                fg = c.onAccent,
                                                bold = true
                                            )
                                            PillTag(
                                                text = "${focusTask.start} – ${focusTask.end}",
                                                bg = Color.White.copy(alpha = 0.16f),
                                                fg = Color.White
                                            )
                                            PillTag(
                                                text = focusTask.category,
                                                bg = c.lime.copy(alpha = 0.2f),
                                                fg = c.lime,
                                                bold = true
                                            )
                                        }
                                        if (focusCarryOver != null) {
                                            Spacer(Modifier.height(6.dp))
                                            Text(focusCarryOver, color = Color.White.copy(alpha = 0.72f), fontSize = 11.sp)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Compact downtime badges row
                    if (upcomingDowntime.isNotEmpty()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 2.dp),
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
                                    color = c.forest,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    textDecoration = TextDecoration.Underline,
                                    modifier = Modifier.clickable(onClick = onSeeAllDowntime)
                                )
                            }
                            if (upcomingDowntime.size <= 3) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    upcomingDowntime.forEach { entry ->
                                        val badgeAccent = if (entry.isBook) Color(0xFF0F9D8A) else Color(0xFF9B5DE5)
                                        Row(
                                            modifier = Modifier
                                                .weight(1f)
                                                .clip(CircleShape)
                                                .background(badgeAccent.copy(alpha = if (c.isDark) 0.24f else 0.12f))
                                                .border(1.dp, badgeAccent.copy(alpha = 0.72f), CircleShape)
                                                .clickable(onClick = onSeeAllDowntime)
                                                .padding(horizontal = 12.dp, vertical = 9.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(7.dp)
                                        ) {
                                            Icon(
                                                imageVector = if (entry.isBook) Icons.Rounded.MenuBook else Icons.Rounded.Movie,
                                                contentDescription = null,
                                                tint = badgeAccent,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Text(
                                                text = "${entry.title} · ${entry.subtitle.substringAfter(", ", entry.subtitle)}",
                                                color = badgeAccent,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 12.sp,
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
                                    items(upcomingDowntime.size) { idx ->
                                        val entry = upcomingDowntime[idx]
                                        val badgeAccent = if (entry.isBook) c.second else c.forest
                                        Row(
                                            modifier = Modifier
                                                .width(184.dp)
                                                .clip(CircleShape)
                                                .background(c.card)
                                                .border(1.dp, badgeAccent.copy(alpha = 0.35f), CircleShape)
                                                .clickable(onClick = onSeeAllDowntime)
                                                .padding(horizontal = 12.dp, vertical = 9.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(7.dp)
                                        ) {
                                            Icon(
                                                imageVector = if (entry.isBook) Icons.Rounded.MenuBook else Icons.Rounded.Movie,
                                                contentDescription = null,
                                                tint = badgeAccent,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Text(
                                                text = "${entry.title} · ${entry.subtitle.substringAfter(", ", entry.subtitle)}",
                                                color = badgeAccent,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 12.sp,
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
                            text = if (focusTask != null) "Focus · ${focusTask.title} (${focusTask.start})" else "My Day",
                            color = if (c.isDark) c.lime else c.ink,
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
                            color = c.mute,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                    // Line 2: Holidays/events + downtime badges always preserved (horizontal scroll if >3)
                    val downtimeEntries = upcomingDowntime.map { entry ->
                        val t = entry.subtitle.substringAfter(", ", entry.subtitle)
                        val iconTag = if (entry.isBook) "📖" else "🎬"
                        "$iconTag ${entry.title} · $t" to (if (entry.isBook) c.second else c.lime)
                    }
                    val line2Items = buildList {
                        labelEntries.forEach { add(it.text to it.accent) }
                        if (size < 2) {
                            downtimeEntries.take(maxOf(2 - size, if (labelEntries.isEmpty()) upcomingDowntime.size else 1)).forEach { add(it) }
                        } else {
                            downtimeEntries.take(2).forEach { add(it) }
                        }
                    }
                    if (line2Items.isNotEmpty()) {
                        if (line2Items.size <= 3) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                line2Items.forEach { (txt, accent) ->
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(CircleShape)
                                            .background(c.card)
                                            .border(1.dp, accent.copy(alpha = 0.3f), CircleShape)
                                            .padding(horizontal = 10.dp, vertical = 4.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = txt,
                                            color = if (c.isDark) c.ink else accent,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            letterSpacing = 0.1.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        } else {
                            LazyRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                items(line2Items.size) { idx ->
                                    val (txt, accent) = line2Items[idx]
                                    Box(
                                        modifier = Modifier
                                            .width(156.dp)
                                            .clip(CircleShape)
                                            .background(c.card)
                                            .border(1.dp, accent.copy(alpha = 0.3f), CircleShape)
                                            .padding(horizontal = 10.dp, vertical = 4.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = txt,
                                            color = if (c.isDark) c.ink else accent,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            letterSpacing = 0.1.sp,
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
        }

        // Scrollable task timeline
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clipToBounds(),
            contentPadding = PaddingValues(top = 8.dp, bottom = 152.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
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
                                Box(Modifier.size(38.dp).clip(CircleShape).background(c.forest), contentAlignment = Alignment.Center) {
                                    Text("✦", color = c.lime, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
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
            }
            itemsIndexed(tasks, key = { _, t -> t.id }) { index, row ->
                if (index > 0) {
                    val prevTask = tasks[index - 1]
                    val gapMin = gapMinutesBetween(prevTask.end, row.start)
                    if (gapMin >= 10) {
                        val gapHeight = (gapMin.coerceIn(15, 120) * 0.65f).dp.coerceIn(40.dp, 72.dp)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(gapHeight)
                                .padding(horizontal = 16.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onAddInGap(prevTask.end) },
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Spacer(Modifier.width(42.dp))
                            val dashColor = categoryColor(prevTask.category)
                            Canvas(modifier = Modifier.width(48.dp).fillMaxHeight()) {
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
                                    start = Offset.Zero,
                                    end = Offset(size.width, 0f),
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

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .animateItem()
                        .padding(horizontal = 14.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = row.start,
                        color = c.mute,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.width(44.dp)
                    )

                    val fillTarget = elapsedFillFraction(row.start, row.end, row.isDone)
                    val animatedFill by animateFloatAsState(
                        targetValue = fillTarget,
                        animationSpec = tween(durationMillis = 420),
                        label = "capsuleElapsedFill"
                    )
                    Box(
                        modifier = Modifier
                            .width(34.dp)
                            .height(58.dp)
                            .clip(CircleShape)
                            .background(accent.copy(alpha = 0.14f))
                            .border(2.dp, accent, CircleShape),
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
                            .clickable { onOpenTask(row) }
                            .padding(horizontal = 14.dp)
                    ) {
                        Text(
                            text = row.title,
                            color = if (row.isDone) c.mute else c.ink,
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
                                .clickable { onToggleTask(row.id) },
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

            item(key = "stats_rings") {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    BareRingStat(scoreText, "Score", scorePercent, c.second)
                    BareRingStat(tasksRingText, "Tasks", tasksRingPercent, c.forest)
                    BareRingStat(habitsRingText, "Habits", habitsRingPercent, c.lime)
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
    val slate = Color.White.copy(alpha = 0.25f)
    val screen = c.second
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
                drawPath(torso, accent.copy(alpha = 0.85f))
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
    val holidayTone = Color(0xFFFFA8A8)
    val weekdayColor = when {
        day.isSelected -> Color(0xFFD4FF48)
        isHoliday -> holidayTone
        onHeroGradient -> Color.White.copy(alpha = 0.85f)
        else -> c.mute
    }
    val dayNumColor = when {
        day.isSelected && isHoliday -> Color(0xFF15352D)
        day.isSelected -> Color(0xFF15352D)
        isHoliday -> holidayTone
        onHeroGradient -> Color.White
        else -> c.ink
    }
    val selectedCardBg = Color(0xFFF8F7F3)
    val cellScale by animateFloatAsState(
        targetValue = if (day.isSelected) 1.05f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "dayCellScale"
    )
    val animatedHeaderBg by animateColorAsState(
        targetValue = if (day.isSelected) Color(0xFF15352D) else Color.Transparent,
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
    return if (diff > 0) diff else 0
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
