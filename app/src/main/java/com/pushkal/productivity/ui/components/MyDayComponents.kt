package com.pushkal.productivity.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PersonOutline
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.WorkOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pushkal.productivity.ui.model.AppRoute
import com.pushkal.productivity.ui.theme.LocalMyDayColors
import kotlin.math.abs

private val BuiltInCategoryColors = mapOf(
    "Work" to Color(0xFF2878D0),
    "Team" to Color(0xFF0D9488),
    "Product" to Color(0xFF5263C7),
    "Learning" to Color(0xFF8655C7),
    "Personal" to Color(0xFFE07845),
    "Health" to Color(0xFF269B70),
    "Finance" to Color(0xFFB18420),
    "Errands" to Color(0xFFD45B32),
    "Creative" to Color(0xFFC34F91),
    "Home" to Color(0xFF98704D),
    "Social" to Color(0xFF168DA8),
    "Custom" to Color(0xFF788493)
)

private val CustomCategoryPalette = listOf(
    Color(0xFF2878D0),
    Color(0xFF8655C7),
    Color(0xFF0D9488),
    Color(0xFF269B70),
    Color(0xFFD45B32),
    Color(0xFFC34F91),
    Color(0xFF5263C7),
    Color(0xFF168DA8),
    Color(0xFFB18420),
    Color(0xFF98704D),
    Color(0xFF6B8E23),
    Color(0xFFB65C9A),
    Color(0xFF477D9E),
    Color(0xFF9B6AC6),
    Color(0xFFCC7953),
    Color(0xFF657A91)
)

val DefaultTaskCategories = listOf(
    "Work", "Team", "Product", "Learning", "Personal",
    "Health", "Finance", "Errands", "Creative", "Home", "Social", "Custom"
)

fun categoryColor(category: String): Color {
    val trimmed = category.trim()
    BuiltInCategoryColors[trimmed]?.let { return it }
    if (trimmed.isEmpty()) return Color(0xFF868E96)
    val idx = abs(trimmed.lowercase().hashCode()) % CustomCategoryPalette.size
    return CustomCategoryPalette[idx]
}

fun categoryIcon(category: String): ImageVector {
    val v = category.lowercase()
    return when {
        v.contains("team") || v.contains("social") || v.contains("call") || v.contains("meet") -> Icons.Rounded.Groups
        v.contains("product") -> Icons.Rounded.Inventory2
        v.contains("work") -> Icons.Rounded.WorkOutline
        v.contains("learn") || v.contains("study") || v.contains("read") -> Icons.Rounded.MenuBook
        v.contains("health") || v.contains("gym") || v.contains("fitness") -> Icons.Rounded.FitnessCenter
        v.contains("finance") || v.contains("budget") || v.contains("tax") -> Icons.Rounded.AccountBalanceWallet
        v.contains("errand") || v.contains("shop") || v.contains("grocer") -> Icons.Rounded.ShoppingBag
        v.contains("creat") || v.contains("design") || v.contains("art") -> Icons.Rounded.Palette
        v.contains("home") || v.contains("house") || v.contains("clean") -> Icons.Rounded.Home
        v.contains("personal") -> Icons.Rounded.PersonOutline
        else -> Icons.Rounded.Category
    }
}

@Composable
fun MyDayTopBar(
    title: String,
    onNotifications: () -> Unit,
    onSync: () -> Unit
) {
    val c = LocalMyDayColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Surface(
            modifier = Modifier.size(40.dp).clickable(onClick = onNotifications),
            shape = RoundedCornerShape(12.dp),
            color = c.card
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Notifications, contentDescription = "Notifications", tint = c.ink, modifier = Modifier.size(20.dp))
            }
        }
        Text(title, color = c.ink, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
        Surface(
            modifier = Modifier.size(40.dp).clickable(onClick = onSync),
            shape = RoundedCornerShape(12.dp),
            color = c.card
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Sync, contentDescription = "Sync", tint = c.ink, modifier = Modifier.size(20.dp))
            }
        }
    }
}

