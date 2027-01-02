package com.pushkal.productivity.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.IntOffset
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.layout.onSizeChanged
import kotlin.math.roundToInt

/** Reveals a delete affordance on left swipe; deletion is delegated so the owner can confirm first. */
@Composable
fun SwipeToDeleteRow(
    modifier: Modifier = Modifier,
    onDeleteRequested: () -> Unit,
    content: @Composable () -> Unit
) {
    var dragOffset by remember { mutableFloatStateOf(0f) }
    var rowWidth by remember { mutableFloatStateOf(1f) }
    val currentOnDeleteRequested by rememberUpdatedState(onDeleteRequested)
    val animatedOffset by animateFloatAsState(dragOffset, label = "swipeDeleteOffset")
    BoxWithConstraints(
        modifier = modifier
            .onSizeChanged { rowWidth = it.width.toFloat().coerceAtLeast(1f) }
            .clip(RoundedCornerShape(16.dp))
    ) {
        Box(
            modifier = Modifier.fillMaxSize().background(Color(0xFF9F252D)).padding(end = 18.dp),
            contentAlignment = Alignment.CenterEnd
        ) {
            androidx.compose.foundation.layout.Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = Color.White)
                Text("Delete", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .offset { IntOffset(animatedOffset.roundToInt(), 0) }
                .pointerInput(rowWidth) {
                    detectHorizontalDragGestures(
                        onHorizontalDrag = { change, amount ->
                            change.consume()
                            dragOffset = (dragOffset + amount).coerceIn(-rowWidth * 0.42f, 0f)
                        },
                        onDragEnd = {
                            if (dragOffset <= -rowWidth * 0.24f) currentOnDeleteRequested()
                            dragOffset = 0f
                        },
                        onDragCancel = { dragOffset = 0f }
                    )
                }
        ) { content() }
    }
}
