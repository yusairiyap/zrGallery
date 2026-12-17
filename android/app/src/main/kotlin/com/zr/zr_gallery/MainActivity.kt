package com.zr.zr_gallery

import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import io.flutter.embedding.android.FlutterFragmentActivity
import io.flutter.embedding.engine.FlutterEngine
import io.flutter.plugin.common.MethodChannel

// FlutterFragmentActivity (not FlutterActivity) is required by local_auth,
// which shows the fingerprint dialog for the vault.
class MainActivity : FlutterFragmentActivity() {
    // Set from Settings > High refresh rate. Off lets the screen fall back
    // to the system's own choice, which saves battery on 120 Hz panels.
    private var highRefresh = true

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        preferHighRefreshRate()
    }

    override fun onResume() {
        super.onResume()
        preferHighRefreshRate()
    }

    // Many phones and tablets keep apps at 60 Hz unless the app asks for more.
    // Pick the fastest display mode that keeps the current resolution, so
    // scrolling and animations run at 90/120/144 Hz where the screen supports it.
    private fun preferHighRefreshRate() {
        val disp = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            display
        } else {
            @Suppress("DEPRECATION")
            windowManager.defaultDisplay
        } ?: return
        val current = disp.mode
        val best = disp.supportedModes
            .filter {
                it.physicalWidth == current.physicalWidth &&
                    it.physicalHeight == current.physicalHeight
            }
            .maxByOrNull { it.refreshRate } ?: return
        val wanted = if (highRefresh) best.modeId else 0
        val params = window.attributes
        if (params.preferredDisplayModeId != wanted) {
            params.preferredDisplayModeId = wanted
            window.attributes = params
        }
    }

    override fun configureFlutterEngine(flutterEngine: FlutterEngine) {
        super.configureFlutterEngine(flutterEngine)
        // Keeps the screen awake while videos or slideshows play.
        MethodChannel(flutterEngine.dartExecutor.binaryMessenger, "com.zr.zr_gallery/screen")
            .setMethodCallHandler { call, result ->
                when (call.method) {
                    "keepOn" -> {
                        if (call.arguments == true) {
                            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                        } else {
                            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                        }
                        result.success(null)
                    }
                    "highRefresh" -> {
                        highRefresh = call.arguments == true
                        preferHighRefreshRate()
                        result.success(null)
                    }
                    else -> result.notImplemented()
                }
            }
    }
}
