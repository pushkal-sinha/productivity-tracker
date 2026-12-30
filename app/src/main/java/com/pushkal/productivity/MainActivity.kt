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
import androidx.activity.ComponentActivity
import androidx.documentfile.provider.DocumentFile
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import android.util.Base64
import android.util.Log
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

class MainActivity : ComponentActivity() {
    private lateinit var webView: WebView
    private lateinit var systemBarTop: android.view.View
    private lateinit var systemBarBottom: android.view.View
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

    private fun applyImmersiveFullscreen() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) applyImmersiveFullscreen()
    }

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
        // Read the active planner palette so the setup dialog follows the selected theme.
        webView.evaluateJavascript("""(function(){var c=getComputedStyle(document.documentElement), canvas=document.createElement('canvas'), ctx=canvas.getContext('2d');return JSON.stringify(['--card','--ink','--mute','--second','--paper','--lime','--on'].map(k=>{ctx.clearRect(0,0,1,1);ctx.fillStyle=c.getPropertyValue(k).trim();ctx.fillRect(0,0,1,1);let p=ctx.getImageData(0,0,1,1).data;return '#'+[p[0],p[1],p[2]].map(v=>v.toString(16).padStart(2,'0')).join('')}))})()""") { encoded ->
            val colors = runCatching {
                val json = org.json.JSONArray(org.json.JSONTokener(encoded).nextValue() as String)
                (0 until json.length()).map { android.graphics.Color.parseColor(json.getString(it)) }
            }.getOrElse { listOf(Color.WHITE, Color.rgb(24,40,34), Color.DKGRAY, Color.rgb(35,110,80), Color.WHITE, Color.rgb(201,241,88), Color.BLACK) }
            val density = resources.displayMetrics.density
            fun dp(v: Int) = (v * density + 0.5f).toInt()
            fun rounded(color: Int, radius: Int) = android.graphics.drawable.GradientDrawable().apply {
                setColor(color); cornerRadius = dp(radius).toFloat()
            }
            val dialog = android.app.Dialog(this)
            val panel = android.widget.LinearLayout(this).apply {
                orientation = android.widget.LinearLayout.VERTICAL
                setPadding(dp(16), dp(16), dp(16), dp(10))
                background = rounded(colors[0], 28)
            }
            fun label(value: String, size: Float, color: Int, bold: Boolean = false) =
                android.widget.TextView(this).apply {
                    text = value; textSize = size; setTextColor(color)
                    if (bold) typeface = android.graphics.Typeface.DEFAULT_BOLD
                }
            fun add(view: android.view.View, top: Int) {
                panel.addView(view, android.widget.LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(top) })
            }
            add(label("PRODUCTIVITY TRACKER", 10f, colors[3], true), 0)
            add(label("Set up your workbook", 20f, colors[1], true), 8)
            add(label("Choose where to save your planner data. You can also connect a workbook later in Settings.", 13f, colors[2]), 5)
            fun option(title: String, description: String, create: Boolean) {
                val item = android.widget.LinearLayout(this).apply {
                    orientation = android.widget.LinearLayout.VERTICAL
                    setPadding(dp(12), dp(8), dp(12), dp(8))
                    background = rounded(colors[4], 12).apply { setStroke(dp(1), colors[3]) }
                    isClickable = true; isFocusable = true
                    setOnClickListener {
                        dialog.dismiss()
                        pendingSheetMode = if (create) "create" else "import"
                        if (create) createSpreadsheet() else pickSpreadsheet()
                    }
                }
                item.addView(label(title, 16f, colors[1], true))
                item.addView(label(description, 13f, colors[2]), android.widget.LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(4) })
                add(item, 7)
            }
            option("Create a new workbook", "Start with a new Excel file", true)
            option("Connect an existing workbook", "Import an existing .xlsx file", false)
            val later = label("Not now", 14f, colors[3], true).apply {
                gravity = android.view.Gravity.CENTER
                setPadding(0, dp(6), 0, dp(3))
                setOnClickListener {
                    workbookPrefs.edit().putBoolean("setup_prompt_completed", true).apply()
                    dialog.dismiss()
                }
            }
            add(later, 3)
            dialog.setContentView(panel)
            dialog.window?.apply {
                setBackgroundDrawableResource(android.R.color.transparent)
                setLayout((resources.displayMetrics.widthPixels - dp(40)).coerceAtMost(dp(420)), android.view.WindowManager.LayoutParams.WRAP_CONTENT)
                setDimAmount(0.55f)
            }
            dialog.show()
        }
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
        // Update the mounted React state directly. Reloading the WebView briefly paints
        // its default light background before the saved appearance preferences initialise.
        webView.evaluateJavascript(
            "(function(v){localStorage.setItem('tasks',v);var data=JSON.parse(v);if(typeof window.__applySyncedTasks==='function'){window.__applySyncedTasks(data);}else{location.reload();}})($quoted);",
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
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).apply {
            addFlags(
                Intent.FLAG_GRANT_READ_URI_PERMISSION or
                    Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
                    Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION or
                    Intent.FLAG_GRANT_PREFIX_URI_PERMISSION
            )
        }
        startActivityForResult(intent, createNewSheet)
    }

    private fun applySystemBarTheme(dark: Boolean) {
        val status = if (dark) Color.rgb(24, 40, 34) else Color.rgb(240, 239, 232)
        val navigation = if (dark) Color.rgb(14, 26, 22) else Color.rgb(251, 250, 245)
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT
        if (Build.VERSION.SDK_INT >= 29) {
            window.isStatusBarContrastEnforced = false
            window.isNavigationBarContrastEnforced = false
        }
        if (::systemBarTop.isInitialized) systemBarTop.setBackgroundColor(status)
        if (::systemBarBottom.isInitialized) systemBarBottom.setBackgroundColor(navigation)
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
                val workbookUri = if (requestCode == createNewSheet) {
                    val folder = DocumentFile.fromTreeUri(this, uri)
                        ?: error("The selected folder is not available.")
                    require(folder.isDirectory) { "Choose a folder for the new workbook." }
                    require(folder.findFile("Productivity Tracker.xlsx") == null) {
                        "A Productivity Tracker.xlsx already exists in this folder. Import it or choose another folder."
                    }
                    folder.createFile(
                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                        "Productivity Tracker.xlsx"
                    )?.uri ?: error("Could not create the workbook in the selected folder.")
                } else uri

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
        WindowCompat.setDecorFitsSystemWindows(window, false)
        applySystemBarTheme(false)
        applyImmersiveFullscreen()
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
                    maybePromptWorkbookSetup()
                }
            }
            webChromeClient = object : WebChromeClient() {
                override fun onConsoleMessage(message: android.webkit.ConsoleMessage): Boolean {
                    Log.e("ProductivityWebView", message.message() + " -- line " + message.lineNumber() + " (" + message.sourceId() + ")")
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
        // Draw behind system bars, while keeping interactive WebView content inside safe areas.
        val root = android.widget.LinearLayout(this).apply {
            orientation = android.widget.LinearLayout.VERTICAL
        }
        systemBarTop = android.view.View(this).apply {
            setBackgroundColor(Color.rgb(240, 239, 232))
            importantForAccessibility = android.view.View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        systemBarBottom = android.view.View(this).apply {
            setBackgroundColor(Color.rgb(251, 250, 245))
            importantForAccessibility = android.view.View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        root.addView(systemBarTop, android.widget.LinearLayout.LayoutParams(-1, 0))
        root.addView(webView, android.widget.LinearLayout.LayoutParams(-1, 0, 1f))
        root.addView(systemBarBottom, android.widget.LinearLayout.LayoutParams(-1, 0))
        androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(root) { _, insets ->
            val bars = insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.systemBars() or
                androidx.core.view.WindowInsetsCompat.Type.displayCutout())
            systemBarTop.layoutParams = systemBarTop.layoutParams.apply { height = bars.top }
            systemBarBottom.layoutParams = systemBarBottom.layoutParams.apply { height = bars.bottom }
            root.setPadding(bars.left, 0, bars.right, 0)
            insets
        }
        setContentView(root)
        androidx.core.view.ViewCompat.requestApplyInsets(root)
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
            AlertDialog.Builder(this).setTitle("Disable app lock").setMessage("Enter your current PIN to disable the app lock.")
                .setView(input).setNegativeButton("Cancel", null).setPositiveButton("Disable") { _, _ ->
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
                }
            }.show()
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
        val input = EditText(this).apply {
            hint = "Enter PIN"
            inputType = android.text.InputType.TYPE_CLASS_NUMBER or android.text.InputType.TYPE_NUMBER_VARIATION_PASSWORD
        }
        AlertDialog.Builder(this).setTitle("My Day is locked").setMessage("Enter your PIN to continue.")
            .setView(input).setCancelable(false).setPositiveButton("Unlock") { _, _ ->
                if (verifyPin(input.text.toString())) needsUnlockAfterBackground = false
                else { Toast.makeText(this, "Incorrect PIN.", Toast.LENGTH_SHORT).show(); showUnlockAfterBackground() }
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
        val input = EditText(this).apply {
            hint = "Enter PIN"
            inputType = android.text.InputType.TYPE_CLASS_NUMBER or
                android.text.InputType.TYPE_NUMBER_VARIATION_PASSWORD
        }
        AlertDialog.Builder(this)
            .setTitle("My Day is locked")
            .setMessage("Enter your security PIN to continue.")
            .setView(input)
            .setCancelable(false)
            .setPositiveButton("Unlock") { _, _ ->
                if (verifyPin(input.text.toString())) {
                    openApp()
                } else {
                    Toast.makeText(this, "Incorrect PIN", Toast.LENGTH_SHORT).show()
                    requestUnlock()
                }
            }
            .setNegativeButton("Exit") { _, _ -> finish() }
            .show()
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
