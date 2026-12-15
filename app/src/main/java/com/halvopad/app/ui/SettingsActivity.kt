package com.halvopad.app.ui

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.widget.Button
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import com.halvopad.app.BuildConfig
import com.halvopad.app.HalvopadApp
import com.halvopad.app.R
import com.halvopad.app.core.Settings

/**
 * Settings (PLAN.md Phase 5): pointer speed, scroll speed, reverse scroll, vibration and click
 * strip height. Every change is saved at once and used as soon as the touchpad is back.
 */
@Suppress("UseSwitchCompatOrMaterialCode") // plain platform views, no AndroidX in this app
class SettingsActivity : Activity() {

    private val app get() = application as HalvopadApp
    private val store get() = app.settings

    private lateinit var pointerSpeed: SeekBar
    private lateinit var pointerValue: TextView
    private lateinit var scrollSpeed: SeekBar
    private lateinit var scrollValue: TextView
    private lateinit var reverseScroll: Switch
    private lateinit var vibration: Switch
    private lateinit var showAsHalvopad: Switch
    private lateinit var stripHeight: SeekBar
    private lateinit var stripValue: TextView

    private var current = Settings()
    private var showing = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)

        pointerSpeed = findViewById(R.id.pointer_speed)
        pointerValue = findViewById(R.id.pointer_speed_value)
        scrollSpeed = findViewById(R.id.scroll_speed)
        scrollValue = findViewById(R.id.scroll_speed_value)
        reverseScroll = findViewById(R.id.reverse_scroll)
        vibration = findViewById(R.id.vibration)
        showAsHalvopad = findViewById(R.id.show_as_halvopad)
        stripHeight = findViewById(R.id.strip_height)
        stripValue = findViewById(R.id.strip_height_value)

        pointerSpeed.max = Settings.MAX_LEVEL - Settings.MIN_LEVEL
        scrollSpeed.max = Settings.MAX_LEVEL - Settings.MIN_LEVEL
        stripHeight.max = Settings.MAX_STRIP_PERCENT - Settings.MIN_STRIP_PERCENT

        pointerSpeed.setOnSeekBarChangeListener(onSlide("Pointer speed") {
            current.copy(pointerSpeed = it + Settings.MIN_LEVEL)
        })
        scrollSpeed.setOnSeekBarChangeListener(onSlide("Scroll speed") {
            current.copy(scrollSpeed = it + Settings.MIN_LEVEL)
        })
        stripHeight.setOnSeekBarChangeListener(onSlide("Click strip height") {
            current.copy(stripPercent = it + Settings.MIN_STRIP_PERCENT)
        })
        reverseScroll.setOnCheckedChangeListener { _, on ->
            if (!showing) change(current.copy(reverseScroll = on), "Reverse scroll: $on")
        }
        vibration.setOnCheckedChangeListener { _, on ->
            if (!showing) change(current.copy(vibration = on), "Vibration: $on")
        }

        showAsHalvopad.setOnCheckedChangeListener { _, on ->
            if (!showing) change(current.copy(showAsHalvopad = on), "Show as Halvopad on the PC: $on")
        }

        findViewById<Button>(R.id.reset_button).setOnClickListener {
            change(Settings(), "Settings reset to defaults")
            show(current)
        }
        findViewById<Button>(R.id.help_button).setOnClickListener {
            startActivity(Intent(this, ConnectActivity::class.java))
        }
        findViewById<Button>(R.id.done_button).setOnClickListener { finish() }
        findViewById<TextView>(R.id.version_text).text =
            getString(R.string.settings_version, BuildConfig.VERSION_NAME)
    }

    override fun onStart() {
        super.onStart()
        current = store.load()
        show(current)
    }

    private fun show(s: Settings) {
        showing = true
        pointerSpeed.progress = s.pointerSpeed - Settings.MIN_LEVEL
        scrollSpeed.progress = s.scrollSpeed - Settings.MIN_LEVEL
        stripHeight.progress = s.stripPercent - Settings.MIN_STRIP_PERCENT
        reverseScroll.isChecked = s.reverseScroll
        vibration.isChecked = s.vibration
        showAsHalvopad.isChecked = s.showAsHalvopad
        showValues(s)
        showing = false
    }

    private fun showValues(s: Settings) {
        pointerValue.text = getString(R.string.settings_level, s.pointerSpeed)
        scrollValue.text = getString(R.string.settings_level, s.scrollSpeed)
        stripValue.text = getString(R.string.settings_percent, s.stripPercent)
    }

    private fun change(new: Settings, logLine: String?) {
        current = new.clamped()
        store.save(current)
        app.bluetoothName.enabled = current.showAsHalvopad
        showValues(current)
        logLine?.let { AppLog.i(it) }
    }

    private fun onSlide(name: String, update: (Int) -> Settings) = object : SeekBar.OnSeekBarChangeListener {
        override fun onProgressChanged(bar: SeekBar, progress: Int, fromUser: Boolean) {
            if (fromUser && !showing) change(update(progress), null)
        }

        override fun onStartTrackingTouch(bar: SeekBar) = Unit

        override fun onStopTrackingTouch(bar: SeekBar) {
            AppLog.i("$name set to ${update(bar.progress).let { describe(it, name) }}")
        }
    }

    private fun describe(s: Settings, name: String) = when (name) {
        "Pointer speed" -> s.pointerSpeed.toString()
        "Scroll speed" -> s.scrollSpeed.toString()
        else -> "${s.stripPercent}%"
    }
}
