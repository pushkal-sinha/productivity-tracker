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
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.temporal.ChronoUnit

private data class DeleteRequest(val title: String, val message: String, val confirm: () -> Unit)

private enum class NativeDestination(val label: String) {
    HOME("My Day"), CALENDAR("Calendar"), INSIGHTS("Insights"), DOWNTIME("Downtime"), EVENTS("Events"),
    MORE("More"), HABITS("Habits"), LIBRARY("Library"), HOLIDAYS("Holidays"),
    CATEGORIES("Categories"), FOCUS("Focus"), SETTINGS("Settings"), NOTIFICATIONS("Notifications")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NativeProductivityApp(context: Context, initialPalette: AppPalette = AppPalette.FOREST, initialAppearance: AppearanceMode = AppearanceMode.SYSTEM) {
    var pinEnabled by remember { mutableStateOf(NativePinLock.isEnabled(context)) }
    var biometricEnabled by remember { mutableStateOf(NativePinLock.isBiometricEnabled(context)) }
    val biometricAvailable = NativePinLock.canUseBiometric(context)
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
            PinUnlockScreen(onUnlock = { pin -> if (NativePinLock.verify(context, pin)) { locked = false; true } else false }, biometricEnabled = biometricEnabled && biometricAvailable, onBiometricUnlock = {
                (context as? androidx.fragment.app.FragmentActivity)?.let { activity -> NativePinLock.authenticate(activity) { locked = false } }
            })
        } else {
            NativeProductivityContent(context, pinEnabled, biometricEnabled, biometricAvailable, { enabled -> biometricEnabled = enabled; NativePinLock.setBiometricEnabled(context, enabled) }, { locked = true }, {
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
                                NativePinLock.disable(context); NativePinLock.setBiometricEnabled(context, false); biometricEnabled = false; pinEnabled = false; showPinDialog = false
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
private fun PinUnlockScreen(onUnlock: (String) -> Boolean, biometricEnabled: Boolean, onBiometricUnlock: () -> Unit) {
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
        Button(onClick = { if (!onUnlock(pin)) error = "Incorrect PIN." }, modifier = Modifier.fillMaxWidth()) { Text("Unlock with PIN") }
        if (biometricEnabled) OutlinedButton(onClick = onBiometricUnlock, modifier = Modifier.fillMaxWidth()) { Icon(Icons.Default.Fingerprint, null); Spacer(Modifier.width(8.dp)); Text("Unlock with biometrics") }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NativeProductivityContent(context: Context, pinEnabled: Boolean, biometricEnabled: Boolean, biometricAvailable: Boolean, onBiometricChange: (Boolean) -> Unit, onLockNow: () -> Unit, onConfigurePin: () -> Unit, initialPalette: AppPalette, initialAppearance: AppearanceMode) {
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
    var moreMenuExpanded by remember { mutableStateOf(false) }
    var addMenuExpanded by remember { mutableStateOf(false) }
    var settingsInitialTab by remember { mutableIntStateOf(0) }
    var selectedDate by remember { mutableStateOf(LocalDate.now().toString()) }
    var showEditor by remember { mutableStateOf(false) }
    var editorStep by remember { mutableIntStateOf(0) }
    var downtimeEditId by remember { mutableStateOf<String?>(null) }
    var showLibraryPicker by remember { mutableStateOf(false) }
    var deleteRequest by remember { mutableStateOf<DeleteRequest?>(null) }
    var showDatePicker by remember { mutableStateOf(false) }
    var showHolidayEditor by remember { mutableStateOf(false) }
    var showEventEditor by remember { mutableStateOf(false) }
    var eventTitle by remember { mutableStateOf("") }
    var eventDate by remember { mutableStateOf(LocalDate.now().toString()) }
    var eventType by remember { mutableStateOf("Birthday") }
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
        editorStep = 0
        downtimeEditId = null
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
    MaterialTheme(colorScheme = NativePalettes.colorScheme(palette, dark), shapes = androidx.compose.material3.Shapes(
        extraSmall = RoundedCornerShape(8.dp), small = RoundedCornerShape(14.dp),
        medium = RoundedCornerShape(20.dp), large = RoundedCornerShape(26.dp), extraLarge = RoundedCornerShape(32.dp)
    )) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            topBar = {
                if (destination != NativeDestination.HOME) Row(
                    Modifier.fillMaxWidth().statusBarsPadding().height(56.dp).padding(horizontal = 16.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surface) {
                        IconButton(onClick = { if (destination == NativeDestination.HOME) moreMenuExpanded = true else destination = NativeDestination.HOME }, modifier = Modifier.size(40.dp)) {
                            Icon(if (destination == NativeDestination.HOME) Icons.Default.Menu else Icons.Default.ArrowBack, contentDescription = "Menu", tint = MaterialTheme.colorScheme.onSurface)
                        }
                    }
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(destination.label, style = MaterialTheme.typography.titleSmall.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.ExtraBold))
                        if (destination == NativeDestination.HOME) {
                            Text(LocalDate.parse(selectedDate).format(java.time.format.DateTimeFormatter.ofPattern("EEEE, d MMM", java.util.Locale.getDefault())), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surface) {
                            IconButton(onClick = { destination = NativeDestination.NOTIFICATIONS }, modifier = Modifier.size(40.dp)) {
                                Icon(Icons.Default.NotificationsNone, "Notifications", tint = MaterialTheme.colorScheme.onSurface)
                            }
                        }
                        Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surface) {
                            IconButton(onClick = {
                                val uri = NativeWorkbookBridge.savedWorkbook(context)
                                if (uri == null) openWorkbookLauncher.launch(arrayOf("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", "application/octet-stream"))
                                else scope.launch {
                                    runCatching { NativeWorkbookBridge.sync(context, uri, dao, tasks) }
                                        .onSuccess { workbookStatus = "Workbook synced · $it tasks." }
                                        .onFailure { workbookStatus = "Workbook sync failed: ${it.message}" }
                                }
                            }, modifier = Modifier.size(40.dp)) { Icon(Icons.Default.Sync, "Sync workbook", tint = MaterialTheme.colorScheme.onSurface) }
                        }
                    }
                }
            },
            bottomBar = {
                Box(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 12.dp, vertical = 8.dp)) {
                    Surface(modifier = Modifier.fillMaxWidth().height(76.dp), shape = RoundedCornerShape(30.dp),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = .98f), shadowElevation = 16.dp) {
                        Row(Modifier.fillMaxSize().padding(horizontal = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                            val morePages = listOf(NativeDestination.MORE, NativeDestination.HABITS, NativeDestination.LIBRARY, NativeDestination.HOLIDAYS, NativeDestination.CATEGORIES, NativeDestination.FOCUS, NativeDestination.SETTINGS, NativeDestination.DOWNTIME, NativeDestination.EVENTS)
                            val items = listOf(
                                Triple(NativeDestination.HOME, Icons.Default.Home, "Home"),
                                Triple(NativeDestination.CALENDAR, Icons.Default.CalendarMonth, "Calendar"),
                                Triple(NativeDestination.INSIGHTS, Icons.Default.BarChart, "Insights"),
                                Triple(NativeDestination.MORE, Icons.Default.MoreHoriz, "More")
                            )
                            items.forEachIndexed { index, (target, icon, label) ->
                                if (index == 2) {
                                    Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                                        Box {
                                            Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.primary, shadowElevation = 4.dp) {
                                                IconButton(onClick = { addMenuExpanded = true }, modifier = Modifier.size(48.dp)) { Icon(Icons.Default.Add, "Add", tint = MaterialTheme.colorScheme.onPrimary) }
                                            }
                                            DropdownMenu(expanded = addMenuExpanded, onDismissRequest = { addMenuExpanded = false }, containerColor = MaterialTheme.colorScheme.surfaceContainerHigh) {
                                                DropdownMenuItem(text = { Text("Task") }, leadingIcon = { Icon(Icons.Default.TaskAlt, null) }, onClick = { addMenuExpanded = false; openEditor() })
                                                DropdownMenuItem(text = { Text("Birthday / anniversary") }, leadingIcon = { Icon(Icons.Default.Cake, null) }, onClick = { addMenuExpanded = false; eventTitle = ""; eventDate = selectedDate; eventType = "Birthday"; showEventEditor = true })
                                                DropdownMenuItem(text = { Text("Downtime") }, leadingIcon = { Icon(Icons.Default.Bedtime, null) }, onClick = { addMenuExpanded = false; destination = NativeDestination.DOWNTIME; title = ""; notes = ""; date = selectedDate; kind = "sleep"; start = "09:00"; end = "10:00"; showEditor = true })
                                                DropdownMenuItem(text = { Text("Habit") }, leadingIcon = { Icon(Icons.Default.CheckCircle, null) }, onClick = { addMenuExpanded = false; destination = NativeDestination.HABITS })
                                                DropdownMenuItem(text = { Text("Category") }, leadingIcon = { Icon(Icons.Default.Category, null) }, onClick = { addMenuExpanded = false; destination = NativeDestination.CATEGORIES; title = ""; category = "#868E96"; kind = "category"; showEditor = true })
                                                DropdownMenuItem(text = { Text("Day off / holiday") }, leadingIcon = { Icon(Icons.Default.BeachAccess, null) }, onClick = { addMenuExpanded = false; showHolidayEditor = true })
                                            }
                                        }
                                    }
                                }
                                val selected = if (target == NativeDestination.MORE) destination in morePages else destination == target
                                val iconScale by androidx.compose.animation.core.animateFloatAsState(
                                    targetValue = if (selected) 1.08f else 1f,
                                    animationSpec = tween(220), label = "dock-icon-scale"
                                )
                                Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                                Column(Modifier.fillMaxSize().clickable { if (target == NativeDestination.MORE) moreMenuExpanded = !moreMenuExpanded else destination = target },
                                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                                    Surface(
                                        shape = RoundedCornerShape(16.dp),
                                        color = if (selected) MaterialTheme.colorScheme.primaryContainer else androidx.compose.ui.graphics.Color.Transparent
                                    ) {
                                        Icon(icon, label, Modifier.padding(horizontal = 12.dp, vertical = 4.dp).size(22.dp).scale(iconScale),
                                            tint = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Text(label, style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = if (selected) androidx.compose.ui.text.font.FontWeight.Bold else androidx.compose.ui.text.font.FontWeight.Normal
                                    ), color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                if (target == NativeDestination.MORE) {
                                    DropdownMenu(expanded = moreMenuExpanded, onDismissRequest = { moreMenuExpanded = false }, containerColor = MaterialTheme.colorScheme.surfaceContainerHigh) {
                                        listOf(NativeDestination.DOWNTIME, NativeDestination.EVENTS, NativeDestination.HABITS,
                                            NativeDestination.LIBRARY, NativeDestination.HOLIDAYS, NativeDestination.CATEGORIES,
                                            NativeDestination.FOCUS, NativeDestination.SETTINGS).forEach { item ->
                                            DropdownMenuItem(text = { Text(item.label, color = MaterialTheme.colorScheme.onSurface) },
                                                onClick = { moreMenuExpanded = false; destination = item },
                                                leadingIcon = { Icon(when (item) {
                                                    NativeDestination.DOWNTIME -> Icons.Default.Bedtime
                                                    NativeDestination.EVENTS -> Icons.Default.Cake
                                                    NativeDestination.HABITS -> Icons.Default.CheckCircle
                                                    NativeDestination.LIBRARY -> Icons.Default.MenuBook
                                                    NativeDestination.HOLIDAYS -> Icons.Default.BeachAccess
                                                    NativeDestination.CATEGORIES -> Icons.Default.Category
                                                    NativeDestination.FOCUS -> Icons.Default.Timer
                                                    else -> Icons.Default.Settings
                                                }, null, tint = MaterialTheme.colorScheme.primary) })
                                        }
                                    }
                                }
                                }
                            }
                        }
                    }

                }
            }
        ) { padding ->
            when (destination) {
                NativeDestination.HOME -> HomeScreen(
                    tasks, selectedDate, holidays.firstOrNull { it.date == selectedDate }, downtime, holidays, palette, dark,
                    onDateChange = { selectedDate = it },
                    onOpenDatePicker = { showDatePicker = true },
                    onNavigate = { destination = it },
                    onOpenNotifications = { destination = NativeDestination.NOTIFICATIONS },
                    onOpenSettings = { destination = NativeDestination.SETTINGS },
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
                    onDelete = { task -> deleteRequest = DeleteRequest("Delete task?", "${task.title} will be permanently deleted.") { scope.launch { dao.deleteTask(task.id) } } },
                    onEdit = { task -> openEditor(task) },
                    onMove = { first, second -> scope.launch {
                        dao.updateTask(first.copy(startTime = second.startTime, endTime = second.endTime, updatedAt = System.currentTimeMillis()))
                        dao.updateTask(second.copy(startTime = first.startTime, endTime = first.endTime, updatedAt = System.currentTimeMillis()))
                    } }
                )
                NativeDestination.INSIGHTS -> InsightsScreen(tasks, downtime, sessions, Modifier.padding(padding))
                NativeDestination.DOWNTIME -> DowntimeScreen(
                    downtime, Modifier.padding(padding),
                    onDelete = { id -> downtime.firstOrNull { it.id == id }?.let { item -> deleteRequest = DeleteRequest("Delete downtime?", "${item.title} will be permanently deleted.") { scope.launch { dao.deleteDowntime(id) } } } },
                    onEdit = { item -> title = item.title; notes = item.notes; date = item.date; kind = item.kind; start = item.startTime; end = item.endTime; downtimeEditId = item.id; editorStep = 0; showEditor = true },
                    onAdd = { title = ""; notes = ""; date = selectedDate; kind = "sleep"; start = "09:00"; end = "10:00"; downtimeEditId = null; editorStep = 0; showEditor = true }
                )
                NativeDestination.CALENDAR -> CalendarScreen(
                    selectedDate = selectedDate, tasks = tasks, events = events, holidays = holidays,
                    onDateChange = { selectedDate = it }, onAddHoliday = { showHolidayEditor = true },
                    modifier = Modifier.padding(padding)
                )
                NativeDestination.EVENTS -> EventsScreen(
                    events, Modifier.padding(padding),
                    onDelete = { id -> events.firstOrNull { it.id == id }?.let { item -> deleteRequest = DeleteRequest("Delete event?", "${item.title} will be permanently deleted.") { scope.launch { dao.deleteEvent(id) } } } },
                    onMarkHoliday = { showHolidayEditor = true },
                    onAddEvent = { eventTitle = ""; eventDate = selectedDate; eventType = "Birthday"; showEventEditor = true }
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
                    onDelete = { id -> habits.firstOrNull { it.id == id }?.let { item -> deleteRequest = DeleteRequest("Delete habit?", "${item.title} will be permanently deleted.") { scope.launch { dao.deleteHabit(id) } } } }
                )
                NativeDestination.LIBRARY -> RecordScreen(
                    "Your library", library.map { Triple(it.id, it.title, "${it.itemType} · ${it.genre}") },
                    onDelete = { id -> library.firstOrNull { it.id == id }?.let { item -> deleteRequest = DeleteRequest("Delete library item?", "${item.title} will be permanently deleted.") { scope.launch { dao.deleteLibraryItem(id) } } } },
                    onAddToDowntime = { id ->
                        library.firstOrNull { it.id == id }?.let { item ->
                            destination = NativeDestination.DOWNTIME
                            title = item.title
                            kind = when (item.itemType.lowercase()) {
                                "book", "reading" -> "reading"
                                "movie", "film", "series", "tv show", "show" -> "entertainment"
                                else -> item.itemType.lowercase().ifBlank { "leisure" }
                            }
                            notes = listOf(item.genre, item.notes).filter { it.isNotBlank() }.joinToString(" · ")
                            date = selectedDate
                            start = "19:00"
                            end = "20:00"
                            showEditor = true
                        }
                    },
                    modifier = Modifier.padding(padding)
                )
                NativeDestination.HOLIDAYS -> RecordScreen(
                    "Marked holidays", holidays.map { Triple(it.id, it.title, it.date) },
                    onDelete = { id -> holidays.firstOrNull { it.id == id }?.let { item -> deleteRequest = DeleteRequest("Delete holiday?", "${item.title} will be permanently deleted.") { scope.launch { dao.deleteHoliday(id) } } } }, modifier = Modifier.padding(padding),
                    headerAction = { TextButton(onClick = { showHolidayEditor = true }) { Text("Mark days off") } }
                )
                NativeDestination.CATEGORIES -> RecordScreen(
                    "Categories", categories.map { Triple(it.id, it.name, if (it.isDowntime) "Downtime" else "Task") },
                    onDelete = { id -> categories.firstOrNull { it.id == id }?.let { item -> deleteRequest = DeleteRequest("Delete category?", "${item.name} will be permanently deleted.") { scope.launch { dao.deleteCategory(id) } } } }, modifier = Modifier.padding(padding),
                    headerAction = { TextButton(onClick = { title = ""; category = "#868E96"; kind = "category"; showEditor = true }) { Text("Add category") } }
                )
                NativeDestination.FOCUS -> FocusScreen(sessions, focusMinutes, { focusMinutes = it }, {
                    scope.launch { dao.insertFocusSession(FocusSessionRecord(startedAt = System.currentTimeMillis(), durationMinutes = focusMinutes, completed = true)) }
                }, Modifier.padding(padding))
                NativeDestination.NOTIFICATIONS -> NotificationInbox(tasks, events, rules, notificationStatus, Modifier.padding(padding), onSchedule = {
                    if (Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    else { NativeReminderScheduler.schedule(context, notificationPayload); notificationStatus = "Task and event reminders scheduled." }
                })
                NativeDestination.SETTINGS -> SettingsScreen(
                    palette, appearance, paletteExpanded, appearanceExpanded, settingsInitialTab,
                    onPaletteExpanded = { paletteExpanded = it }, onAppearanceExpanded = { appearanceExpanded = it },
                    onPalette = { value -> palette = value; scope.launch { dao.putSetting(AppSettingRecord("app_theme", value.name.lowercase())) } },
                    onAppearance = { value -> appearance = value; scope.launch { dao.putSetting(AppSettingRecord("appearance_mode", value.name.lowercase())) } },
                    notificationCount = rules.size,
                    pinEnabled = pinEnabled,
                    biometricEnabled = biometricEnabled,
                    biometricAvailable = biometricAvailable,
                    onBiometricChange = onBiometricChange,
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
                onDismissRequest = { showEditor = false; editorStep = 0 },
                title = { Text(if (destination == NativeDestination.HOME && editId != null) "Edit task" else if (destination == NativeDestination.DOWNTIME && downtimeEditId != null) "Edit downtime" else when (destination) {
                    NativeDestination.DOWNTIME -> "Add downtime"
                    NativeDestination.EVENTS -> "Add event"
                    NativeDestination.HABITS -> "Add habit"
                    NativeDestination.LIBRARY -> "Add to library"
                    NativeDestination.CATEGORIES -> "Add category"
                    else -> "New task"
                }) },
                text = {
                    Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                        if (destination == NativeDestination.HOME || destination == NativeDestination.DOWNTIME) {
                            Text("Step ${editorStep + 1} of 2", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                        }
                        if (editorStep == 0 || destination !in listOf(NativeDestination.HOME, NativeDestination.DOWNTIME)) {
                            OutlinedTextField(title, { title = it }, label = { Text(if (destination == NativeDestination.HOME) "Task name" else "Name") }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), singleLine = true)
                            when (destination) {
                                NativeDestination.HOME -> {
                                    Text("Category", style = MaterialTheme.typography.labelLarge)
                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        val names = (categories.filter { !it.isDowntime }.map { it.name } + category).distinct()
                                        names.chunked(2).forEach { pair ->
                                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                pair.forEach { name ->
                                                    FilterChip(selected = category == name, onClick = { category = name }, label = { Text(name) })
                                                }
                                            }
                                        }
                                    }
                                }
                                NativeDestination.DOWNTIME -> OutlinedTextField(kind, { kind = it }, label = { Text("Type: sleep, travel, relax, reading, entertainment…") }, singleLine = true)
                                NativeDestination.EVENTS -> { ThemedDateField(date, { date = it }, "Date"); OutlinedTextField(kind, { kind = it }, label = { Text("Event type") }, singleLine = true) }
                                NativeDestination.HABITS -> OutlinedTextField(notes, { notes = it }, label = { Text("Schedule / frequency") })
                                NativeDestination.LIBRARY -> { OutlinedTextField(kind, { kind = it }, label = { Text("Type: book, movie, series, etc.") }, singleLine = true); OutlinedTextField(category, { category = it }, label = { Text("Genre") }, singleLine = true); OutlinedTextField(notes, { notes = it }, label = { Text("Notes") }) }
                                NativeDestination.CATEGORIES -> { OutlinedTextField(category, { category = it }, label = { Text("Color hex") }, singleLine = true); OutlinedTextField(kind, { kind = it }, label = { Text("Icon name") }, singleLine = true) }
                                else -> Unit
                            }
                        } else {
                            when (destination) {
                                NativeDestination.HOME -> {
                                    ThemedDateField(date, { date = it }, "Date")
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { ThemedTimeField(start, { start = it }, "Start", Modifier.weight(1f)); ThemedTimeField(end, { end = it }, "End", Modifier.weight(1f)) }
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { listOf("normal", "high").forEach { p -> FilterChip(selected = priority == p, onClick = { priority = p }, label = { Text(p.replaceFirstChar { it.uppercase() }) }) } }
                                    OutlinedTextField(reminderMinutes, { reminderMinutes = it.filter(Char::isDigit).take(3) }, label = { Text("Reminder minutes before (optional)") }, singleLine = true)
                                    Text("Repeat on", style = MaterialTheme.typography.labelLarge)
                                    val weekdayLabels = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
                                    val selectedDays = repeatDays.split(",").mapNotNull { it.toIntOrNull() }.toSet()
                                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        weekdayLabels.forEachIndexed { index, label ->
                                            val day = (index + 1) % 7
                                            FilterChip(selected = day in selectedDays, onClick = {
                                                val next = if (day in selectedDays) selectedDays - day else selectedDays + day
                                                repeatDays = next.sorted().joinToString(",")
                                            }, label = { Text(label, style = MaterialTheme.typography.labelSmall) })
                                        }
                                    }
                                    Text(if (selectedDays.isEmpty()) "Does not repeat" else "Repeats weekly", style = MaterialTheme.typography.bodySmall)
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        TextButton(onClick = { repeatDays = "1,2,3,4,5" }) { Text("Weekdays") }
                                        TextButton(onClick = { repeatDays = "0,1,2,3,4,5,6" }) { Text("Every day") }
                                        TextButton(onClick = { repeatDays = "" }) { Text("Clear") }
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(occursOnHoliday, { occursOnHoliday = it }); Text("Occurs on holidays") }
                                    OutlinedTextField(notes, { notes = it }, label = { Text("Notes") })
                                }
                                NativeDestination.DOWNTIME -> {
                                    ThemedDateField(date, { date = it }, "Date")
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { ThemedTimeField(start, { start = it }, "Start", Modifier.weight(1f)); ThemedTimeField(end, { end = it }, "End", Modifier.weight(1f)) }
                                    OutlinedTextField(notes, { notes = it }, label = { Text("Notes") })
                                    OutlinedButton(onClick = { showLibraryPicker = true }, modifier = Modifier.fillMaxWidth()) { Text("Choose a book or movie from library") }
                                }
                                else -> Unit
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        if (destination in listOf(NativeDestination.HOME, NativeDestination.DOWNTIME) && editorStep == 0) { editorStep = 1; return@TextButton }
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
                                    val existing = downtime.firstOrNull { it.id == downtimeEditId }
                                    if (existing == null) dao.insertDowntime(DowntimeRecord(title = clean, kind = kind, date = date, startTime = start, endTime = end, notes = notes))
                                    else dao.updateDowntime(existing.copy(title = clean, kind = kind, date = date, startTime = start, endTime = end, notes = notes))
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
                            editorStep = 0
                        }
                    }) { Text(if (destination in listOf(NativeDestination.HOME, NativeDestination.DOWNTIME) && editorStep == 0) "Next" else "Save") }
                },
                dismissButton = { TextButton(onClick = { if (editorStep == 1 && destination in listOf(NativeDestination.HOME, NativeDestination.DOWNTIME)) editorStep = 0 else showEditor = false }) { Text(if (editorStep == 1) "Back" else "Cancel") } }
            )
        }

        if (showLibraryPicker) {
            AlertDialog(onDismissRequest = { showLibraryPicker = false }, title = { Text("Choose from your library") },
                text = { Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    val choices = library.filter { it.itemType.contains("book", true) || it.itemType.contains("movie", true) || it.itemType.contains("film", true) || it.itemType.contains("series", true) || it.itemType.contains("show", true) }
                    if (choices.isEmpty()) Text("No books or movies in your library yet.")
                    choices.forEach { item -> TextButton(onClick = { title = item.title; kind = if (item.itemType.contains("book", true)) "reading" else "entertainment"; notes = listOf(item.genre, item.notes).filter { it.isNotBlank() }.joinToString(" · "); showLibraryPicker = false }) { Text("${item.title} · ${item.itemType}") } }
                } }, confirmButton = { TextButton(onClick = { showLibraryPicker = false }) { Text("Close") } })
        }
        if (deleteRequest != null) {
            val request = deleteRequest!!
            AlertDialog(onDismissRequest = { deleteRequest = null }, title = { Text(request.title) }, text = { Text(request.message) },
                confirmButton = { TextButton(onClick = { request.confirm(); deleteRequest = null }, colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)) { Text("Delete") } },
                dismissButton = { TextButton(onClick = { deleteRequest = null }) { Text("Cancel") } })
        }
        if (showEventEditor) {
            AlertDialog(
                onDismissRequest = { showEventEditor = false },
                title = { Text("Add important date") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(eventTitle, { eventTitle = it }, label = { Text("Name") }, singleLine = true)
                        ThemedDateField(eventDate, { eventDate = it }, "Date")
                        WorkspaceTabs(listOf("Birthday", "Anniversary", "Other"), listOf("Birthday", "Anniversary", "Other").indexOf(eventType).coerceAtLeast(0)) { eventType = listOf("Birthday", "Anniversary", "Other")[it] }
                        Text("Add a date to keep it visible in your events list and calendar.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        val validDate = runCatching { LocalDate.parse(eventDate) }.getOrNull()
                        if (eventTitle.isNotBlank() && validDate != null) scope.launch {
                            dao.insertEvent(EventRecord(title = eventTitle.trim(), eventType = eventType, date = eventDate, notificationEnabled = true))
                            showEventEditor = false
                            destination = NativeDestination.EVENTS
                        }
                    }) { Text("Save") }
                },
                dismissButton = { TextButton(onClick = { showEventEditor = false }) { Text("Cancel") } }
            )
        }
        if (showHolidayEditor) {
            AlertDialog(
                onDismissRequest = { showHolidayEditor = false },
                title = { Text("Mark holidays / days off") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        ThemedDateField(fromDate, { fromDate = it }, "From")
                        ThemedDateField(toDate, { toDate = it }, "To")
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

private fun eventOccursOnDate(event: EventRecord, dateText: String): Boolean {
    val target = runCatching { LocalDate.parse(dateText) }.getOrNull() ?: return false
    val eventDate = runCatching { LocalDate.parse(event.date) }.getOrNull() ?: return false
    return eventDate == target || (event.eventType.equals("Birthday", true) || event.eventType.equals("Anniversary", true)) &&
        eventDate.monthValue == target.monthValue && eventDate.dayOfMonth == target.dayOfMonth
}

private fun nextEventDate(event: EventRecord, from: LocalDate = LocalDate.now()): LocalDate? {
    val eventDate = runCatching { LocalDate.parse(event.date) }.getOrNull() ?: return null
    if (!event.eventType.equals("Birthday", true) && !event.eventType.equals("Anniversary", true)) return eventDate
    val thisYear = runCatching { LocalDate.of(from.year, eventDate.monthValue, eventDate.dayOfMonth) }.getOrNull() ?: return null
    return if (thisYear.isBefore(from)) runCatching { thisYear.plusYears(1) }.getOrNull() else thisYear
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
    tasks: List<TaskRecord>, selectedDate: String, holiday: HolidayRecord?,
    downtime: List<DowntimeRecord>, holidays: List<HolidayRecord>, palette: AppPalette, darkMode: Boolean,
    onDateChange: (String) -> Unit, onNavigate: (NativeDestination) -> Unit,
    onOpenNotifications: () -> Unit, onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier, onToggle: (TaskRecord) -> Unit, onDelete: (TaskRecord) -> Unit, onEdit: (TaskRecord) -> Unit, onMove: (TaskRecord, TaskRecord) -> Unit, onOpenDatePicker: () -> Unit
) {
    val selected = runCatching { LocalDate.parse(selectedDate) }.getOrDefault(LocalDate.now())
    val today = LocalDate.now()
    val stripAnchor = remember { LocalDate.now() }
    val dateStripScroll = rememberScrollState()
    val dateScope = rememberCoroutineScope()
    val stripDensity = androidx.compose.ui.platform.LocalDensity.current
    val screenWidthPx = with(stripDensity) { androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp.dp.roundToPx() }
    val stripStepPx = with(stripDensity) { 58.dp.roundToPx() + 5.dp.roundToPx() }
    val stripStartPx = with(stripDensity) { 12.dp.roundToPx() }
    val halfItemPx = with(stripDensity) { 58.dp.roundToPx() / 2 }
    val todayCenterPx = (stripStartPx + 14 * stripStepPx + halfItemPx - screenWidthPx / 2).coerceAtLeast(0)
    LaunchedEffect(stripAnchor) { dateStripScroll.scrollTo(todayCenterPx) }
    val weekStart = selected.minusDays(selected.dayOfWeek.value % 7L)
    val dayTasks = remember(tasks, selectedDate, holiday) { tasks.filter { taskOccursOn(it, selectedDate) && (holiday == null || it.occursOnHoliday) }.sortedBy { it.startTime } }
    val doneTasks = remember(dayTasks, selectedDate) { dayTasks.filter { taskDoneOn(it, selectedDate) } }
    val pending = remember(dayTasks, selectedDate) { dayTasks.filterNot { taskDoneOn(it, selectedDate) } }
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
    var focusExpanded by remember { mutableStateOf(true) }
    var holidayExpanded by remember { mutableStateOf(true) }
    var downtimeExpanded by remember { mutableStateOf(true) }
    // Avoid continuous recomposition of the large home screen while scrolling.
    val artScale = 1f
    val nextHoliday = remember(holidays, selected) { holidays.filter {
        runCatching { LocalDate.parse(it.date).isAfter(selected.minusDays(1)) }.getOrDefault(false)
    }.minByOrNull { it.date } }
    val upcomingDowntime = remember(downtime, selected) { downtime.filter {
        runCatching { LocalDate.parse(it.date).isAfter(selected.minusDays(1)) }.getOrDefault(false)
    }.sortedWith(compareBy<DowntimeRecord> { it.date }.thenBy { it.startTime }).take(3) }
    val greeting = when (java.time.LocalTime.now().hour) {
        in 5..11 -> "Good Morning!"
        in 12..16 -> "Good Afternoon!"
        in 17..21 -> "Good Evening!"
        else -> "Welcome back!"
    }
    val homeScroll = rememberScrollState()
    val collapseRangePx = with(androidx.compose.ui.platform.LocalDensity.current) { 188.dp.toPx() }
    var headerCollapsePx by remember { mutableFloatStateOf(0f) }
    val collapseProgress by remember { derivedStateOf { (((headerCollapsePx / collapseRangePx).coerceIn(0f, 1f) * 24f + .5f).toInt() / 24f) } }
    val collapseConnection = remember(collapseRangePx) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (available.y >= 0f) return Offset.Zero
                val previous = headerCollapsePx
                headerCollapsePx = (headerCollapsePx - available.y).coerceIn(0f, collapseRangePx)
                return Offset(0f, -(headerCollapsePx - previous))
            }
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (available.y <= 0f) return Offset.Zero
                val previous = headerCollapsePx
                headerCollapsePx = (headerCollapsePx - available.y).coerceIn(0f, collapseRangePx)
                return Offset(0f, previous - headerCollapsePx)
            }
        }
    }
    // Track the drag directly; a second animation made the header lag behind the finger.
    val compactHeader = 214.dp - 104.dp * collapseProgress
    val hour = java.time.LocalTime.now().hour
    val bannerTop = when (hour) {
        in 5..10 -> androidx.compose.ui.graphics.Color(0xFFFFD6A5)
        in 11..16 -> androidx.compose.ui.graphics.Color(0xFFB9D9E8)
        in 17..20 -> androidx.compose.ui.graphics.Color(0xFFFFB58A)
        else -> androidx.compose.ui.graphics.Color(0xFF17283F)
    }
    val bannerBottom = when (palette) {
        AppPalette.FOREST -> if (darkMode) androidx.compose.ui.graphics.Color(0xFF18372D) else androidx.compose.ui.graphics.Color(0xFFB8D4C2)
        AppPalette.OCEAN -> if (darkMode) androidx.compose.ui.graphics.Color(0xFF153C4C) else androidx.compose.ui.graphics.Color(0xFF9CCDDC)
        AppPalette.LAVENDER -> if (darkMode) androidx.compose.ui.graphics.Color(0xFF382C54) else androidx.compose.ui.graphics.Color(0xFFD4C5EF)
        AppPalette.SUNSET -> if (darkMode) androidx.compose.ui.graphics.Color(0xFF55301F) else androidx.compose.ui.graphics.Color(0xFFFFC58F)
        AppPalette.ROSE -> if (darkMode) androidx.compose.ui.graphics.Color(0xFF4C2637) else androidx.compose.ui.graphics.Color(0xFFF2B8C8)
        AppPalette.MIDNIGHT -> if (darkMode) androidx.compose.ui.graphics.Color(0xFF1B2850) else androidx.compose.ui.graphics.Color(0xFFB8C8F4)
        AppPalette.MONOCHROME -> if (darkMode) androidx.compose.ui.graphics.Color(0xFF343434) else androidx.compose.ui.graphics.Color(0xFFDADADA)
        AppPalette.MINT -> if (darkMode) androidx.compose.ui.graphics.Color(0xFF16443D) else androidx.compose.ui.graphics.Color(0xFFA8E4D0)
        AppPalette.CLAY -> if (darkMode) androidx.compose.ui.graphics.Color(0xFF50372D) else androidx.compose.ui.graphics.Color(0xFFE6B9A1)
        AppPalette.DUSK -> if (darkMode) androidx.compose.ui.graphics.Color(0xFF332D53) else androidx.compose.ui.graphics.Color(0xFFC5B8E8)
        AppPalette.CITRUS -> if (darkMode) androidx.compose.ui.graphics.Color(0xFF45421C) else androidx.compose.ui.graphics.Color(0xFFE9E69A)
    }
    val taskCountsByDate = remember(tasks, stripAnchor) {
        (-14..14).associate { offset ->
            val key = stripAnchor.plusDays(offset.toLong()).toString()
            key to tasks.count { taskOccursOn(it, key) }
        }
    }
    val bannerPrimary = MaterialTheme.colorScheme.primary
    val bannerText = if (darkMode || hour >= 21 || hour < 5) androidx.compose.ui.graphics.Color(0xFFF4F4F0) else MaterialTheme.colorScheme.onPrimaryContainer
    Column(modifier.fillMaxSize().nestedScroll(collapseConnection).verticalScroll(homeScroll)) {
        Box(
            Modifier.fillMaxWidth().height(compactHeader)
                .clip(RoundedCornerShape(bottomStart = 44.dp, bottomEnd = 44.dp))
                .background(androidx.compose.ui.graphics.Brush.verticalGradient(
                    listOf(bannerTop, bannerTop.copy(alpha = .72f), bannerBottom)
                ))
        ) {
            androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val sun = if (hour in 17..20) androidx.compose.ui.graphics.Color(0xFFFFB35C) else if (hour >= 21 || hour < 5) androidx.compose.ui.graphics.Color(0xFFE7ECF4) else androidx.compose.ui.graphics.Color(0xFFFFF1C9)
                drawCircle(sun.copy(alpha = if (darkMode) .72f else 1f), radius = 28.dp.toPx() * artScale, center = androidx.compose.ui.geometry.Offset(w * .78f, h * .42f + (artScale - 1f) * 35.dp.toPx()))
                val back = androidx.compose.ui.graphics.Path().apply {
                    moveTo(0f, h * .72f); quadraticTo(w * .22f, h * .42f, w * .43f, h * .68f)
                    quadraticTo(w * .68f, h * .35f, w, h * .66f); lineTo(w, h); lineTo(0f, h); close()
                }
                drawPath(back, bannerPrimary.copy(alpha = .38f))
                val front = androidx.compose.ui.graphics.Path().apply {
                    moveTo(0f, h * .80f); quadraticTo(w * .28f, h * .56f, w * .52f, h * .82f)
                    quadraticTo(w * .76f, h * .52f, w, h * .77f); lineTo(w, h); lineTo(0f, h); close()
                }
                drawPath(front, bannerPrimary.copy(alpha = .82f))
                val trees = listOf(.03f,.09f,.16f,.23f,.82f,.89f,.96f)
                trees.forEachIndexed { index, x ->
                    val baseY = h * (if (index % 2 == 0) .84f else .79f)
                    val tree = androidx.compose.ui.graphics.Path().apply {
                        moveTo(w*x, baseY); lineTo(w*x + 12.dp.toPx(), baseY - 36.dp.toPx())
                        lineTo(w*x + 24.dp.toPx(), baseY); close()
                    }
                    drawPath(tree, bannerPrimary)
                }
            }
            Row(
                Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 20.dp, vertical = if (compactHeader < 120.dp) 5.dp else 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top
            ) {
                Surface(onClick = onOpenNotifications, shape = RoundedCornerShape(50), color = androidx.compose.ui.graphics.Color.White.copy(alpha = .72f), shadowElevation = 2.dp) {
                    Box(Modifier.size(if (compactHeader < 120.dp) 38.dp else 48.dp), contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.NotificationsNone, "Notifications", tint = bannerText)
                        Box(Modifier.align(Alignment.TopEnd).padding(7.dp).size(8.dp).background(androidx.compose.ui.graphics.Color(0xFFE85B55), RoundedCornerShape(50)))
                    }
                }
                Column(Modifier.weight(1f).padding(top = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    androidx.compose.animation.AnimatedVisibility(visible = compactHeader > 120.dp, enter = androidx.compose.animation.fadeIn(tween(180)), exit = androidx.compose.animation.fadeOut(tween(120))) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(greeting, style = MaterialTheme.typography.headlineSmall.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.ExtraBold), color = bannerText)
                            Text(
                                "${selected.format(java.time.format.DateTimeFormatter.ofPattern("EEE, dd MMM", java.util.Locale.getDefault()))}  •  Keep going!",
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Medium), color = bannerText.copy(alpha = .82f)
                            )
                            Surface(onClick = onOpenDatePicker, shape = RoundedCornerShape(50), color = bannerText.copy(alpha = .12f)) {
                                Row(Modifier.padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                    Icon(Icons.Default.CalendarMonth, null, modifier = Modifier.size(14.dp), tint = bannerText)
                                    Text(selected.format(java.time.format.DateTimeFormatter.ofPattern("d MMMM yyyy", java.util.Locale.getDefault())), style = MaterialTheme.typography.labelMedium, color = bannerText)
                                }
                            }
                        }
                    }
                    androidx.compose.animation.AnimatedVisibility(visible = compactHeader <= 120.dp, enter = androidx.compose.animation.fadeIn(tween(180))) {
                        Text(selected.format(java.time.format.DateTimeFormatter.ofPattern("EEE, d MMM", java.util.Locale.getDefault())), style = MaterialTheme.typography.titleSmall.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Bold), color = bannerText)
                    }
                }
                Surface(onClick = onOpenSettings, shape = RoundedCornerShape(50), color = androidx.compose.ui.graphics.Color.White.copy(alpha = .72f), shadowElevation = 2.dp) {
                    Box(Modifier.size(if (compactHeader < 120.dp) 38.dp else 48.dp), contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.Settings, "Settings", tint = bannerText)
                    }
                }
            }
        }
        Box(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().horizontalScroll(dateStripScroll).padding(horizontal = 12.dp, vertical = 7.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            (-14..14).forEach { offset ->
                val date = stripAnchor.plusDays(offset.toLong())
                val key = date.toString()
                val selectedDay = key == selectedDate
                val isToday = date == today
                val count = taskCountsByDate[key] ?: 0
                Column(Modifier.width(58.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Surface(onClick = { if (selectedDay) onOpenDatePicker() else onDateChange(key) }, shape = RoundedCornerShape(13.dp),
                        color = if (selectedDay) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface, shadowElevation = if (selectedDay) 3.dp else 0.dp) {
                        Column(Modifier.fillMaxWidth().padding(vertical = 7.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(date.dayOfWeek.name.take(3), style = MaterialTheme.typography.labelSmall,
                                color = if (selectedDay) MaterialTheme.colorScheme.onPrimary.copy(alpha = .75f) else MaterialTheme.colorScheme.onSurfaceVariant)
                            Box(
                                Modifier.size(36.dp).clip(androidx.compose.foundation.shape.CircleShape)
                                    .background(if (selectedDay) MaterialTheme.colorScheme.onPrimary.copy(alpha = .18f) else androidx.compose.ui.graphics.Color.Transparent),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(date.dayOfMonth.toString(),
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.ExtraBold),
                                    color = if (selectedDay) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface)
                            }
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
        if (kotlin.math.abs(dateStripScroll.value - todayCenterPx) > with(stripDensity) { 72.dp.roundToPx() }) {
            Surface(Modifier.align(if (dateStripScroll.value > todayCenterPx) Alignment.CenterStart else Alignment.CenterEnd).padding(horizontal = 6.dp), shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.primary, shadowElevation = 5.dp) {
                IconButton(onClick = { onDateChange(today.toString()); dateScope.launch { dateStripScroll.animateScrollTo(todayCenterPx) } }) {
                    Icon(if (dateStripScroll.value > todayCenterPx) Icons.Default.ArrowBack else Icons.Default.ArrowForward, "Jump to today", tint = MaterialTheme.colorScheme.onPrimary)
                }
            }
        }
        }
        androidx.compose.animation.AnimatedVisibility(
            visible = collapseProgress < .76f,
            enter = androidx.compose.animation.fadeIn(tween(180)),
            exit = androidx.compose.animation.fadeOut(tween(120))
        ) {
        Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
        Surface(
            Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 5.dp),
            shape = RoundedCornerShape(26.dp), color = MaterialTheme.colorScheme.primaryContainer, shadowElevation = 5.dp
        ) {
            Column(Modifier.background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(
                MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.primaryContainer.copy(alpha = .78f)
            ))).padding(17.dp)) {
                Row(Modifier.fillMaxWidth().clickable { focusExpanded = !focusExpanded }, verticalAlignment = Alignment.CenterVertically) {
                    Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.TrackChanges, null, tint = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.size(23.dp))
                        Text(focusLabel, style = MaterialTheme.typography.titleMedium.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.ExtraBold), color = MaterialTheme.colorScheme.onPrimaryContainer)
                    }
                    Surface(shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.primary.copy(alpha = .16f)) {
                        Row(Modifier.padding(horizontal = 11.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Surface(Modifier.size(7.dp), shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.primary) {}
                            Text(if (focus == null) "Complete" else "Active", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
                        }
                    }
                }
                androidx.compose.animation.AnimatedVisibility(visible = focusExpanded) {
                Column {
                if (focus != null) {
                    Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surface.copy(alpha = .65f)) {
                            Icon(featuredIcon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(13.dp).size(42.dp).scale(artScale))
                        }
                        Spacer(Modifier.width(13.dp))
                        Column(Modifier.weight(1f)) {
                            Text(focus.title, style = MaterialTheme.typography.titleLarge.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.ExtraBold), color = MaterialTheme.colorScheme.onPrimaryContainer, maxLines = 2)
                            Text("${focus.startTime} – ${focus.endTime}  ·  ${focus.category}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = .78f))
                            Spacer(Modifier.height(9.dp))
                            val progressValue = if (dayTasks.isEmpty()) 0f else doneTasks.size.toFloat() / dayTasks.size
                            val animatedFocusProgress by androidx.compose.animation.core.animateFloatAsState(
                                targetValue = progressValue, animationSpec = tween(650), label = "focus-card-progress"
                            )
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                                LinearProgressIndicator(progress = { animatedFocusProgress }, modifier = Modifier.weight(1f).height(7.dp).clip(RoundedCornerShape(50)), color = MaterialTheme.colorScheme.primary, trackColor = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = .18f))
                                Text("${(progressValue * 100).toInt()}%", style = MaterialTheme.typography.labelLarge.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Bold), color = MaterialTheme.colorScheme.onPrimaryContainer)
                            }
                        }
                        IconButton(onClick = { onEdit(focus) }) { Icon(Icons.Default.ChevronRight, "Edit focus task", tint = MaterialTheme.colorScheme.onPrimaryContainer) }
                    }
                } else {
                    Text("Your planned tasks are complete.", Modifier.padding(top = 8.dp), color = MaterialTheme.colorScheme.onPrimaryContainer)
                }
                }
                }
            }
        }
        nextHoliday?.let { upcomingHoliday ->
            Surface(
                Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 5.dp).clickable { holidayExpanded = !holidayExpanded },
                shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.secondaryContainer, shadowElevation = 3.dp
            ) {
                Row(Modifier.background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(
                    MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.secondaryContainer.copy(alpha = .82f)
                ))).padding(horizontal = 16.dp, vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) {
                    androidx.compose.foundation.Canvas(Modifier.size(width = 78.dp, height = 58.dp).scale(if (holidayExpanded) artScale else .7f)) {
                        val w = size.width
                        val h = size.height
                        val sand = androidx.compose.ui.graphics.Path().apply {
                            moveTo(0f, h * .72f); quadraticTo(w * .48f, h * .50f, w, h * .72f)
                            quadraticTo(w * .55f, h * .98f, 0f, h * .72f); close()
                        }
                        drawPath(sand, androidx.compose.ui.graphics.Color(0xFFE9C98B))
                        drawOval(androidx.compose.ui.graphics.Color(0xFF78C9D2), topLeft = androidx.compose.ui.geometry.Offset(0f, h * .72f), size = androidx.compose.ui.geometry.Size(w, h * .25f))
                        drawLine(androidx.compose.ui.graphics.Color(0xFF94623C), androidx.compose.ui.geometry.Offset(w * .48f, h * .70f), androidx.compose.ui.geometry.Offset(w * .55f, h * .20f), strokeWidth = 5.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round)
                        val leafColor = androidx.compose.ui.graphics.Color(0xFF3B9562)
                        val crown = androidx.compose.ui.geometry.Offset(w * .55f, h * .22f)
                        listOf(-150f, -110f, -65f, -20f, 25f).forEach { angle ->
                            val radians = Math.toRadians(angle.toDouble())
                            val end = androidx.compose.ui.geometry.Offset(
                                crown.x + kotlin.math.cos(radians).toFloat() * 25.dp.toPx(),
                                crown.y + kotlin.math.sin(radians).toFloat() * 20.dp.toPx()
                            )
                            drawLine(leafColor, crown, end, strokeWidth = 4.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round)
                        }
                        drawCircle(androidx.compose.ui.graphics.Color(0xFF6AAB70), radius = 3.dp.toPx(), center = crown)
                    }
                    Spacer(Modifier.width(13.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Next Holiday", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSecondaryContainer)
                        androidx.compose.animation.AnimatedVisibility(visible = holidayExpanded) { Text(upcomingHoliday.title, style = MaterialTheme.typography.titleLarge.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Bold), color = MaterialTheme.colorScheme.onSecondaryContainer, maxLines = 1) }
                        val holidayDate = runCatching { LocalDate.parse(upcomingHoliday.date) }.getOrDefault(selected)
                        val daysLeft = ChronoUnit.DAYS.between(selected, holidayDate).coerceAtLeast(0)
                        androidx.compose.animation.AnimatedVisibility(visible = holidayExpanded) { Text("${holidayDate.format(java.time.format.DateTimeFormatter.ofPattern("d MMM yyyy"))}  ·  ${daysLeft} days left", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSecondaryContainer) }
                    }
                    Icon(if (holidayExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore, "Expand or collapse holiday", tint = MaterialTheme.colorScheme.onSecondaryContainer)
                }
            }
        }
        Surface(
            Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 5.dp),
            shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surfaceVariant
        ) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(Modifier.fillMaxWidth().clickable { downtimeExpanded = !downtimeExpanded }, verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Schedule, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.width(8.dp))
                    Text("Upcoming Downtime", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Bold), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    TextButton(onClick = { onNavigate(NativeDestination.DOWNTIME) }) { Text("View all  ›", color = MaterialTheme.colorScheme.primary) }
                }
                androidx.compose.animation.AnimatedVisibility(visible = downtimeExpanded) {
                Column {
                if (upcomingDowntime.isEmpty()) {
                    Text("No downtime planned yet", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        upcomingDowntime.forEach { item ->
                            val kind = item.kind.lowercase()
                            val chipColor = MaterialTheme.colorScheme.tertiaryContainer
                            val chipIcon = when {
                                "break" in kind -> Icons.Default.Coffee
                                "free" in kind -> Icons.Default.Spa
                                "rest" in kind || "sleep" in kind -> Icons.Default.Bed
                                else -> Icons.Default.Schedule
                            }
                            val duration = (toMinutes(item.endTime) - toMinutes(item.startTime)).coerceAtLeast(0)
                            Surface(shape = RoundedCornerShape(50), color = chipColor) {
                                Row(Modifier.padding(horizontal = 12.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Icon(chipIcon, null, modifier = Modifier.size(17.dp), tint = MaterialTheme.colorScheme.onTertiaryContainer)
                                    Text("${item.title} · ${if (duration >= 60) "${duration / 60}h" else "${duration.coerceAtLeast(15)} min"}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onTertiaryContainer, maxLines = 1)
                                }
                            }
                        }
                    }
                }
                }
                }
            }
        }
        }
        }
        androidx.compose.animation.AnimatedVisibility(
            visible = collapseProgress >= .76f,
            enter = androidx.compose.animation.fadeIn(tween(220)),
            exit = androidx.compose.animation.fadeOut(tween(100))
        ) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val completedRatio = if (dayTasks.isEmpty()) 0 else (doneTasks.size * 100 / dayTasks.size)
                listOf(
                    Triple(Icons.Default.TrackChanges, "$completedRatio% done", MaterialTheme.colorScheme.primaryContainer),
                    Triple(Icons.Default.Event, nextHoliday?.title ?: "No holiday", MaterialTheme.colorScheme.secondaryContainer),
                    Triple(Icons.Default.Coffee, upcomingDowntime.firstOrNull()?.title ?: "Plan downtime", MaterialTheme.colorScheme.tertiaryContainer)
                ).forEachIndexed { index, item ->
                    Surface(
                        Modifier.weight(1f).height(48.dp).clickable {
                            when (index) {
                                0 -> focus?.let(onEdit)
                                1 -> onNavigate(NativeDestination.HOLIDAYS)
                                else -> onNavigate(NativeDestination.DOWNTIME)
                            }
                        },
                        shape = RoundedCornerShape(50), color = item.third
                    ) {
                        Row(Modifier.padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                            Icon(item.first, null, modifier = Modifier.size(17.dp), tint = MaterialTheme.colorScheme.onSurface)
                            Spacer(Modifier.width(5.dp))
                            Text(item.second, style = MaterialTheme.typography.labelSmall, maxLines = 1, color = MaterialTheme.colorScheme.onSurface)
                        }
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Task timeline", style = MaterialTheme.typography.titleLarge.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.ExtraBold), modifier = Modifier.weight(1f))
            Text("${dayTasks.size} planned", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (dayTasks.isEmpty()) EmptyState("Nothing planned. Tap + to add your first task.")
        else Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
            dayTasks.forEachIndexed { index, task ->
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
                val progressTarget = when {
                    complete -> 1f
                    isActive -> ((nowMinutes - startMinutes).toFloat() / duration).coerceIn(0f, 1f)
                    else -> 0f
                }
                // Derive progress directly rather than animating every timeline row.
                val progress = progressTarget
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
                val rowHeight = (88f + duration * .6f).coerceAtMost(150f)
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
                    Box(Modifier.width(48.dp).fillMaxHeight(), contentAlignment = Alignment.TopCenter) {
                        Box(Modifier.padding(top = 3.dp).width(3.dp).fillMaxHeight(.94f)
                            .clip(RoundedCornerShape(50)).background(taskColor.copy(alpha = .22f)))
                        Box(Modifier.padding(top = if (isActive) 0.dp else 3.dp)
                            .size(if (isActive) 22.dp else 16.dp)
                            .clip(androidx.compose.foundation.shape.CircleShape)
                            .background(if (complete) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface)
                            .padding(3.dp)
                            .clip(androidx.compose.foundation.shape.CircleShape)
                            .background(if (complete) MaterialTheme.colorScheme.onPrimary else taskColor))
                    }
                    Row(
                        Modifier.weight(1f).fillMaxHeight().padding(start = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(18.dp))
                                .background(categoryColor.copy(alpha = if (complete) .05f else .10f))
                                .clickable { onEdit(task) }
                                .padding(vertical = 6.dp, horizontal = 10.dp),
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
                            Surface(shape = RoundedCornerShape(50), color = categoryColor.copy(alpha = .13f)) {
                                Text(task.category, Modifier.padding(horizontal = 9.dp, vertical = 3.dp), style = MaterialTheme.typography.labelSmall.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold), color = categoryColor, maxLines = 1)
                            }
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
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text("INSIGHTS", style = MaterialTheme.typography.labelSmall.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, letterSpacing = 1.6.sp), color = MaterialTheme.colorScheme.primary)
            Text("Your productivity", style = MaterialTheme.typography.headlineMedium.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.ExtraBold))
            Text("A clearer picture of how your time adds up.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        WorkspaceTabs(tabs, selectedTab) { selectedTab = it }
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
                        val completionTarget = if (tasks.isEmpty()) 0f else completed.toFloat() / tasks.size
                        val completionProgress by androidx.compose.animation.core.animateFloatAsState(completionTarget, tween(700), label = "insights-completion")
                        LinearProgressIndicator(
                            progress = { completionProgress },
                            modifier = Modifier.fillMaxWidth().padding(top = 12.dp).height(9.dp).clip(RoundedCornerShape(50)),
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant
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
                        val categoryTarget = if (total == 0) 0f else count.toFloat() / total
                        val categoryProgress by androidx.compose.animation.core.animateFloatAsState(
                            categoryTarget, tween(550), label = "category-progress-$name"
                        )
                        LinearProgressIndicator(
                            progress = { categoryProgress },
                            modifier = Modifier.fillMaxWidth().padding(top = 5.dp).height(8.dp).clip(RoundedCornerShape(50)),
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant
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
        
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DowntimeScreen(items: List<DowntimeRecord>, modifier: Modifier, onDelete: (String) -> Unit, onEdit: (DowntimeRecord) -> Unit, onAdd: () -> Unit) {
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
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).swipeBetweenPages(selectedTab, tabs.size) { selectedTab = it }.padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text("REST & RESET", style = MaterialTheme.typography.labelSmall.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, letterSpacing = 1.6.sp), color = MaterialTheme.colorScheme.primary)
            Row(verticalAlignment = Alignment.CenterVertically) { Text("Downtime", Modifier.weight(1f), style = MaterialTheme.typography.headlineMedium.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.ExtraBold)); TextButton(onClick = onAdd) { Text("Add") } }
            Text("Make room for the pauses that keep you going.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        WorkspaceTabs(tabs, selectedTab) { selectedTab = it }
        if (filtered.isEmpty()) {
            EmptyState(if (items.isEmpty()) "No downtime recorded yet. Use + to add sleep, travel, breaks and more." else "No entries in this section.")
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(filtered, key = { it.id }) { item ->
                    androidx.compose.animation.AnimatedVisibility(
                        visible = true,
                        enter = androidx.compose.animation.fadeIn(tween(320)) + androidx.compose.animation.slideInVertically(tween(320)) { it / 8 }
                    ) {
                    Card(shape = RoundedCornerShape(22.dp), elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)) {
                        Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                when (item.kind.lowercase()) {
                                    "sleep", "nap" -> Icons.Default.Bedtime
                                    "travel", "commute", "trip" -> Icons.Default.Flight
                                    "relax", "rest", "meditation", "wellness" -> Icons.Default.SelfImprovement
                                    "break", "walk", "coffee" -> Icons.Default.Coffee
                                    "reading", "book" -> Icons.Default.MenuBook
                                    "entertainment", "movie", "film", "series" -> Icons.Default.Movie
                                    "gaming", "game" -> Icons.Default.SportsEsports
                                    "social", "friends" -> Icons.Default.Groups
                                    "outdoors", "nature" -> Icons.Default.Park
                                    "music" -> Icons.Default.MusicNote
                                    "hobby", "hobbies" -> Icons.Default.Brush
                                    "food", "cooking" -> Icons.Default.Restaurant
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
                            IconButton(onClick = { onEdit(item) }) { Icon(Icons.Default.Edit, "Edit downtime") }
                            IconButton(onClick = { onDelete(item.id) }) { Icon(Icons.Default.DeleteOutline, "Delete") }
                        }
                    }
                    }
                }
            }
        }
        
    }
}

