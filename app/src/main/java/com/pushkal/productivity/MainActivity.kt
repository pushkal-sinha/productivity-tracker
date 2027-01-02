package com.pushkal.productivity

import android.graphics.Color as AndroidColor
import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.foundation.isSystemInDarkTheme
import com.pushkal.productivity.data.MyDayPersistence
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pushkal.productivity.data.BiometricAuthHelper
import com.pushkal.productivity.data.MyDayStoreEngine
import com.pushkal.productivity.data.RegionHolidays
import com.pushkal.productivity.data.WorkbookSyncManager
import com.pushkal.productivity.ui.components.AddMovieDialog
import com.pushkal.productivity.ui.components.DefaultTaskCategories
import com.pushkal.productivity.ui.components.FloatingAddPopover
import com.pushkal.productivity.ui.components.FloatingForestDock
import com.pushkal.productivity.ui.components.FloatingMorePopover
import com.pushkal.productivity.ui.components.MarkHolidaysDialog
import com.pushkal.productivity.ui.components.MyDayTopBar
import com.pushkal.productivity.ui.components.PlanDowntimeDialog
import com.pushkal.productivity.ui.components.TaskEditorDialog
import com.pushkal.productivity.ui.model.AppRoute
import com.pushkal.productivity.ui.model.BookItem
import com.pushkal.productivity.ui.model.DowntimeItem
import com.pushkal.productivity.ui.model.EditScope
import com.pushkal.productivity.ui.model.EventItem
import com.pushkal.productivity.ui.model.GoalItem
import com.pushkal.productivity.ui.model.HolidayItem
import com.pushkal.productivity.ui.model.MyDayStoreState
import com.pushkal.productivity.ui.model.OccurrenceOverride
import com.pushkal.productivity.ui.model.RecurrenceType
import com.pushkal.productivity.ui.model.StoreStatus
import com.pushkal.productivity.ui.model.TaskItem
import com.pushkal.productivity.ui.model.UiCategoryBar
import com.pushkal.productivity.ui.model.UiDayItem
import com.pushkal.productivity.ui.model.UiDeadlineRow
import com.pushkal.productivity.ui.model.UiDowntimePreview
import com.pushkal.productivity.ui.screens.AddBookDialog
import com.pushkal.productivity.ui.screens.CalendarScreen
import com.pushkal.productivity.ui.screens.DowntimeScreen
import com.pushkal.productivity.ui.screens.EditBookDialog
import com.pushkal.productivity.ui.screens.EditMovieDialog
import com.pushkal.productivity.ui.screens.EventsScreen
import com.pushkal.productivity.ui.screens.InsightsScreen
import com.pushkal.productivity.ui.screens.MyDayHomeScreen
import com.pushkal.productivity.ui.screens.NotificationsScreen
import com.pushkal.productivity.ui.screens.PlanScreen
import com.pushkal.productivity.ui.screens.PomodoroScreen
import com.pushkal.productivity.ui.screens.SettingsScreen
import com.pushkal.productivity.ui.theme.LocalMyDayColors
import com.pushkal.productivity.ui.theme.MyDayTheme
import com.pushkal.productivity.ui.theme.MyDayThemes
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale

class MainActivity : androidx.fragment.app.FragmentActivity() {
    /*
     * ActivityResultRegistry uses 32-bit request codes, while FragmentActivity's
     * startActivityForResult guard only accepts 16-bit codes. Keep the full code
     * for registry dispatch, but pass a 16-bit token through FragmentActivity.
     */
    private val registryRequestCodes = mutableMapOf<Int, Int>()

    override fun startActivityForResult(
        intent: android.content.Intent,
        requestCode: Int,
        options: Bundle?
    ) {
        if (requestCode == -1) {
            super.startActivityForResult(intent, requestCode, options)
            return
        }
        val platformCode = requestCode and 0xFFFF
        registryRequestCodes[platformCode] = requestCode
        super.startActivityForResult(intent, platformCode, options)
    }

    @Deprecated("Deprecated in Android")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: android.content.Intent?) {
        val registryCode = registryRequestCodes.remove(requestCode)
        if (registryCode != null && activityResultRegistry.dispatchResult(registryCode, resultCode, data)) {
            return
        }
        super.onActivityResult(requestCode, resultCode, data)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
        )
        setContent {
            val context = applicationContext
            val scope = rememberCoroutineScope()
            var storeState by remember {
                mutableStateOf(
                    MyDayStoreEngine.initialEmptyState().copy(status = StoreStatus.LOADING)
                )
            }
            LaunchedEffect(Unit) {
                val hasSavedData = MyDayPersistence.hasSavedData(context)
                MyDayPersistence.loadState(context).onSuccess { loaded ->
                    // An intentionally empty saved snapshot is still authoritative.
                    // Do not resurrect demo records after the user deletes everything.
                    val readyState = if (hasSavedData) loaded.copy(status = StoreStatus.READY)
                    else storeState.copy(status = StoreStatus.READY)
                    storeState = readyState
                    MyDayPersistence.syncReminders(context, readyState)
                    MyDayPersistence.scheduleWorkbookAutoSync(
                        context,
                        readyState.preferences.workbookAutoSyncEnabled,
                        readyState.preferences.workbookUri
                    )
                }.onFailure { err ->
                    storeState = storeState.copy(status = StoreStatus.ERROR, errorMessage = err.message)
                }
            }
            val prefs = storeState.preferences
            val systemDark = isSystemInDarkTheme()
            val useDarkTheme = when (prefs.colourMode) {
                "dark" -> true
                "light" -> false
                else -> systemDark
            }
            val activeThemeIndex = if (useDarkTheme) prefs.darkThemeIndex else prefs.lightThemeIndex
            MyDayTheme(preset = MyDayThemes.getOrElse(activeThemeIndex) { MyDayThemes[14] }, mode = prefs.colourMode) {
                MyDayAppRoot(
                    storeState = storeState,
                    onUpdateStore = { next ->
                        val tracked = MyDayStoreEngine.trackSyncChanges(storeState, next)
                        storeState = tracked
                        MyDayPersistence.syncReminders(context, tracked)
                        MyDayPersistence.scheduleWorkbookAutoSync(
                            context,
                            tracked.preferences.workbookAutoSyncEnabled,
                            tracked.preferences.workbookUri
                        )
                        scope.launch {
                            MyDayPersistence.saveState(context, tracked)
                            if (tracked.preferences.workbookAutoSyncEnabled && !tracked.preferences.workbookUri.isNullOrBlank()) {
                                MyDayPersistence.syncWorkbookNow(context, tracked.preferences.workbookUri)
                            }
                        }
                    },
                    onUpdateStatusBar = { darkIcons ->
                        enableEdgeToEdge(
                            statusBarStyle = if (darkIcons) {
                                SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
                            } else {
                                SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                            },
                            navigationBarStyle = if (darkIcons) {
                                SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
                            } else {
                                SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                            }
                        )
                    }
                )
            }
        }
    }

    // Request from the resumed activity, independently of data loading and onboarding.
    private var notificationRequestChecked = false

    override fun onPostResume() {
        super.onPostResume()
        if (notificationRequestChecked) return
        notificationRequestChecked = true
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) ==
            android.content.pm.PackageManager.PERMISSION_GRANTED) return
        val permissionPrefs = getSharedPreferences("notification_permission", MODE_PRIVATE)
        if (!permissionPrefs.getBoolean("requested", false)) {
            permissionPrefs.edit().putBoolean("requested", true).apply()
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.POST_NOTIFICATIONS), 7421)
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode != 7421) return
        if (grantResults.firstOrNull() == android.content.pm.PackageManager.PERMISSION_GRANTED) return
        if (isFinishing || isDestroyed) return
        android.app.AlertDialog.Builder(this)
            .setTitle("Enable reminders")
            .setMessage("Allow notifications in Android settings to receive task and event reminders.")
            .setPositiveButton("Open settings") { _, _ ->
                val intent = android.content.Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, packageName)
                runCatching { startActivity(intent) }
            }
            .setNegativeButton("Not now", null)
            .show()
    }
}

