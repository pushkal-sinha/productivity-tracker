package com.pushkal.productivity

import android.annotation.SuppressLint
import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import org.json.JSONObject
import org.json.JSONArray
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import android.app.AlertDialog
import android.os.Bundle
import android.content.Intent
import android.net.Uri
import android.webkit.JavascriptInterface
import android.view.WindowManager
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.EditText
import android.widget.Toast
import android.graphics.Color
import android.view.Window
import androidx.fragment.app.FragmentActivity
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.documentfile.provider.DocumentFile
import androidx.core.view.WindowCompat
import android.util.Base64
import android.util.Log
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

class MainActivity : FragmentActivity() {
    private lateinit var webView: WebView
    private var pendingSnapshot: String = ""
    private var pendingSheetMode: String = "import"
    private var setupPromptShown = false
    private val workbookPrefs by lazy { getSharedPreferences("workbook_sync", MODE_PRIVATE) }
    private val pickExistingSheet = 4101
    private val createNewSheet = 4102
    private lateinit var notificationPermissionLauncher: androidx.activity.result.ActivityResultLauncher<String>
    private var pendingNotificationPayload = ""
    private var notificationPermissionRequested = false
    private var needsUnlockAfterBackground = false

    private inner class AndroidBridge {
        @JavascriptInterface
        fun syncWithSheet(snapshot: String) {
            runOnUiThread {
                pendingSnapshot = snapshot
                val linked = workbookPrefs.getString("workbook_uri", null)
                if (linked.isNullOrBlank()) showWorkbookSetupDialog(snapshot)
                else syncLinkedWorkbook(Uri.parse(linked), snapshot)
            }
        }

        @JavascriptInterface
        fun createWorkbook(snapshot: String) {
            runOnUiThread {
                pendingSnapshot = snapshot
                pendingSheetMode = "create"
                createSpreadsheet()
            }
        }

        @JavascriptInterface
        fun connectWorkbook() {
            runOnUiThread {
                pendingSheetMode = "import"
                pickSpreadsheet()
            }
        }

        @JavascriptInterface
        fun syncWorkbook(snapshot: String) {
            runOnUiThread {
                pendingSnapshot = snapshot
                val linked = workbookPrefs.getString("workbook_uri", null)
                if (linked.isNullOrBlank()) showWorkbookSetupDialog(snapshot)
                else syncLinkedWorkbook(Uri.parse(linked), snapshot)
            }
        }

        @JavascriptInterface
        fun importFromSheet() {
            runOnUiThread {
                val linked = workbookPrefs.getString("workbook_uri", null)
                if (linked.isNullOrBlank()) showWorkbookSetupDialog("")
                else importLinkedWorkbook(Uri.parse(linked))
            }
        }

        @JavascriptInterface
        fun configureAppLock() {
            runOnUiThread { showAppLockConfiguration() }
        }

        @JavascriptInterface
        fun resetAppData() {
            runOnUiThread {
                AlertDialog.Builder(this@MainActivity)
                    .setTitle("Reset app data?")
                    .setMessage("This permanently deletes all tasks, habits, movies, books, plans, settings and the app lock from this device. This cannot be undone.")
                    .setNegativeButton("Cancel", null)
                    .setPositiveButton("Reset") { _, _ ->
                        scheduleNotificationsNow("{\"tasks\":[],\"settings\":{}}")
                        getSharedPreferences("myday", MODE_PRIVATE).edit().clear().apply()
                        getSharedPreferences("myday_notifications", MODE_PRIVATE).edit().clear().apply()
                        if (::webView.isInitialized) webView.evaluateJavascript("localStorage.clear();location.reload();", null)
                        Toast.makeText(this@MainActivity, "App data reset.", Toast.LENGTH_LONG).show()
                    }.show()
            }
        }

        @JavascriptInterface
        fun scheduleNotifications(payload: String) {
            runOnUiThread { requestNotificationPermissionAndSchedule(payload) }
        }

        @JavascriptInterface
        fun setDarkMode(dark: Boolean) {
            runOnUiThread { applySystemBarTheme(dark) }
        }

        @JavascriptInterface
        fun isSystemDark(): Boolean {
            return (resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) == android.content.res.Configuration.UI_MODE_NIGHT_YES
        }
    }