@Composable
private fun MetricCard(label: String, value: String, modifier: Modifier = Modifier) {
    Card(modifier, shape = RoundedCornerShape(24.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)) { Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) { Text(value, style = MaterialTheme.typography.headlineLarge.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.ExtraBold), color = MaterialTheme.colorScheme.onSurface); Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant) } }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CalendarScreen(
    selectedDate: String,
    tasks: List<TaskRecord>,
    events: List<EventRecord>,
    holidays: List<HolidayRecord>,
    onDateChange: (String) -> Unit,
    onAddHoliday: () -> Unit,
    modifier: Modifier = Modifier
) {
    var mode by remember { mutableStateOf("Month") }
    val selected = runCatching { LocalDate.parse(selectedDate) }.getOrDefault(LocalDate.now())
    var month by remember(selected.year, selected.monthValue) { mutableStateOf(selected.withDayOfMonth(1)) }
    val start = if (mode == "Week") selected.minusDays((selected.dayOfWeek.value % 7).toLong())
        else month.minusDays((month.dayOfWeek.value % 7).toLong())
    val count = if (mode == "Week") 7 else 42
    val visibleDays = (0 until count).map { start.plusDays(it.toLong()) }
    val monthEvents = events.filter { it.date.startsWith(month.toString().take(7)) }
    val selectedEvents = events.filter { eventOccursOnDate(it, selectedDate) }
    val selectedHolidays = holidays.filter { it.date == selectedDate }
    val selectedTasks = tasks.filter { taskOccursOn(it, selectedDate) }
    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).pointerInput(mode, month, selectedDate) {
        var drag = 0f
        detectHorizontalDragGestures(onHorizontalDrag = { _, amount -> drag += amount }, onDragEnd = {
            if (kotlin.math.abs(drag) > 55f) {
                if (mode == "Month") month = if (drag < 0f) month.plusMonths(1) else month.minusMonths(1)
                else onDateChange(if (drag < 0f) selected.plusWeeks(1).toString() else selected.minusWeeks(1).toString())
            }
            drag = 0f
        })
    }.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("YOUR SCHEDULE", style = MaterialTheme.typography.labelSmall.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, letterSpacing = 1.5.sp), color = MaterialTheme.colorScheme.primary)
                Text("Calendar", style = MaterialTheme.typography.headlineMedium.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.ExtraBold))
            }
            IconButton(onClick = onAddHoliday) { Icon(Icons.Default.BeachAccess, "Add holiday") }
            IconButton(onClick = { onDateChange(LocalDate.now().toString()); month = LocalDate.now().withDayOfMonth(1) }) { Icon(Icons.Default.Today, "Today") }
        }
        WorkspaceTabs(listOf("Week", "Month"), if (mode == "Week") 0 else 1) { mode = if (it == 0) "Week" else "Month" }
        Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surface, shadowElevation = 1.dp) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { month = month.minusMonths(1); if (mode == "Week") onDateChange(selected.minusWeeks(1).toString()) }) { Icon(Icons.Default.ChevronLeft, "Previous") }
                    Text(if (mode == "Week") "Week of ${selected.format(java.time.format.DateTimeFormatter.ofPattern("d MMM"))}" else month.format(java.time.format.DateTimeFormatter.ofPattern("MMMM yyyy")), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Bold), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                    IconButton(onClick = { month = month.plusMonths(1); if (mode == "Week") onDateChange(selected.plusWeeks(1).toString()) }) { Icon(Icons.Default.ChevronRight, "Next") }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceAround) {
                    listOf("S","M","T","W","T","F","S").forEach { Text(it, Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                }
                visibleDays.chunked(7).forEach { week ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        week.forEach { day ->
                            val key = day.toString()
                            val chosen = key == selectedDate
                            val inMonth = day.month == month.month
                            val dayTasks = tasks.filter { taskOccursOn(it, key) }
                            val hasEvent = events.any { eventOccursOnDate(it, key) }
                            val hasHoliday = holidays.any { it.date == key }
                            Surface(
                                onClick = { onDateChange(key); if (mode == "Month" && !inMonth) month = day.withDayOfMonth(1) },
                                modifier = Modifier.weight(1f).height(64.dp),
                                shape = RoundedCornerShape(13.dp),
                                color = if (chosen) MaterialTheme.colorScheme.primary else if (day == LocalDate.now()) MaterialTheme.colorScheme.primaryContainer else androidx.compose.ui.graphics.Color.Transparent
                            ) {
                                Column(Modifier.fillMaxSize().padding(vertical = 7.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text(day.dayOfMonth.toString(), style = MaterialTheme.typography.bodyMedium.copy(fontWeight = if (chosen) androidx.compose.ui.text.font.FontWeight.ExtraBold else androidx.compose.ui.text.font.FontWeight.Medium), color = when { chosen -> MaterialTheme.colorScheme.onPrimary; !inMonth -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = .38f); else -> MaterialTheme.colorScheme.onSurface })
                                    Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                        dayTasks.take(3).forEach { task ->
                                            val done = taskDoneOn(task, key)
                                            Box(Modifier.size(5.dp).background(
                                                if (chosen) MaterialTheme.colorScheme.onPrimary.copy(alpha = if (done) 1f else .42f)
                                                else if (done) androidx.compose.ui.graphics.Color(0xFF35A56D) else MaterialTheme.colorScheme.primary,
                                                RoundedCornerShape(50)
                                            ))
                                        }
                                        if (hasEvent) Box(Modifier.size(5.dp).background(if (chosen) MaterialTheme.colorScheme.onPrimary else androidx.compose.ui.graphics.Color(0xFFE28B42), RoundedCornerShape(50)))
                                        if (hasHoliday) Box(Modifier.size(5.dp).background(if (chosen) MaterialTheme.colorScheme.onPrimary else androidx.compose.ui.graphics.Color(0xFF3B9B70), RoundedCornerShape(50)))
                                    }
                                }
                            }
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    CalendarLegendDot("Tasks", MaterialTheme.colorScheme.primary)
                    CalendarLegendDot("Events", androidx.compose.ui.graphics.Color(0xFFE28B42))
                    CalendarLegendDot("Holidays", androidx.compose.ui.graphics.Color(0xFF3B9B70))
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(selected.format(java.time.format.DateTimeFormatter.ofPattern("EEEE, d MMMM")), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Bold))
            Text("${selectedTasks.size} tasks", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        selectedHolidays.forEach { Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.tertiaryContainer) { Text("Holiday · ${it.title}", Modifier.fillMaxWidth().padding(13.dp), color = MaterialTheme.colorScheme.onTertiaryContainer) } }
        selectedEvents.forEach { Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.secondaryContainer) { Row(Modifier.fillMaxWidth().padding(13.dp), verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Default.Cake, null); Spacer(Modifier.width(9.dp)); Column { Text(it.title, style = MaterialTheme.typography.titleSmall); Text(it.eventType, style = MaterialTheme.typography.bodySmall) } } } }
        selectedTasks.forEach { task -> Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceVariant) { Row(Modifier.fillMaxWidth().padding(13.dp), verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Default.TaskAlt, null); Spacer(Modifier.width(10.dp)); Column(Modifier.weight(1f)) { Text(task.title, style = MaterialTheme.typography.titleSmall); Text("${task.startTime} – ${task.endTime} · ${task.category}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }; if (taskDoneOn(task, selectedDate)) Icon(Icons.Default.CheckCircle, null, tint = MaterialTheme.colorScheme.primary) } } }
        if (selectedTasks.isEmpty() && selectedEvents.isEmpty() && selectedHolidays.isEmpty()) EmptyState("Nothing scheduled for this date.")
    }
}

@Composable
private fun CalendarLegendDot(label: String, color: androidx.compose.ui.graphics.Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        Box(Modifier.size(7.dp).background(color, RoundedCornerShape(50)))
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun EventsScreen(events: List<EventRecord>, modifier: Modifier, onDelete: (String) -> Unit, onMarkHoliday: () -> Unit, onAddEvent: () -> Unit) {
    val tabs = listOf("Upcoming", "Past", "All")
    var selectedTab by remember { mutableIntStateOf(0) }
    val today = LocalDate.now()
    val filtered = events.filter { event ->
        val next = nextEventDate(event, today)
        val eventDate = runCatching { LocalDate.parse(event.date) }.getOrNull()
        when (selectedTab) {
            0 -> next == null || !next.isBefore(today)
            1 -> eventDate != null && eventDate.isBefore(today) && !event.eventType.equals("Birthday", true) && !event.eventType.equals("Anniversary", true)
            else -> true
        }
    }.sortedBy { nextEventDate(it, today) ?: LocalDate.MAX }
    Column(
        modifier.fillMaxSize().swipeBetweenPages(selectedTab, tabs.size) { selectedTab = it }.padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text("PLAN AHEAD", style = MaterialTheme.typography.labelSmall.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, letterSpacing = 1.6.sp), color = MaterialTheme.colorScheme.primary)
                Text("Events", style = MaterialTheme.typography.headlineMedium.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.ExtraBold))
            }
            TextButton(onClick = onMarkHoliday) { Text("Days off") }
            IconButton(onClick = onAddEvent) { Icon(Icons.Default.Add, "Add birthday or anniversary") }
        }
        WorkspaceTabs(tabs, selectedTab) { selectedTab = it }
        if (filtered.isEmpty()) EmptyState(if (events.isEmpty()) "No events added yet." else "No events in this section.")
        else LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(filtered, key = { it.id }) { event ->
                androidx.compose.animation.AnimatedVisibility(
                    visible = true,
                    enter = androidx.compose.animation.fadeIn(tween(320)) + androidx.compose.animation.slideInVertically(tween(320)) { it / 8 }
                ) {
                Card(shape = RoundedCornerShape(22.dp), elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)) {
                    Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(event.title, style = MaterialTheme.typography.titleMedium)
                            val nextDate = nextEventDate(event, today) ?: today
                            Text("${nextDate.format(java.time.format.DateTimeFormatter.ofPattern("d MMM yyyy"))} · ${event.eventType}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        IconButton(onClick = { onDelete(event.id) }) { Icon(Icons.Default.DeleteOutline, "Delete event") }
                    }
                }
                }
            }
        }
    }
}

