package com.pushkal.productivity

import android.annotation.SuppressLint
import android.app.AlertDialog
import android.os.Bundle
import android.content.Intent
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
import androidx.core.view.WindowCompat
import android.util.Base64
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

class MainActivity : ComponentActivity() {
    private lateinit var webView: WebView
    private var pendingSnapshot: String = ""
    private var pendingSheetMode: String = "export"
    private val pickExistingSheet = 4101
    private val createNewSheet = 4102

    private inner class AndroidBridge {
        @JavascriptInterface
        fun syncWithSheet(snapshot: String) {
            runOnUiThread {
                pendingSnapshot = snapshot
                AlertDialog.Builder(this@MainActivity)
                    .setTitle("Spreadsheet sync")
                    .setItems(arrayOf(
                        "Update an existing spreadsheet",
                        "Create a new spreadsheet",
                        "Import from a spreadsheet"
                    )) { _, choice ->
                        when (choice) {
                            0 -> { pendingSheetMode = "export"; pickSpreadsheet() }
                            1 -> { pendingSheetMode = "export"; createSpreadsheet() }
                            2 -> { pendingSheetMode = "import"; pickSpreadsheet() }
                        }
                    }
                    .setNegativeButton("Cancel", null)
                    .show()
            }
        }

        @JavascriptInterface
        fun setDarkMode(dark: Boolean) {
            runOnUiThread { applySystemBarTheme(dark) }
        }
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
        if (resultCode != RESULT_OK || data?.data == null) return
        val uri = data.data!!
        runCatching {
            contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            )
        }
        Thread {
            val result = runCatching {
                if (pendingSheetMode == "import" && requestCode == pickExistingSheet) {
                    val json = SheetSync.read(this, uri)
                    runOnUiThread {
                        val quoted = org.json.JSONObject.quote(json)
                        webView.evaluateJavascript(
                            "(function(d){localStorage.setItem('tasks',JSON.stringify(d.tasks||[]));localStorage.setItem('lz-library',JSON.stringify(d.library||{movies:[],books:[]}));localStorage.setItem('lz-downtime',JSON.stringify(d.downtime||[]));localStorage.setItem('lz-autolog',JSON.stringify(d.autoLog||[]));location.reload();})(JSON.parse($quoted));",
                            null
                        )
                        Toast.makeText(this, "Spreadsheet data imported.", Toast.LENGTH_LONG).show()
                    }
                } else {
                    SheetSync.write(this, uri, pendingSnapshot, existingFile = requestCode == pickExistingSheet)
                    runOnUiThread {
                        Toast.makeText(this, "Spreadsheet synced successfully.", Toast.LENGTH_LONG).show()
                    }
                }
            }
            if (result.isFailure) runOnUiThread {
                Toast.makeText(this, result.exceptionOrNull()?.message ?: "Spreadsheet sync failed.", Toast.LENGTH_LONG).show()
            }
        }.start()
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Keep Android system bars visually aligned with the original My Day web design.
        WindowCompat.setDecorFitsSystemWindows(window, true)
        applySystemBarTheme(false)

        if (isPinEnabled() && !requestUnlock()) {
            return
        }

        webView = WebView(this).apply {
            setBackgroundColor(Color.rgb(251, 250, 245))
            overScrollMode = WebView.OVER_SCROLL_NEVER
            isVerticalScrollBarEnabled = false
            isHorizontalScrollBarEnabled = false
            webViewClient = WebViewClient()
            webChromeClient = WebChromeClient()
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
            webChromeClient = WebChromeClient()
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
