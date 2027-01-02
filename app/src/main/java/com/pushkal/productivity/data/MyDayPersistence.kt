package com.pushkal.productivity.data

import android.content.Context
import android.net.Uri
import com.google.gson.Gson
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.work.ExistingWorkPolicy
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import androidx.work.CoroutineWorker
import com.pushkal.productivity.ui.model.AppPreferences
import com.pushkal.productivity.ui.model.EventItem
import com.pushkal.productivity.ui.model.HolidayItem
import com.pushkal.productivity.ui.model.MyDayStoreState
import com.pushkal.productivity.ui.model.StoreStatus
import com.pushkal.productivity.ui.model.TaskItem
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Duration
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.concurrent.TimeUnit

private val Context.myDayDataStore by preferencesDataStore(name = "my_day_store_prefs")

object MyDayPersistence {
    private val KEY_SNAPSHOT = stringPreferencesKey("snapshot_v2")
    private val gson = Gson()
    private val KEY_PREFS = stringPreferencesKey("prefs_v1")
    private val KEY_TASKS = stringPreferencesKey("tasks_v1")
    private val KEY_EVENTS = stringPreferencesKey("events_v1")
    private val KEY_HOLIDAYS = stringPreferencesKey("holidays_v1")

    suspend fun hasSavedData(context: Context): Boolean {
        val values = context.myDayDataStore.data.first()
        return values[KEY_SNAPSHOT] != null || values[KEY_TASKS] != null ||
            values[KEY_EVENTS] != null || values[KEY_HOLIDAYS] != null || values[KEY_PREFS] != null
    }

    suspend fun loadState(context: Context): Result<MyDayStoreState> = runCatching {
        val prefsMap = context.myDayDataStore.data.first()
        val snapshot = prefsMap[KEY_SNAPSHOT]
        if (!snapshot.isNullOrBlank()) {
            val restored = gson.fromJson(snapshot, MyDayStoreState::class.java)
            val storedPreferences = restored.preferences ?: AppPreferences()
            val preferenceJson = gson.fromJson(snapshot, com.google.gson.JsonObject::class.java)
                ?.getAsJsonObject("preferences")
            val restoredPreferences = if (preferenceJson?.has("lightThemeIndex") != true ||
                preferenceJson.has("darkThemeIndex") != true) {
                storedPreferences.copy(
                    lightThemeIndex = storedPreferences.themeIndex,
                    darkThemeIndex = storedPreferences.themeIndex
                )
            } else storedPreferences
            return@runCatching restored.copy(
                dayNotes = restored.dayNotes.orEmpty(),
                status = StoreStatus.READY,
                errorMessage = null,
                tasks = restored.tasks.orEmpty().map { task ->
                    task.copy(
                        subtasks = task.subtasks.orEmpty(),
                        completedSubtaskIndexes = task.completedSubtaskIndexes.orEmpty()
                    )
                },
                goals = restored.goals.orEmpty().map { goal ->
                    goal.copy(linkedTaskIds = goal.linkedTaskIds.orEmpty())
                },
                focusSessions = restored.focusSessions.orEmpty(),
                preferences = restoredPreferences.copy(customCategories = restoredPreferences.customCategories.orEmpty(), dayStartTime = restoredPreferences.dayStartTime?.takeIf { runCatching { java.time.LocalTime.parse(it) }.isSuccess } ?: "00:00", dayEndTime = restoredPreferences.dayEndTime?.takeIf { runCatching { java.time.LocalTime.parse(it) }.isSuccess } ?: "23:59")
            )
        }
        val rawPrefs = prefsMap[KEY_PREFS]
        val appPrefs = if (rawPrefs.isNullOrBlank()) {
            AppPreferences()
        } else {
            val parts = rawPrefs.split("|")
            AppPreferences(
                themeIndex = parts.getOrNull(0)?.toIntOrNull() ?: 1,
                lightThemeIndex = parts.getOrNull(9)?.toIntOrNull() ?: parts.getOrNull(0)?.toIntOrNull() ?: 1,
                darkThemeIndex = parts.getOrNull(10)?.toIntOrNull() ?: parts.getOrNull(0)?.toIntOrNull() ?: 1,
                dayStartTime = parts.getOrNull(11) ?: "00:00",
                dayEndTime = parts.getOrNull(12) ?: "23:59",
                colourMode = parts.getOrNull(1) ?: "light",
                userName = parts.getOrNull(2) ?: "Pushkal",
                regionCode = parts.getOrNull(3) ?: "IN",
                use24HourClock = parts.getOrNull(4)?.toBoolean() ?: true,
                notificationsExplanationShown = parts.getOrNull(5)?.toBoolean() ?: false,
                notificationsPermissionGranted = parts.getOrNull(6)?.toBoolean() ?: false,
                appLockEnabled = parts.getOrNull(7)?.toBoolean() ?: false,
                biometricAuthEnabled = parts.getOrNull(8)?.toBoolean() ?: true
            )
        }
        val tasks = prefsMap[KEY_TASKS].orEmpty()
            .lineSequence()
            .filter { it.isNotBlank() }
            .mapNotNull { line ->
                val p = line.split("\t")
                if (p.size < 7) null else TaskItem(
                    id = p[0],
                    title = p[1],
                    dateIso = p[2],
                    start = p[3],
                    end = p[4],
                    durationLabel = "30 min",
                    category = p[5],
                    isDone = p[6].toBoolean(),
                    reminderEnabled = p.getOrNull(7)?.toBoolean() ?: false,
                    reminderLabel = p.getOrNull(8) ?: "Off"
                )
            }.toList()

        val events = prefsMap[KEY_EVENTS].orEmpty()
            .lineSequence()
            .filter { it.isNotBlank() }
            .mapNotNull { line ->
                val p = line.split("\t")
                if (p.size < 4) null else EventItem(
                    id = p[0],
                    kind = p[1],
                    name = p[2],
                    dateIso = p[3],
                    reminderEnabled = p.getOrNull(4)?.toBoolean() ?: true,
                    reminderTime24 = p.getOrNull(5) ?: "09:00"
                )
            }.toList()

        val holidays = prefsMap[KEY_HOLIDAYS].orEmpty()
            .lineSequence()
            .filter { it.isNotBlank() }
            .mapNotNull { line ->
                val p = line.split("\t")
                if (p.size < 3) null else HolidayItem(
                    dateIso = p[0],
                    name = p[1],
                    kind = p[2],
                    regionCode = p.getOrNull(3) ?: appPrefs.regionCode,
                    source = p.getOrNull(4) ?: "PERSONAL"
                )
            }.toList()

        MyDayStoreState(
            status = StoreStatus.READY,
            preferences = appPrefs,
            tasks = tasks,
            events = events,
            holidays = holidays
        )
    }