    private fun showWorkbookSetupDialog(snapshot: String) {
        pendingSnapshot = snapshot
        AlertDialog.Builder(this)
            .setTitle("Connect an Excel workbook")
            .setMessage("Create a new Productivity Tracker workbook or import an existing .xlsx file. You can also skip this and use the app normally. Workbook setup is available later in Settings.")
            .setPositiveButton("Create new workbook") { _, _ ->
                pendingSheetMode = "create"
                createSpreadsheet()
            }
            .setNeutralButton("Import existing workbook") { _, _ ->
                pendingSheetMode = "import"
                pickSpreadsheet()
            }
            .setNegativeButton("Not now") { _, _ ->
                workbookPrefs.edit().putBoolean("setup_prompt_completed", true).apply()
            }
            .setOnCancelListener {
                // Back button or outside tap simply closes the prompt; the app remains usable.
            }
            .show()
    }

    private fun maybePromptWorkbookSetup() {
        if (setupPromptShown || workbookPrefs.getBoolean("setup_prompt_completed", false)) return
        setupPromptShown = true
        webView.evaluateJavascript(
            "JSON.stringify({tasks:JSON.parse(localStorage.getItem('tasks')||'[]')})"
        ) { encoded ->
            val snapshot = runCatching {
                org.json.JSONTokener(encoded).nextValue() as String
            }.getOrDefault("""{"tasks":[]}""")
            showWorkbookSetupDialog(snapshot)
        }
    }

    private fun saveWorkbookLink(uri: Uri, baseline: JSONArray) {
        workbookPrefs.edit()
            .putString("workbook_uri", uri.toString())
            .putString("baseline_tasks", baseline.toString())
            .putBoolean("setup_prompt_completed", true)
            .apply()
    }

    private fun updateLocalTasks(tasks: JSONArray, message: String) {
        val quoted = JSONObject.quote(tasks.toString())
        webView.evaluateJavascript(
            "(function(v){localStorage.setItem('tasks',v);location.reload();})(JSON.parse($quoted));",
            null
        )
        Toast.makeText(this, message, Toast.LENGTH_LONG).show()
    }

    private fun syncLinkedWorkbook(uri: Uri, snapshot: String) {
        Thread {
            val result = runCatching {
                val baseline = workbookPrefs.getString("baseline_tasks", "[]") ?: "[]"
                SheetSync.sync(this, uri, snapshot, baseline)
            }
            runOnUiThread {
                result.onSuccess { tasks ->
                    saveWorkbookLink(uri, tasks)
                    updateLocalTasks(tasks, "Spreadsheet synced successfully.")
                }.onFailure {
                    Toast.makeText(this, it.message ?: "Spreadsheet sync failed.", Toast.LENGTH_LONG).show()
                }
            }
        }.start()
    }

    private fun importLinkedWorkbook(uri: Uri) {
        Thread {
            val result = runCatching {
                val baseline = JSONArray(workbookPrefs.getString("baseline_tasks", "[]") ?: "[]")
                SheetSync.readTasks(this, uri, baseline).also { tasks ->
                    SheetSync.write(this, uri, JSONObject().put("tasks", tasks).toString(), existingFile = true)
                }
            }
            runOnUiThread {
                result.onSuccess { tasks ->
                    saveWorkbookLink(uri, tasks)
                    updateLocalTasks(tasks, "Spreadsheet data imported.")
                }.onFailure {
                    Toast.makeText(this, it.message ?: "Spreadsheet import failed.", Toast.LENGTH_LONG).show()
                }
            }
        }.start()
    }

