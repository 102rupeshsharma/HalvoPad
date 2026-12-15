package com.halvopad.app

import android.app.Activity
import android.app.Application
import android.os.Build
import android.os.Bundle
import com.halvopad.app.bt.BluetoothName
import com.halvopad.app.bt.HidMouse
import com.halvopad.app.ui.AppLog
import com.halvopad.app.ui.SettingsStore

/**
 * Holds the one [HidMouse] and the settings for the whole app, and tells the mouse when
 * Halvopad comes on screen or leaves it (any of its screens counts).
 */
class HalvopadApp : Application() {

    lateinit var settings: SettingsStore
        private set

    lateinit var mouse: HidMouse
        private set

    /** Calls the phone "Halvopad" on Bluetooth while Halvopad is on screen. */
    lateinit var bluetoothName: BluetoothName
        private set

    private var screensStarted = 0

    override fun onCreate() {
        super.onCreate()
        AppLog.i(
            "Halvopad ${BuildConfig.VERSION_NAME} started on ${phoneName()}, " +
                "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})"
        )
        settings = SettingsStore(this)
        mouse = HidMouse(this, settings, AppLog::i)
        bluetoothName = BluetoothName(this, settings, AppLog::i)
        bluetoothName.enabled = settings.load().showAsHalvopad
        // Bluetooth coming on or the permission arriving both show up as a connection change.
        mouse.addListener { bluetoothName.refresh() }
        registerActivityLifecycleCallbacks(OnScreenTracker())
    }

    private inner class OnScreenTracker : ActivityLifecycleCallbacks {
        override fun onActivityStarted(activity: Activity) {
            if (screensStarted++ == 0) {
                AppLog.i("Halvopad is on screen")
                bluetoothName.setOnScreen(true)
                mouse.setOnScreen(true)
            }
        }

        override fun onActivityStopped(activity: Activity) {
            if (--screensStarted == 0) {
                AppLog.i("Halvopad left the screen")
                mouse.setOnScreen(false)
                bluetoothName.setOnScreen(false)
            }
        }

        override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
        override fun onActivityResumed(activity: Activity) = Unit
        override fun onActivityPaused(activity: Activity) = Unit
        override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
        override fun onActivityDestroyed(activity: Activity) = Unit
    }

    companion object {
        fun phoneName(): String {
            val maker = Build.MANUFACTURER.replaceFirstChar { it.uppercase() }
            return if (Build.MODEL.startsWith(Build.MANUFACTURER, ignoreCase = true)) Build.MODEL
            else "$maker ${Build.MODEL}"
        }
    }
}