    suspend fun saveState(context: Context, state: MyDayStoreState) {
        val p = state.preferences
        val prefsEncoded = listOf(
            p.themeIndex,
            p.colourMode,
            p.userName.replace("|", " "),
            p.regionCode,
            p.use24HourClock,
            p.notificationsExplanationShown,
            p.notificationsPermissionGranted,
            p.appLockEnabled,
            p.biometricAuthEnabled,
            p.lightThemeIndex,
            p.darkThemeIndex,
            p.dayStartTime,
            p.dayEndTime
        ).joinToString("|")

        val tasksEncoded = state.tasks.joinToString("\n") { t ->
            listOf(
                t.id,
                t.title.replace("\t", " "),
                t.dateIso,
                t.start,
                t.end,
                t.category,
                t.isDone,
                t.reminderEnabled,
                t.reminderLabel
            ).joinToString("\t")
        }
        val eventsEncoded = state.events.joinToString("\n") { ev ->
            listOf(ev.id, ev.kind, ev.name.replace("\t", " "), ev.dateIso, ev.reminderEnabled, ev.reminderTime24).joinToString("\t")
        }
        val holidaysEncoded = state.holidays.joinToString("\n") { h ->
            listOf(h.dateIso, h.name.replace("\t", " "), h.kind, h.regionCode, h.source).joinToString("\t")
        }

        context.myDayDataStore.edit { store ->
            store[KEY_SNAPSHOT] = gson.toJson(state)
            store[KEY_PREFS] = prefsEncoded
            store[KEY_TASKS] = tasksEncoded
            store[KEY_EVENTS] = eventsEncoded
            store[KEY_HOLIDAYS] = holidaysEncoded
        }
    }

    fun scheduleWorkbookAutoSync(context: Context, enabled: Boolean, uriString: String?) {
        val manager = WorkManager.getInstance(context.applicationContext)
        if (!enabled || uriString.isNullOrBlank()) {
            manager.cancelUniqueWork("my_day_workbook_auto_sync")
            return
        }
        val request = PeriodicWorkRequestBuilder<WorkbookAutoSyncWorker>(15, TimeUnit.MINUTES)
            .setInputData(androidx.work.workDataOf("workbook_uri" to uriString))
            .build()
        manager.enqueueUniquePeriodicWork(
            "my_day_workbook_auto_sync",
            ExistingPeriodicWorkPolicy.UPDATE,
            request
        )
    }