@Composable
private fun MyDayAppRoot(
    storeState: MyDayStoreState,
    onUpdateStore: (MyDayStoreState) -> Unit,
    onUpdateStatusBar: (darkIcons: Boolean) -> Unit
) {
    val c = LocalMyDayColors.current
    val prefs = storeState.preferences
    val today = remember { LocalDate.now() }
    val todayIso = today.toString()

    var currentRoute by remember { mutableStateOf(AppRoute.HOME) }
    var anchorDate by remember { mutableStateOf(LocalDate.now()) }
    var selectedDate by remember { mutableStateOf(anchorDate.toString()) }
    var unlocked by remember(prefs.appLockEnabled) { mutableStateOf(!prefs.appLockEnabled) }
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    val activity = context as? androidx.fragment.app.FragmentActivity
    var lockError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(currentRoute, c.isDark) {
        // The status-bar inset sits over the neutral paper header on every route.
        // Match icon brightness to that surface, not the forest home backdrop.
        val useDarkIcons = !c.isDark
        onUpdateStatusBar(useDarkIcons)
    }

    LaunchedEffect(storeState.tasks, storeState.events, prefs.regionCode) {
        MyDayStoreEngine.buildReminderSchedules(storeState, ZoneId.systemDefault().id)
    }

    var showSetupDialog by remember { mutableStateOf(false) }
    var showSyncConnectDialog by remember { mutableStateOf(false) }
    var pendingConnectAfterExport by remember { mutableStateOf(false) }
    var setupStep by remember { mutableStateOf(0) }
    var onboardingUserName by remember(prefs.userName) { mutableStateOf("") }
    var onboardingRegionCodes by remember(prefs.regionCodes, prefs.regionCode) {
        mutableStateOf(prefs.regionCodes.orEmpty().ifEmpty { listOf(prefs.regionCode) })
    }
    LaunchedEffect(storeState.status, prefs.onboardingComplete) {
        if (storeState.status == StoreStatus.READY && !prefs.onboardingComplete) showSetupDialog = true
    }

    var showAddMenu by remember { mutableStateOf(false) }
    var showMoreMenu by remember { mutableStateOf(false) }
    var showTaskEditor by remember { mutableStateOf(false) }
    var taskEditorStartTime by remember { mutableStateOf("09:00") }
    var editingTask by remember { mutableStateOf<TaskItem?>(null) }
    var focusTaskId by remember { mutableStateOf<String?>(null) }
    var focusTaskRequest by remember { mutableStateOf(0) }
    var showHolidaysDialog by remember { mutableStateOf(false) }
    var showDowntimeDialog by remember { mutableStateOf(false) }
    var editingDowntime by remember { mutableStateOf<DowntimeItem?>(null) }
    var showMovieDialog by remember { mutableStateOf(false) }
    var showBookDialog by remember { mutableStateOf(false) }
    var editingMovie by remember { mutableStateOf<com.pushkal.productivity.ui.model.WatchlistItem?>(null) }
    var editingBook by remember { mutableStateOf<BookItem?>(null) }
    var deleteTaskCandidate by remember { mutableStateOf<TaskItem?>(null) }
    var deleteMovieId by remember { mutableStateOf<String?>(null) }
    var deleteBookId by remember { mutableStateOf<String?>(null) }
    var pendingScopeTask by remember { mutableStateOf<TaskItem?>(null) }
    var taskEditScope by remember { mutableStateOf<EditScope?>(null) }
    var pendingDeleteScopeTask by remember { mutableStateOf<TaskItem?>(null) }
    var pendingOverlapDowntime by remember { mutableStateOf<DowntimeItem?>(null) }
    var statusMessage by remember { mutableStateOf<String?>(null) }

    // Back handler priority: popovers -> dialogs -> route
    BackHandler(enabled = showAddMenu || showMoreMenu || showTaskEditor || showHolidaysDialog || showDowntimeDialog || showMovieDialog || showBookDialog || editingMovie != null || editingBook != null || deleteTaskCandidate != null || deleteMovieId != null || deleteBookId != null || pendingScopeTask != null || pendingDeleteScopeTask != null || pendingOverlapDowntime != null || currentRoute != AppRoute.HOME) {
        when {
            showAddMenu -> showAddMenu = false
            showMoreMenu -> showMoreMenu = false
            showTaskEditor -> { showTaskEditor = false; editingTask = null; taskEditScope = null }
            showHolidaysDialog -> showHolidaysDialog = false
            showDowntimeDialog -> { showDowntimeDialog = false; editingDowntime = null }
            showMovieDialog -> showMovieDialog = false
            showBookDialog -> showBookDialog = false
            editingMovie != null -> editingMovie = null
            editingBook != null -> editingBook = null
            deleteTaskCandidate != null -> deleteTaskCandidate = null
            deleteMovieId != null -> deleteMovieId = null
            deleteBookId != null -> deleteBookId = null
            pendingScopeTask != null -> pendingScopeTask = null
            pendingDeleteScopeTask != null -> pendingDeleteScopeTask = null
            pendingOverlapDowntime != null -> pendingOverlapDowntime = null
            currentRoute != AppRoute.HOME -> currentRoute = AppRoute.HOME
        }
    }

    if (storeState.status == StoreStatus.LOADING) {
        Box(modifier = Modifier.fillMaxSize().background(c.paper), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                CircularProgressIndicator(color = c.forest)
                Text("Loading My Day...", color = c.ink, fontWeight = FontWeight.Bold)
            }
        }
        return
    }

    if (storeState.status == StoreStatus.ERROR) {
        Box(modifier = Modifier.fillMaxSize().background(c.paper).padding(24.dp), contentAlignment = Alignment.Center) {
            Surface(shape = RoundedCornerShape(22.dp), color = c.card) {
                Column(modifier = Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Unable to load data", color = c.ink, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
                    Text(storeState.errorMessage ?: "Local store read failed.", color = c.mute, fontSize = 13.sp)
                    Box(
                        modifier = Modifier.clip(CircleShape).background(c.forest).clickable {
                            onUpdateStore(storeState.copy(status = StoreStatus.READY, errorMessage = null))
                        }.padding(horizontal = 20.dp, vertical = 10.dp)
                    ) {
                        Text("Retry", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
        return
    }

    if (!unlocked && prefs.appLockEnabled) {
        LaunchedEffect(activity, prefs.appLockEnabled) {
            val act = activity
            if (act != null && BiometricAuthHelper.canAuthenticate(act)) {
                BiometricAuthHelper.authenticate(
                    activity = act,
                    onSuccess = { unlocked = true; lockError = null },
                    onError = { err -> lockError = err }
                )
            }
        }
        Box(modifier = Modifier.fillMaxSize().background(c.paper).padding(24.dp), contentAlignment = Alignment.Center) {
            Surface(shape = RoundedCornerShape(24.dp), color = c.card, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("My Day Locked", color = c.ink, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp)
                    Text("Verify your fingerprint or face to unlock your records.", color = c.mute, fontSize = 13.sp)
                    if (lockError != null) Text(lockError!!, color = Color(0xFFD9480F), fontSize = 12.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(modifier = Modifier.weight(1f).clip(CircleShape).background(c.forest).clickable {
                            val act = activity
                            if (act != null && BiometricAuthHelper.canAuthenticate(act)) {
                                BiometricAuthHelper.authenticate(
                                    activity = act,
                                    onSuccess = { unlocked = true; lockError = null },
                                    onError = { err -> lockError = err }
                                )
                            } else {
                                lockError = "Biometric hardware not enrolled on this device."
                            }
                        }.padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
                            Text("Unlock with biometrics", color = Color.White, fontWeight = FontWeight.Bold)
                        }
                        Box(modifier = Modifier.clip(CircleShape).background(c.paper).clickable {
                            statusMessage = "Recovery: local records are preserved; manage app lock in Settings."
                            unlocked = true
                        }.padding(horizontal = 14.dp, vertical = 12.dp)) {
                            Text("Recover", color = c.ink, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
        return
    }

    var customCategories by remember(prefs.customCategories) { mutableStateOf(prefs.customCategories.orEmpty()) }
    val allCategories = remember(customCategories) { (DefaultTaskCategories + customCategories).distinct() }

    // Insights needs generated recurring occurrences across the full calendar year,
    // not just the base task definitions stored in the repository.
    val insightTasks = remember(storeState) {
        val firstDay = java.time.LocalDate.now().withDayOfYear(1)
        (0 until firstDay.lengthOfYear()).flatMap { offset ->
            MyDayStoreEngine.tasksForDate(storeState, firstDay.plusDays(offset.toLong()).toString())
        }
    }

    val holidayItems = storeState.holidays
    val events = storeState.events
    val tasks = remember(storeState, selectedDate) {
        val start = prefs.dayStartTime
        val end = prefs.dayEndTime
        val overnight = end < start
        val day = runCatching { LocalDate.parse(selectedDate) }.getOrNull()
        val todayTasks = MyDayStoreEngine.tasksForDate(storeState, selectedDate)
        fun clipWindow(items: List<TaskItem>, lower: String, upper: String): List<TaskItem> =
            items.filter { it.start <= upper && it.end >= lower }.map {
                it.copy(start = maxOf(it.start, lower), end = minOf(it.end, upper))
            }
        if (overnight && day != null) {
            val beforeMidnight = clipWindow(todayTasks, start, "23:59")
            val afterMidnight = clipWindow(
                MyDayStoreEngine.tasksForDate(storeState, day.plusDays(1).toString()), "00:00", end
            )
            // The calendar-day query returns separate pieces of a single occurrence.
            // Keep one capsule when that occurrence crosses midnight inside the schedule.
            val continued = mutableSetOf<String>()
            val joined = beforeMidnight.map { first ->
                val second = afterMidnight.firstOrNull {
                    it.id == first.id &&
                        it.timelineOccurrenceDateIso == first.timelineOccurrenceDateIso &&
                        first.end == "23:59" && it.start == "00:00"
                }
                if (second != null) {
                    continued.add("${second.id}__${second.timelineOccurrenceDateIso}")
                    first.copy(end = second.end)
                } else first
            }
            joined + afterMidnight.filterNot { "${it.id}__${it.timelineOccurrenceDateIso}" in continued }
        } else clipWindow(todayTasks, start, end)
    }
    val upcomingDowntime = remember(storeState.downtime, selectedDate) {
        MyDayStoreEngine.downtimeForDate(storeState, selectedDate)
            .filter { !it.isDone }
            .map { d ->
                UiDowntimePreview(
                    id = d.id,
                    title = d.name.ifBlank { d.linkedItemSnapshotTitle ?: d.kind },
                    subtitle = if (d.fullDay) "All day" else "${d.dateIso}, ${d.startTime}",
                    isBook = d.kind == "Reading",
                    kind = d.kind,
                    start = if (d.fullDay) "00:00" else d.startTime
                )
            }
    }

    val days = remember(anchorDate, selectedDate, today, storeState.tasks) {
        (-3..3).map { offset ->
            val d = anchorDate.plusDays(offset.toLong())
            val iso = d.toString()
            val dayTasks = MyDayStoreEngine.tasksForDate(storeState, iso)
            UiDayItem(
                isoDate = iso,
                weekday = d.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.ENGLISH).uppercase(),
                dayNumber = d.dayOfMonth.toString(),
                isSelected = iso == selectedDate,
                isToday = d == today,
                dotColors = if (dayTasks.isEmpty()) emptyList()
                else listOf(Color(0xFF1C7ED6), Color(0xFF0C9B9B), Color(0xFF8E44D6)).take(dayTasks.size.coerceAtMost(3))
            )
        }
    }

    val holidayDates = remember(holidayItems) { holidayItems.map { it.dateIso }.toSet() }
    val eventDatesMmDd = remember(events) {
        events.filter { it.dateIso.length >= 10 }.map { it.dateIso.substring(5, 10) }.toSet()
    }
    val holidaysForSelectedDay = remember(holidayItems, selectedDate) { holidayItems.filter { it.dateIso == selectedDate } }
    val eventsForSelectedDay = remember(events, selectedDate) {
        val mmdd = if (selectedDate.length >= 10) selectedDate.substring(5, 10) else ""
        events.filter { event ->
            if (event.annual) {
                event.dateIso.length >= 10 && event.dateIso.substring(5, 10) == mmdd
            } else {
                event.dateIso == selectedDate
            }
        }
    }

    val doneCount = tasks.count { it.isDone }
    val focusTask = tasks.firstOrNull { !it.isDone } ?: tasks.firstOrNull()

    val importWorkbookLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val importState = storeState
            statusMessage = "Importing Excel workbook…"
            scope.launch {
                val result = withContext(Dispatchers.IO) {
                    runCatching { WorkbookSyncManager.importWorkbookFromUri(context, uri, importState).getOrThrow() }
                }
                result.onSuccess { report ->
                    onUpdateStore(report.mergedState)
                    val warn = report.warnings.firstOrNull()?.let { " · $it" }.orEmpty()
                    statusMessage = "Imported ${report.importedTasksCount} task(s) from Excel$warn"
                }.onFailure { err ->
                    statusMessage = "Excel import failed (local data preserved): ${err.message ?: "Unsupported or damaged workbook."}"
                }
            }
        }
    }
    val exportWorkbookLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")) { uri ->
        if (uri != null) {
            val exportState = storeState
            val shouldConnect = showSetupDialog || pendingConnectAfterExport
            statusMessage = "Creating Excel workbook…"
            scope.launch {
                val result = withContext(Dispatchers.IO) {
                    WorkbookSyncManager.writeWorkbookToUri(context, uri, exportState)
                }
                result.onSuccess {
                    var next = exportState.copy(syncQueue = emptyList(), lastWorkbookSyncIso = MyDayStoreEngine.nowIso())
                    if (shouldConnect) {
                        val flags = android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                        val writable = runCatching {
                            context.contentResolver.takePersistableUriPermission(uri, flags)
                            true
                        }.getOrDefault(false)
                        next = next.copy(preferences = next.preferences.copy(
                            workbookUri = uri.toString(),
                            workbookName = WorkbookSyncManager.DEFAULT_WORKBOOK_NAME,
                            workbookAutoSyncEnabled = writable
                        ))
                        pendingConnectAfterExport = false
                        if (showSetupDialog) setupStep = 1
                    }
                    onUpdateStore(next)
                    statusMessage = if (shouldConnect) "Excel workbook created." else "Excel workbook exported."
                }.onFailure { err ->
                    statusMessage = "Workbook creation failed: ${err.message ?: "Unable to write file."}"
                }
            }
        }
    }

    val chooseSyncWorkbookLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val importBase = storeState
            val flags = android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or
                android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            val permissionResult = runCatching {
                context.contentResolver.takePersistableUriPermission(uri, flags)
            }.recoverCatching {
                context.contentResolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            if (permissionResult.isSuccess) {
                statusMessage = "Reading Excel workbook…"
                scope.launch {
                    val imported = withContext(Dispatchers.IO) {
                        runCatching { WorkbookSyncManager.importWorkbookFromUri(context, uri, importBase).getOrThrow() }
                    }
                    imported.onSuccess { report ->
                        val displayName = uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
                            ?: WorkbookSyncManager.DEFAULT_WORKBOOK_NAME
                        onUpdateStore(report.mergedState.copy(preferences = report.mergedState.preferences.copy(
                            workbookUri = uri.toString(),
                            workbookName = displayName,
                            workbookAutoSyncEnabled = context.contentResolver.persistedUriPermissions.any { it.uri == uri && it.isWritePermission }
                        )))
                        statusMessage = "Excel connected and imported ${report.importedTasksCount} task(s)."
                        if (showSetupDialog) setupStep = 1
                    }.onFailure { err ->
                        statusMessage = "Excel was not connected: ${err.message ?: "The workbook could not be read."} Create a new workbook or choose a valid Productivity Tracker .xlsx file."
                    }
                }
            } else {
                statusMessage = "Could not keep access to this workbook. Choose it again from a provider that supports persistent access."
            }
        }
    }

    var pendingPermissionCallback by remember { mutableStateOf<((Boolean) -> Unit)?>(null) }
    val requestNotificationsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        onUpdateStore(
            storeState.copy(
                preferences = prefs.copy(
                    notificationsExplanationShown = true,
                    notificationsPermissionGranted = granted
                )
            )
        )
        pendingPermissionCallback?.invoke(granted)
        pendingPermissionCallback = null
    }

    fun requestPostNotificationsSafe(onComplete: (Boolean) -> Unit = {}) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            onUpdateStore(
                storeState.copy(
                    preferences = prefs.copy(
                        notificationsExplanationShown = true,
                        notificationsPermissionGranted = true
                    )
                )
            )
            onComplete(true)
            return
        }
        val grantedNow = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS
        ) == android.content.pm.PackageManager.PERMISSION_GRANTED
        if (grantedNow) {
            onUpdateStore(
                storeState.copy(
                    preferences = prefs.copy(
                        notificationsExplanationShown = true,
                        notificationsPermissionGranted = true
                    )
                )
            )
            onComplete(true)
            return
        }
        pendingPermissionCallback = onComplete
        val launched = runCatching {
            requestNotificationsLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }.isSuccess
        if (!launched) {
            // Fallback: dismiss explanation and let user grant in system app settings if launcher is blocked
            onUpdateStore(
                storeState.copy(
                    preferences = prefs.copy(
                        notificationsExplanationShown = true,
                        notificationsPermissionGranted = false
                    )
                )
            )
            statusMessage = "Open App Info → Notifications to enable alerts."
            onComplete(false)
        }
    }

    LaunchedEffect(storeState.status) {
        if (storeState.status == StoreStatus.READY) {
            val manager = context.getSystemService(android.app.NotificationManager::class.java)
            manager.createNotificationChannel(android.app.NotificationChannel(
                "my_day_reminders", "Reminders", android.app.NotificationManager.IMPORTANCE_DEFAULT
            ).apply { description = "Task and event reminders" })
        }

    }

    LaunchedEffect(statusMessage) {
        if (statusMessage != null) {
            kotlinx.coroutines.delay(3000)
            statusMessage = null
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            containerColor = c.paper,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            topBar = {
                if (currentRoute != AppRoute.HOME) {
                    MyDayTopBar(
                        title = currentRoute.title,
                        onNotifications = { currentRoute = AppRoute.NOTIFICATIONS },
                        onSync = {
                            onUpdateStore(
                                MyDayStoreEngine.evaluateAutomations(storeState, trigger = "MANUAL_SYNC")
                            )
                            if (!prefs.workbookUri.isNullOrBlank()) {
                                MyDayPersistence.syncWorkbookNow(context, prefs.workbookUri)
                                statusMessage = "Excel sync started."
                            } else {
                                showSyncConnectDialog = true
                            }
                        }
                    )
                }
            },
            bottomBar = {
                Box(
                    modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 12.dp, vertical = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    FloatingForestDock(
                        currentRoute = currentRoute,
                        addMenuOpen = showAddMenu,
                        moreMenuOpen = showMoreMenu,
                        onSelectRoute = { showAddMenu = false; showMoreMenu = false; currentRoute = it },
                        onToggleAdd = { showMoreMenu = false; editingTask = null; taskEditScope = null; showAddMenu = !showAddMenu },
                        onToggleMore = { showAddMenu = false; showMoreMenu = !showMoreMenu }
                    )
                }
            }
        ) { innerPadding ->
            Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
                AnimatedContent(
                    targetState = currentRoute,
                    transitionSpec = {
                        (slideInHorizontally { it / 12 } + fadeIn())
                            .togetherWith(slideOutHorizontally { -it / 12 } + fadeOut())
                    },
                    label = "routeTransition"
                ) { route ->
                    when (route) {
                        AppRoute.HOME -> MyDayHomeScreen(
                            days = days,
                            selectedDateIso = selectedDate,
                            holidaysForDay = holidaysForSelectedDay,
                            eventsForDay = eventsForSelectedDay,
                            holidayDates = holidayDates,
                            eventDatesMmDd = eventDatesMmDd,
                            focusTask = focusTask,
                            focusCarryOver = null,
                            doneCount = doneCount,
                            totalCount = tasks.size,
                            upcomingDowntime = upcomingDowntime,
                            scheduleStartTime = prefs.dayStartTime,
                            tasks = tasks,
                            scoreText = if (tasks.isEmpty()) "0" else "${(doneCount * 100 / tasks.size)}",
                            scorePercent = if (tasks.isEmpty()) 0f else (doneCount.toFloat() / tasks.size) * 100f,
                            tasksRingText = "$doneCount/${tasks.size}",
                            tasksRingPercent = if (tasks.isEmpty()) 0f else (doneCount.toFloat() / tasks.size) * 100f,
                            last7Summary = "Selected day: $doneCount of ${tasks.size} done",
                            hoursSummary = "${tasks.size} scheduled occurrences",
                            hoursFraction = if (tasks.isEmpty()) 0f else doneCount.toFloat() / tasks.size,
                            categoryBars = tasks.groupBy { it.category }.entries.take(3).map { (cat, list) ->
                                UiCategoryBar(cat, "${list.size} tasks", if (tasks.isEmpty()) 0f else list.size.toFloat() / tasks.size, c.forest)
                            },
                            deadlines = tasks.filter { !it.isDone }.take(3).map {
                                UiDeadlineRow(it.id, it.title, "${it.dateIso} ${it.end}", c.second)
                            },
                            showJumpLeft = selectedDate > todayIso,
                            showJumpRight = selectedDate < todayIso,
                            onOpenNotifications = { currentRoute = AppRoute.NOTIFICATIONS },
                            onSync = {
                                onUpdateStore(MyDayStoreEngine.evaluateAutomations(storeState, trigger = "HOME_SYNC"))
                                if (!prefs.workbookUri.isNullOrBlank()) {
                                    MyDayPersistence.syncWorkbookNow(context, prefs.workbookUri)
                                    statusMessage = "Excel sync started."
                                } else {
                                    showSyncConnectDialog = true
                                }
                            },
                            onSelectDay = { iso -> selectedDate = iso; anchorDate = LocalDate.parse(iso) },
                            onShiftWeek = { delta -> anchorDate = anchorDate.plusDays(delta * 7L); selectedDate = anchorDate.toString() },
                            onJumpToday = { anchorDate = today; selectedDate = todayIso },
                            onSeeAllDowntime = { currentRoute = AppRoute.DOWNTIME },
                            onToggleTask = { task -> onUpdateStore(MyDayStoreEngine.toggleTaskOccurrence(storeState, task.id, task.timelineOccurrenceDateIso.ifBlank { task.dateIso })) },
                            onMoveTask = { index, delta ->
                                val target = index + delta
                                if (index in tasks.indices && target in tasks.indices) {
                                    val orderedIds = tasks.map { it.id }.toMutableList()
                                    val moved = orderedIds.removeAt(index)
                                    orderedIds.add(target, moved)
                                    val rankMap = orderedIds.withIndex().associate { it.value to it.index }
                                    val sortedAll = storeState.tasks.sortedBy { rankMap[it.id] ?: Int.MAX_VALUE }
                                    onUpdateStore(storeState.copy(tasks = sortedAll))
                                }
                            },
                            onAddInGap = { time -> editingTask = null; taskEditorStartTime = time; showTaskEditor = true },
                            focusTaskId = focusTaskId,
                            focusTaskRequest = focusTaskRequest,
                            onOpenTask = { task -> focusTaskId = task.id; focusTaskRequest++ },
                            onEditTask = { task ->
                                val occurrenceIso = task.timelineOccurrenceDateIso.ifBlank { task.dateIso }
                                val baseTask = storeState.tasks.firstOrNull { it.id == task.id } ?: task
                                val occurrenceOverride = storeState.occurrenceOverrides[
                                    MyDayStoreEngine.occurrenceKey(task.id, occurrenceIso)
                                ]
                                val baseStartDate = runCatching { LocalDate.parse(baseTask.dateIso) }.getOrNull()
                                    ?: LocalDate.parse(occurrenceIso)
                                val baseEndDate = baseTask.endDateIso.takeIf { it.isNotBlank() }
                                    ?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
                                    ?: run {
                                        val start = MyDayStoreEngine.parseTime24(baseTask.start)
                                        val end = MyDayStoreEngine.parseTime24(baseTask.end)
                                        if (start != null && end != null && !end.isAfter(start)) baseStartDate.plusDays(1) else baseStartDate
                                    }
                                val durationDays = java.time.temporal.ChronoUnit.DAYS.between(baseStartDate, baseEndDate).coerceAtLeast(0L)
                                val occurrenceStart = occurrenceOverride?.startDateOverride
                                    ?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
                                    ?: LocalDate.parse(occurrenceIso)
                                val occurrenceEnd = occurrenceOverride?.endDateOverride
                                    ?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
                                    ?: occurrenceStart.plusDays(durationDays)
                                val preparedTask = task.copy(
                                    dateIso = occurrenceStart.toString(),
                                    endDateIso = occurrenceEnd.toString(),
                                    start = occurrenceOverride?.startOverride ?: baseTask.start,
                                    end = occurrenceOverride?.endOverride ?: baseTask.end,
                                    title = occurrenceOverride?.titleOverride ?: task.title,
                                    category = occurrenceOverride?.categoryOverride ?: task.category,
                                    highPriority = occurrenceOverride?.highPriorityOverride ?: task.highPriority,
                                    notes = occurrenceOverride?.notesOverride ?: task.notes,
                                    subtasks = occurrenceOverride?.subtasksOverride ?: task.subtasks,
                                    completedSubtaskIndexes = occurrenceOverride?.completedSubtaskIndexesOverride ?: task.completedSubtaskIndexes,
                                    reminderLabel = occurrenceOverride?.reminderLabelOverride ?: task.reminderLabel,
                                    reminderEnabled = occurrenceOverride?.reminderEnabledOverride ?: task.reminderEnabled
                                )
                                taskEditorStartTime = preparedTask.start
                                if (preparedTask.recurrence.type != RecurrenceType.NONE) {
                                    pendingScopeTask = preparedTask
                                } else {
                                    editingTask = preparedTask
                                    taskEditScope = null
                                    showTaskEditor = true
                                }
                            },
                            onRequestDeleteTask = { task -> deleteTaskCandidate = task }
                        )

                        AppRoute.CALENDAR -> CalendarScreen(
                            selectedDateIso = selectedDate,
                            dayNote = storeState.dayNotes[selectedDate].orEmpty(),
                            onSaveDayNote = { note ->
                                val updatedNotes = storeState.dayNotes.toMutableMap().apply {
                                    if (note.isBlank()) remove(selectedDate) else put(selectedDate, note)
                                }
                                onUpdateStore(storeState.copy(dayNotes = updatedNotes))
                                statusMessage = "Note saved."
                            },
                            tasksForDate = { dateIso -> MyDayStoreEngine.tasksForDate(storeState, dateIso) },
                            holidayItems = holidayItems,
                            events = events,
                            onSelectDate = { selectedDate = it; anchorDate = LocalDate.parse(it) },
                            onOpenDay = { iso -> selectedDate = iso; anchorDate = LocalDate.parse(iso); currentRoute = AppRoute.HOME },
                            onOpenTask = { task -> selectedDate = task.dateIso; anchorDate = LocalDate.parse(task.dateIso); focusTaskId = task.id; focusTaskRequest++; currentRoute = AppRoute.HOME },
                            onRequestDeleteTask = { task -> deleteTaskCandidate = task },
                            onOpenMarkHolidays = { showHolidaysDialog = true }
                        )

                        AppRoute.INSIGHTS -> InsightsScreen(
                            tasks = insightTasks,
                            automationLogs = storeState.automationLogs,
                            onDecideLog = { logId, approve ->
                                onUpdateStore(MyDayStoreEngine.decideAutomationLog(storeState, logId, approve))
                            },
                            onToggleRuleEnabled = { taskId, enabled ->
                                onUpdateStore(MyDayStoreEngine.setAutomationRuleEnabled(storeState, taskId, enabled))
                            }
                        )

                        AppRoute.POMODORO -> PomodoroScreen(
                            sessions = storeState.focusSessions,
                            activeTimer = storeState.activeFocusTimer,
                            onActiveTimerChange = { timer ->
                                onUpdateStore(storeState.copy(activeFocusTimer = timer))
                            },
                            onSessionComplete = { session ->
                                onUpdateStore(storeState.copy(
                                    focusSessions = storeState.focusSessions + session,
                                    activeFocusTimer = null
                                ))
                            }
                        )

                        AppRoute.PLAN -> PlanScreen(
                            tasks = storeState.tasks,
                            goals = storeState.goals,
                            occurrenceOverrides = storeState.occurrenceOverrides,
                            onUpdateGoal = { goal -> onUpdateStore(storeState.copy(goals = storeState.goals.map { if (it.id == goal.id) goal else it })) },
                            onDeleteGoal = { id -> onUpdateStore(storeState.copy(goals = storeState.goals.filterNot { it.id == id })) },
                            onAddGoal = { title, bkt, scope ->
                                val now = MyDayStoreEngine.nowIso()
                                onUpdateStore(
                                    storeState.copy(
                                        goals = storeState.goals + GoalItem(id = MyDayStoreEngine.newId("goal"), title = title, bucket = bkt, scope = scope, createdAtIso = now, updatedAtIso = now, version = 1)
                                    )
                                )
                            }
                        )

                        AppRoute.DOWNTIME -> DowntimeScreen(
                            downtime = storeState.downtime,
                            movies = storeState.movies,
                            books = storeState.books,
                            onOpenPlanSheet = { editingDowntime = null; showDowntimeDialog = true },
                            onOpenMovieSheet = { showMovieDialog = true },
                            onOpenBookSheet = { showBookDialog = true },
                            onToggleDowntimeDone = { id -> onUpdateStore(MyDayStoreEngine.toggleDowntimeDone(storeState, id)) },
                            onEditDowntime = { item -> editingDowntime = item; showDowntimeDialog = true },
                            onCycleMovieStatus = { id ->
                                val target = storeState.movies.firstOrNull { it.id == id } ?: return@DowntimeScreen
                                val nextStatus = when (target.status) {
                                    "To Watch" -> "Watching"
                                    "Watching" -> "Watched"
                                    else -> "To Watch"
                                }
                                MyDayStoreEngine.upsertMovie(storeState, target.copy(status = nextStatus)).onSuccess { onUpdateStore(it) }
                            },
                            onCycleBookStatus = { id ->
                                val target = storeState.books.firstOrNull { it.id == id } ?: return@DowntimeScreen
                                val nextStatus = when (target.status) {
                                    "To Read" -> "Currently Reading"
                                    "Currently Reading" -> "Completed"
                                    else -> "To Read"
                                }
                                MyDayStoreEngine.upsertBook(storeState, target.copy(status = nextStatus)).onSuccess { onUpdateStore(it) }
                            },
                            onEditMovie = { editingMovie = it },
                            onEditBook = { editingBook = it },
                            onDeleteMovie = { id -> deleteMovieId = id },
                            onDeleteBook = { id -> deleteBookId = id },
                            onDeleteDowntime = { id -> onUpdateStore(MyDayStoreEngine.deleteDowntime(storeState, id)) },
                            onDeleteDowntimeGroup = { kind, name ->
                                onUpdateStore(MyDayStoreEngine.deleteDowntimeGroup(storeState, kind, name))
                            }
                        )

                        AppRoute.EVENTS -> EventsScreen(
                            events = events,
                            onAddEvent = { kind, name, date, annual ->
                                val now = MyDayStoreEngine.nowIso()
                                onUpdateStore(storeState.copy(events = storeState.events + EventItem(
                                    MyDayStoreEngine.newId("ev"), kind, name, date,
                                    annual = annual,
                                    reminderTime24 = prefs.defaultEventReminderTime,
                                    createdAtIso = now,
                                    updatedAtIso = now
                                )))
                            },
                            onUpdateEvent = { updated ->
                                val existing = storeState.events.firstOrNull { it.id == updated.id }
                                val saved = updated.copy(updatedAtIso = MyDayStoreEngine.nowIso(), version = (existing?.version ?: 0) + 1)
                                onUpdateStore(storeState.copy(events = storeState.events.map { if (it.id == saved.id) saved else it }))
                            },
                            onDeleteEvent = { id -> onUpdateStore(storeState.copy(events = storeState.events.filterNot { it.id == id })) }
                        )

                        AppRoute.NOTIFICATIONS -> NotificationsScreen(
                            tasks = storeState.tasks,
                            events = events,
                            automationLogs = storeState.automationLogs,
                            preferences = prefs,
                            onRequestPermission = { requestPostNotificationsSafe() },
                            onToggleTaskReminder = { taskId, enabled ->
                                val nextTasks = storeState.tasks.map { t ->
                                    if (t.id == taskId) t.copy(
                                        reminderEnabled = enabled,
                                        reminderLabel = if (enabled && t.reminderLabel == "Off") "At task time" else t.reminderLabel,
                                        updatedAtIso = MyDayStoreEngine.nowIso(),
                                        version = t.version + 1
                                    ) else t
                                }
                                onUpdateStore(storeState.copy(tasks = nextTasks))
                            },
                            onToggleEventReminder = { eventId, enabled ->
                                val nextEvents = storeState.events.map { ev ->
                                    if (ev.id == eventId) ev.copy(
                                        reminderEnabled = enabled,
                                        updatedAtIso = MyDayStoreEngine.nowIso(),
                                        version = ev.version + 1
                                    ) else ev
                                }
                                onUpdateStore(storeState.copy(events = nextEvents))
                            },
                            onDecideAutomationLog = { logId, approve ->
                                onUpdateStore(MyDayStoreEngine.decideAutomationLog(storeState, logId, approve))
                            },
                            onOpenTaskById = { taskId ->
                                val found = storeState.tasks.firstOrNull { it.id == taskId }
                                if (found != null) {
                                    editingTask = found
                                    taskEditorStartTime = found.start
                                    showTaskEditor = true
                                }
                            }
                        )

                        AppRoute.SETTINGS -> SettingsScreen(
                            lightThemeIndex = prefs.lightThemeIndex,
                            darkThemeIndex = prefs.darkThemeIndex,
                            colourMode = prefs.colourMode,
                            userName = prefs.userName,
                            preferences = prefs,
                            pendingSyncCount = storeState.syncQueue.size,
                            onSelectLightTheme = { idx -> onUpdateStore(storeState.copy(preferences = prefs.copy(themeIndex = idx, lightThemeIndex = idx))) },
                            onSelectDarkTheme = { idx -> onUpdateStore(storeState.copy(preferences = prefs.copy(themeIndex = idx, darkThemeIndex = idx))) },
                            onChangeColourMode = { mode -> onUpdateStore(storeState.copy(preferences = prefs.copy(colourMode = mode))) },
                            onChangeUserName = { name -> onUpdateStore(storeState.copy(preferences = prefs.copy(userName = name))) },
                            onDayScheduleChange = { start, end -> onUpdateStore(storeState.copy(preferences = prefs.copy(dayStartTime = start, dayEndTime = end))) },
                            onDefaultEventReminderTime = { time -> onUpdateStore(storeState.copy(preferences = prefs.copy(defaultEventReminderTime = time))) },
                            onSelectHolidayRegions = { regions ->
                                val selected = regions.ifEmpty { listOf("IN") }
                                val updatedHolidays = RegionHolidays.applyRegionsHolidays(
                                    existing = storeState.holidays,
                                    regionCodes = selected
                                )
                                onUpdateStore(storeState.copy(
                                    preferences = prefs.copy(regionCode = selected.first(), regionCodes = selected),
                                    holidays = updatedHolidays
                                ))
                                statusMessage = "Updated holidays for ${selected.joinToString()}."
                            },
                            onAddCustomHoliday = { d, name ->
                                onUpdateStore(
                                    storeState.copy(
                                        holidays = (storeState.holidays + HolidayItem(d, name, "Personal", prefs.regionCode, "PERSONAL"))
                                            .distinctBy { "${it.dateIso}|${it.name.lowercase()}" }
                                    )
                                )
                            },
                            onToggleAppLock = { enabled ->
                                onUpdateStore(storeState.copy(preferences = prefs.copy(appLockEnabled = enabled)))
                            },
                            onImportWorkbookDemo = {
                                val merged = MyDayStoreEngine.mergeWorkbookSnapshot(
                                    storeState,
                                    importedTasks = storeState.tasks,
                                    importedHolidays = storeState.holidays,
                                    importedEvents = storeState.events
                                )
                                merged.onSuccess {
                                    onUpdateStore(it)
                                    statusMessage = "Workbook merged (workbook wins on matching IDs)."
                                }.onFailure { err ->
                                    statusMessage = err.message ?: "Workbook validation failed."
                                }
                            },
                            onPickImportWorkbook = { importWorkbookLauncher.launch(arrayOf("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", "text/csv", "text/comma-separated-values")) },
                            onPickExportWorkbook = { exportWorkbookLauncher.launch(WorkbookSyncManager.DEFAULT_WORKBOOK_NAME) },
                            onChooseSyncWorkbook = { chooseSyncWorkbookLauncher.launch(arrayOf("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")) },
                            onToggleWorkbookAutoSync = { enabled ->
                                onUpdateStore(storeState.copy(preferences = prefs.copy(workbookAutoSyncEnabled = enabled)))
                            },
                            onSyncWorkbookNow = {
                                MyDayPersistence.syncWorkbookNow(context, prefs.workbookUri)
                                statusMessage = if (prefs.workbookUri.isNullOrBlank()) "Choose a workbook before syncing." else "Workbook sync queued."
                            }
                        )
                    }
                }

                if (statusMessage != null) {
                    Surface(
                        modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp, start = 16.dp, end = 16.dp),
                        shape = RoundedCornerShape(14.dp),
                        color = c.forest
                    ) {
                        Row(modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(statusMessage!!, color = Color.White, fontSize = 12.sp, modifier = Modifier.weight(1f))
                            Text("Dismiss", color = c.lime, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clickable { statusMessage = null })
                        }
                    }
                }
            }
        }

        if (showAddMenu) {
            FloatingAddPopover(
                onDismiss = { showAddMenu = false },
                onNewTask = { editingTask = null; taskEditorStartTime = "09:00"; showTaskEditor = true },
                onTaskWithReminder = { editingTask = null; taskEditorStartTime = "09:00"; showTaskEditor = true },
                onPlanDowntime = { editingDowntime = null; showDowntimeDialog = true },
                onStartFocus = { currentRoute = AppRoute.POMODORO }
            )
        }

        if (showMoreMenu) {
            FloatingMorePopover(
                onDismiss = { showMoreMenu = false },
                onSelectRoute = { currentRoute = it }
            )
        }
    }



    if (showSyncConnectDialog) {
        AlertDialog(
            shape = RoundedCornerShape(24.dp),
            containerColor = c.paper,
            titleContentColor = c.ink,
            textContentColor = c.mute,
            tonalElevation = 8.dp,
            onDismissRequest = { showSyncConnectDialog = false },
            title = { Text("Connect Excel workbook", fontWeight = FontWeight.ExtraBold) },
            text = { Text("Connect an existing .xlsx workbook or create a new Productivity Tracker workbook. Once connected, the sync button will save your latest app data.", color = c.mute) },
            confirmButton = {
                Column(horizontalAlignment = Alignment.End) {
                    TextButton(onClick = {
                        showSyncConnectDialog = false
                        chooseSyncWorkbookLauncher.launch(arrayOf("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                    }) { Text("Connect existing") }
                    TextButton(onClick = {
                        showSyncConnectDialog = false
                        pendingConnectAfterExport = true
                        exportWorkbookLauncher.launch(WorkbookSyncManager.DEFAULT_WORKBOOK_NAME)
                    }) { Text("Create new workbook") }
                }
            },
            dismissButton = { TextButton(onClick = { showSyncConnectDialog = false }) { Text("Cancel") } }
        )
    }

    if (showSetupDialog) {
        AlertDialog(
            shape = RoundedCornerShape(24.dp),
            containerColor = c.paper,
            titleContentColor = c.ink,
            textContentColor = c.mute,
            tonalElevation = 8.dp,
            onDismissRequest = { },
            title = { Text(when (setupStep) { 0 -> "Welcome to My Day"; 1 -> "Set up your holiday calendar"; else -> "What should we call you?" }, fontWeight = FontWeight.ExtraBold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    when (setupStep) {
                        0 -> {
                            Text("Step 1 of 3 · Choose how to store your data", color = c.mute, fontSize = 13.sp)
                            Text("Connect an existing Excel workbook or create a new one. You can also do this later in Settings.", color = c.ink, fontSize = 14.sp)
                        }
                        1 -> {
                            Text("Step 2 · Select the countries whose public holidays you want on your calendar.", color = c.mute, fontSize = 13.sp)
                            RegionHolidays.SupportedRegions.forEach { region ->
                                val active = region.code in onboardingRegionCodes
                                Row(
                                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                                        .background(if (active) c.forest.copy(alpha = 0.16f) else c.card)
                                        .clickable {
                                            onboardingRegionCodes = if (active) {
                                                (onboardingRegionCodes - region.code).ifEmpty { listOf(region.code) }
                                            } else onboardingRegionCodes + region.code
                                        }.padding(horizontal = 12.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(if (active) "✓" else "○", color = if (active) c.forest else c.mute, fontWeight = FontWeight.Bold)
                                    Text("  ${region.label}", color = c.ink, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                        else -> {
                            Text("Step 3 · Personalise your home screen.", color = c.mute, fontSize = 13.sp)
                            OutlinedTextField(
                                value = onboardingUserName,
                                onValueChange = { onboardingUserName = it },
                                label = { Text("Your name") },
                                placeholder = { Text("Enter your name") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            },
            confirmButton = {
                if (setupStep == 0) {
                    Column(horizontalAlignment = Alignment.End) {
                        TextButton(onClick = { chooseSyncWorkbookLauncher.launch(arrayOf("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")) }) { Text("Connect existing Excel") }
                        TextButton(onClick = { exportWorkbookLauncher.launch(WorkbookSyncManager.DEFAULT_WORKBOOK_NAME) }) { Text("Create new Excel workbook") }
                        TextButton(onClick = { setupStep = 1 }) { Text("Continue without Excel") }
                    }
                } else if (setupStep == 1) {
                    TextButton(onClick = {
                        val selected = onboardingRegionCodes.ifEmpty { listOf("IN") }
                        if (prefs.workbookUri.isNullOrBlank()) {
                            setupStep = 2
                        } else {
                            val updated = RegionHolidays.applyRegionsHolidays(storeState.holidays, selected)
                            onUpdateStore(storeState.copy(
                                preferences = prefs.copy(regionCode = selected.first(), regionCodes = selected, onboardingComplete = true),
                                holidays = updated
                            ))
                            showSetupDialog = false
                        }
                    }) { Text(if (prefs.workbookUri.isNullOrBlank()) "Continue" else "Finish setup") }
                } else {
                    TextButton(onClick = {
                        if (onboardingUserName.isBlank()) return@TextButton
                        val selected = onboardingRegionCodes.ifEmpty { listOf("IN") }
                        val updated = RegionHolidays.applyRegionsHolidays(storeState.holidays, selected)
                        onUpdateStore(storeState.copy(
                            preferences = prefs.copy(
                                userName = onboardingUserName.trim(),
                                regionCode = selected.first(),
                                regionCodes = selected,
                                onboardingComplete = true
                            ),
                            holidays = updated
                        ))
                        showSetupDialog = false
                    }, enabled = onboardingUserName.isNotBlank()) { Text("Finish setup") }
                }
            },
            dismissButton = {
                if (setupStep == 1) TextButton(onClick = { setupStep = 0 }) { Text("Back") }
                if (setupStep == 2) TextButton(onClick = { setupStep = 1 }) { Text("Back") }
            }
        )
    }

    if (showTaskEditor) {
        TaskEditorDialog(
            initialDateIso = selectedDate,
            initialStartTime = taskEditorStartTime,
            editingTask = editingTask,
            allCategories = allCategories,
            onDelete = { task ->
                showTaskEditor = false
                editingTask = null
                taskEditScope = null
                deleteTaskCandidate = task
            },
            onAddCategory = { value ->
                val updated = (customCategories + value.trim()).filter { it.isNotBlank() }.distinct()
                customCategories = updated
                onUpdateStore(storeState.copy(preferences = prefs.copy(customCategories = updated)))
            },
            onDismiss = { showTaskEditor = false; editingTask = null; taskEditScope = null },
            onSave = { savedTask ->
                val isRecurringEdit = editingTask != null && editingTask?.recurrence?.type != RecurrenceType.NONE
                val selectedScope = if (isRecurringEdit) taskEditScope ?: EditScope.THIS_OCCURRENCE else EditScope.THIS_AND_FUTURE
                MyDayStoreEngine.upsertTask(storeState, savedTask, selectedScope).onSuccess { next ->
                    onUpdateStore(next)
                    showTaskEditor = false
                    editingTask = null
                    taskEditScope = null
                }.onFailure { err ->
                    statusMessage = err.message ?: "Unable to save task."
                }
            }
        )
    }

    if (showHolidaysDialog) {
        MarkHolidaysDialog(
            initialDateIso = selectedDate,
            categories = allCategories,
            onDismiss = { showHolidaysDialog = false },
            onConfirm = { from, to, categoriesToRemove ->
                val startDate = LocalDate.parse(from)
                val endDate = LocalDate.parse(to)
                val overrides = storeState.occurrenceOverrides.toMutableMap()
                var date = startDate
                while (!date.isAfter(endDate)) {
                    val dateIso = date.toString()
                    MyDayStoreEngine.tasksForDate(storeState, dateIso)
                        .filter { it.category in categoriesToRemove }
                        .forEach { task ->
                            val key = MyDayStoreEngine.occurrenceKey(task.id, dateIso)
                            val existing = overrides[key]
                            overrides[key] = (existing ?: OccurrenceOverride(seriesId = task.id, dateIso = dateIso)).copy(deleted = true)
                        }
                    date = date.plusDays(1)
                }
                val holidayDates = generateSequence(startDate) { current ->
                    if (current.isBefore(endDate)) current.plusDays(1) else null
                }.map { it.toString() }.toList()
                onUpdateStore(
                    storeState.copy(
                        occurrenceOverrides = overrides,
                        holidays = (storeState.holidays + holidayDates.map {
                            HolidayItem(it, "Holiday", "Marked", prefs.regionCode, "MARKED")
                        }).distinctBy { "${it.dateIso}|${it.name.lowercase()}" }
                    )
                )
                showHolidaysDialog = false
            }
        )
    }

    if (showDowntimeDialog) {
        PlanDowntimeDialog(
            initialDateIso = selectedDate,
            editingItem = editingDowntime,
            movies = storeState.movies,
            books = storeState.books,
            onRequestAddMovie = { showDowntimeDialog = false; editingDowntime = null; showMovieDialog = true },
            onRequestAddBook = { showDowntimeDialog = false; editingDowntime = null; showBookDialog = true },
            onDismiss = { showDowntimeDialog = false; editingDowntime = null },
            onSave = { d ->
                val overlaps = MyDayStoreEngine.detectDowntimeOverlaps(storeState, d)
                if (overlaps.isNotEmpty()) {
                    pendingOverlapDowntime = d
                } else {
                    MyDayStoreEngine.upsertDowntime(storeState, d).onSuccess { next ->
                        onUpdateStore(next)
                        showDowntimeDialog = false; editingDowntime = null
                    }.onFailure { err ->
                        statusMessage = err.message ?: "Unable to save downtime."
                    }
                }
            }
        )
    }

    if (showMovieDialog) {
        AddMovieDialog(
            onDismiss = { showMovieDialog = false },
            onSave = { m ->
                MyDayStoreEngine.upsertMovie(storeState, m).onSuccess { next ->
                    onUpdateStore(next)
                    showMovieDialog = false
                }.onFailure { err ->
                    statusMessage = err.message ?: "Unable to save movie."
                }
            }
        )
    }

    if (showBookDialog) {
        AddBookDialog(
            onDismiss = { showBookDialog = false },
            onSave = { b ->
                MyDayStoreEngine.upsertBook(storeState, b).onSuccess { next ->
                    onUpdateStore(next)
                    showBookDialog = false
                }.onFailure { err ->
                    statusMessage = err.message ?: "Unable to save book."
                }
            }
        )
    }

    editingMovie?.let { movie ->
        EditMovieDialog(
            movie = movie,
            onDismiss = { editingMovie = null },
            onSave = { updated ->
                MyDayStoreEngine.upsertMovie(storeState, updated).onSuccess { next ->
                    onUpdateStore(next)
                    editingMovie = null
                }.onFailure { err ->
                    statusMessage = err.message ?: "Unable to update movie or show."
                }
            }
        )
    }

    editingBook?.let { book ->
        EditBookDialog(
            book = book,
            onDismiss = { editingBook = null },
            onSave = { updated ->
                MyDayStoreEngine.upsertBook(storeState, updated).onSuccess { next ->
                    onUpdateStore(next)
                    editingBook = null
                }.onFailure { err ->
                    statusMessage = err.message ?: "Unable to update book."
                }
            }
        )
    }

    deleteTaskCandidate?.let { t ->
        AlertDialog(
            shape = RoundedCornerShape(24.dp),
            containerColor = c.paper,
            titleContentColor = c.ink,
            textContentColor = c.mute,
            tonalElevation = 8.dp,
            onDismissRequest = { deleteTaskCandidate = null },
            title = { Text("Delete task", fontWeight = FontWeight.ExtraBold) },
            text = { Text("Remove \"${t.title}\" and cancel its reminders?") },
            confirmButton = {
                TextButton(onClick = {
                    deleteTaskCandidate = null
                    if (t.recurrence.type != RecurrenceType.NONE) {
                        pendingDeleteScopeTask = t
                    } else {
                        onUpdateStore(MyDayStoreEngine.deleteTask(storeState, t.id, t.timelineOccurrenceDateIso.ifBlank { t.dateIso }, EditScope.THIS_AND_FUTURE))
                    }
                }) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { deleteTaskCandidate = null }) { Text("Cancel") }
            }
        )
    }

    deleteMovieId?.let { id ->
        AlertDialog(
            shape = RoundedCornerShape(24.dp),
            containerColor = c.paper,
            titleContentColor = c.ink,
            textContentColor = c.mute,
            tonalElevation = 8.dp,
            onDismissRequest = { deleteMovieId = null },
            title = { Text("Delete movie or show", fontWeight = FontWeight.ExtraBold) },
            text = { Text("Linked downtime plans will preserve a title snapshot.") },
            confirmButton = {
                TextButton(onClick = {
                    onUpdateStore(MyDayStoreEngine.deleteMoviePreserveSnapshots(storeState, id))
                    deleteMovieId = null
                }) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { deleteMovieId = null }) { Text("Cancel") }
            }
        )
    }

    deleteBookId?.let { id ->
        AlertDialog(
            shape = RoundedCornerShape(24.dp),
            containerColor = c.paper,
            titleContentColor = c.ink,
            textContentColor = c.mute,
            tonalElevation = 8.dp,
            onDismissRequest = { deleteBookId = null },
            title = { Text("Delete book", fontWeight = FontWeight.ExtraBold) },
            text = { Text("Linked downtime plans will preserve a title snapshot.") },
            confirmButton = {
                TextButton(onClick = {
                    onUpdateStore(MyDayStoreEngine.deleteBookPreserveSnapshots(storeState, id))
                    deleteBookId = null
                }) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { deleteBookId = null }) { Text("Cancel") }
            }
        )
    }

    pendingScopeTask?.let { scopedTask ->
        AlertDialog(
            shape = RoundedCornerShape(26.dp),
            containerColor = c.paper,
            titleContentColor = c.ink,
            textContentColor = c.mute,
            tonalElevation = 10.dp,
            onDismissRequest = { pendingScopeTask = null },
            title = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Edit recurring task", fontWeight = FontWeight.ExtraBold, fontSize = 20.sp)
                    Text("Choose which part of the schedule to update.", color = c.mute, fontSize = 13.sp, fontWeight = FontWeight.Normal)
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(c.card).padding(horizontal = 12.dp, vertical = 10.dp)) {
                        Text("Selected occurrence · ${scopedTask.dateIso}", color = c.ink, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(c.card).clickable {
                            editingTask = scopedTask
                            taskEditScope = EditScope.THIS_OCCURRENCE
                            taskEditorStartTime = scopedTask.start
                            pendingScopeTask = null
                            showTaskEditor = true
                        }.padding(13.dp)) {
                            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text("This occurrence", color = c.ink, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                Text("Change only this scheduled task.", color = c.mute, fontSize = 12.sp)
                            }
                        }
                        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(c.card).clickable {
                            editingTask = scopedTask
                            taskEditScope = EditScope.THIS_AND_FUTURE
                            taskEditorStartTime = scopedTask.start
                            pendingScopeTask = null
                            showTaskEditor = true
                        }.padding(13.dp)) {
                            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text("This and future occurrences", color = c.ink, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                Text("Keep past occurrences unchanged.", color = c.mute, fontSize = 12.sp)
                            }
                        }
                        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(c.card).clickable {
                            editingTask = scopedTask
                            taskEditScope = EditScope.ENTIRE_SERIES
                            taskEditorStartTime = scopedTask.start
                            pendingScopeTask = null
                            showTaskEditor = true
                        }.padding(13.dp)) {
                            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text("Entire series", color = c.ink, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                Text("Apply changes to every occurrence.", color = c.mute, fontSize = 12.sp)
                            }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { pendingScopeTask = null }) { Text("Cancel", color = c.forest, fontWeight = FontWeight.SemiBold) }
            }
        )
    }

    pendingDeleteScopeTask?.let { scopedTask ->
        AlertDialog(
            shape = RoundedCornerShape(24.dp),
            containerColor = c.paper,
            titleContentColor = c.ink,
            textContentColor = c.mute,
            tonalElevation = 8.dp,
            onDismissRequest = { pendingDeleteScopeTask = null },
            title = { Text("Delete recurring task", fontWeight = FontWeight.ExtraBold) },
            text = { Text("Choose whether to delete this occurrence, this and future occurrences, or the entire series.") },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = {
                        onUpdateStore(MyDayStoreEngine.deleteTask(storeState, scopedTask.id, selectedDate, EditScope.THIS_AND_FUTURE))
                        pendingDeleteScopeTask = null
                    }) { Text("This and future") }
                    TextButton(onClick = {
                        onUpdateStore(MyDayStoreEngine.deleteTask(storeState, scopedTask.id, selectedDate, EditScope.ENTIRE_SERIES))
                        pendingDeleteScopeTask = null
                    }) { Text("Entire series") }
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    onUpdateStore(MyDayStoreEngine.deleteTask(storeState, scopedTask.id, selectedDate, EditScope.THIS_OCCURRENCE))
                    pendingDeleteScopeTask = null
                }) { Text("This occurrence") }
            }
        )
    }

    pendingOverlapDowntime?.let { overlapItem ->
        AlertDialog(
            shape = RoundedCornerShape(24.dp),
            containerColor = c.paper,
            titleContentColor = c.ink,
            textContentColor = c.mute,
            tonalElevation = 8.dp,
            onDismissRequest = { pendingOverlapDowntime = null },
            title = { Text("Overlapping downtime", fontWeight = FontWeight.ExtraBold) },
            text = { Text("Another downtime plan overlaps ${overlapItem.dateIso}. Save anyway?") },
            confirmButton = {
                TextButton(onClick = {
                    MyDayStoreEngine.upsertDowntime(storeState, overlapItem).onSuccess { next ->
                        onUpdateStore(next)
                        pendingOverlapDowntime = null
                        showDowntimeDialog = false; editingDowntime = null
                    }
                }) { Text("Save anyway") }
            },
            dismissButton = {
                TextButton(onClick = { pendingOverlapDowntime = null }) { Text("Cancel") }
            }
        )
    }
}