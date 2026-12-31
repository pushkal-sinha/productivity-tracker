package com.pushkal.productivity

import android.os.Bundle
import androidx.fragment.app.FragmentActivity
import androidx.activity.compose.setContent
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.pushkal.productivity.nativeapp.AppPalette
import com.pushkal.productivity.nativeapp.AppearanceMode
import com.pushkal.productivity.nativeapp.NativeProductivityApp
import com.pushkal.productivity.nativeapp.ProductivityDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking

class NativeActivity : FragmentActivity() {
    private fun applyImmersiveMode() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.navigationBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        applyImmersiveMode()

        // Read persisted appearance before the first Compose frame to prevent a light/dark flash.
        val (initialPalette, initialAppearance) = runBlocking(Dispatchers.IO) {
            val dao = ProductivityDatabase.get(applicationContext).productivityDao()
            val storedPalette = dao.getSetting("app_theme")?.value
            val storedAppearance = dao.getSetting("appearance_mode")?.value
            val palette = AppPalette.entries.firstOrNull { it.name.equals(storedPalette, true) } ?: AppPalette.FOREST
            val appearance = AppearanceMode.entries.firstOrNull { it.name.equals(storedAppearance, true) } ?: AppearanceMode.SYSTEM
            palette to appearance
        }

        setContent {
            NativeProductivityApp(applicationContext, initialPalette, initialAppearance)
        }
    }

    override fun onResume() {
        super.onResume()
        applyImmersiveMode()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) applyImmersiveMode()
    }
}
