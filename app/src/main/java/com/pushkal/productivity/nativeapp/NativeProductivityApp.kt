package com.pushkal.productivity.nativeapp

import android.content.Context
import android.os.Build
import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.BackHandler
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.background
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.clickable
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.temporal.ChronoUnit

private enum class NativeDestination(val label: String) {
    HOME("My Day"), INSIGHTS("Insights"), DOWNTIME("Downtime"), EVENTS("Events"),
    MORE("More"), HABITS("Habits"), LIBRARY("Library"), HOLIDAYS("Holidays"),
    CATEGORIES("Categories"), FOCUS("Focus"), SETTINGS("Settings")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NativeProductivityApp(context: Context, initialPalette: AppPalette = AppPalette.FOREST, initialAppearance: AppearanceMode = AppearanceMode.SYSTEM) {
    var pinEnabled by remember { mutableStateOf(NativePinLock.isEnabled(context)) }
    var locked by remember { mutableStateOf(pinEnabled) }
    var showPinDialog by remember { mutableStateOf(false) }
    var currentPin by remember { mutableStateOf("") }
    var newPin by remember { mutableStateOf("") }
    var confirmPin by remember { mutableStateOf("") }
    var pinError by remember { mutableStateOf("") }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, pinEnabled) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP && pinEnabled) locked = true
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    BackHandler(enabled = locked) {}
    val initialDarkMode = when (initialAppearance) {
        AppearanceMode.SYSTEM -> androidx.compose.foundation.isSystemInDarkTheme()
        AppearanceMode.LIGHT -> false
        AppearanceMode.DARK -> true
    }
    MaterialTheme(colorScheme = NativePalettes.colorScheme(initialPalette, initialDarkMode)) {
        if (locked) {
            PinUnlockScreen { pin -> if (NativePinLock.verify(context, pin)) { locked = false; true } else false }
        } else {
            NativeProductivityContent(context, pinEnabled, { locked = true }, {
                currentPin = ""; newPin = ""; confirmPin = ""; pinError = ""; showPinDialog = true
            }, initialPalette, initialAppearance)
        }
        if (showPinDialog) {
            AlertDialog(
                onDismissRequest = { showPinDialog = false },
                title = { Text(if (pinEnabled) "Disable app lock" else "Set app lock") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (pinEnabled) {
                            OutlinedTextField(currentPin, { currentPin = it.filter(Char::isDigit).take(8) }, label = { Text("Current PIN") }, singleLine = true)
                        } else {
                            OutlinedTextField(newPin, { newPin = it.filter(Char::isDigit).take(8) }, label = { Text("Create 4–8 digit PIN") }, singleLine = true)
                            OutlinedTextField(confirmPin, { confirmPin = it.filter(Char::isDigit).take(8) }, label = { Text("Confirm PIN") }, singleLine = true)
                        }
                        if (pinError.isNotBlank()) Text(pinError, color = MaterialTheme.colorScheme.error)
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        if (pinEnabled) {
                            if (NativePinLock.verify(context, currentPin)) {
                                NativePinLock.disable(context); pinEnabled = false; showPinDialog = false
                            } else pinError = "Incorrect PIN."
                        } else if (newPin.length !in 4..8) pinError = "PIN must contain 4–8 digits."
                        else if (newPin != confirmPin) pinError = "PINs do not match."
                        else {
                            NativePinLock.save(context, newPin); pinEnabled = true; showPinDialog = false
                        }
                    }) { Text(if (pinEnabled) "Disable" else "Enable") }
                },
                dismissButton = { TextButton(onClick = { showPinDialog = false }) { Text("Cancel") } }
            )
        }
    }
}