    fun syncWorkbookNow(context: Context, uriString: String?) {
        if (uriString.isNullOrBlank()) return
        val request = OneTimeWorkRequestBuilder<WorkbookAutoSyncWorker>()
            .setInputData(androidx.work.workDataOf("workbook_uri" to uriString))
            .build()
        WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
            "my_day_workbook_sync_now",
            ExistingWorkPolicy.REPLACE,
            request
        )
    }

    fun syncReminders(context: Context, state: MyDayStoreState) {
        runCatching {
            val appCtx = context.applicationContext
            val wm = WorkManager.getInstance(appCtx)
            val entries = MyDayStoreEngine.buildReminderSchedules(state, ZoneId.systemDefault().id)
            wm.cancelAllWorkByTag("my_day_reminder")
            val now = LocalDateTime.now()
            entries.forEach { entry ->
                val target = runCatching { LocalDateTime.parse(entry.triggerIso) }.getOrNull() ?: return@forEach
                if (!target.isAfter(now)) return@forEach
                val delayMs = Duration.between(now, target).toMillis()
                val title = when (entry.ownerType) {
                    "TASK" -> state.tasks.find { it.id == entry.ownerId }?.title
                    "EVENT" -> state.events.find { it.id == entry.ownerId }?.name
                    else -> null
                } ?: "Reminder"
                val req = OneTimeWorkRequestBuilder<ReminderWorker>()
                    .setInputData(androidx.work.workDataOf("title" to title))
                    .addTag("my_day_reminder")
                    .setInitialDelay(delayMs, TimeUnit.MILLISECONDS)
                    .build()
                wm.enqueueUniqueWork(entry.id, ExistingWorkPolicy.REPLACE, req)
            }
        }
    }
}

class ReminderWorker(
    applicationContext: Context,
    params: WorkerParameters
) : Worker(applicationContext, params) {
    override fun doWork(): Result {
        val title = inputData.getString("title") ?: return Result.success()
        if (android.os.Build.VERSION.SDK_INT >= 33 &&
            androidx.core.content.ContextCompat.checkSelfPermission(applicationContext, android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) return Result.success()
        val manager = applicationContext.getSystemService(android.app.NotificationManager::class.java)
        val channel = "my_day_reminders"
        manager.createNotificationChannel(android.app.NotificationChannel(channel, "Reminders", android.app.NotificationManager.IMPORTANCE_DEFAULT))
        val intent = android.content.Intent(applicationContext, com.pushkal.productivity.MainActivity::class.java)
            .addFlags(android.content.Intent.FLAG_ACTIVITY_CLEAR_TOP or android.content.Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val pending = android.app.PendingIntent.getActivity(applicationContext, id.hashCode(), intent, android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE)
        val notification = androidx.core.app.NotificationCompat.Builder(applicationContext, channel)
            .setSmallIcon(android.R.drawable.ic_popup_reminder).setContentTitle(title)
            .setContentText("Scheduled reminder").setContentIntent(pending).setAutoCancel(true).build()
        manager.notify(id.hashCode(), notification)
        return Result.success()
    }
}

class WorkbookAutoSyncWorker(
    applicationContext: Context,
    params: WorkerParameters
) : CoroutineWorker(applicationContext, params) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val uriString = inputData.getString("workbook_uri") ?: return@withContext Result.failure()
        val state = MyDayPersistence.loadState(applicationContext).getOrElse {
            return@withContext if (runAttemptCount < 3) Result.retry() else Result.failure()
        }
        val syncedAt = MyDayStoreEngine.nowIso()
        val exportedQueueIds = state.syncQueue.map { it.id }.toSet()
        val exportState = state.copy(syncQueue = emptyList(), lastWorkbookSyncIso = syncedAt)
        val writeResult = WorkbookSyncManager.writeWorkbookToUri(
            applicationContext,
            Uri.parse(uriString),
            exportState
        )
        if (writeResult.isFailure) {
            return@withContext if (runAttemptCount < 5) Result.retry() else Result.failure()
        }
        // Never overwrite newer app edits with the snapshot that was being exported.
        val latestState = MyDayPersistence.loadState(applicationContext).getOrElse {
            return@withContext Result.retry()
        }
        val reconciled = latestState.copy(
            syncQueue = latestState.syncQueue.filterNot { it.id in exportedQueueIds },
            lastWorkbookSyncIso = syncedAt
        )
        MyDayPersistence.saveState(applicationContext, reconciled)
        Result.success()
    }
}
