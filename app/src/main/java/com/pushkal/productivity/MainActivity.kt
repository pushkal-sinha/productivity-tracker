package com.pushkal.productivity

import android.annotation.SuppressLint
import android.app.AlertDialog
import android.os.Bundle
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

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Keep Android system bars visually aligned with the original My Day web design.
        WindowCompat.setDecorFitsSystemWindows(window, true)
        window.statusBarColor = Color.rgb(251, 250, 245)
        window.navigationBarColor = Color.rgb(251, 250, 245)
        @Suppress("DEPRECATION")
        window.decorView.systemUiVisibility =
            android.view.View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or
            android.view.View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR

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