@Composable
private fun PinUnlockScreen(onUnlock: (String) -> Boolean) {
    var pin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize().padding(28.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(Icons.Default.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(44.dp))
        Spacer(Modifier.height(16.dp))
        Text("Productivity Tracker is locked", style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(pin, { pin = it.filter(Char::isDigit).take(8); error = "" }, label = { Text("Enter PIN") }, singleLine = true)
        if (error.isNotBlank()) Text(error, color = MaterialTheme.colorScheme.error)
        Spacer(Modifier.height(12.dp))
        Button(onClick = { if (!onUnlock(pin)) error = "Incorrect PIN." }, modifier = Modifier.fillMaxWidth()) { Text("Unlock") }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NativeProductivityContent(context: Context, pinEnabled: Boolean, onLockNow: () -> Unit, onConfigurePin: () -> Unit, initialPalette: AppPalette, initialAppearance: AppearanceMode) {
    val database = remember { ProductivityDatabase.get(context) }
    val dao = remember { database.productivityDao() }
    val tasks by dao.observeTasks().collectAsState(initial = emptyList())
    val downtime by dao.observeDowntime().collectAsState(initial = emptyList())
    val events by dao.observeEvents().collectAsState(initial = emptyList())
    val holidays by dao.observeHolidays().collectAsState(initial = emptyList())
    val categories by dao.observeCategories().collectAsState(initial = emptyList())
    val habits by dao.observeHabits().collectAsState(initial = emptyList())
    val library by dao.observeLibraryItems().collectAsState(initial = emptyList())
    val sessions by dao.observeFocusSessions().collectAsState(initial = emptyList())
    val rules by dao.observeNotificationRules().collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()

    var destination by remember { mutableStateOf(NativeDestination.HOME) }
    var selectedDate by remember { mutableStateOf(LocalDate.now().toString()) }
    var showEditor by remember { mutableStateOf(false) }
    var showDatePicker by remember { mutableStateOf(false) }
    var showHolidayEditor by remember { mutableStateOf(false) }
    var palette by remember { mutableStateOf(initialPalette) }
    var appearance by remember { mutableStateOf(initialAppearance) }
    var title by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("Personal") }
    var start by remember { mutableStateOf("09:00") }
    var end by remember { mutableStateOf("10:00") }
    var notes by remember { mutableStateOf("") }
    var kind by remember { mutableStateOf("sleep") }
    var date by remember { mutableStateOf(LocalDate.now().toString()) }
    var priority by remember { mutableStateOf("normal") }
    var fromDate by remember { mutableStateOf(LocalDate.now().toString()) }
    var toDate by remember { mutableStateOf(LocalDate.now().toString()) }
    var removeTasksForHoliday by remember { mutableStateOf(false) }
    var holidayDeleteCategories by remember { mutableStateOf(setOf<String>()) }
    var occursOnHoliday by remember { mutableStateOf(false) }
    var editId by remember { mutableStateOf<String?>(null) }
    var focusMinutes by remember { mutableIntStateOf(25) }
    var paletteExpanded by remember { mutableStateOf(false) }
    var appearanceExpanded by remember { mutableStateOf(false) }
    var workbookStatus by remember { mutableStateOf(if (NativeWorkbookBridge.savedWorkbook(context) != null) "Workbook connected." else "No workbook synced yet.") }
    var notificationStatus by remember { mutableStateOf("Reminders are not scheduled yet.") }
    var reminderMinutes by remember { mutableStateOf("") }
    var repeatDays by remember { mutableStateOf("") }

    val notificationPayload = remember(tasks, events) {
        val root = org.json.JSONObject(NativeWorkbookBridge.snapshot(tasks))
        val eventArray = org.json.JSONArray()
        events.forEach { event -> eventArray.put(org.json.JSONObject().put("id", event.id).put("date", event.date).put("name", event.title).put("type", event.eventType).put("notify", event.notificationEnabled)) }
        root.put("events", eventArray).put("settings", org.json.JSONObject().put("taskRem", true).put("habitRem", true))
        root.toString()
    }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) { NativeReminderScheduler.schedule(context, notificationPayload); notificationStatus = "Task and event reminders scheduled." }
        else notificationStatus = "Notification permission is disabled. Enable it in Android settings."
    }

    val createWorkbookLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")) { uri ->
        if (uri != null) scope.launch {
            runCatching {
                context.contentResolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
                NativeWorkbookBridge.create(context, uri, tasks)
            }.onSuccess { workbookStatus = "New workbook created and linked." }
             .onFailure { workbookStatus = "Workbook creation failed: ${it.message}" }
        }
    }
    val openWorkbookLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            runCatching {
                context.contentResolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
                val count = NativeWorkbookBridge.sync(context, uri, dao, tasks)
                count
            }.onSuccess { workbookStatus = "Workbook connected and synced · $it tasks." }
             .onFailure { workbookStatus = "Workbook sync failed: ${it.message}" }
        }
    }

    val dark = when (appearance) {
        AppearanceMode.SYSTEM -> androidx.compose.foundation.isSystemInDarkTheme()
        AppearanceMode.LIGHT -> false
        AppearanceMode.DARK -> true
    }
    LaunchedEffect(Unit) { DemoDataSeeder(database).seedIfEmpty() }
    fun openEditor(task: TaskRecord? = null) {
        title = task?.title.orEmpty()
        notes = task?.notes.orEmpty()
        start = task?.startTime ?: "09:00"
        end = task?.endTime ?: "10:00"
        date = task?.date ?: selectedDate
        category = task?.category ?: (categories.firstOrNull { !it.isDowntime }?.name ?: "Personal")
        kind = "sleep"
        priority = task?.priority ?: "normal"
        occursOnHoliday = task?.occursOnHoliday ?: false
        editId = task?.id
        reminderMinutes = runCatching {
            val values = org.json.JSONArray(task?.reminderJson ?: "")
            if (values.length() > 0) values.optInt(0).toString() else ""
        }.getOrDefault("")
        repeatDays = runCatching {
            val values = org.json.JSONArray(task?.recurrenceJson ?: "")
            (0 until values.length()).joinToString(",") { values.optInt(it).toString() }
        }.getOrDefault("")
        showEditor = true
    }

    if (showDatePicker) {
        val chosen = runCatching { LocalDate.parse(selectedDate) }.getOrDefault(LocalDate.now())
        DisposableEffect(selectedDate) {
            val dialog = android.app.DatePickerDialog(context, { _, year, month, day ->
                selectedDate = LocalDate.of(year, month + 1, day).toString()
                showDatePicker = false
            }, chosen.year, chosen.monthValue - 1, chosen.dayOfMonth)
            dialog.setOnDismissListener { showDatePicker = false }
            dialog.show()
            onDispose { dialog.dismiss() }
        }
    }
    MaterialTheme(colorScheme = NativePalettes.colorScheme(palette, dark)) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            topBar = {
                Row(
                    Modifier.fillMaxWidth().statusBarsPadding().height(56.dp).padding(horizontal = 16.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surface) {
                        IconButton(onClick = { destination = if (destination == NativeDestination.HOME) NativeDestination.MORE else NativeDestination.HOME }, modifier = Modifier.size(40.dp)) {
                            Icon(if (destination == NativeDestination.HOME) Icons.Default.Menu else Icons.Default.ArrowBack, contentDescription = "Menu", tint = MaterialTheme.colorScheme.onSurface)
                        }
                    }
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(destination.label, style = MaterialTheme.typography.titleSmall.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.ExtraBold))
                        if (destination == NativeDestination.HOME) {
                            Text(LocalDate.parse(selectedDate).format(java.time.format.DateTimeFormatter.ofPattern("EEEE, d MMM", java.util.Locale.getDefault())), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surface) {
                        IconButton(onClick = {
                            if (destination == NativeDestination.HOME) showDatePicker = true
                            else {
                            val uri = NativeWorkbookBridge.savedWorkbook(context)
                            if (uri == null) openWorkbookLauncher.launch(arrayOf("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", "application/octet-stream"))
                            else scope.launch {
                                runCatching { NativeWorkbookBridge.sync(context, uri, dao, tasks) }
                                    .onSuccess { workbookStatus = "Workbook synced · $it tasks." }
                                    .onFailure { workbookStatus = "Workbook sync failed: ${it.message}" }
                            }
                            }
                        }, modifier = Modifier.size(40.dp)) {
                            Icon(if (destination == NativeDestination.HOME) Icons.Default.CalendarMonth else Icons.Default.Sync, contentDescription = if (destination == NativeDestination.HOME) "Choose date" else "Sync", tint = MaterialTheme.colorScheme.onSurface)
                        }
                    }
                }
            },
            bottomBar = {
                Box(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 12.dp, vertical = 8.dp)) {
                    Surface(modifier = Modifier.fillMaxWidth().height(72.dp), shape = RoundedCornerShape(26.dp),
                        color = MaterialTheme.colorScheme.surface, shadowElevation = 12.dp) {
                        Row(Modifier.fillMaxSize().padding(horizontal = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                            val morePages = listOf(NativeDestination.MORE, NativeDestination.HABITS, NativeDestination.LIBRARY, NativeDestination.HOLIDAYS, NativeDestination.CATEGORIES, NativeDestination.FOCUS, NativeDestination.SETTINGS, NativeDestination.DOWNTIME)
                            val items = listOf(
                                Triple(NativeDestination.HOME, Icons.Default.Home, "Home"),
                                Triple(NativeDestination.EVENTS, Icons.Default.CalendarMonth, "Calendar"),
                                Triple(NativeDestination.INSIGHTS, Icons.Default.BarChart, "Insights"),
                                Triple(NativeDestination.MORE, Icons.Default.Menu, "More")
                            )
                            items.forEachIndexed { index, (target, icon, label) ->
                                if (index == 2) {
                                    Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                                        Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.primary, shadowElevation = 4.dp) {
                                            IconButton(onClick = { openEditor() }, modifier = Modifier.size(48.dp)) {
                                                Icon(Icons.Default.Add, "Add task", tint = MaterialTheme.colorScheme.onPrimary)
                                            }
                                        }
                                    }
                                }
                                val selected = if (target == NativeDestination.MORE) destination in morePages else destination == target
                                Column(Modifier.weight(1f).fillMaxHeight().clickable { destination = target },
                                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                                    Surface(shape = RoundedCornerShape(16.dp), color = if (selected) MaterialTheme.colorScheme.primaryContainer else androidx.compose.ui.graphics.Color.Transparent) {
                                        Icon(icon, label, Modifier.padding(horizontal = 12.dp, vertical = 4.dp).size(22.dp),
                                            tint = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Text(label, style = MaterialTheme.typography.labelSmall, color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }
        ) { padding ->
            when (destination) {
                NativeDestination.HOME -> HomeScreen(
                    tasks, selectedDate, holidays.firstOrNull { it.date == selectedDate },
                    onDateChange = { selectedDate = it },
                    modifier = Modifier.padding(padding),
                    onToggle = { task -> scope.launch {
                        val payload = runCatching { org.json.JSONObject(task.payloadJson) }.getOrElse { org.json.JSONObject() }
                        val doneDates = payload.optJSONArray("done") ?: org.json.JSONArray().apply { if (task.completed) put(task.date) }
                        val existing = (0 until doneDates.length()).filter { doneDates.optString(it) == selectedDate }
                        if (existing.isEmpty()) doneDates.put(selectedDate) else existing.asReversed().forEach { doneDates.remove(it) }
                        payload.put("done", doneDates)
                        val baseDone = (0 until doneDates.length()).any { doneDates.optString(it) == task.date }
                        dao.updateTask(task.copy(completed = baseDone, payloadJson = payload.toString(), updatedAt = System.currentTimeMillis()))
                    } },
                    onDelete = { task -> scope.launch { dao.deleteTask(task.id) } },
                    onEdit = { task -> openEditor(task) },
                    onMove = { first, second -> scope.launch {
                        dao.updateTask(first.copy(startTime = second.startTime, endTime = second.endTime, updatedAt = System.currentTimeMillis()))
                        dao.updateTask(second.copy(startTime = first.startTime, endTime = first.endTime, updatedAt = System.currentTimeMillis()))
                    } }
                )
                NativeDestination.INSIGHTS -> InsightsScreen(tasks, downtime, sessions, Modifier.padding(padding))
                NativeDestination.DOWNTIME -> DowntimeScreen(
                    downtime, Modifier.padding(padding),
                    onDelete = { id -> scope.launch { dao.deleteDowntime(id) } }
                )
                NativeDestination.EVENTS -> EventsScreen(
                    events, Modifier.padding(padding),
                    onDelete = { id -> scope.launch { dao.deleteEvent(id) } },
                    onMarkHoliday = { showHolidayEditor = true }
                )
                NativeDestination.MORE -> MoreScreen(Modifier.padding(padding), onNavigate = { destination = it })
                NativeDestination.HABITS -> HabitScreen(
                    habits, modifier = Modifier.padding(padding),
                    onToggle = { habit -> scope.launch {
                        val history = runCatching { org.json.JSONObject(habit.historyJson) }.getOrElse { org.json.JSONObject() }
                        val today = LocalDate.now().toString()
                        history.put(today, !history.optBoolean(today, false))
                        dao.updateHabit(habit.copy(historyJson = history.toString()))
                    } },
                    onDelete = { id -> scope.launch { dao.deleteHabit(id) } }
                )
                NativeDestination.LIBRARY -> RecordScreen(
                    "Your library", library.map { Triple(it.id, it.title, "${it.itemType} · ${it.genre}") },
                    onDelete = { id -> scope.launch { dao.deleteLibraryItem(id) } }, modifier = Modifier.padding(padding)
                )
                NativeDestination.HOLIDAYS -> RecordScreen(
                    "Marked holidays", holidays.map { Triple(it.id, it.title, it.date) },
                    onDelete = { id -> scope.launch { dao.deleteHoliday(id) } }, modifier = Modifier.padding(padding),
                    headerAction = { TextButton(onClick = { showHolidayEditor = true }) { Text("Mark days off") } }
                )
                NativeDestination.CATEGORIES -> RecordScreen(
                    "Categories", categories.map { Triple(it.id, it.name, if (it.isDowntime) "Downtime" else "Task") },
                    onDelete = { id -> scope.launch { dao.deleteCategory(id) } }, modifier = Modifier.padding(padding)
                )
                NativeDestination.FOCUS -> FocusScreen(sessions, focusMinutes, { focusMinutes = it }, {
                    scope.launch { dao.insertFocusSession(FocusSessionRecord(startedAt = System.currentTimeMillis(), durationMinutes = focusMinutes, completed = true)) }
                }, Modifier.padding(padding))
                NativeDestination.SETTINGS -> SettingsScreen(
                    palette, appearance, paletteExpanded, appearanceExpanded,
                    onPaletteExpanded = { paletteExpanded = it }, onAppearanceExpanded = { appearanceExpanded = it },
                    onPalette = { value -> palette = value; scope.launch { dao.putSetting(AppSettingRecord("app_theme", value.name.lowercase())) } },
                    onAppearance = { value -> appearance = value; scope.launch { dao.putSetting(AppSettingRecord("appearance_mode", value.name.lowercase())) } },
                    notificationCount = rules.size,
                    pinEnabled = pinEnabled,
                    onConfigurePin = onConfigurePin,
                    onLockNow = onLockNow,
                    notificationStatus = notificationStatus,
                    onScheduleReminders = {
                        if (Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        else { NativeReminderScheduler.schedule(context, notificationPayload); notificationStatus = "Task and event reminders scheduled." }
                    },
                    workbookStatus = workbookStatus,
                    onCreateWorkbook = { createWorkbookLauncher.launch("Productivity Tracker.xlsx") },
                    onConnectWorkbook = { openWorkbookLauncher.launch(arrayOf("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", "application/octet-stream")) },
                    onSyncWorkbook = {
                        val uri = NativeWorkbookBridge.savedWorkbook(context)
                        if (uri == null) {
                            openWorkbookLauncher.launch(arrayOf("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", "application/octet-stream"))
                        } else scope.launch {
                            runCatching { NativeWorkbookBridge.sync(context, uri, dao, tasks) }
                                .onSuccess { workbookStatus = "Workbook synced · $it tasks." }
                                .onFailure { workbookStatus = "Workbook sync failed: ${it.message}" }
                        }
                    },
                    modifier = Modifier.padding(padding)
                )
            }
        }

        if (showEditor) {
            AlertDialog(
                onDismissRequest = { showEditor = false },
                title = { Text(if (destination == NativeDestination.HOME && editId != null) "Edit task" else when (destination) {
                    NativeDestination.DOWNTIME -> "Add downtime"
                    NativeDestination.EVENTS -> "Add event"
                    NativeDestination.HABITS -> "Add habit"
                    NativeDestination.LIBRARY -> "Add to library"
                    NativeDestination.CATEGORIES -> "Add category"
                    else -> "New task"
                }) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(title, { title = it }, label = { Text("Name") }, singleLine = true)
                        when (destination) {
                            NativeDestination.HOME -> {
                                OutlinedTextField(date, { date = it }, label = { Text("Date (YYYY-MM-DD)") }, singleLine = true)
                                OutlinedTextField(category, { category = it }, label = { Text("Category") }, singleLine = true)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedTextField(start, { start = it }, label = { Text("Start") }, modifier = Modifier.weight(1f), singleLine = true)
                                    OutlinedTextField(end, { end = it }, label = { Text("End") }, modifier = Modifier.weight(1f), singleLine = true)
                                }
                                OutlinedTextField(priority, { priority = it }, label = { Text("Priority: normal / high") }, singleLine = true)
                                OutlinedTextField(reminderMinutes, { reminderMinutes = it.filter(Char::isDigit).take(3) }, label = { Text("Reminder minutes before (optional)") }, singleLine = true)
                                OutlinedTextField(repeatDays, { repeatDays = it }, label = { Text("Repeat weekdays: 0–6, comma separated (optional)") }, singleLine = true)
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Checkbox(occursOnHoliday, { occursOnHoliday = it })
                                    Text("Occurs on holidays")
                                }
                            }
                            NativeDestination.DOWNTIME -> {
                                OutlinedTextField(date, { date = it }, label = { Text("Date (YYYY-MM-DD)") }, singleLine = true)
                                OutlinedTextField(kind, { kind = it }, label = { Text("Type: sleep, travel, relax, etc.") }, singleLine = true)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedTextField(start, { start = it }, label = { Text("Start") }, modifier = Modifier.weight(1f), singleLine = true)
                                    OutlinedTextField(end, { end = it }, label = { Text("End") }, modifier = Modifier.weight(1f), singleLine = true)
                                }
                            }
                            NativeDestination.EVENTS -> {
                                OutlinedTextField(date, { date = it }, label = { Text("Date (YYYY-MM-DD)") }, singleLine = true)
                                OutlinedTextField(kind, { kind = it }, label = { Text("Event type") }, singleLine = true)
                            }
                            NativeDestination.HABITS -> OutlinedTextField(notes, { notes = it }, label = { Text("Schedule / frequency") })
                            NativeDestination.LIBRARY -> {
                                OutlinedTextField(kind, { kind = it }, label = { Text("Type: book, movie, series, etc.") }, singleLine = true)
                                OutlinedTextField(category, { category = it }, label = { Text("Genre") }, singleLine = true)
                                OutlinedTextField(notes, { notes = it }, label = { Text("Notes") })
                            }
                            NativeDestination.CATEGORIES -> {
                                OutlinedTextField(category, { category = it }, label = { Text("Color hex") }, singleLine = true)
                                OutlinedTextField(kind, { kind = it }, label = { Text("Icon name") }, singleLine = true)
                            }
                            else -> Unit
                        }
                        if (destination !in listOf(NativeDestination.HABITS, NativeDestination.LIBRARY, NativeDestination.CATEGORIES)) {
                            OutlinedTextField(notes, { notes = it }, label = { Text("Notes") })
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        val clean = title.trim()
                        if (clean.isNotEmpty()) scope.launch {
                            when (destination) {
                                NativeDestination.HOME -> runCatching {
                                    val reminders = if (reminderMinutes.isBlank()) "" else org.json.JSONArray().put(reminderMinutes.toInt()).toString()
                                    val recurrence = org.json.JSONArray().apply {
                                        repeatDays.split(",").mapNotNull { it.trim().toIntOrNull() }.filter { it in 0..6 }.distinct().forEach { put(it) }
                                    }.let { if (repeatDays.isBlank()) "" else it.toString() }
                                    val existing = tasks.firstOrNull { it.id == editId }
                                    if (existing == null) {
                                        dao.insertTask(TaskRecord(title = clean, date = date, startTime = start, endTime = end,
                                            category = category, priority = priority.lowercase(), occursOnHoliday = occursOnHoliday, notes = notes,
                                            reminderJson = reminders, recurrenceJson = recurrence))
                                    } else {
                                        dao.updateTask(existing.copy(title = clean, date = date, startTime = start, endTime = end,
                                            category = category, priority = priority.lowercase(), occursOnHoliday = occursOnHoliday, notes = notes,
                                            reminderJson = reminders, recurrenceJson = recurrence, updatedAt = System.currentTimeMillis()))
                                    }
                                }
                                NativeDestination.DOWNTIME -> runCatching {
                                    dao.insertDowntime(DowntimeRecord(title = clean, kind = kind, date = date, startTime = start, endTime = end, notes = notes))
                                }
                                NativeDestination.EVENTS -> runCatching {
                                    dao.insertEvent(EventRecord(title = clean, eventType = kind, date = date))
                                }
                                NativeDestination.HABITS -> dao.insertHabit(HabitRecord(title = clean, scheduleJson = notes))
                                NativeDestination.LIBRARY -> dao.insertLibraryItem(LibraryRecord(title = clean, itemType = kind, genre = category, notes = notes))
                                NativeDestination.CATEGORIES -> dao.insertCategory(CategoryRecord(name = clean, color = category, icon = kind, isDowntime = false))
                                else -> Unit
                            }
                            showEditor = false
                        }
                    }) { Text("Save") }
                },
                dismissButton = { TextButton(onClick = { showEditor = false }) { Text("Cancel") } }
            )
        }

        if (showHolidayEditor) {
            AlertDialog(
                onDismissRequest = { showHolidayEditor = false },
                title = { Text("Mark holidays / days off") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(fromDate, { fromDate = it }, label = { Text("From (YYYY-MM-DD)") }, singleLine = true)
                        OutlinedTextField(toDate, { toDate = it }, label = { Text("To (YYYY-MM-DD)") }, singleLine = true)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(removeTasksForHoliday, { removeTasksForHoliday = it })
                            Text("Choose task categories to remove")
                        }
                        if (removeTasksForHoliday) {
                            categories.filter { !it.isDowntime }.forEach { item ->
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Checkbox(item.name in holidayDeleteCategories, { checked ->
                                        holidayDeleteCategories = if (checked) holidayDeleteCategories + item.name else holidayDeleteCategories - item.name
                                    })
                                    Text(item.name)
                                }
                            }
                        }
                        Text("Downtime is always kept. Tasks marked as occurring on holidays are also kept.", style = MaterialTheme.typography.bodySmall)
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        val parsedFrom = runCatching { LocalDate.parse(fromDate) }.getOrNull()
                        val parsedTo = runCatching { LocalDate.parse(toDate) }.getOrNull()
                        val range = if (parsedFrom != null && parsedTo != null && !parsedTo.isBefore(parsedFrom) &&
                            ChronoUnit.DAYS.between(parsedFrom, parsedTo) <= 366) Pair(parsedFrom, parsedTo) else null
                        if (range != null) scope.launch {
                            val startDay = range.first
                            val endDay = range.second
                            var day = startDay
                            while (!day.isAfter(endDay)) {
                                dao.insertHoliday(HolidayRecord(id = day.toString(), date = day.toString(), title = "Day off", isMarkedByUser = true,
                                    markedCategoriesJson = org.json.JSONArray(holidayDeleteCategories.toList()).toString()))
                                day = day.plusDays(1)
                            }
                            if (removeTasksForHoliday && holidayDeleteCategories.isNotEmpty()) {
                                dao.deleteTasksInRange(startDay.toString(), endDay.toString(), holidayDeleteCategories.toList())
                            }
                            showHolidayEditor = false
                            removeTasksForHoliday = false
                            holidayDeleteCategories = emptySet()
                        }
                    }) { Text("Mark days") }
                },
                dismissButton = { TextButton(onClick = { showHolidayEditor = false }) { Text("Cancel") } }
            )
        }
    }
}

