package com.pushkal.productivity.nativeapp

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.SelfImprovement
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.room.Room
import kotlinx.coroutines.launch
import java.time.LocalDate

private enum class NativeDestination(val label: String) {
    HOME("My Day"), INSIGHTS("Insights"), DOWNTIME("Downtime"), EVENTS("Events"), SETTINGS("Settings")
}

/**
 * Native Compose application shell. This is the first screen layer of the staged
 * migration; the legacy launcher remains active until every workflow and import path
 * has been migrated and verified.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NativeProductivityApp(context: Context) {
    val database = remember { ProductivityDatabase.get(context) }
    val dao = remember { database.productivityDao() }
    val tasks by dao.observeTasks().collectAsState(initial = emptyList())
    val downtime by dao.observeDowntime().collectAsState(initial = emptyList())
    val events by dao.observeEvents().collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()
    var destination by remember { mutableStateOf(NativeDestination.HOME) }
    var showAddTask by remember { mutableStateOf(false) }
    var taskTitle by remember { mutableStateOf("") }
    var taskCategory by remember { mutableStateOf("Personal") }
    var palette by remember { mutableStateOf(AppPalette.FOREST) }
    var appearance by remember { mutableStateOf(AppearanceMode.SYSTEM) }
    val dark = when (appearance) {
        AppearanceMode.SYSTEM -> androidx.compose.foundation.isSystemInDarkTheme()
        AppearanceMode.LIGHT -> false
        AppearanceMode.DARK -> true
    }

    LaunchedEffect(Unit) {
        DemoDataSeeder(database).seedIfEmpty()
        val savedPalette = dao.getSetting("app_theme")?.value
        palette = AppPalette.entries.firstOrNull { it.name.equals(savedPalette, true) } ?: AppPalette.FOREST
        val savedAppearance = dao.getSetting("appearance_mode")?.value
        appearance = AppearanceMode.entries.firstOrNull { it.name.equals(savedAppearance, true) } ?: AppearanceMode.SYSTEM
    }

    MaterialTheme(colorScheme = NativePalettes.colorScheme(palette, dark)) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text(destination.label, style = MaterialTheme.typography.titleLarge) },
                    actions = {
                        if (destination == NativeDestination.HOME) {
                            IconButton(onClick = { showAddTask = true }) {
                                Icon(Icons.Default.Add, contentDescription = "Add task")
                            }
                        }
                    }
                )
            },
            bottomBar = {
                NavigationBar {
                    NativeDestination.entries.forEach { item ->
                        val icon = when (item) {
                            NativeDestination.HOME -> Icons.Default.Home
                            NativeDestination.INSIGHTS -> Icons.Default.BarChart
                            NativeDestination.DOWNTIME -> Icons.Default.SelfImprovement
                            NativeDestination.EVENTS -> Icons.Default.CalendarMonth
                            NativeDestination.SETTINGS -> Icons.Default.Settings
                        }
                        NavigationBarItem(
                            selected = destination == item,
                            onClick = { destination = item },
                            icon = { Icon(icon, contentDescription = item.label) },
                            label = { Text(item.label) }
                        )
                    }
                }
            },
            floatingActionButton = {
                if (destination == NativeDestination.HOME) {
                    FloatingActionButton(onClick = { showAddTask = true }) {
                        Icon(Icons.Default.Add, contentDescription = "Add task")
                    }
                }
            }
        ) { padding ->
            when (destination) {
                NativeDestination.HOME -> HomeScreen(
                    tasks.filter { it.date == LocalDate.now().toString() },
                    modifier = Modifier.padding(padding),
                    onToggle = { task -> scope.launch { dao.updateTask(task.copy(completed = !task.completed, updatedAt = System.currentTimeMillis())) } }
                )
                NativeDestination.INSIGHTS -> InsightsScreen(tasks, Modifier.padding(padding))
                NativeDestination.DOWNTIME -> SimpleRecordScreen(
                    title = "Your downtime", empty = "No downtime logged yet.",
                    rows = downtime.map { "${it.title} · ${it.kind} · ${it.date}" },
                    modifier = Modifier.padding(padding)
                )
                NativeDestination.EVENTS -> SimpleRecordScreen(
                    title = "Upcoming events", empty = "No events added yet.",
                    rows = events.sortedBy { it.date }.map { "${it.title} · ${it.date}" },
                    modifier = Modifier.padding(padding)
                )
                NativeDestination.SETTINGS -> SettingsScreen(
                    palette, appearance,
                    onPalette = { value ->
                        palette = value
                        scope.launch { dao.putSetting(AppSettingRecord("app_theme", value.name.lowercase())) }
                    },
                    onAppearance = { value ->
                        appearance = value
                        scope.launch { dao.putSetting(AppSettingRecord("appearance_mode", value.name.lowercase())) }
                    },
                    modifier = Modifier.padding(padding)
                )
            }
        }
    }

    if (showAddTask) {
        AlertDialog(
            onDismissRequest = { showAddTask = false },
            title = { Text("New task") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(taskTitle, { taskTitle = it }, label = { Text("Task name") }, singleLine = true)
                    OutlinedTextField(taskCategory, { taskCategory = it }, label = { Text("Category") }, singleLine = true)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val title = taskTitle.trim()
                    if (title.isNotEmpty()) scope.launch {
                        dao.insertTask(TaskRecord(title = title, date = LocalDate.now().toString(), category = taskCategory.trim().ifBlank { "Personal" }))
                        taskTitle = ""
                        taskCategory = "Personal"
                        showAddTask = false
                    }
                }) { Text("Add task") }
            },
            dismissButton = { TextButton(onClick = { showAddTask = false }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun HomeScreen(tasks: List<TaskRecord>, modifier: Modifier = Modifier, onToggle: (TaskRecord) -> Unit) {
    val done = tasks.count { it.completed }
    Column(modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 16.dp)) {
        Text(LocalDate.now().toString(), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(8.dp))
        Text("Today’s focus", style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(16.dp))
        Card(shape = RoundedCornerShape(24.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(Modifier.fillMaxWidth().padding(20.dp)) {
                Text("Daily progress", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                LinearProgressIndicator(progress = { if (tasks.isEmpty()) 0f else done.toFloat() / tasks.size }, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                Text("$done of ${tasks.size} tasks completed", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.height(20.dp))
        Text("Tasks", style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(8.dp))
        if (tasks.isEmpty()) {
            EmptyState("Nothing planned for today. Add a task to get started.")
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(tasks, key = { it.id }) { task ->
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = task.completed, onCheckedChange = { onToggle(task) })
                            Column(Modifier.weight(1f)) {
                                Text(task.title, style = MaterialTheme.typography.titleMedium)
                                Text("${task.startTime}–${task.endTime} · ${task.category}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (task.completed) Icon(Icons.Default.CheckCircle, contentDescription = "Completed", tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InsightsScreen(tasks: List<TaskRecord>, modifier: Modifier = Modifier) {
    val completed = tasks.count { it.completed }
    val rate = if (tasks.isEmpty()) 0 else completed * 100 / tasks.size
    Column(modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Your consistency", style = MaterialTheme.typography.headlineMedium)
        Card(shape = RoundedCornerShape(24.dp)) {
            Column(Modifier.fillMaxWidth().padding(20.dp)) {
                Text("$rate%", style = MaterialTheme.typography.displayMedium, color = MaterialTheme.colorScheme.primary)
                Text("Completion across ${tasks.size} recorded tasks")
                Spacer(Modifier.height(12.dp))
                LinearProgressIndicator(progress = { rate / 100f }, modifier = Modifier.fillMaxWidth())
            }
        }
        Text("$completed completed", style = MaterialTheme.typography.titleMedium)
        Text("${tasks.size - completed} remaining", color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun SimpleRecordScreen(title: String, empty: String, rows: List<String>, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(title, style = MaterialTheme.typography.headlineMedium)
        if (rows.isEmpty()) EmptyState(empty) else LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(rows) { row -> Card { Text(row, Modifier.fillMaxWidth().padding(16.dp)) } }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SettingsScreen(
    palette: AppPalette, appearance: AppearanceMode,
    onPalette: (AppPalette) -> Unit, onAppearance: (AppearanceMode) -> Unit,
    modifier: Modifier = Modifier
) {
    var paletteExpanded by remember { mutableStateOf(false) }
    var appearanceExpanded by remember { mutableStateOf(false) }
    Column(modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text("Appearance", style = MaterialTheme.typography.headlineMedium)
        ExposedDropdownMenuBox(expanded = paletteExpanded, onExpandedChange = { paletteExpanded = it }) {
            OutlinedTextField(palette.label, {}, readOnly = true, label = { Text("Theme") }, trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(paletteExpanded) }, modifier = Modifier.menuAnchor().fillMaxWidth())
            ExposedDropdownMenu(expanded = paletteExpanded, onDismissRequest = { paletteExpanded = false }) {
                AppPalette.entries.forEach { value -> DropdownMenuItem(text = { Text(value.label) }, onClick = { onPalette(value); paletteExpanded = false }) }
            }
        }
        ExposedDropdownMenuBox(expanded = appearanceExpanded, onExpandedChange = { appearanceExpanded = it }) {
            OutlinedTextField(appearance.name.lowercase().replaceFirstChar { it.uppercase() }, {}, readOnly = true, label = { Text("Appearance mode") }, trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(appearanceExpanded) }, modifier = Modifier.menuAnchor().fillMaxWidth())
            ExposedDropdownMenu(expanded = appearanceExpanded, onDismissRequest = { appearanceExpanded = false }) {
                AppearanceMode.entries.forEach { value -> DropdownMenuItem(text = { Text(value.name.lowercase().replaceFirstChar { it.uppercase() }) }, onClick = { onAppearance(value); appearanceExpanded = false }) }
            }
        }
        Text("Native Android interface · Jetpack Compose + Material 3", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun EmptyState(message: String) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
        Text(message, Modifier.fillMaxWidth().padding(18.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
