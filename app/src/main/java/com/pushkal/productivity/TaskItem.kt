package com.pushkal.productivity

/**
 * Shared task model used by the workbook import/export code.
 *
 * Kept outside MainActivity so the data layer remains available when the
 * original My Day HTML interface is hosted in a WebView.
 */
data class TaskItem(
    val id: Long = System.currentTimeMillis(),
    val title: String,
    val date: String,
    val start: String = "09:00",
    val end: String = "10:00",
    val category: String = "Personal",
    val high: Boolean = false,
    val notes: String = "",
    val done: Boolean = false
)
