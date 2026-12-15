package com.halvopad.app.ui

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import android.widget.TextView
import com.halvopad.app.HalvopadApp
import com.halvopad.app.R
import com.halvopad.app.core.GestureConfig
import com.halvopad.app.core.GestureEngine
import com.halvopad.app.core.GestureFeedback
import com.halvopad.app.core.LinkPhase
import com.halvopad.app.core.LinkState

/**
 * The main screen: the touchpad, full screen and portrait, with a small top bar
 * (connection dot and status, settings, close). Touches on the top bar are not mouse input.
 */
class TouchpadActivity : Activity() {

    private val app get() = application as HalvopadApp

    private lateinit var pad: TouchpadView
    private lateinit var topBar: View
    private lateinit var statusText: TextView
    private lateinit var engine: GestureEngine
    private lateinit var haptics: Haptics
    private val dot = GradientDrawable().apply { shape = GradientDrawable.OVAL }

    private var lastPhase: LinkPhase? = null
    private var askedForPermission = false

    private val stateListener: (LinkState) -> Unit = { onLinkState(it) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        window.attributes = window.attributes.apply {
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
        setContentView(R.layout.activity_touchpad)

        pad = findViewById(R.id.pad)
        topBar = findViewById(R.id.top_bar)
        statusText = findViewById(R.id.status_text)
        findViewById<View>(R.id.status_dot).background = dot

        haptics = Haptics(this)
        engine = GestureEngine(
            sink = app.mouse,
            config = GestureConfig.from(app.settings.load(), resources.displayMetrics.density),
            feedback = ::onFeedback,
        )
        pad.engine = engine

        statusText.setOnClickListener { open(ConnectActivity::class.java) }
        findViewById<View>(R.id.status_dot).setOnClickListener { open(ConnectActivity::class.java) }
        findViewById<View>(R.id.settings_button).setOnClickListener { open(SettingsActivity::class.java) }
        findViewById<View>(R.id.close_button).setOnClickListener {
            AppLog.i("Close tapped")
            finish()
        }

        // Keep the top bar clear of a camera cutout.
        findViewById<View>(R.id.root).setOnApplyWindowInsetsListener { _, insets ->
            topBar.setPadding(topBar.paddingLeft, cutoutTop(insets), topBar.paddingRight, 0)
            insets
        }

        askedForPermission = savedInstanceState?.getBoolean(KEY_ASKED) ?: false
    }

    override fun onStart() {
        super.onStart()
        app.mouse.addListener(stateListener)
        applySettings()
        lastPhase = app.mouse.state.phase
        onLinkState(app.mouse.state)
        askForPermissionsOnce()
        if (!app.settings.helpShown) showPairingHelp()
    }

    override fun onResume() {
        super.onResume()
        enterImmersive()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) enterImmersive() else engine.reset() // G13
    }

    override fun onPause() {
        // G13: the screen is leaving the foreground. Release every held button now, while the
        // connection is still there.
        engine.reset()
        super.onPause()
    }

    override fun onStop() {
        app.mouse.removeListener(stateListener)
        super.onStop()
    }

    override fun onDestroy() {
        if (isFinishing) {
            AppLog.i("Halvopad closed")
            app.mouse.stop()
        }
        super.onDestroy()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(KEY_ASKED, askedForPermission)
    }

    // ---- settings and feedback ---------------------------------------------------------------

    /** Settings may have changed on the Settings screen: apply them at once. */
    private fun applySettings() {
        val s = app.settings.load()
        engine.config = GestureConfig.from(s, resources.displayMetrics.density)
        pad.stripPercent = s.stripPercent
        haptics.enabled = s.vibration
    }

    private fun onFeedback(f: GestureFeedback) {
        when (f) {
            is GestureFeedback.Pressed -> haptics.click()
            is GestureFeedback.Buttons -> pad.heldButtons = f.held
            is GestureFeedback.Scrolling -> pad.scrolling = f.active
        }
    }

    // ---- connection --------------------------------------------------------------------------

    private fun onLinkState(s: LinkState) {
        // G14: the connection dropped. Reset so no button is down after reconnecting.
        if (lastPhase == LinkPhase.CONNECTED && s.phase != LinkPhase.CONNECTED) {
            engine.reset()
            AppLog.i("Connection dropped: every button released")
        }
        lastPhase = s.phase

        val name = s.pc?.name ?: ""
        val (color, text) = when (s.phase) {
            LinkPhase.CONNECTED -> R.color.yes to getString(R.string.status_connected, name)
            LinkPhase.CONNECTING -> R.color.waiting to getString(R.string.status_connecting, name)
            LinkPhase.READY -> R.color.accent to getString(R.string.bar_ready)
            LinkPhase.PROFILE_PENDING, LinkPhase.REGISTERING -> R.color.waiting to getString(R.string.status_getting_ready)
            LinkPhase.BLUETOOTH_OFF -> R.color.waiting to getString(R.string.bar_bluetooth_off)
            LinkPhase.NO_PERMISSION -> R.color.no to getString(R.string.bar_no_permission)
            LinkPhase.NOT_SUPPORTED -> R.color.no to getString(R.string.bar_not_supported)
            LinkPhase.STOPPED -> R.color.text_secondary to getString(R.string.bar_stopped)
            LinkPhase.ERROR -> R.color.no to getString(R.string.bar_error)
        }
        statusText.text = text
        dot.setColor(getColor(color))
        pad.hint = if (s.phase == LinkPhase.CONNECTED) null else getString(R.string.pad_not_connected)
    }

    // ---- permission and first-run help -------------------------------------------------------

    private fun askForPermissionsOnce() {
        if (askedForPermission || Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        val missing = listOf(
            Manifest.permission.BLUETOOTH_CONNECT,
            Manifest.permission.BLUETOOTH_ADVERTISE,
            Manifest.permission.BLUETOOTH_SCAN,
        )
            .filter { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
        if (missing.isEmpty()) return
        askedForPermission = true
        AppLog.i("Asking for the Bluetooth (Nearby devices) permission")
        requestPermissions(missing.toTypedArray(), REQUEST_PERMISSIONS)
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray,
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode != REQUEST_PERMISSIONS) return
        val allowed = com.halvopad.app.bt.HidMouse.hasConnectPermission(this)
        AppLog.i(if (allowed) "Bluetooth permission allowed" else "Bluetooth permission denied")
        app.mouse.start()
    }

    /** Phase 5: first-run help, pairing in three steps. */
    private fun showPairingHelp() {
        app.settings.helpShown = true
        AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle(R.string.help_title)
            .setMessage(R.string.help_message)
            .setPositiveButton(R.string.help_open_connect) { _, _ -> open(ConnectActivity::class.java) }
            .setNegativeButton(R.string.help_later, null)
            .show()
    }

    // ---- window ------------------------------------------------------------------------------

    private fun enterImmersive() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            window.setDecorFitsSystemWindows(false)
            window.insetsController?.let {
                it.hide(WindowInsets.Type.systemBars())
                it.systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            }
        } else {
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility = (
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                    or View.SYSTEM_UI_FLAG_FULLSCREEN
                    or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                    or View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                    or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                    or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                )
        }
    }

    private fun cutoutTop(insets: WindowInsets): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            insets.getInsets(WindowInsets.Type.displayCutout()).top
        } else {
            insets.displayCutout?.safeInsetTop ?: 0
        }

    private fun open(screen: Class<out Activity>) {
        startActivity(Intent(this, screen))
    }

    private companion object {
        const val REQUEST_PERMISSIONS = 10
        const val KEY_ASKED = "askedForPermission"
    }
}