@Composable
fun ConicProgressRing(
    percent: Float,
    color: Color,
    size: Dp,
    strokeWidth: Dp = 6.dp,
    trackColor: Color? = null,
    centerColor: Color? = null,
    content: @Composable () -> Unit
) {
    val colors = LocalMyDayColors.current
    val animatedSweep by animateFloatAsState(
        targetValue = (percent.coerceIn(0f, 100f) / 100f) * 360f,
        animationSpec = tween(durationMillis = 550, easing = FastOutSlowInEasing),
        label = "ringSweep"
    )

    Box(modifier = Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val stroke = Stroke(width = strokeWidth.toPx(), cap = StrokeCap.Round)
            drawArc(
                color = trackColor ?: colors.card,
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                style = stroke
            )
            drawArc(
                color = color,
                startAngle = -90f,
                sweepAngle = animatedSweep,
                useCenter = false,
                style = stroke
            )
        }
        if (centerColor != null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(strokeWidth + 2.dp)
                    .clip(CircleShape)
                    .background(centerColor),
                contentAlignment = Alignment.Center
            ) {
                content()
            }
        } else {
            content()
        }
    }
}

@Composable
fun FloatingForestDock(
    currentRoute: AppRoute,
    addMenuOpen: Boolean,
    moreMenuOpen: Boolean,
    onSelectRoute: (AppRoute) -> Unit,
    onToggleAdd: () -> Unit,
    onToggleMore: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalMyDayColors.current
    val fabRotation by animateFloatAsState(
        targetValue = if (addMenuOpen) 45f else 0f,
        animationSpec = tween(180),
        label = "fabRotate"
    )

    Surface(
        modifier = modifier
            .widthIn(max = 420.dp)
            .fillMaxWidth()
            .height(68.dp)
            .shadow(18.dp, RoundedCornerShape(26.dp))
            .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(26.dp)),
        shape = RoundedCornerShape(26.dp),
        color = if (colors.isDark) Color.Black else colors.forest,
        contentColor = if (colors.isDark) Color.White else colors.onAccent
    ) {
        Row(
            modifier = Modifier.fillMaxSize().padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            DockItem(Icons.Rounded.Home, "Home", currentRoute == AppRoute.HOME, if (colors.isDark) Color.White else colors.onAccent) { onSelectRoute(AppRoute.HOME) }
            DockItem(Icons.Rounded.CalendarMonth, "Calendar", currentRoute == AppRoute.CALENDAR, if (colors.isDark) Color.White else colors.onAccent) { onSelectRoute(AppRoute.CALENDAR) }

            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(CircleShape)
                    .background(if (colors.isDark) Color(0xFFE4E4E7) else colors.card)
                    .clickable(onClick = onToggleAdd),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier.size(28.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = "Add",
                        tint = if (colors.isDark) Color.Black else colors.forest,
                        modifier = Modifier
                            .size(24.dp)
                            .rotate(fabRotation)
                    )
                }
            }

            DockItem(Icons.Rounded.BarChart, "Insights", currentRoute == AppRoute.INSIGHTS, if (colors.isDark) Color.White else colors.onAccent) { onSelectRoute(AppRoute.INSIGHTS) }
            val inMore = currentRoute in setOf(
                AppRoute.POMODORO, AppRoute.PLAN, AppRoute.DOWNTIME, AppRoute.EVENTS, AppRoute.SETTINGS
            )
            DockItem(
                icon = Icons.Rounded.GridView,
                label = "More",
                selected = moreMenuOpen || inMore,
                ink = if (colors.isDark) Color.White else colors.onAccent,
                onClick = onToggleMore
            )
        }
    }
}

@Composable
private fun DockItem(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    ink: Color,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .width(64.dp)
            .height(48.dp)
            .clip(RoundedCornerShape(15.dp))
            .background(if (selected) ink.copy(alpha = 0.12f) else Color.Transparent)
            .clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = ink,
            modifier = Modifier.size(21.dp)
        )
        Text(
            text = label,
            color = ink,
            fontSize = 10.sp,
            maxLines = 1
        )
    }
}