@Composable
private fun RecordScreen(
    title: String, rows: List<Triple<String, String, String>>, onDelete: (String) -> Unit,
    modifier: Modifier = Modifier, headerAction: (@Composable () -> Unit)? = null,
    onAddToDowntime: ((String) -> Unit)? = null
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
                androidx.compose.animation.AnimatedVisibility(
                    visible = true,
                    enter = androidx.compose.animation.fadeIn(tween(300)) + androidx.compose.animation.slideInVertically(tween(300)) { it / 10 }
                ) {
                    Card(shape = RoundedCornerShape(22.dp), elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)) {
                        Row(Modifier.fillMaxWidth().padding(15.dp), verticalAlignment = Alignment.CenterVertically) {
                            Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.primaryContainer) {
                                Icon(Icons.Default.BookmarkBorder, null, Modifier.padding(11.dp).size(21.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer)
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(heading, style = MaterialTheme.typography.titleMedium.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Bold))
                                Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (onAddToDowntime != null) TextButton(onClick = { onAddToDowntime(id) }) { Text("Plan") }
                            IconButton(onClick = { onDelete(id) }) { Icon(Icons.Default.DeleteOutline, "Delete") }
                        }
                    }
                }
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
        Text("YOUR SPACE", style = MaterialTheme.typography.labelSmall.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, letterSpacing = 1.6.sp), color = MaterialTheme.colorScheme.primary)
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
        Text("SMALL STEPS, BIG MOMENTUM", style = MaterialTheme.typography.labelSmall.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, letterSpacing = 1.4.sp), color = MaterialTheme.colorScheme.primary)
        Text("Your habits", style = MaterialTheme.typography.headlineMedium.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.ExtraBold))
        Text("Check in as you complete each habit.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(12.dp))
        if (habits.isEmpty()) EmptyState("No habits yet. Use + to create a routine.")
        else LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(habits, key = { it.id }) { habit ->
                val history = remember(habit.historyJson) { runCatching { org.json.JSONObject(habit.historyJson) }.getOrElse { org.json.JSONObject() } }
                val checked = history.optBoolean(today, false)
                androidx.compose.animation.AnimatedVisibility(
                    visible = true,
                    enter = androidx.compose.animation.fadeIn(tween(320)) + androidx.compose.animation.slideInVertically(tween(320)) { it / 8 }
                ) {
                Card(shape = RoundedCornerShape(22.dp), elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)) { Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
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
        Text("MAKE SPACE TO FOCUS", style = MaterialTheme.typography.labelSmall.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, letterSpacing = 1.4.sp), color = MaterialTheme.colorScheme.primary)
        Text("Focus sessions", style = MaterialTheme.typography.headlineMedium.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.ExtraBold))
        Text("Choose a session length and start a focus block.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            listOf(15, 25, 45, 60).forEach { value ->
                FilterChip(selected = minutes == value, onClick = { running = false; onMinutes(value) }, label = { Text(value.toString() + " min") }, enabled = !running)
            }
        }
        val timerProgressTarget = if (minutes <= 0) 0f else remaining.toFloat() / (minutes * 60)
        val timerProgress by androidx.compose.animation.core.animateFloatAsState(timerProgressTarget, tween(450), label = "focus-timer-progress")
        Box(Modifier.fillMaxWidth().padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
            androidx.compose.material3.CircularProgressIndicator(
                progress = { timerProgress },
                modifier = Modifier.size(218.dp),
                strokeWidth = 9.dp,
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceVariant
            )
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text("FOCUS TIME", style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.5.sp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("%02d:%02d".format(remaining / 60, remaining % 60), style = MaterialTheme.typography.displayLarge.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.ExtraBold), color = MaterialTheme.colorScheme.primary)
                Text(if (running) "Stay in the flow" else "Ready when you are", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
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
    initialTab: Int,
    onPaletteExpanded: (Boolean) -> Unit, onAppearanceExpanded: (Boolean) -> Unit,
    onPalette: (AppPalette) -> Unit, onAppearance: (AppearanceMode) -> Unit,
    notificationCount: Int, notificationStatus: String, onScheduleReminders: () -> Unit,
    pinEnabled: Boolean, biometricEnabled: Boolean, biometricAvailable: Boolean, onBiometricChange: (Boolean) -> Unit,
    onConfigurePin: () -> Unit, onLockNow: () -> Unit, workbookStatus: String,
    onCreateWorkbook: () -> Unit, onConnectWorkbook: () -> Unit, onSyncWorkbook: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tabs = listOf("Appearance", "Security", "Notifications", "Data & sync")
    var selectedTab by remember(initialTab) { mutableIntStateOf(initialTab.coerceIn(0, tabs.lastIndex)) }
    Column(
        modifier.fillMaxSize().swipeBetweenPages(selectedTab, tabs.size) { selectedTab = it }.padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text("PREFERENCES", style = MaterialTheme.typography.labelSmall.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, letterSpacing = 1.6.sp), color = MaterialTheme.colorScheme.primary)
        Text("Settings", style = MaterialTheme.typography.headlineMedium.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.ExtraBold))
        WorkspaceTabs(tabs, selectedTab) { selectedTab = it }
        when (selectedTab) {
            0 -> {
                Text("Choose your app colors and appearance.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("Color palette", style = MaterialTheme.typography.titleSmall.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Bold))
                AppPalette.entries.chunked(2).forEach { pair ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                        pair.forEach { option ->
                            val tokens = NativePalettes.tokens(option, androidx.compose.foundation.isSystemInDarkTheme() && appearance != AppearanceMode.LIGHT || appearance == AppearanceMode.DARK)
                            Surface(
                                onClick = { onPalette(option) },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(18.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = androidx.compose.foundation.BorderStroke(
                                    if (palette == option) 2.dp else 1.dp,
                                    if (palette == option) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                                )
                            ) {
                                Column(Modifier.padding(11.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                        listOf(tokens.background, tokens.surface, tokens.primary, tokens.accent).forEach { colorValue ->
                                            Box(Modifier.weight(1f).height(25.dp).clip(RoundedCornerShape(7.dp)).background(androidx.compose.ui.graphics.Color(colorValue)))
                                        }
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(option.label, Modifier.weight(1f), style = MaterialTheme.typography.labelLarge.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Bold))
                                        if (palette == option) Icon(Icons.Default.CheckCircle, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(17.dp))
                                    }
                                }
                            }
                        }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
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
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Biometric unlock", style = MaterialTheme.typography.bodyMedium)
                        Text(if (biometricAvailable) "Unlock with fingerprint or supported biometrics." else "No supported biometric is enrolled on this device.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(checked = biometricEnabled, onCheckedChange = onBiometricChange, enabled = pinEnabled && biometricAvailable)
                }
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
    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = .72f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(Modifier.fillMaxWidth().padding(22.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Default.AutoAwesome, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(30.dp))
            Text(message, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun WorkspaceTabs(tabs: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .horizontalScroll(androidx.compose.foundation.rememberScrollState())
            .padding(5.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        tabs.forEachIndexed { index, label ->
            val selectedColor by androidx.compose.animation.animateColorAsState(
                targetValue = if (index == selected) MaterialTheme.colorScheme.primary else androidx.compose.ui.graphics.Color.Transparent,
                animationSpec = tween(220), label = "workspace-tab-color"
            )
            Surface(
                onClick = { onSelect(index) },
                shape = RoundedCornerShape(16.dp),
                color = selectedColor
            ) {
                Text(label, Modifier.padding(horizontal = 15.dp, vertical = 10.dp),
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Bold),
                    color = if (index == selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun NotificationInbox(tasks: List<TaskRecord>, events: List<EventRecord>, rules: List<NotificationRuleRecord>, status: String, modifier: Modifier, onSchedule: () -> Unit) {
    val reminders = tasks.filter { it.reminderJson.isNotBlank() && it.reminderJson != "[]" }
    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Notifications", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onSurface)
        Text("Task reminders and important dates", color = MaterialTheme.colorScheme.onSurfaceVariant)
        Button(onClick = onSchedule) { Text("Enable / refresh reminders") }
        Text(status, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text("Task reminders", style = MaterialTheme.typography.titleMedium)
        if (reminders.isEmpty()) Text("No task reminders configured.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        reminders.forEach { task -> Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = RoundedCornerShape(16.dp)) { Column(Modifier.fillMaxWidth().padding(14.dp)) { Text(task.title, color = MaterialTheme.colorScheme.onPrimaryContainer); Text("${task.date} · ${task.startTime}", color = MaterialTheme.colorScheme.onPrimaryContainer) } } }
        Text("Important dates", style = MaterialTheme.typography.titleMedium)
        val enabled = events.filter { it.notificationEnabled }
        if (enabled.isEmpty()) Text("No event reminders configured.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        enabled.forEach { event -> Text("${event.title} · ${event.date}", color = MaterialTheme.colorScheme.onSurface) }
        Text("${rules.size} notification rules", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}


@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ThemedDateField(value: String, onChange: (String) -> Unit, label: String) {
    var open by remember { mutableStateOf(false) }
    OutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) {
        Icon(Icons.Default.DateRange, null)
        Spacer(Modifier.width(8.dp))
        Text("$label · $value")
    }
    if (open) {
        val initial = remember(value) { runCatching { LocalDate.parse(value).toEpochDay() * 86400000L }.getOrNull() }
        val state = rememberDatePickerState(initialSelectedDateMillis = initial)
        DatePickerDialog(onDismissRequest = { open = false }, confirmButton = {
            TextButton(onClick = {
                state.selectedDateMillis?.let { onChange(LocalDate.ofEpochDay(Math.floorDiv(it, 86400000L)).toString()) }
                open = false
            }, enabled = state.selectedDateMillis != null) { Text("Apply") }
        }, dismissButton = { TextButton(onClick = { open = false }) { Text("Cancel") } }) {
            DatePicker(state = state)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ThemedTimeField(value: String, onChange: (String) -> Unit, label: String, modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    OutlinedButton(onClick = { open = true }, modifier = modifier, shape = RoundedCornerShape(16.dp)) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(label, style = MaterialTheme.typography.labelSmall)
            Text(value, style = MaterialTheme.typography.titleMedium)
        }
    }
    if (open) {
        val parts = value.split(":")
        val state = rememberTimePickerState(initialHour = parts.getOrNull(0)?.toIntOrNull()?.coerceIn(0, 23) ?: 9,
            initialMinute = parts.getOrNull(1)?.toIntOrNull()?.coerceIn(0, 59) ?: 0, is24Hour = true)
        AlertDialog(onDismissRequest = { open = false }, title = { Text("Select $label time") },
            text = { TimePicker(state = state) },
            confirmButton = { TextButton(onClick = {
                onChange("%02d:%02d".format(java.util.Locale.ROOT, state.hour, state.minute)); open = false
            }) { Text("Apply") } },
            dismissButton = { TextButton(onClick = { open = false }) { Text("Cancel") } })
    }
}