    private fun pickSpreadsheet() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
        }
        startActivityForResult(intent, pickExistingSheet)
    }

    private fun createSpreadsheet() {
        val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
            putExtra(Intent.EXTRA_TITLE, "Productivity Tracker.xlsx")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
        }
        startActivityForResult(intent, createNewSheet)
    }

    private fun applySystemBarTheme(dark: Boolean) {
        // Match the status bar to the app's card surface; keep the navigation bar on the page surface.
        window.statusBarColor = if (dark) Color.rgb(24, 40, 34) else Color.rgb(240, 239, 232)
        window.navigationBarColor = if (dark) Color.rgb(14, 26, 22) else Color.rgb(251, 250, 245)
        @Suppress("DEPRECATION")
        window.decorView.systemUiVisibility = if (dark) 0 else
            android.view.View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or
                android.view.View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != pickExistingSheet && requestCode != createNewSheet) return
        if (resultCode != RESULT_OK || data?.data == null) return
        val uri = data.data!!
        val grantedFlags = data.flags and (Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        runCatching { contentResolver.takePersistableUriPermission(uri, grantedFlags) }

        Thread {
            val result = runCatching {
                val workbookUri = uri

                val tasks = if (requestCode == createNewSheet) {
                    SheetSync.parseTasks(pendingSnapshot).also {
                        SheetSync.write(this, workbookUri, pendingSnapshot, existingFile = false)
                    }
                } else {
                    SheetSync.readTasks(this, workbookUri).also {
                        SheetSync.write(this, workbookUri, JSONObject().put("tasks", it).toString(), existingFile = true)
                    }
                }
                Pair(workbookUri, tasks to if (requestCode == createNewSheet) "Spreadsheet created and connected." else "Spreadsheet data imported.")
            }
            runOnUiThread {
                result.onSuccess { (workbookUri, resultData) ->
                    val (tasks, message) = resultData
                    saveWorkbookLink(workbookUri, tasks)
                    updateLocalTasks(tasks, message)
                }.onFailure {
                    Toast.makeText(this, it.message ?: "Spreadsheet setup failed.", Toast.LENGTH_LONG).show()
                }
            }
        }.start()
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Keep Android system bars visually aligned with the original My Day web design.
        WindowCompat.setDecorFitsSystemWindows(window, true)
        applySystemBarTheme(false)
        notificationPermissionLauncher = registerForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) { granted ->
            if (granted && pendingNotificationPayload.isNotBlank()) scheduleNotificationsNow(pendingNotificationPayload)
            else if (!granted) {
                scheduleNotificationsNow("{\"tasks\":[],\"settings\":{}}")
                Toast.makeText(this, "Allow notifications in Android settings to receive reminders.", Toast.LENGTH_LONG).show()
            }
        }

        if (isPinEnabled() && !requestUnlock()) {
            return
        }

        webView = WebView(this).apply {
            setBackgroundColor(Color.rgb(251, 250, 245))
            overScrollMode = WebView.OVER_SCROLL_NEVER
            isVerticalScrollBarEnabled = false
            isHorizontalScrollBarEnabled = false
            webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView?, url: String?) {
                    super.onPageFinished(view, url)
                    Log.i("ProductivityWebView", "Page loaded: " + url)
                    if (url?.startsWith("file:///android_asset/") == true) {
                        maybePromptWorkbookSetup()
                    }
                }
                override fun onReceivedError(view: WebView?, request: android.webkit.WebResourceRequest?, error: android.webkit.WebResourceError?) {
                    super.onReceivedError(view, request, error)
                    if (request?.isForMainFrame == true) {
                        val detail = "Unable to load app page: " + (error?.description ?: "unknown WebView error")
                        Log.e("ProductivityWebView", detail)
                        Toast.makeText(this@MainActivity, detail, Toast.LENGTH_LONG).show()
                    }
                }
            }
            webChromeClient = object : WebChromeClient() {
                override fun onConsoleMessage(message: android.webkit.ConsoleMessage): Boolean {
                    val detail = message.message() + " -- line " + message.lineNumber() + " (" + message.sourceId() + ")"
                    if (message.messageLevel() == android.webkit.ConsoleMessage.MessageLevel.ERROR) {
                        Log.e("ProductivityWebView", detail)
                        runOnUiThread {
                            Toast.makeText(this@MainActivity, "App script error: " + message.message().take(150), Toast.LENGTH_LONG).show()
                        }
                    } else {
                        Log.d("ProductivityWebView", detail)
                    }
                    return true
                }
            }
            addJavascriptInterface(AndroidBridge(), "AndroidBridge")
            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                allowFileAccess = true
                allowContentAccess = true
                cacheMode = WebSettings.LOAD_DEFAULT
                useWideViewPort = true
                loadWithOverviewMode = false
                builtInZoomControls = false
                displayZoomControls = false
                textZoom = 100
            }
        }
        setContentView(webView)
        webView.loadUrl("file:///android_asset/My%20Day.html")
    }

    @Deprecated("Deprecated in Android")
    override fun onBackPressed() {
        if (!::webView.isInitialized) { super.onBackPressed(); return }
        webView.evaluateJavascript("window.__androidBack ? window.__androidBack() : false") { result ->
            if (result != "true") super@MainActivity.onBackPressed()
        }
    }

    private fun showAppLockConfiguration() {
        if (isPinEnabled()) {
            val input = EditText(this).apply {
                hint = "Enter current PIN"
                inputType = android.text.InputType.TYPE_CLASS_NUMBER or android.text.InputType.TYPE_NUMBER_VARIATION_PASSWORD
            }
            AlertDialog.Builder(this).setTitle("Manage app lock")
                .setMessage("Enter your current PIN to change biometric settings or disable the lock.")
                .setView(input).setNegativeButton("Cancel", null).setNeutralButton("Biometric settings") { _, _ ->
                    if (verifyPin(input.text.toString())) showBiometricSettings()
                    else Toast.makeText(this, "Incorrect PIN.", Toast.LENGTH_SHORT).show()
                }.setPositiveButton("Disable lock") { _, _ ->
                    if (verifyPin(input.text.toString())) {
                        getSharedPreferences("myday", MODE_PRIVATE).edit().clear().apply()
                        Toast.makeText(this, "App lock disabled.", Toast.LENGTH_SHORT).show()
                    } else Toast.makeText(this, "Incorrect PIN.", Toast.LENGTH_SHORT).show()
                }.show()
            return
        }
        val input = EditText(this).apply {
            hint = "Create a 4–8 digit PIN"
            inputType = android.text.InputType.TYPE_CLASS_NUMBER or android.text.InputType.TYPE_NUMBER_VARIATION_PASSWORD
        }
        AlertDialog.Builder(this).setTitle("Set app lock").setMessage("Choose a 4–8 digit PIN.")
            .setView(input).setNegativeButton("Cancel", null).setPositiveButton("Continue") { _, _ ->
                val pin = input.text.toString()
                if (pin.length !in 4..8 || !pin.all(Char::isDigit)) {
                    Toast.makeText(this, "PIN must contain 4–8 digits.", Toast.LENGTH_LONG).show()
                } else confirmAndSavePin(pin)
            }.show()
    }

    private fun confirmAndSavePin(pin: String) {
        val confirm = EditText(this).apply {
            hint = "Re-enter PIN"
            inputType = android.text.InputType.TYPE_CLASS_NUMBER or android.text.InputType.TYPE_NUMBER_VARIATION_PASSWORD
        }
        AlertDialog.Builder(this).setTitle("Confirm app lock").setView(confirm)
            .setNegativeButton("Cancel", null).setPositiveButton("Enable") { _, _ ->
                if (confirm.text.toString() != pin) {
                    Toast.makeText(this, "PINs do not match.", Toast.LENGTH_LONG).show()
                } else {
                    val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
                    getSharedPreferences("myday", MODE_PRIVATE).edit()
                        .putString("pin_salt", Base64.encodeToString(salt, Base64.NO_WRAP))
                        .putString("pin_hash", derivePinHash(pin, salt)).apply()
                    Toast.makeText(this, "App lock enabled.", Toast.LENGTH_SHORT).show()
                    showBiometricSettings()
                }
            }.show()
    }

    private fun isBiometricAvailable(): Boolean =
        BiometricManager.from(this).canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG) == BiometricManager.BIOMETRIC_SUCCESS

    private fun isBiometricEnabled(): Boolean =
        getSharedPreferences("myday", MODE_PRIVATE).getBoolean("biometric_enabled", false)

    private fun showBiometricSettings() {
        val available = isBiometricAvailable()
        val checked = booleanArrayOf(isBiometricEnabled())
        AlertDialog.Builder(this).setTitle("Biometric unlock")
            .setMessage(if (available) "Use your fingerprint or supported biometric to unlock. Your PIN remains available as a fallback." else "Set up a strong biometric on this device to enable biometric unlock.")
            .setMultiChoiceItems(arrayOf("Enable biometric unlock"), checked) { _, _, value -> checked[0] = value }
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Save") { _, _ ->
                if (checked[0] && !available) Toast.makeText(this, "Biometrics are not enrolled or supported on this device.", Toast.LENGTH_LONG).show()
                else {
                    getSharedPreferences("myday", MODE_PRIVATE).edit().putBoolean("biometric_enabled", checked[0]).apply()
                    Toast.makeText(this, if (checked[0]) "Biometric unlock enabled." else "Biometric unlock disabled.", Toast.LENGTH_SHORT).show()
                }
            }.show()
    }

    private fun launchBiometric(onSuccess: () -> Unit, onFallback: () -> Unit) {
        if (!isBiometricEnabled() || !isBiometricAvailable()) { onFallback(); return }
        val prompt = BiometricPrompt(this, ContextCompat.getMainExecutor(this),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = onSuccess()
                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    if (errorCode != BiometricPrompt.ERROR_NEGATIVE_BUTTON && errorCode != BiometricPrompt.ERROR_USER_CANCELED && errorCode != BiometricPrompt.ERROR_CANCELED)
                        Toast.makeText(this@MainActivity, errString, Toast.LENGTH_SHORT).show()
                    onFallback()
                }
            })
        prompt.authenticate(BiometricPrompt.PromptInfo.Builder().setTitle("Unlock Productivity Tracker")
            .setSubtitle("Verify your identity to continue").setNegativeButtonText("Use PIN").build())
    }

    private fun requestNotificationPermissionAndSchedule(payload: String) {
        pendingNotificationPayload = payload
        val root = runCatching { JSONObject(payload) }.getOrNull() ?: return
        val tasks = root.optJSONArray("tasks") ?: JSONArray()
        val settings = root.optJSONObject("settings") ?: JSONObject()
        val hasTaskReminder = (0 until tasks.length()).any { index ->
            val task = tasks.optJSONObject(index) ?: return@any false
            task.optJSONArray("remind")?.length()?.let { it > 0 } == true &&
                if (task.optJSONArray("days")?.length()?.let { it > 0 } == true) settings.optBoolean("habitRem", true)
                else settings.optBoolean("taskRem", true)
        }
        val hasDailyReminder = settings.optString("daily", "").matches(Regex("\\d{2}:\\d{2}"))
        val events = root.optJSONArray("events") ?: JSONArray()
        val hasEventReminder = (0 until events.length()).any { index -> events.optJSONObject(index)?.optBoolean("notify", false) == true }
        if (!hasTaskReminder && !hasDailyReminder && !hasEventReminder) {
            scheduleNotificationsNow(payload)
            return
        }
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            if (!notificationPermissionRequested) {
                notificationPermissionRequested = true
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else scheduleNotificationsNow(payload)
        } else scheduleNotificationsNow(payload)
    }

    private fun scheduleNotificationsNow(payload: String) {
        val root = runCatching { JSONObject(payload) }.getOrNull() ?: return
        val tasks = root.optJSONArray("tasks") ?: JSONArray()
        val settings = root.optJSONObject("settings") ?: JSONObject()
        val taskReminders = settings.optBoolean("taskRem", true)
        val habitReminders = settings.optBoolean("habitRem", true)
        val dailyTime = settings.optString("daily", "")
        val alarm = getSystemService(ALARM_SERVICE) as AlarmManager
        val prefs = getSharedPreferences("myday_notifications", MODE_PRIVATE)
        prefs.getStringSet("request_ids", emptySet()).orEmpty().forEach { raw ->
            val requestId = raw.toIntOrNull() ?: return@forEach
            val intent = Intent(this, ReminderReceiver::class.java)
            val pending = PendingIntent.getBroadcast(this, requestId, intent, PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE)
            pending?.let { alarm.cancel(it); it.cancel() }
        }
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            prefs.edit().putStringSet("request_ids", emptySet()).apply()
            return
        }
        val newIds = mutableSetOf<String>()
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        fun schedule(title: String, triggerAt: Long, unique: String, body: String = "Your scheduled task is coming up.") {
            if (triggerAt <= System.currentTimeMillis() + 5_000L) return
            val requestId = (unique.hashCode() and 0x7fffffff).let { if (it == 0) 1 else it }
            val intent = Intent(this, ReminderReceiver::class.java).putExtra("title", title).putExtra("body", body)
            val pending = PendingIntent.getBroadcast(this, requestId, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            alarm.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pending)
            newIds += requestId.toString()
        }
        for (index in 0 until tasks.length()) {
            val task = tasks.optJSONObject(index) ?: continue
            val dateText = task.optString("date", "")
            val baseDate = runCatching { LocalDate.parse(dateText) }.getOrNull() ?: continue
            val days = task.optJSONArray("days") ?: JSONArray()
            val untilText = task.optString("until", "")
            val until = runCatching { LocalDate.parse(untilText) }.getOrNull()
            val done = task.optJSONArray("done") ?: JSONArray()
            val remind = task.optJSONArray("remind") ?: JSONArray()
            if (remind.length() == 0) continue
            val isHabit = days.length() > 0
            if (if (isHabit) !habitReminders else !taskReminders) continue
            for (offset in 0..30) {
                val date = today.plusDays(offset.toLong())
                if (date.isBefore(baseDate) || (until != null && date.isAfter(until))) continue
                val applies = if (isHabit) {
                    (0 until days.length()).any { days.optInt(it, -1) == date.dayOfWeek.value % 7 }
                } else date == baseDate
                if (!applies || (0 until done.length()).any { done.optString(it) == date.toString() }) continue
                val start = runCatching { LocalTime.parse(task.optString("start", "09:00")) }.getOrNull() ?: continue
                val title = task.optString("title", "Task").ifBlank { "Task reminder" }
                for (reminderIndex in 0 until remind.length()) {
                    val minutes = remind.optInt(reminderIndex, -1)
                    if (minutes < 0) continue
                    val fireAt = LocalDateTime.of(date, start).atZone(zone).toInstant().toEpochMilli() - minutes * 60_000L
                    schedule(title, fireAt, "${task.optString("id", index.toString())}|${date}|${minutes}")
                }
            }
        }
        val events = root.optJSONArray("events") ?: JSONArray()
        for (index in 0 until events.length()) {
            val event = events.optJSONObject(index) ?: continue
            if (!event.optBoolean("notify", false)) continue
            val dateText = event.optString("date", "")
            val originalDate = runCatching { LocalDate.parse(dateText) }.getOrNull() ?: continue
            val title = event.optString("name", "Special date").ifBlank { "Special date" }
            val type = event.optString("type", "Event")
            for (yearOffset in 0..1) {
                val year = today.year + yearOffset
                val monthLength = LocalDate.of(year, originalDate.monthValue, 1).lengthOfMonth()
                val day = minOf(originalDate.dayOfMonth, monthLength)
                val occurrence = runCatching { LocalDate.of(year, originalDate.monthValue, day) }.getOrNull() ?: continue
                if (occurrence.isBefore(today)) continue
                val eventTime = runCatching { LocalTime.parse(settings.optString("eventTime", "09:00")) }.getOrDefault(LocalTime.of(9, 0))
                val fireAt = LocalDateTime.of(occurrence, eventTime).atZone(zone).toInstant().toEpochMilli()
                schedule("$type: $title", fireAt, "special|${event.optString("id", index.toString())}|${occurrence}", "Today is $title's $type.")
            }
        }
        if (dailyTime.matches(Regex("\\d{2}:\\d{2}"))) {
            val time = runCatching { LocalTime.parse(dailyTime) }.getOrNull()
            if (time != null) for (offset in 0..7) {
                val date = today.plusDays(offset.toLong())
                schedule("Daily plan reminder", LocalDateTime.of(date, time).atZone(zone).toInstant().toEpochMilli(), "daily|${date}")
            }
        }
        prefs.edit().putStringSet("request_ids", newIds).apply()
    }

    private fun showUnlockAfterBackground() {
        if (!isPinEnabled() || !needsUnlockAfterBackground) return
        launchBiometric({ needsUnlockAfterBackground = false }, { showPinUnlockDialog(true) })
    }

    private fun showPinUnlockDialog(afterBackground: Boolean) {
        val input = EditText(this).apply {
            hint = "Enter PIN"
            inputType = android.text.InputType.TYPE_CLASS_NUMBER or android.text.InputType.TYPE_NUMBER_VARIATION_PASSWORD
        }
        AlertDialog.Builder(this).setTitle("Productivity Tracker is locked").setMessage("Enter your PIN to continue.")
            .setView(input).setCancelable(false).setPositiveButton("Unlock") { _, _ ->
                if (verifyPin(input.text.toString())) {
                    if (afterBackground) needsUnlockAfterBackground = false else openApp()
                } else { Toast.makeText(this, "Incorrect PIN.", Toast.LENGTH_SHORT).show(); showPinUnlockDialog(afterBackground) }
            }.setNegativeButton("Exit") { _, _ -> finish() }.show()
    }

    override fun onPause() {
        if (isPinEnabled()) needsUnlockAfterBackground = true
        super.onPause()
    }

    override fun onResume() {
        super.onResume()
        if (needsUnlockAfterBackground) showUnlockAfterBackground()
    }

    private fun isPinEnabled(): Boolean =
        getSharedPreferences("myday", MODE_PRIVATE).contains("pin_hash")

    private fun requestUnlock(): Boolean {
        launchBiometric({ openApp() }, { showPinUnlockDialog(false) })
        return false
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun openApp() {
        webView = WebView(this).apply {
            setBackgroundColor(Color.rgb(251, 250, 245))
            overScrollMode = WebView.OVER_SCROLL_NEVER
            isVerticalScrollBarEnabled = false
            isHorizontalScrollBarEnabled = false
            webViewClient = WebViewClient()
            webChromeClient = object : WebChromeClient() {
                override fun onConsoleMessage(message: android.webkit.ConsoleMessage): Boolean {
                    Log.e("ProductivityWebView", message.message() + " -- line " + message.lineNumber() + " (" + message.sourceId() + ")")
                    return true
                }
            }
            addJavascriptInterface(AndroidBridge(), "AndroidBridge")
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.allowFileAccess = true
            settings.allowContentAccess = true
            settings.useWideViewPort = true
            settings.textZoom = 100
        }
        setContentView(webView)
        webView.loadUrl("file:///android_asset/My%20Day.html")
    }

    private fun verifyPin(pin: String): Boolean {
        val prefs = getSharedPreferences("myday", MODE_PRIVATE)
        val saltText = prefs.getString("pin_salt", null) ?: return false
        val expected = prefs.getString("pin_hash", null) ?: return false
        return runCatching {
            val actual = derivePinHash(pin, Base64.decode(saltText, Base64.NO_WRAP))
            java.security.MessageDigest.isEqual(
                Base64.decode(expected, Base64.NO_WRAP),
                Base64.decode(actual, Base64.NO_WRAP)
            )
        }.getOrDefault(false)
    }

    private fun derivePinHash(pin: String, salt: ByteArray): String {
        val spec = PBEKeySpec(pin.toCharArray(), salt, 120_000, 256)
        return try {
            Base64.encodeToString(
                SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
                    .generateSecret(spec).encoded,
                Base64.NO_WRAP
            )
        } finally {
            spec.clearPassword()
        }
    }

    override fun onDestroy() {
        if (::webView.isInitialized) {
            webView.destroy()
        }
        super.onDestroy()
    }
}
