package com.pushkal.productivity.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * Compatibility wrapper retained for existing call sites.
 * Swipe-to-delete is disabled throughout the app; deletion remains available
 * through the explicit actions and confirmation dialogs.
 */
@Composable
fun SwipeToDeleteRow(
    modifier: Modifier = Modifier,
    onDeleteRequested: () -> Unit,
    content: @Composable () -> Unit
) {
    Box(modifier = modifier.fillMaxWidth()) {
        content()
    }
}