private fun taskOccursOn(task: TaskRecord, dateText: String): Boolean {
    if (task.date == dateText) return true
    val days = runCatching { org.json.JSONArray(task.recurrenceJson) }.getOrNull() ?: return false
    val selected = runCatching { LocalDate.parse(dateText) }.getOrNull() ?: return false
    val base = runCatching { LocalDate.parse(task.date) }.getOrNull() ?: return false
    return !selected.isBefore(base) && (0 until days.length()).any { days.optInt(it, -1) == selected.dayOfWeek.value % 7 }
}

private fun taskDoneOn(task: TaskRecord, dateText: String): Boolean {
    val done = runCatching { org.json.JSONObject(task.payloadJson).optJSONArray("done") }.getOrNull()
    if (done != null) return (0 until done.length()).any { done.optString(it) == dateText }
    return task.date == dateText && task.completed
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HomeScreen(
    tasks: List<TaskRecord>, selectedDate: String, holiday: HolidayRecord?, onDateChange: (String) -> Unit,
    modifier: Modifier = Modifier, onToggle: (TaskRecord) -> Unit, onDelete: (TaskRecord) -> Unit, onEdit: (TaskRecord) -> Unit, onMove: (TaskRecord, TaskRecord) -> Unit
) {
    val selected = runCatching { LocalDate.parse(selectedDate) }.getOrDefault(LocalDate.now())
    val today = LocalDate.now()
    val weekStart = selected.minusDays(selected.dayOfWeek.value % 7L)
    val dayTasks = tasks.filter { taskOccursOn(it, selectedDate) && (holiday == null || it.occursOnHoliday) }.sortedBy { it.startTime }
    val doneTasks = dayTasks.filter { taskDoneOn(it, selectedDate) }
    val pending = dayTasks.filterNot { taskDoneOn(it, selectedDate) }
    val nowMinutes = java.time.LocalTime.now().let { it.hour * 60 + it.minute }
    fun toMinutes(value: String): Int = runCatching { value.substring(0, 2).toInt() * 60 + value.substring(3, 5).toInt() }.getOrDefault(0)
    val live = if (selected == today) pending.filter { toMinutes(it.startTime) <= nowMinutes && toMinutes(it.endTime) > nowMinutes } else emptyList()
    val overdue = if (selected == today) pending.filter { toMinutes(it.endTime) <= nowMinutes } else emptyList()
    val upcoming = if (selected == today) pending.filter { toMinutes(it.startTime) > nowMinutes } else pending
    val focus = live.firstOrNull() ?: overdue.firstOrNull() ?: upcoming.firstOrNull()
    val focusLabel = when { focus == null -> "All done"; live.isNotEmpty() -> "Focus now"; overdue.isNotEmpty() -> "Pending"; else -> "Next up" }
    val focusState = when {
        focus == null -> ""
        live.isNotEmpty() -> "In progress"
        overdue.isNotEmpty() -> "Not done yet"
        selected != today -> "Scheduled"
        else -> { val left = (toMinutes(focus.startTime) - nowMinutes).coerceAtLeast(0); "Starts in ${left / 60}h ${left % 60}m" }
    }
    val category = focus?.category?.lowercase().orEmpty()
    val featuredIcon = when {
        listOf("gym", "fitness", "workout", "exercise").any { it in category } -> Icons.Default.FitnessCenter
        listOf("study", "learning", "read").any { it in category } -> Icons.Default.School
        "work" in category -> Icons.Default.Work
        "sleep" in category -> Icons.Default.Bedtime
        "travel" in category -> Icons.Default.Flight
        "cook" in category -> Icons.Default.Restaurant
        else -> Icons.Default.Today
    }
    val pulse = rememberInfiniteTransition(label = "home-focus-art")
    val artScale by pulse.animateFloat(0.96f, 1.04f, infiniteRepeatable(tween(1100), RepeatMode.Reverse), label = "home-focus-scale")
    Column(modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().swipeBetweenPages(1, 3) { index ->
            if (index != 1) onDateChange(selected.plusWeeks((index - 1).toLong()).toString())
        }.padding(horizontal = 12.dp, vertical = 7.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            (0..6).forEach { offset ->
                val date = weekStart.plusDays(offset.toLong())
                val key = date.toString()
                val selectedDay = key == selectedDate
                val isToday = date == today
                val count = tasks.count { taskOccursOn(it, key) }
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Surface(onClick = { onDateChange(key) }, shape = RoundedCornerShape(13.dp),
                        color = if (selectedDay) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface) {
                        Column(Modifier.fillMaxWidth().padding(vertical = 7.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(date.dayOfWeek.name.take(3), style = MaterialTheme.typography.labelSmall,
                                color = if (selectedDay) androidx.compose.ui.graphics.Color.White.copy(alpha = .75f) else MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(date.dayOfMonth.toString(), style = MaterialTheme.typography.titleMedium.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.ExtraBold),
                                color = if (selectedDay) androidx.compose.ui.graphics.Color.White else MaterialTheme.colorScheme.onSurface)
                            Row(Modifier.height(5.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                repeat(minOf(count, 3)) {
                                    Surface(Modifier.size(4.dp), shape = RoundedCornerShape(50),
                                        color = if (selectedDay) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary) {}
                                }
                            }
                        }
                    }
                    if (isToday && !selectedDay) Text("•", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelSmall)
                }
            }
        }
        if (holiday != null) {
            Surface(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp), shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
                Row(Modifier.padding(horizontal = 13.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.BeachAccess, null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(9.dp))
                    Column {
                        Text("Day off", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(holiday.title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Bold))
                    }
                }
            }
        }
        Surface(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp), shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.primary, shadowElevation = 8.dp) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Surface(Modifier.size(8.dp), shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.secondary) {}
                        Text(focusLabel, style = MaterialTheme.typography.labelSmall.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.ExtraBold, letterSpacing = 1.1.sp), color = MaterialTheme.colorScheme.secondary)
                    }
                    Text("${doneTasks.size} of ${dayTasks.size} done", style = MaterialTheme.typography.labelSmall, color = androidx.compose.ui.graphics.Color.White.copy(alpha = .72f))
                }
                if (focus != null) {
                    Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(featuredIcon, null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(48.dp).scale(artScale))
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(focus.title, style = MaterialTheme.typography.titleLarge.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.ExtraBold, lineHeight = 25.sp), color = androidx.compose.ui.graphics.Color.White)
                            Spacer(Modifier.height(7.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                listOf(focusState, "${focus.startTime} – ${focus.endTime}", focus.category).forEachIndexed { index, value ->
                                    Surface(shape = RoundedCornerShape(8.dp), color = if (index == 0) MaterialTheme.colorScheme.secondary else androidx.compose.ui.graphics.Color.White.copy(alpha = .12f)) {
                                        Text(value, Modifier.padding(horizontal = 8.dp, vertical = 5.dp), style = MaterialTheme.typography.labelSmall,
                                            color = if (index == 0) MaterialTheme.colorScheme.onSecondary else androidx.compose.ui.graphics.Color.White)
                                    }
                                }
                            }
                        }
                        Surface(onClick = { onToggle(focus) }, shape = RoundedCornerShape(50), color = androidx.compose.ui.graphics.Color.Transparent,
                            border = androidx.compose.foundation.BorderStroke(2.dp, MaterialTheme.colorScheme.secondary)) {
                            Box(Modifier.size(36.dp), contentAlignment = Alignment.Center) { Icon(Icons.Default.Check, "Complete task", tint = MaterialTheme.colorScheme.secondary) }
                        }
                    }
                    live.drop(1).forEach { task ->
                        Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(task.title, Modifier.weight(1f), style = MaterialTheme.typography.labelMedium, color = androidx.compose.ui.graphics.Color.White.copy(alpha = .9f), maxLines = 1)
                            Text("until ${task.endTime}", style = MaterialTheme.typography.labelSmall, color = androidx.compose.ui.graphics.Color.White.copy(alpha = .65f))
                        }
                    }
                } else {
                    Text("Nothing left for this day", Modifier.padding(top = 8.dp), style = MaterialTheme.typography.titleLarge.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.ExtraBold), color = androidx.compose.ui.graphics.Color.White)
                }
                if (dayTasks.isNotEmpty()) {
                    Spacer(Modifier.height(12.dp))
                    LinearProgressIndicator(progress = { doneTasks.size.toFloat() / dayTasks.size }, modifier = Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.secondary, trackColor = androidx.compose.ui.graphics.Color.White.copy(alpha = .18f))
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Your day", style = MaterialTheme.typography.titleMedium.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.ExtraBold), modifier = Modifier.weight(1f))
            Text("${dayTasks.size} planned", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (dayTasks.isEmpty()) EmptyState("Nothing planned. Tap + to add your first task.")
        else LazyColumn(
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 22.dp),
            verticalArrangement = Arrangement.spacedBy(0.dp)
        ) {
            itemsIndexed(dayTasks, key = { _, task -> task.id }) { index, task ->
                val complete = taskDoneOn(task, selectedDate)
                val cat = task.category.lowercase()
                val taskIcon = when {
                    listOf("gym", "fitness", "workout", "exercise").any { it in cat } -> Icons.Default.FitnessCenter
                    listOf("study", "learning", "read").any { it in cat } -> Icons.Default.School
                    "work" in cat -> Icons.Default.Work
                    "sleep" in cat -> Icons.Default.Bedtime
                    "travel" in cat -> Icons.Default.Flight
                    "cook" in cat -> Icons.Default.Restaurant
                    else -> Icons.Default.TaskAlt
                }
                val startMinutes = toMinutes(task.startTime)
                val endMinutes = toMinutes(task.endTime).coerceAtLeast(startMinutes + 1)
                val duration = endMinutes - startMinutes
                val isActive = selected == today && !complete && nowMinutes in startMinutes until endMinutes
                val isOverdue = !complete && selected == today && endMinutes <= nowMinutes
                val progress = when {
                    complete -> 1f
                    isActive -> ((nowMinutes - startMinutes).toFloat() / duration).coerceIn(0f, 1f)
                    else -> 0f
                }
                // Category identity remains visible even when a task is overdue or complete.
                val categoryColor = when (cat) {
                    "work", "team", "product" -> androidx.compose.ui.graphics.Color(0xFF1C7ED6)
                    "learning", "personal" -> androidx.compose.ui.graphics.Color(0xFF8E44D6)
                    "health" -> androidx.compose.ui.graphics.Color(0xFF0C9B9B)
                    else -> androidx.compose.ui.graphics.Color(0xFF868E96)
                }
                val taskColor = when {
                    complete -> if (MaterialTheme.colorScheme.background.red < 0.2f) androidx.compose.ui.graphics.Color(0xFF1D3B30) else androidx.compose.ui.graphics.Color(0xFF0F2A22)
                    isOverdue -> androidx.compose.ui.graphics.Color(0xFFF08C00)
                    else -> categoryColor
                }
                if (index > 0) {
                    val previous = dayTasks[index - 1]
                    val previousEnd = toMinutes(previous.endTime)
                    val gapMinutes = (startMinutes - previousEnd).coerceAtLeast(0)
                    val gapHeight = (36f + gapMinutes * .25f).coerceAtMost(80f)
                    val previousCategory = previous.category.lowercase()
                    val connectorColor = when (previousCategory) {
                        "work", "team", "product" -> androidx.compose.ui.graphics.Color(0xFF1C7ED6)
                        "learning", "personal" -> androidx.compose.ui.graphics.Color(0xFF8E44D6)
                        "health" -> androidx.compose.ui.graphics.Color(0xFF0C9B9B)
                        else -> androidx.compose.ui.graphics.Color(0xFF868E96)
                    }
                    Row(Modifier.fillMaxWidth().height(gapHeight.dp), verticalAlignment = Alignment.CenterVertically) {
                        Spacer(Modifier.width(44.dp))
                        Box(Modifier.width(48.dp).fillMaxHeight(), contentAlignment = Alignment.Center) {
                            androidx.compose.foundation.Canvas(Modifier.fillMaxHeight().width(2.dp)) {
                                drawLine(
                                    color = connectorColor.copy(alpha = .75f),
                                    start = androidx.compose.ui.geometry.Offset(size.width / 2, 0f),
                                    end = androidx.compose.ui.geometry.Offset(size.width / 2, size.height),
                                    strokeWidth = 2.dp.toPx(),
                                    pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 5.dp.toPx()))
                                )
                            }
                        }
                        if (gapMinutes >= 15) {
                            Row(
                                Modifier.padding(start = 12.dp).padding(vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(Icons.Default.Schedule, null, modifier = Modifier.size(13.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(
                                    if (gapMinutes < 60) "$gapMinutes min free" else "${gapMinutes / 60}h ${gapMinutes % 60} min free",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
                val rowHeight = (64f + duration * .6f).coerceAtMost(132f)
                Row(
                    Modifier.fillMaxWidth().height(rowHeight.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        Modifier.width(44.dp).fillMaxHeight().padding(vertical = 2.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(task.startTime, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(task.endTime, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Box(
                        Modifier.width(48.dp).fillMaxHeight().clip(RoundedCornerShape(50))
                            .background(taskColor.copy(alpha = .18f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            Modifier.fillMaxWidth().fillMaxHeight(progress)
                                .background(taskColor, RoundedCornerShape(50))
                                .align(Alignment.TopCenter)
                        )
                        Icon(
                            if (complete) Icons.Default.Check else taskIcon,
                            null,
                            Modifier.size(20.dp),
                            tint = if (progress > .5f) androidx.compose.ui.graphics.Color.White else taskColor
                        )
                    }
                    Row(
                        Modifier.weight(1f).fillMaxHeight().padding(start = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            Modifier.weight(1f).fillMaxHeight().clickable { onEdit(task) }
                                .padding(vertical = 7.dp, horizontal = 2.dp),
                            verticalArrangement = Arrangement.Center
                        ) {
                            Text(
                                when {
                                    isActive -> "${endMinutes - nowMinutes} min remaining"
                                    isOverdue -> "Overdue"
                                    else -> if (duration < 60) "$duration min" else "${duration / 60} h${if (duration % 60 > 0) " ${duration % 60} min" else ""}"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = taskColor
                            )
                            Text(
                                task.title,
                                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Bold),
                                color = if (complete) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                                textDecoration = if (complete) androidx.compose.ui.text.style.TextDecoration.LineThrough else null,
                                maxLines = 2
                            )
                            Text(
                                task.category,
                                style = MaterialTheme.typography.labelSmall,
                                color = categoryColor
                            )
                        }
                        Column(
                            Modifier.width(36.dp).fillMaxHeight(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            IconButton(onClick = { if (index > 0) onMove(dayTasks[index - 1], task) }, enabled = index > 0, modifier = Modifier.size(25.dp)) {
                                Icon(Icons.Default.KeyboardArrowUp, "Move up", modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            IconButton(onClick = { onToggle(task) }, modifier = Modifier.size(36.dp)) {
                                Icon(if (complete) Icons.Default.Check else Icons.Default.Circle, "Complete task", modifier = Modifier.size(25.dp), tint = if (complete) MaterialTheme.colorScheme.primary else taskColor)
                            }
                            IconButton(onClick = { if (index < dayTasks.lastIndex) onMove(task, dayTasks[index + 1]) }, enabled = index < dayTasks.lastIndex, modifier = Modifier.size(25.dp)) {
                                Icon(Icons.Default.KeyboardArrowDown, "Move down", modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }

    }
}

private fun Modifier.swipeBetweenPages(current: Int, pageCount: Int, onPageChange: (Int) -> Unit): Modifier =
    pointerInput(current, pageCount) {
        var horizontalDistance = 0f
        detectHorizontalDragGestures(
            onHorizontalDrag = { change, dragAmount ->
                change.consume()
                horizontalDistance += dragAmount
            },
            onDragEnd = {
                when {
                    horizontalDistance < -72f -> onPageChange((current + 1).coerceAtMost(pageCount - 1))
                    horizontalDistance > 72f -> onPageChange((current - 1).coerceAtLeast(0))
                }
                horizontalDistance = 0f
            },
            onDragCancel = { horizontalDistance = 0f }
        )
    }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun InsightsScreen(tasks: List<TaskRecord>, downtime: List<DowntimeRecord>, sessions: List<FocusSessionRecord>, modifier: Modifier = Modifier) {
    val tabs = listOf("Overview", "Categories", "Focus")
    var selectedTab by remember { mutableIntStateOf(0) }
    val completed = tasks.count { it.completed }
    val rate = if (tasks.isEmpty()) 0 else completed * 100 / tasks.size
    val categories = tasks.groupBy { it.category }.mapValues { entry -> entry.value.count { it.completed } }
    Column(
        modifier.fillMaxSize().swipeBetweenPages(selectedTab, tabs.size) { selectedTab = it }
            .verticalScroll(rememberScrollState()).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Your productivity", style = MaterialTheme.typography.headlineMedium)
        TabRow(selectedTabIndex = selectedTab) {
            tabs.forEachIndexed { index, label ->
                Tab(selectedTab == index, onClick = { selectedTab = index }, text = { Text(label) })
            }
        }
        when (selectedTab) {
            0 -> {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MetricCard("Completion", "$rate%", Modifier.weight(1f))
                    MetricCard("Tasks", tasks.size.toString(), Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MetricCard("Downtime", downtime.size.toString(), Modifier.weight(1f))
                    MetricCard("Focus sessions", sessions.size.toString(), Modifier.weight(1f))
                }
                Card {
                    Column(Modifier.fillMaxWidth().padding(16.dp)) {
                        Text("Task completion", style = MaterialTheme.typography.titleMedium)
                        Text("$completed of ${tasks.size} tasks completed", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        LinearProgressIndicator(
                            progress = { if (tasks.isEmpty()) 0f else completed.toFloat() / tasks.size },
                            modifier = Modifier.fillMaxWidth().padding(top = 12.dp)
                        )
                    }
                }
            }
            1 -> Card {
                Column(Modifier.fillMaxWidth().padding(16.dp)) {
                    Text("Completion by category", style = MaterialTheme.typography.titleMedium)
                    categories.forEach { (name, count) ->
                        val total = tasks.count { it.category == name }
                        Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(name, Modifier.weight(1f))
                            Text("$count / $total", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        LinearProgressIndicator(
                            progress = { if (total == 0) 0f else count.toFloat() / total },
                            modifier = Modifier.fillMaxWidth().padding(top = 5.dp)
                        )
                    }
                    if (categories.isEmpty()) Text("Add tasks to see category insights.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            else -> {
                Text("Focus history", style = MaterialTheme.typography.titleMedium)
                if (sessions.isEmpty()) EmptyState("Complete a focus session to see it here.")
                sessions.take(30).forEach { session ->
                    Card {
                        Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Timer, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text("${session.durationMinutes} minutes", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    java.time.Instant.ofEpochMilli(session.startedAt).atZone(java.time.ZoneId.systemDefault()).toLocalDate().toString(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(if (session.completed) "Done" else "Partial", color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
        }
        Text("Swipe horizontally or choose a tab to switch sections.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DowntimeScreen(items: List<DowntimeRecord>, modifier: Modifier, onDelete: (String) -> Unit) {
    val tabs = listOf("All", "Sleep", "Travel", "Relax", "Break", "Other")
    var selectedTab by remember { mutableIntStateOf(0) }
    val filtered = items.filter { item ->
        if (selectedTab == 0) true else {
            val kind = item.kind.lowercase()
            when (tabs[selectedTab]) {
                "Sleep" -> kind in setOf("sleep", "nap")
                "Travel" -> kind in setOf("travel", "commute", "trip")
                "Relax" -> kind in setOf("relax", "rest", "meditation", "leisure")
                "Break" -> kind in setOf("break", "walk", "exercise")
                else -> kind !in setOf("sleep", "nap", "travel", "commute", "trip", "relax", "rest", "meditation", "leisure", "break", "walk", "exercise")
            }
        }
    }
    Column(
        modifier.fillMaxSize().swipeBetweenPages(selectedTab, tabs.size) { selectedTab = it }.padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("Downtime log", style = MaterialTheme.typography.headlineMedium)
        ScrollableTabRow(selectedTabIndex = selectedTab, edgePadding = 0.dp) {
            tabs.forEachIndexed { index, label ->
                Tab(selectedTab == index, onClick = { selectedTab = index }, text = { Text(label) })
            }
        }
        if (filtered.isEmpty()) {
            EmptyState(if (items.isEmpty()) "No downtime recorded yet. Use + to add sleep, travel, breaks and more." else "No entries in this section.")
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(filtered, key = { it.id }) { item ->
                    Card {
                        Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                when (item.kind.lowercase()) {
                                    "sleep", "nap" -> Icons.Default.Bedtime
                                    "travel", "commute", "trip" -> Icons.Default.Flight
                                    "relax", "rest", "meditation" -> Icons.Default.SelfImprovement
                                    "break", "walk" -> Icons.Default.Coffee
                                    else -> Icons.Default.Spa
                                },
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(item.title, style = MaterialTheme.typography.titleMedium)
                                Text("${item.kind} · ${item.date} · ${item.startTime}–${item.endTime}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            IconButton(onClick = { onDelete(item.id) }) { Icon(Icons.Default.DeleteOutline, "Delete") }
                        }
                    }
                }
            }
        }
        Text("Swipe horizontally or choose a category.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun MetricCard(label: String, value: String, modifier: Modifier = Modifier) {
    Card(modifier, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) { Column(Modifier.padding(16.dp)) { Text(value, style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.primary); Text(label, style = MaterialTheme.typography.bodySmall) } }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EventsScreen(events: List<EventRecord>, modifier: Modifier, onDelete: (String) -> Unit, onMarkHoliday: () -> Unit) {
    val tabs = listOf("Upcoming", "Past", "All")
    var selectedTab by remember { mutableIntStateOf(0) }
    val today = LocalDate.now()
    val filtered = events.filter { event ->
        val eventDate = runCatching { LocalDate.parse(event.date) }.getOrNull()
        when (selectedTab) {
            0 -> eventDate == null || !eventDate.isBefore(today)
            1 -> eventDate != null && eventDate.isBefore(today)
            else -> true
        }
    }
    Column(
        modifier.fillMaxSize().swipeBetweenPages(selectedTab, tabs.size) { selectedTab = it }.padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Events", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.weight(1f))
            TextButton(onClick = onMarkHoliday) { Text("Days off") }
        }
        TabRow(selectedTabIndex = selectedTab) {
            tabs.forEachIndexed { index, label -> Tab(selectedTab == index, onClick = { selectedTab = index }, text = { Text(label) }) }
        }
        if (filtered.isEmpty()) EmptyState(if (events.isEmpty()) "No events added yet." else "No events in this section.")
        else LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(filtered, key = { it.id }) { event ->
                Card {
                    Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(event.title, style = MaterialTheme.typography.titleMedium)
                            Text("${event.date} · ${event.eventType}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        IconButton(onClick = { onDelete(event.id) }) { Icon(Icons.Default.DeleteOutline, "Delete event") }
                    }
                }
            }
        }
    }
}

@Composable
private fun RecordScreen(
    title: String, rows: List<Triple<String, String, String>>, onDelete: (String) -> Unit,
    modifier: Modifier = Modifier, headerAction: (@Composable () -> Unit)? = null
) {
    Column(modifier.fillMaxSize().padding(18.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
            headerAction?.invoke()
        }
        Spacer(Modifier.height(8.dp))
        if (rows.isEmpty()) EmptyState("Nothing here yet. Use + to add your first item.")
        else LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(rows, key = { it.first }) { (id, heading, detail) ->
                Card { Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) { Text(heading, style = MaterialTheme.typography.titleMedium); Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    IconButton(onClick = { onDelete(id) }) { Icon(Icons.Default.DeleteOutline, "Delete") }
                } }
            }
        }
    }
}

@Composable
private fun MoreScreen(modifier: Modifier, onNavigate: (NativeDestination) -> Unit) {
    val entries = listOf(
        NativeDestination.DOWNTIME to "Track sleep, travel and breaks",
        NativeDestination.HABITS to "Build routines and track habits",
        NativeDestination.LIBRARY to "Books, films, series and saved items",
        NativeDestination.HOLIDAYS to "Mark date ranges as days off",
        NativeDestination.CATEGORIES to "Manage task and downtime categories",
        NativeDestination.FOCUS to "Log focused work sessions",
        NativeDestination.SETTINGS to "Themes, appearance and app preferences"
    )
    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Your workspace", style = MaterialTheme.typography.headlineMedium.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.ExtraBold))
        Text("Routines, collections and preferences", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(4.dp))
        entries.forEach { (destination, description) ->
            val icon = when (destination) {
                NativeDestination.DOWNTIME -> Icons.Default.Bedtime
                NativeDestination.HABITS -> Icons.Default.CheckCircle
                NativeDestination.LIBRARY -> Icons.Default.MenuBook
                NativeDestination.HOLIDAYS -> Icons.Default.BeachAccess
                NativeDestination.CATEGORIES -> Icons.Default.Category
                NativeDestination.FOCUS -> Icons.Default.Timer
                else -> Icons.Default.Settings
            }
            Surface(onClick = { onNavigate(destination) }, modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp), color = MaterialTheme.colorScheme.surface, shadowElevation = 2.dp) {
                Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Surface(shape = RoundedCornerShape(15.dp), color = MaterialTheme.colorScheme.primaryContainer) {
                        Icon(icon, null, Modifier.padding(12.dp).size(24.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer)
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(destination.label, style = MaterialTheme.typography.titleMedium.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Bold))
                        Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Icon(Icons.Default.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun HabitScreen(habits: List<HabitRecord>, modifier: Modifier, onToggle: (HabitRecord) -> Unit, onDelete: (String) -> Unit) {
    val today = LocalDate.now().toString()
    Column(modifier.fillMaxSize().padding(18.dp)) {
        Text("Your habits", style = MaterialTheme.typography.headlineMedium)
        Text("Check in as you complete each habit.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(12.dp))
        if (habits.isEmpty()) EmptyState("No habits yet. Use + to create a routine.")
        else LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(habits, key = { it.id }) { habit ->
                val history = remember(habit.historyJson) { runCatching { org.json.JSONObject(habit.historyJson) }.getOrElse { org.json.JSONObject() } }
                val checked = history.optBoolean(today, false)
                Card { Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked, { onToggle(habit) })
                    Column(Modifier.weight(1f)) {
                        Text(habit.title, style = MaterialTheme.typography.titleMedium)
                        Text(if (checked) "Completed today" else habit.scheduleJson.ifBlank { "Daily habit" }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    IconButton(onClick = { onDelete(habit.id) }) { Icon(Icons.Default.DeleteOutline, "Delete habit") }
                } }
            }
        }
    }
}

@Composable
private fun FocusScreen(sessions: List<FocusSessionRecord>, minutes: Int, onMinutes: (Int) -> Unit, onLog: () -> Unit, modifier: Modifier) {
    var remaining by remember(minutes) { mutableIntStateOf(minutes * 60) }
    var running by remember { mutableStateOf(false) }
    LaunchedEffect(running) {
        while (running && remaining > 0) {
            delay(1000)
            remaining -= 1
        }
        if (running && remaining == 0) {
            running = false
            onLog()
        }
    }
    Column(modifier.fillMaxSize().padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Focus sessions", style = MaterialTheme.typography.headlineMedium)
        Text("Choose a session length and start a focus block.")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            listOf(15, 25, 45, 60).forEach { value ->
                FilterChip(selected = minutes == value, onClick = { running = false; onMinutes(value) }, label = { Text(value.toString() + " min") }, enabled = !running)
            }
        }
        Text("%02d:%02d".format(remaining / 60, remaining % 60), style = MaterialTheme.typography.displayLarge, color = MaterialTheme.colorScheme.primary)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { running = !running }, modifier = Modifier.weight(1f)) { Text(if (running) "Pause" else "Start focus") }
            OutlinedButton(onClick = { running = false; remaining = minutes * 60 }, modifier = Modifier.weight(1f)) { Text("Reset") }
        }
        OutlinedButton(onClick = { running = false; onLog(); remaining = minutes * 60 }, modifier = Modifier.fillMaxWidth()) { Text("Finish session now") }
        Text("History · " + sessions.size + " sessions", style = MaterialTheme.typography.titleMedium)
        sessions.take(30).forEach { session ->
            Card { Text(session.durationMinutes.toString() + " minutes · " + java.time.Instant.ofEpochMilli(session.startedAt).atZone(java.time.ZoneId.systemDefault()).toLocalDate(), Modifier.fillMaxWidth().padding(14.dp)) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SettingsScreen(
    palette: AppPalette, appearance: AppearanceMode, paletteExpanded: Boolean, appearanceExpanded: Boolean,
    onPaletteExpanded: (Boolean) -> Unit, onAppearanceExpanded: (Boolean) -> Unit,
    onPalette: (AppPalette) -> Unit, onAppearance: (AppearanceMode) -> Unit,
    notificationCount: Int, notificationStatus: String, onScheduleReminders: () -> Unit,
    pinEnabled: Boolean, onConfigurePin: () -> Unit, onLockNow: () -> Unit, workbookStatus: String,
    onCreateWorkbook: () -> Unit, onConnectWorkbook: () -> Unit, onSyncWorkbook: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tabs = listOf("Appearance", "Security", "Notifications", "Data & sync")
    var selectedTab by remember { mutableIntStateOf(0) }
    Column(
        modifier.fillMaxSize().swipeBetweenPages(selectedTab, tabs.size) { selectedTab = it }.padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text("Settings", style = MaterialTheme.typography.headlineMedium)
        TabRow(selectedTabIndex = selectedTab) {
            tabs.forEachIndexed { index, label -> Tab(selectedTab == index, onClick = { selectedTab = index }, text = { Text(label) }) }
        }
        when (selectedTab) {
            0 -> {
                Text("Choose your app colors and appearance.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                ExposedDropdownMenuBox(expanded = paletteExpanded, onExpandedChange = onPaletteExpanded) {
                    OutlinedTextField(palette.label, {}, readOnly = true, label = { Text("Color theme") }, trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(paletteExpanded) }, modifier = Modifier.menuAnchor().fillMaxWidth())
                    ExposedDropdownMenu(expanded = paletteExpanded, onDismissRequest = { onPaletteExpanded(false) }) {
                        AppPalette.entries.forEach { value -> DropdownMenuItem(text = { Text(value.label) }, onClick = { onPalette(value); onPaletteExpanded(false) }) }
                    }
                }
                ExposedDropdownMenuBox(expanded = appearanceExpanded, onExpandedChange = onAppearanceExpanded) {
                    OutlinedTextField(appearance.name.lowercase().replaceFirstChar { it.uppercase() }, {}, readOnly = true, label = { Text("Appearance mode") }, trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(appearanceExpanded) }, modifier = Modifier.menuAnchor().fillMaxWidth())
                    ExposedDropdownMenu(expanded = appearanceExpanded, onDismissRequest = { onAppearanceExpanded(false) }) {
                        AppearanceMode.entries.forEach { value -> DropdownMenuItem(text = { Text(value.name.lowercase().replaceFirstChar { it.uppercase() }) }, onClick = { onAppearance(value); onAppearanceExpanded(false) }) }
                    }
                }
            }
            1 -> Card { Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Security", style = MaterialTheme.typography.titleMedium)
                Text(if (pinEnabled) "App lock is enabled." else "Protect the app with a 4–8 digit PIN.", style = MaterialTheme.typography.bodySmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = onConfigurePin, modifier = Modifier.weight(1f)) { Text(if (pinEnabled) "Disable lock" else "Set PIN lock") }
                    if (pinEnabled) OutlinedButton(onClick = onLockNow, modifier = Modifier.weight(1f)) { Text("Lock now") }
                }
            } }
            2 -> Card { Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Notifications", style = MaterialTheme.typography.titleMedium)
                Text("$notificationCount reminder rules configured", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(notificationStatus, style = MaterialTheme.typography.bodySmall)
                Button(onClick = onScheduleReminders, modifier = Modifier.fillMaxWidth()) { Text("Schedule task and event reminders") }
            } }
            else -> Card { Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Data & sync", style = MaterialTheme.typography.titleMedium)
                Text(workbookStatus, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = onCreateWorkbook, modifier = Modifier.weight(1f)) { Text("Create") }
                    OutlinedButton(onClick = onConnectWorkbook, modifier = Modifier.weight(1f)) { Text("Connect") }
                }
                OutlinedButton(onClick = onSyncWorkbook, modifier = Modifier.fillMaxWidth()) { Text("Sync workbook now") }
            } }
        }
        Text("Swipe horizontally or choose a tab to switch sections.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun EmptyState(message: String) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
        Text(message, Modifier.fillMaxWidth().padding(18.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
        ) { padding ->
            when (destination) {
                NativeDestination.HOME -> HomeScreen(
                    tasks, selectedDate, holidays.firstOrNull { it.date == selectedDate },
                    onDateChange = { selectedDate = it },
                    modifier = Modifier.padding(padding),
                    onToggle = { task -> scope.launch {
                        val payload = runCatching { org.json.JSONObject(task.payloadJson) }.getOrElse { org.json.JSONObject() }
                        val doneDates = payload.optJSONArray("done") ?: org.json.JSONArray().apply { if (task.completed) put(task.date) }
                        val existing = (0 until doneDates.length()).filter { doneDates.optString(it) == selectedDate }
                        if (existing.isEmpty()) doneDates.put(selectedDate) else existing.asReversed().forEach { doneDates.remove(it) }
                        payload.put("done", doneDates)
                        val baseDone = (0 until doneDates.length()).any { doneDates.optString(it) == task.date }
                        dao.updateTask(task.copy(completed = baseDone, payloadJson = payload.toString(), updatedAt = System.currentTimeMillis()))
                    } },
                    onDelete = { task -> scope.launch { dao.deleteTask(task.id) } },
                    onEdit = { task -> openEditor(task) },
                    onMove = { first, second -> scope.launch {
                        dao.updateTask(first.copy(startTime = second.startTime, endTime = second.endTime, updatedAt = System.currentTimeMillis()))
                        dao.updateTask(second.copy(startTime = first.startTime, endTime = first.endTime, updatedAt = System.currentTimeMillis()))
                    } }
                )
                NativeDestination.INSIGHTS -> InsightsScreen(tasks, downtime, sessions, Modifier.padding(padding))
                NativeDestination.DOWNTIME -> DowntimeScreen(
                    downtime, Modifier.padding(padding),
                    onDelete = { id -> scope.launch { dao.deleteDowntime(id) } }
                )
                NativeDestination.EVENTS -> EventsScreen(
                    events, Modifier.padding(padding),
                    onDelete = { id -> scope.launch { dao.deleteEvent(id) } },
                    onMarkHoliday = { showHolidayEditor = true }
                )
                NativeDestination.MORE -> MoreScreen(Modifier.padding(padding), onNavigate = { destination = it })
                NativeDestination.HABITS -> HabitScreen(
                    habits, modifier = Modifier.padding(padding),
                    onToggle = { habit -> scope.launch {
                        val history = runCatching { org.json.JSONObject(habit.historyJson) }.getOrElse { org.json.JSONObject() }
                        val today = LocalDate.now().toString()
                        history.put(today, !history.optBoolean(today, false))
                        dao.updateHabit(habit.copy(historyJson = history.toString()))
                    } },
                    onDelete = { id -> scope.launch { dao.deleteHabit(id) } }
                )
                NativeDestination.LIBRARY -> RecordScreen(
                    "Your library", library.map { Triple(it.id, it.title, "${it.itemType} · ${it.genre}") },
                    onDelete = { id -> scope.launch { dao.deleteLibraryItem(id) } }, modifier = Modifier.padding(padding)
                )
                NativeDestination.HOLIDAYS -> RecordScreen(
                    "Marked holidays", holidays.map { Triple(it.id, it.title, it.date) },
                    onDelete = { id -> scope.launch { dao.deleteHoliday(id) } }, modifier = Modifier.padding(padding),
                    headerAction = { TextButton(onClick = { showHolidayEditor = true }) { Text("Mark days off") } }
                )
                NativeDestination.CATEGORIES -> RecordScreen(
                    "Categories", categories.map { Triple(it.id, it.name, if (it.isDowntime) "Downtime" else "Task") },
                    onDelete = { id -> scope.launch { dao.deleteCategory(id) } }, modifier = Modifier.padding(padding)
                )
                NativeDestination.FOCUS -> FocusScreen(sessions, focusMinutes, { focusMinutes = it }, {
                    scope.launch { dao.insertFocusSession(FocusSessionRecord(startedAt = System.currentTimeMillis(), durationMinutes = focusMinutes, completed = true)) }
                }, Modifier.padding(padding))
                NativeDestination.SETTINGS -> SettingsScreen(
                    palette, appearance, paletteExpanded, appearanceExpanded,
                    onPaletteExpanded = { paletteExpanded = it }, onAppearanceExpanded = { appearanceExpanded = it },
                    onPalette = { value -> palette = value; scope.launch { dao.putSetting(AppSettingRecord("app_theme", value.name.lowercase())) } },
                    onAppearance = { value -> appearance = value; scope.launch { dao.putSetting(AppSettingRecord("appearance_mode", value.name.lowercase())) } },
                    notificationCount = rules.size,
                    pinEnabled = pinEnabled,
                    onConfigurePin = onConfigurePin,
                    onLockNow = onLockNow,
                    notificationStatus = notificationStatus,
                    onScheduleReminders = {
                        if (Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        else { NativeReminderScheduler.schedule(context, notificationPayload); notificationStatus = "Task and event reminders scheduled." }
                    },
                    workbookStatus = workbookStatus,
                    onCreateWorkbook = { createWorkbookLauncher.launch("Productivity Tracker.xlsx") },
                    onConnectWorkbook = { openWorkbookLauncher.launch(arrayOf("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", "application/octet-stream")) },
                    onSyncWorkbook = {
                        val uri = NativeWorkbookBridge.savedWorkbook(context)
                        if (uri == null) {
                            openWorkbookLauncher.launch(arrayOf("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", "application/octet-stream"))
                        } else scope.launch {
                            runCatching { NativeWorkbookBridge.sync(context, uri, dao, tasks) }
                                .onSuccess { workbookStatus = "Workbook synced · $it tasks." }
                                .onFailure { workbookStatus = "Workbook sync failed: ${it.message}" }
                        }
                    },
                    modifier = Modifier.padding(padding)
                )
            }
        }

        if (showEditor) {
            AlertDialog(
                onDismissRequest = { showEditor = false },
                title = { Text(if (destination == NativeDestination.HOME && editId != null) "Edit task" else when (destination) {
                    NativeDestination.DOWNTIME -> "Add downtime"
                    NativeDestination.EVENTS -> "Add event"
                    NativeDestination.HABITS -> "Add habit"
                    NativeDestination.LIBRARY -> "Add to library"
                    NativeDestination.CATEGORIES -> "Add category"
                    else -> "New task"
                }) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(title, { title = it }, label = { Text("Name") }, singleLine = true)
                        when (destination) {
                            NativeDestination.HOME -> {
                                OutlinedTextField(date, { date = it }, label = { Text("Date (YYYY-MM-DD)") }, singleLine = true)
                                OutlinedTextField(category, { category = it }, label = { Text("Category") }, singleLine = true)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedTextField(start, { start = it }, label = { Text("Start") }, modifier = Modifier.weight(1f), singleLine = true)
                                    OutlinedTextField(end, { end = it }, label = { Text("End") }, modifier = Modifier.weight(1f), singleLine = true)
                                }
                                OutlinedTextField(priority, { priority = it }, label = { Text("Priority: normal / high") }, singleLine = true)
                                OutlinedTextField(reminderMinutes, { reminderMinutes = it.filter(Char::isDigit).take(3) }, label = { Text("Reminder minutes before (optional)") }, singleLine = true)
                                OutlinedTextField(repeatDays, { repeatDays = it }, label = { Text("Repeat weekdays: 0–6, comma separated (optional)") }, singleLine = true)
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Checkbox(occursOnHoliday, { occursOnHoliday = it })
                                    Text("Occurs on holidays")
                                }
                            }
                            NativeDestination.DOWNTIME -> {
                                OutlinedTextField(date, { date = it }, label = { Text("Date (YYYY-MM-DD)") }, singleLine = true)
                                OutlinedTextField(kind, { kind = it }, label = { Text("Type: sleep, travel, relax, etc.") }, singleLine = true)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedTextField(start, { start = it }, label = { Text("Start") }, modifier = Modifier.weight(1f), singleLine = true)
                                    OutlinedTextField(end, { end = it }, label = { Text("End") }, modifier = Modifier.weight(1f), singleLine = true)
                                }
                            }
                            NativeDestination.EVENTS -> {
                                OutlinedTextField(date, { date = it }, label = { Text("Date (YYYY-MM-DD)") }, singleLine = true)
                                OutlinedTextField(kind, { kind = it }, label = { Text("Event type") }, singleLine = true)
                            }
                            NativeDestination.HABITS -> OutlinedTextField(notes, { notes = it }, label = { Text("Schedule / frequency") })
                            NativeDestination.LIBRARY -> {
                                OutlinedTextField(kind, { kind = it }, label = { Text("Type: book, movie, series, etc.") }, singleLine = true)
                                OutlinedTextField(category, { category = it }, label = { Text("Genre") }, singleLine = true)
                                OutlinedTextField(notes, { notes = it }, label = { Text("Notes") })
                            }
                            NativeDestination.CATEGORIES -> {
                                OutlinedTextField(category, { category = it }, label = { Text("Color hex") }, singleLine = true)
                                OutlinedTextField(kind, { kind = it }, label = { Text("Icon name") }, singleLine = true)
                            }
                            else -> Unit
                        }
                        if (destination !in listOf(NativeDestination.HABITS, NativeDestination.LIBRARY, NativeDestination.CATEGORIES)) {
                            OutlinedTextField(notes, { notes = it }, label = { Text("Notes") })
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        val clean = title.trim()
                        if (clean.isNotEmpty()) scope.launch {
                            when (destination) {
                                NativeDestination.HOME -> runCatching {
                                    val reminders = if (reminderMinutes.isBlank()) "" else org.json.JSONArray().put(reminderMinutes.toInt()).toString()
                                    val recurrence = org.json.JSONArray().apply {
                                        repeatDays.split(",").mapNotNull { it.trim().toIntOrNull() }.filter { it in 0..6 }.distinct().forEach { put(it) }
                                    }.let { if (repeatDays.isBlank()) "" else it.toString() }
                                    val existing = tasks.firstOrNull { it.id == editId }
                                    if (existing == null) {
                                        dao.insertTask(TaskRecord(title = clean, date = date, startTime = start, endTime = end,
                                            category = category, priority = priority.lowercase(), occursOnHoliday = occursOnHoliday, notes = notes,
                                            reminderJson = reminders, recurrenceJson = recurrence))
                                    } else {
                                        dao.updateTask(existing.copy(title = clean, date = date, startTime = start, endTime = end,
                                            category = category, priority = priority.lowercase(), occursOnHoliday = occursOnHoliday, notes = notes,
                                            reminderJson = reminders, recurrenceJson = recurrence, updatedAt = System.currentTimeMillis()))
                                    }
                                }
                                NativeDestination.DOWNTIME -> runCatching {
                                    dao.insertDowntime(DowntimeRecord(title = clean, kind = kind, date = date, startTime = start, endTime = end, notes = notes))
                                }
                                NativeDestination.EVENTS -> runCatching {
                                    dao.insertEvent(EventRecord(title = clean, eventType = kind, date = date))
                                }
                                NativeDestination.HABITS -> dao.insertHabit(HabitRecord(title = clean, scheduleJson = notes))
                                NativeDestination.LIBRARY -> dao.insertLibraryItem(LibraryRecord(title = clean, itemType = kind, genre = category, notes = notes))
                                NativeDestination.CATEGORIES -> dao.insertCategory(CategoryRecord(name = clean, color = category, icon = kind, isDowntime = false))
                                else -> Unit
                            }
                            showEditor = false
                        }
                    }) { Text("Save") }
                },
                dismissButton = { TextButton(onClick = { showEditor = false }) { Text("Cancel") } }
            )
        }

        if (showHolidayEditor) {
            AlertDialog(
                onDismissRequest = { showHolidayEditor = false },
                title = { Text("Mark holidays / days off") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(fromDate, { fromDate = it }, label = { Text("From (YYYY-MM-DD)") }, singleLine = true)
                        OutlinedTextField(toDate, { toDate = it }, label = { Text("To (YYYY-MM-DD)") }, singleLine = true)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(removeTasksForHoliday, { removeTasksForHoliday = it })
                            Text("Choose task categories to remove")
                        }
                        if (removeTasksForHoliday) {
                            categories.filter { !it.isDowntime }.forEach { item ->
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Checkbox(item.name in holidayDeleteCategories, { checked ->
                                        holidayDeleteCategories = if (checked) holidayDeleteCategories + item.name else holidayDeleteCategories - item.name
                                    })
                                    Text(item.name)
                                }
                            }
                        }
                        Text("Downtime is always kept. Tasks marked as occurring on holidays are also kept.", style = MaterialTheme.typography.bodySmall)
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        val parsedFrom = runCatching { LocalDate.parse(fromDate) }.getOrNull()
                        val parsedTo = runCatching { LocalDate.parse(toDate) }.getOrNull()
                        val range = if (parsedFrom != null && parsedTo != null && !parsedTo.isBefore(parsedFrom) &&
                            ChronoUnit.DAYS.between(parsedFrom, parsedTo) <= 366) Pair(parsedFrom, parsedTo) else null
                        if (range != null) scope.launch {
                            val startDay = range.first
                            val endDay = range.second
                            var day = startDay
                            while (!day.isAfter(endDay)) {
                                dao.insertHoliday(HolidayRecord(id = day.toString(), date = day.toString(), title = "Day off", isMarkedByUser = true,
                                    markedCategoriesJson = org.json.JSONArray(holidayDeleteCategories.toList()).toString()))
                                day = day.plusDays(1)
                            }
                            if (removeTasksForHoliday && holidayDeleteCategories.isNotEmpty()) {
                                dao.deleteTasksInRange(startDay.toString(), endDay.toString(), holidayDeleteCategories.toList())
                            }
                            showHolidayEditor = false
                            removeTasksForHoliday = false
                            holidayDeleteCategories = emptySet()
                        }
                    }) { Text("Mark days") }
                },
                dismissButton = { TextButton(onClick = { showHolidayEditor = false }) { Text("Cancel") } }
            )
        }
    }
}

private fun taskOccursOn(task: TaskRecord, dateText: String): Boolean {
    if (task.date == dateText) return true
    val days = runCatching { org.json.JSONArray(task.recurrenceJson) }.getOrNull() ?: return false
    val selected = runCatching { LocalDate.parse(dateText) }.getOrNull() ?: return false
    val base = runCatching { LocalDate.parse(task.date) }.getOrNull() ?: return false
    return !selected.isBefore(base) && (0 until days.length()).any { days.optInt(it, -1) == selected.dayOfWeek.value % 7 }
}

private fun taskDoneOn(task: TaskRecord, dateText: String): Boolean {
    val done = runCatching { org.json.JSONObject(task.payloadJson).optJSONArray("done") }.getOrNull()
    if (done != null) return (0 until done.length()).any { done.optString(it) == dateText }
    return task.date == dateText && task.completed
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HomeScreen(
    tasks: List<TaskRecord>, selectedDate: String, holiday: HolidayRecord?, onDateChange: (String) -> Unit,
    modifier: Modifier = Modifier, onToggle: (TaskRecord) -> Unit, onDelete: (TaskRecord) -> Unit, onEdit: (TaskRecord) -> Unit, onMove: (TaskRecord, TaskRecord) -> Unit
) {
    val selected = runCatching { LocalDate.parse(selectedDate) }.getOrDefault(LocalDate.now())
    val today = LocalDate.now()
    val weekStart = selected.minusDays(selected.dayOfWeek.value % 7L)
    val dayTasks = tasks.filter { taskOccursOn(it, selectedDate) && (holiday == null || it.occursOnHoliday) }.sortedBy { it.startTime }
    val doneTasks = dayTasks.filter { taskDoneOn(it, selectedDate) }
    val pending = dayTasks.filterNot { taskDoneOn(it, selectedDate) }
    val nowMinutes = java.time.LocalTime.now().let { it.hour * 60 + it.minute }
    fun toMinutes(value: String): Int = runCatching { value.substring(0, 2).toInt() * 60 + value.substring(3, 5).toInt() }.getOrDefault(0)
    val live = if (selected == today) pending.filter { toMinutes(it.startTime) <= nowMinutes && toMinutes(it.endTime) > nowMinutes } else emptyList()
    val overdue = if (selected == today) pending.filter { toMinutes(it.endTime) <= nowMinutes } else emptyList()
    val upcoming = if (selected == today) pending.filter { toMinutes(it.startTime) > nowMinutes } else pending
    val focus = live.firstOrNull() ?: overdue.firstOrNull() ?: upcoming.firstOrNull()
    val focusLabel = when { focus == null -> "All done"; live.isNotEmpty() -> "Focus now"; overdue.isNotEmpty() -> "Pending"; else -> "Next up" }
    val focusState = when {
        focus == null -> ""
        live.isNotEmpty() -> "In progress"
        overdue.isNotEmpty() -> "Not done yet"
        selected != today -> "Scheduled"
        else -> { val left = (toMinutes(focus.startTime) - nowMinutes).coerceAtLeast(0); "Starts in ${left / 60}h ${left % 60}m" }
    }
    val category = focus?.category?.lowercase().orEmpty()
    val featuredIcon = when {
        listOf("gym", "fitness", "workout", "exercise").any { it in category } -> Icons.Default.FitnessCenter
        listOf("study", "learning", "read").any { it in category } -> Icons.Default.School
        "work" in category -> Icons.Default.Work
        "sleep" in category -> Icons.Default.Bedtime
        "travel" in category -> Icons.Default.Flight
        "cook" in category -> Icons.Default.Restaurant
        else -> Icons.Default.Today
    }
    val pulse = rememberInfiniteTransition(label = "home-focus-art")
    val artScale by pulse.animateFloat(0.96f, 1.04f, infiniteRepeatable(tween(1100), RepeatMode.Reverse), label = "home-focus-scale")
    Column(modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().swipeBetweenPages(1, 3) { index ->
            if (index != 1) onDateChange(selected.plusWeeks((index - 1).toLong()).toString())
        }.padding(horizontal = 12.dp, vertical = 7.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            (0..6).forEach { offset ->
                val date = weekStart.plusDays(offset.toLong())
                val key = date.toString()
                val selectedDay = key == selectedDate
                val isToday = date == today
                val count = tasks.count { taskOccursOn(it, key) }
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Surface(onClick = { onDateChange(key) }, shape = RoundedCornerShape(13.dp),
                        color = if (selectedDay) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface) {
                        Column(Modifier.fillMaxWidth().padding(vertical = 7.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(date.dayOfWeek.name.take(3), style = MaterialTheme.typography.labelSmall,
                                color = if (selectedDay) androidx.compose.ui.graphics.Color.White.copy(alpha = .75f) else MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(date.dayOfMonth.toString(), style = MaterialTheme.typography.titleMedium.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.ExtraBold),
                                color = if (selectedDay) androidx.compose.ui.graphics.Color.White else MaterialTheme.colorScheme.onSurface)
                            Row(Modifier.height(5.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                repeat(minOf(count, 3)) {
                                    Surface(Modifier.size(4.dp), shape = RoundedCornerShape(50),
                                        color = if (selectedDay) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary) {}
                                }
                            }
                        }
                    }
                    if (isToday && !selectedDay) Text("•", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelSmall)
                }
            }
        }
        if (holiday != null) {
            Surface(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp), shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
                Row(Modifier.padding(horizontal = 13.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.BeachAccess, null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(9.dp))
                    Column {
                        Text("Day off", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(holiday.title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Bold))
                    }
                }
            }
        }
        Surface(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp), shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.primary, shadowElevation = 8.dp) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Surface(Modifier.size(8.dp), shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.secondary) {}
                        Text(focusLabel, style = MaterialTheme.typography.labelSmall.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.ExtraBold, letterSpacing = 1.1.sp), color = MaterialTheme.colorScheme.secondary)
                    }
                    Text("${doneTasks.size} of ${dayTasks.size} done", style = MaterialTheme.typography.labelSmall, color = androidx.compose.ui.graphics.Color.White.copy(alpha = .72f))
                }
                if (focus != null) {
                    Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(featuredIcon, null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(48.dp).scale(artScale))
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(focus.title, style = MaterialTheme.typography.titleLarge.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.ExtraBold, lineHeight = 25.sp), color = androidx.compose.ui.graphics.Color.White)
                            Spacer(Modifier.height(7.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                listOf(focusState, "${focus.startTime} – ${focus.endTime}", focus.category).forEachIndexed { index, value ->
                                    Surface(shape = RoundedCornerShape(8.dp), color = if (index == 0) MaterialTheme.colorScheme.secondary else androidx.compose.ui.graphics.Color.White.copy(alpha = .12f)) {
                                        Text(value, Modifier.padding(horizontal = 8.dp, vertical = 5.dp), style = MaterialTheme.typography.labelSmall,
                                            color = if (index == 0) MaterialTheme.colorScheme.onSecondary else androidx.compose.ui.graphics.Color.White)
                                    }
                                }
                            }
                        }
                        Surface(onClick = { onToggle(focus) }, shape = RoundedCornerShape(50), color = androidx.compose.ui.graphics.Color.Transparent,
                            border = androidx.compose.foundation.BorderStroke(2.dp, MaterialTheme.colorScheme.secondary)) {
                            Box(Modifier.size(36.dp), contentAlignment = Alignment.Center) { Icon(Icons.Default.Check, "Complete task", tint = MaterialTheme.colorScheme.secondary) }
                        }
                    }
                    live.drop(1).forEach { task ->
                        Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(task.title, Modifier.weight(1f), style = MaterialTheme.typography.labelMedium, color = androidx.compose.ui.graphics.Color.White.copy(alpha = .9f), maxLines = 1)
                            Text("until ${task.endTime}", style = MaterialTheme.typography.labelSmall, color = androidx.compose.ui.graphics.Color.White.copy(alpha = .65f))
                        }
                    }
                } else {
                    Text("Nothing left for this day", Modifier.padding(top = 8.dp), style = MaterialTheme.typography.titleLarge.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.ExtraBold), color = androidx.compose.ui.graphics.Color.White)
                }
                if (dayTasks.isNotEmpty()) {
                    Spacer(Modifier.height(12.dp))
                    LinearProgressIndicator(progress = { doneTasks.size.toFloat() / dayTasks.size }, modifier = Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.secondary, trackColor = androidx.compose.ui.graphics.Color.White.copy(alpha = .18f))
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Your day", style = MaterialTheme.typography.titleMedium.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.ExtraBold), modifier = Modifier.weight(1f))
            Text("${dayTasks.size} planned", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (dayTasks.isEmpty()) EmptyState("Nothing planned. Tap + to add your first task.")
        else LazyColumn(
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 22.dp),
            verticalArrangement = Arrangement.spacedBy(0.dp)
        ) {
            itemsIndexed(dayTasks, key = { _, task -> task.id }) { index, task ->
                val complete = taskDoneOn(task, selectedDate)
                val cat = task.category.lowercase()
                val taskIcon = when {
                    listOf("gym", "fitness", "workout", "exercise").any { it in cat } -> Icons.Default.FitnessCenter
                    listOf("study", "learning", "read").any { it in cat } -> Icons.Default.School
                    "work" in cat -> Icons.Default.Work
                    "sleep" in cat -> Icons.Default.Bedtime
                    "travel" in cat -> Icons.Default.Flight
                    "cook" in cat -> Icons.Default.Restaurant
                    else -> Icons.Default.TaskAlt
                }
                val startMinutes = toMinutes(task.startTime)
                val endMinutes = toMinutes(task.endTime).coerceAtLeast(startMinutes + 1)
                val duration = endMinutes - startMinutes
                val isActive = selected == today && !complete && nowMinutes in startMinutes until endMinutes
                val isOverdue = !complete && selected == today && endMinutes <= nowMinutes
                val progress = when {
                    complete -> 1f
                    isActive -> ((nowMinutes - startMinutes).toFloat() / duration).coerceIn(0f, 1f)
                    else -> 0f
                }
                // Category identity remains visible even when a task is overdue or complete.
                val categoryColor = when (cat) {
                    "work", "team", "product" -> androidx.compose.ui.graphics.Color(0xFF1C7ED6)
                    "learning", "personal" -> androidx.compose.ui.graphics.Color(0xFF8E44D6)
                    "health" -> androidx.compose.ui.graphics.Color(0xFF0C9B9B)
                    else -> androidx.compose.ui.graphics.Color(0xFF868E96)
                }
                val taskColor = when {
                    complete -> if (MaterialTheme.colorScheme.background.red < 0.2f) androidx.compose.ui.graphics.Color(0xFF1D3B30) else androidx.compose.ui.graphics.Color(0xFF0F2A22)
                    isOverdue -> androidx.compose.ui.graphics.Color(0xFFF08C00)
                    else -> categoryColor
                }
                if (index > 0) {
                    val previous = dayTasks[index - 1]
                    val previousEnd = toMinutes(previous.endTime)
                    val gapMinutes = (startMinutes - previousEnd).coerceAtLeast(0)
                    val gapHeight = (36f + gapMinutes * .25f).coerceAtMost(80f)
                    val previousCategory = previous.category.lowercase()
                    val connectorColor = when (previousCategory) {
                        "work", "team", "product" -> androidx.compose.ui.graphics.Color(0xFF1C7ED6)
                        "learning", "personal" -> androidx.compose.ui.graphics.Color(0xFF8E44D6)
                        "health" -> androidx.compose.ui.graphics.Color(0xFF0C9B9B)
                        else -> androidx.compose.ui.graphics.Color(0xFF868E96)
                    }
                    Row(Modifier.fillMaxWidth().height(gapHeight.dp), verticalAlignment = Alignment.CenterVertically) {
                        Spacer(Modifier.width(44.dp))
                        Box(Modifier.width(48.dp).fillMaxHeight(), contentAlignment = Alignment.Center) {
                            androidx.compose.foundation.Canvas(Modifier.fillMaxHeight().width(2.dp)) {
                                drawLine(
                                    color = connectorColor.copy(alpha = .75f),
                                    start = androidx.compose.ui.geometry.Offset(size.width / 2, 0f),
                                    end = androidx.compose.ui.geometry.Offset(size.width / 2, size.height),
                                    strokeWidth = 2.dp.toPx(),
                                    pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 5.dp.toPx()))
                                )
                            }
                        }
                        if (gapMinutes >= 15) {
                            Row(
                                Modifier.padding(start = 12.dp).padding(vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(Icons.Default.Schedule, null, modifier = Modifier.size(13.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(
                                    if (gapMinutes < 60) "$gapMinutes min free" else "${gapMinutes / 60}h ${gapMinutes % 60} min free",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
                val rowHeight = (64f + duration * .6f).coerceAtMost(132f)
                Row(
                    Modifier.fillMaxWidth().height(rowHeight.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        Modifier.width(44.dp).fillMaxHeight().padding(vertical = 2.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(task.startTime, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(task.endTime, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Box(
                        Modifier.width(48.dp).fillMaxHeight().clip(RoundedCornerShape(50))
                            .background(taskColor.copy(alpha = .18f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            Modifier.fillMaxWidth().fillMaxHeight(progress)
                                .background(taskColor, RoundedCornerShape(50))
                                .align(Alignment.TopCenter)
                        )
                        Icon(
                            if (complete) Icons.Default.Check else taskIcon,
                            null,
                            Modifier.size(20.dp),
                            tint = if (progress > .5f) androidx.compose.ui.graphics.Color.White else taskColor
                        )
                    }
                    Row(
                        Modifier.weight(1f).fillMaxHeight().padding(start = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            Modifier.weight(1f).fillMaxHeight().clickable { onEdit(task) }
                                .padding(vertical = 7.dp, horizontal = 2.dp),
                            verticalArrangement = Arrangement.Center
                        ) {
                            Text(
                                when {
                                    isActive -> "${endMinutes - nowMinutes} min remaining"
                                    isOverdue -> "Overdue"
                                    else -> if (duration < 60) "$duration min" else "${duration / 60} h${if (duration % 60 > 0) " ${duration % 60} min" else ""}"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = taskColor
                            )
                            Text(
                                task.title,
                                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Bold),
                                color = if (complete) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                                textDecoration = if (complete) androidx.compose.ui.text.style.TextDecoration.LineThrough else null,
                                maxLines = 2
                            )
                            Text(
                                task.category,
                                style = MaterialTheme.typography.labelSmall,
                                color = categoryColor
                            )
                        }
                        Column(
                            Modifier.width(36.dp).fillMaxHeight(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            IconButton(onClick = { if (index > 0) onMove(dayTasks[index - 1], task) }, enabled = index > 0, modifier = Modifier.size(25.dp)) {
                                Icon(Icons.Default.KeyboardArrowUp, "Move up", modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            IconButton(onClick = { onToggle(task) }, modifier = Modifier.size(36.dp)) {
                                Icon(if (complete) Icons.Default.Check else Icons.Default.Circle, "Complete task", modifier = Modifier.size(25.dp), tint = if (complete) MaterialTheme.colorScheme.primary else taskColor)
                            }
                            IconButton(onClick = { if (index < dayTasks.lastIndex) onMove(task, dayTasks[index + 1]) }, enabled = index < dayTasks.lastIndex, modifier = Modifier.size(25.dp)) {
                                Icon(Icons.Default.KeyboardArrowDown, "Move down", modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }

    }
}

private fun Modifier.swipeBetweenPages(current: Int, pageCount: Int, onPageChange: (Int) -> Unit): Modifier =
    pointerInput(current, pageCount) {
        var horizontalDistance = 0f
        detectHorizontalDragGestures(
            onHorizontalDrag = { change, dragAmount ->
                change.consume()
                horizontalDistance += dragAmount
            },
            onDragEnd = {
                when {
                    horizontalDistance < -72f -> onPageChange((current + 1).coerceAtMost(pageCount - 1))
                    horizontalDistance > 72f -> onPageChange((current - 1).coerceAtLeast(0))
                }
                horizontalDistance = 0f
            },
            onDragCancel = { horizontalDistance = 0f }
        )
    }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun InsightsScreen(tasks: List<TaskRecord>, downtime: List<DowntimeRecord>, sessions: List<FocusSessionRecord>, modifier: Modifier = Modifier) {
    val tabs = listOf("Overview", "Categories", "Focus")
    var selectedTab by remember { mutableIntStateOf(0) }
    val completed = tasks.count { it.completed }
    val rate = if (tasks.isEmpty()) 0 else completed * 100 / tasks.size
    val categories = tasks.groupBy { it.category }.mapValues { entry -> entry.value.count { it.completed } }
    Column(
        modifier.fillMaxSize().swipeBetweenPages(selectedTab, tabs.size) { selectedTab = it }
            .verticalScroll(rememberScrollState()).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Your productivity", style = MaterialTheme.typography.headlineMedium)
        TabRow(selectedTabIndex = selectedTab) {
            tabs.forEachIndexed { index, label ->
                Tab(selectedTab == index, onClick = { selectedTab = index }, text = { Text(label) })
            }
        }
        when (selectedTab) {
            0 -> {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MetricCard("Completion", "$rate%", Modifier.weight(1f))
                    MetricCard("Tasks", tasks.size.toString(), Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MetricCard("Downtime", downtime.size.toString(), Modifier.weight(1f))
                    MetricCard("Focus sessions", sessions.size.toString(), Modifier.weight(1f))
                }
                Card {
                    Column(Modifier.fillMaxWidth().padding(16.dp)) {
                        Text("Task completion", style = MaterialTheme.typography.titleMedium)
                        Text("$completed of ${tasks.size} tasks completed", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        LinearProgressIndicator(
                            progress = { if (tasks.isEmpty()) 0f else completed.toFloat() / tasks.size },
                            modifier = Modifier.fillMaxWidth().padding(top = 12.dp)
                        )
                    }
                }
            }
            1 -> Card {
                Column(Modifier.fillMaxWidth().padding(16.dp)) {
                    Text("Completion by category", style = MaterialTheme.typography.titleMedium)
                    categories.forEach { (name, count) ->
                        val total = tasks.count { it.category == name }
                        Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(name, Modifier.weight(1f))
                            Text("$count / $total", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        LinearProgressIndicator(
                            progress = { if (total == 0) 0f else count.toFloat() / total },
                            modifier = Modifier.fillMaxWidth().padding(top = 5.dp)
                        )
                    }
                    if (categories.isEmpty()) Text("Add tasks to see category insights.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            else -> {
                Text("Focus history", style = MaterialTheme.typography.titleMedium)
                if (sessions.isEmpty()) EmptyState("Complete a focus session to see it here.")
                sessions.take(30).forEach { session ->
                    Card {
                        Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Timer, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text("${session.durationMinutes} minutes", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    java.time.Instant.ofEpochMilli(session.startedAt).atZone(java.time.ZoneId.systemDefault()).toLocalDate().toString(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(if (session.completed) "Done" else "Partial", color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
        }
        Text("Swipe horizontally or choose a tab to switch sections.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DowntimeScreen(items: List<DowntimeRecord>, modifier: Modifier, onDelete: (String) -> Unit) {
    val tabs = listOf("All", "Sleep", "Travel", "Relax", "Break", "Other")
    var selectedTab by remember { mutableIntStateOf(0) }
    val filtered = items.filter { item ->
        if (selectedTab == 0) true else {
            val kind = item.kind.lowercase()
            when (tabs[selectedTab]) {
                "Sleep" -> kind in setOf("sleep", "nap")
                "Travel" -> kind in setOf("travel", "commute", "trip")
                "Relax" -> kind in setOf("relax", "rest", "meditation", "leisure")
                "Break" -> kind in setOf("break", "walk", "exercise")
                else -> kind !in setOf("sleep", "nap", "travel", "commute", "trip", "relax", "rest", "meditation", "leisure", "break", "walk", "exercise")
            }
        }
    }
    Column(
        modifier.fillMaxSize().swipeBetweenPages(selectedTab, tabs.size) { selectedTab = it }.padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("Downtime log", style = MaterialTheme.typography.headlineMedium)
        ScrollableTabRow(selectedTabIndex = selectedTab, edgePadding = 0.dp) {
            tabs.forEachIndexed { index, label ->
                Tab(selectedTab == index, onClick = { selectedTab = index }, text = { Text(label) })
            }
        }
        if (filtered.isEmpty()) {
            EmptyState(if (items.isEmpty()) "No downtime recorded yet. Use + to add sleep, travel, breaks and more." else "No entries in this section.")
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(filtered, key = { it.id }) { item ->
                    Card {
                        Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                when (item.kind.lowercase()) {
                                    "sleep", "nap" -> Icons.Default.Bedtime
                                    "travel", "commute", "trip" -> Icons.Default.Flight
                                    "relax", "rest", "meditation" -> Icons.Default.SelfImprovement
                                    "break", "walk" -> Icons.Default.Coffee
                                    else -> Icons.Default.Spa
                                },
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(item.title, style = MaterialTheme.typography.titleMedium)
                                Text("${item.kind} · ${item.date} · ${item.startTime}–${item.endTime}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            IconButton(onClick = { onDelete(item.id) }) { Icon(Icons.Default.DeleteOutline, "Delete") }
                        }
                    }
                }
            }
        }
        Text("Swipe horizontally or choose a category.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun MetricCard(label: String, value: String, modifier: Modifier = Modifier) {
    Card(modifier, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) { Column(Modifier.padding(16.dp)) { Text(value, style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.primary); Text(label, style = MaterialTheme.typography.bodySmall) } }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EventsScreen(events: List<EventRecord>, modifier: Modifier, onDelete: (String) -> Unit, onMarkHoliday: () -> Unit) {
    val tabs = listOf("Upcoming", "Past", "All")
    var selectedTab by remember { mutableIntStateOf(0) }
    val today = LocalDate.now()
    val filtered = events.filter { event ->
        val eventDate = runCatching { LocalDate.parse(event.date) }.getOrNull()
        when (selectedTab) {
            0 -> eventDate == null || !eventDate.isBefore(today)
            1 -> eventDate != null && eventDate.isBefore(today)
            else -> true
        }
    }
    Column(
        modifier.fillMaxSize().swipeBetweenPages(selectedTab, tabs.size) { selectedTab = it }.padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Events", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.weight(1f))
            TextButton(onClick = onMarkHoliday) { Text("Days off") }
        }
        TabRow(selectedTabIndex = selectedTab) {
            tabs.forEachIndexed { index, label -> Tab(selectedTab == index, onClick = { selectedTab = index }, text = { Text(label) }) }
        }
        if (filtered.isEmpty()) EmptyState(if (events.isEmpty()) "No events added yet." else "No events in this section.")
        else LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(filtered, key = { it.id }) { event ->
                Card {
                    Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(event.title, style = MaterialTheme.typography.titleMedium)
                            Text("${event.date} · ${event.eventType}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        IconButton(onClick = { onDelete(event.id) }) { Icon(Icons.Default.DeleteOutline, "Delete event") }
                    }
                }
            }
        }
    }
}

@Composable
private fun RecordScreen(
    title: String, rows: List<Triple<String, String, String>>, onDelete: (String) -> Unit,
    modifier: Modifier = Modifier, headerAction: (@Composable () -> Unit)? = null
) {
    Column(modifier.fillMaxSize().padding(18.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
            headerAction?.invoke()
        }
        Spacer(Modifier.height(8.dp))
        if (rows.isEmpty()) EmptyState("Nothing here yet. Use + to add your first item.")
        else LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(rows, key = { it.first }) { (id, heading, detail) ->
                Card { Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) { Text(heading, style = MaterialTheme.typography.titleMedium); Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    IconButton(onClick = { onDelete(id) }) { Icon(Icons.Default.DeleteOutline, "Delete") }
                } }
            }
        }
    }
}

@Composable
private fun MoreScreen(modifier: Modifier, onNavigate: (NativeDestination) -> Unit) {
    val entries = listOf(
        NativeDestination.DOWNTIME to "Track sleep, travel and breaks",
        NativeDestination.HABITS to "Build routines and track habits",
        NativeDestination.LIBRARY to "Books, films, series and saved items",
        NativeDestination.HOLIDAYS to "Mark date ranges as days off",
        NativeDestination.CATEGORIES to "Manage task and downtime categories",
        NativeDestination.FOCUS to "Log focused work sessions",
        NativeDestination.SETTINGS to "Themes, appearance and app preferences"
    )
    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp)) {
        Text("More tools", style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(12.dp))
        entries.forEach { (destination, description) ->
            Card(onClick = { onNavigate(destination) }, modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
                Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) { Text(destination.label, style = MaterialTheme.typography.titleMedium); Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    Icon(Icons.Default.ChevronRight, contentDescription = null)
                }
            }
        }
    }
}

@Composable
private fun HabitScreen(habits: List<HabitRecord>, modifier: Modifier, onToggle: (HabitRecord) -> Unit, onDelete: (String) -> Unit) {
    val today = LocalDate.now().toString()
    Column(modifier.fillMaxSize().padding(18.dp)) {
        Text("Your habits", style = MaterialTheme.typography.headlineMedium)
        Text("Check in as you complete each habit.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(12.dp))
        if (habits.isEmpty()) EmptyState("No habits yet. Use + to create a routine.")
        else LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(habits, key = { it.id }) { habit ->
                val history = remember(habit.historyJson) { runCatching { org.json.JSONObject(habit.historyJson) }.getOrElse { org.json.JSONObject() } }
                val checked = history.optBoolean(today, false)
                Card { Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked, { onToggle(habit) })
                    Column(Modifier.weight(1f)) {
                        Text(habit.title, style = MaterialTheme.typography.titleMedium)
                        Text(if (checked) "Completed today" else habit.scheduleJson.ifBlank { "Daily habit" }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    IconButton(onClick = { onDelete(habit.id) }) { Icon(Icons.Default.DeleteOutline, "Delete habit") }
                } }
            }
        }
    }
}

@Composable
private fun FocusScreen(sessions: List<FocusSessionRecord>, minutes: Int, onMinutes: (Int) -> Unit, onLog: () -> Unit, modifier: Modifier) {
    var remaining by remember(minutes) { mutableIntStateOf(minutes * 60) }
    var running by remember { mutableStateOf(false) }
    LaunchedEffect(running) {
        while (running && remaining > 0) {
            delay(1000)
            remaining -= 1
        }
        if (running && remaining == 0) {
            running = false
            onLog()
        }
    }
    Column(modifier.fillMaxSize().padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Focus sessions", style = MaterialTheme.typography.headlineMedium)
        Text("Choose a session length and start a focus block.")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            listOf(15, 25, 45, 60).forEach { value ->
                FilterChip(selected = minutes == value, onClick = { running = false; onMinutes(value) }, label = { Text(value.toString() + " min") }, enabled = !running)
            }
        }
        Text("%02d:%02d".format(remaining / 60, remaining % 60), style = MaterialTheme.typography.displayLarge, color = MaterialTheme.colorScheme.primary)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { running = !running }, modifier = Modifier.weight(1f)) { Text(if (running) "Pause" else "Start focus") }
            OutlinedButton(onClick = { running = false; remaining = minutes * 60 }, modifier = Modifier.weight(1f)) { Text("Reset") }
        }
        OutlinedButton(onClick = { running = false; onLog(); remaining = minutes * 60 }, modifier = Modifier.fillMaxWidth()) { Text("Finish session now") }
        Text("History · " + sessions.size + " sessions", style = MaterialTheme.typography.titleMedium)
        sessions.take(30).forEach { session ->
            Card { Text(session.durationMinutes.toString() + " minutes · " + java.time.Instant.ofEpochMilli(session.startedAt).atZone(java.time.ZoneId.systemDefault()).toLocalDate(), Modifier.fillMaxWidth().padding(14.dp)) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SettingsScreen(
    palette: AppPalette, appearance: AppearanceMode, paletteExpanded: Boolean, appearanceExpanded: Boolean,
    onPaletteExpanded: (Boolean) -> Unit, onAppearanceExpanded: (Boolean) -> Unit,
    onPalette: (AppPalette) -> Unit, onAppearance: (AppearanceMode) -> Unit,
    notificationCount: Int, notificationStatus: String, onScheduleReminders: () -> Unit,
    pinEnabled: Boolean, onConfigurePin: () -> Unit, onLockNow: () -> Unit, workbookStatus: String,
    onCreateWorkbook: () -> Unit, onConnectWorkbook: () -> Unit, onSyncWorkbook: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tabs = listOf("Appearance", "Security", "Notifications", "Data & sync")
    var selectedTab by remember { mutableIntStateOf(0) }
    Column(
        modifier.fillMaxSize().swipeBetweenPages(selectedTab, tabs.size) { selectedTab = it }.padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text("Settings", style = MaterialTheme.typography.headlineMedium)
        TabRow(selectedTabIndex = selectedTab) {
            tabs.forEachIndexed { index, label -> Tab(selectedTab == index, onClick = { selectedTab = index }, text = { Text(label) }) }
        }
        when (selectedTab) {
            0 -> {
                Text("Choose your app colors and appearance.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                ExposedDropdownMenuBox(expanded = paletteExpanded, onExpandedChange = onPaletteExpanded) {
                    OutlinedTextField(palette.label, {}, readOnly = true, label = { Text("Color theme") }, trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(paletteExpanded) }, modifier = Modifier.menuAnchor().fillMaxWidth())
                    ExposedDropdownMenu(expanded = paletteExpanded, onDismissRequest = { onPaletteExpanded(false) }) {
                        AppPalette.entries.forEach { value -> DropdownMenuItem(text = { Text(value.label) }, onClick = { onPalette(value); onPaletteExpanded(false) }) }
                    }
                }
                ExposedDropdownMenuBox(expanded = appearanceExpanded, onExpandedChange = onAppearanceExpanded) {
                    OutlinedTextField(appearance.name.lowercase().replaceFirstChar { it.uppercase() }, {}, readOnly = true, label = { Text("Appearance mode") }, trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(appearanceExpanded) }, modifier = Modifier.menuAnchor().fillMaxWidth())
                    ExposedDropdownMenu(expanded = appearanceExpanded, onDismissRequest = { onAppearanceExpanded(false) }) {
                        AppearanceMode.entries.forEach { value -> DropdownMenuItem(text = { Text(value.name.lowercase().replaceFirstChar { it.uppercase() }) }, onClick = { onAppearance(value); onAppearanceExpanded(false) }) }
                    }
                }
            }
            1 -> Card { Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Security", style = MaterialTheme.typography.titleMedium)
                Text(if (pinEnabled) "App lock is enabled." else "Protect the app with a 4–8 digit PIN.", style = MaterialTheme.typography.bodySmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = onConfigurePin, modifier = Modifier.weight(1f)) { Text(if (pinEnabled) "Disable lock" else "Set PIN lock") }
                    if (pinEnabled) OutlinedButton(onClick = onLockNow, modifier = Modifier.weight(1f)) { Text("Lock now") }
                }
            } }
            2 -> Card { Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Notifications", style = MaterialTheme.typography.titleMedium)
                Text("$notificationCount reminder rules configured", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(notificationStatus, style = MaterialTheme.typography.bodySmall)
                Button(onClick = onScheduleReminders, modifier = Modifier.fillMaxWidth()) { Text("Schedule task and event reminders") }
            } }
            else -> Card { Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Data & sync", style = MaterialTheme.typography.titleMedium)
                Text(workbookStatus, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = onCreateWorkbook, modifier = Modifier.weight(1f)) { Text("Create") }
                    OutlinedButton(onClick = onConnectWorkbook, modifier = Modifier.weight(1f)) { Text("Connect") }
                }
                OutlinedButton(onClick = onSyncWorkbook, modifier = Modifier.fillMaxWidth()) { Text("Sync workbook now") }
            } }
        }
        Text("Swipe horizontally or choose a tab to switch sections.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun EmptyState(message: String) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
        Text(message, Modifier.fillMaxWidth().padding(18.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
