package com.halvopad.app.ui

import android.app.Application
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import com.halvopad.app.HalvopadApp
import com.halvopad.app.R
import com.halvopad.app.core.Settings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Settings save/load on a real SharedPreferences, and every screen starting without a crash. */
@RunWith(RobolectricTestRunner::class)
class AppScreensTest {

    private val app get() = RuntimeEnvironment.getApplication() as HalvopadApp

    // ---- settings save and load --------------------------------------------------------------

    @Test
    @Config(application = Application::class)
    fun `settings saved by one store are loaded by a new one`() {
        val context = RuntimeEnvironment.getApplication()
        val saved = Settings(pointerSpeed = 9, scrollSpeed = 2, reverseScroll = true, vibration = false, stripPercent = 33)
        SettingsStore(context).save(saved)
        assertEquals(saved, SettingsStore(context).load())
    }

    @Test
    @Config(application = Application::class)
    fun `nothing saved gives the defaults and auto-connect is on`() {
        val store = SettingsStore(RuntimeEnvironment.getApplication())
        assertEquals(Settings(), store.load())
        assertNull(store.lastPcAddress)
        assertTrue(store.autoConnect)
        assertFalse(store.helpShown)
    }

    @Test
    @Config(application = Application::class)
    fun `the last PC and the auto-connect choice are remembered`() {
        val context = RuntimeEnvironment.getApplication()
        SettingsStore(context).apply {
            lastPcAddress = "AA:BB:CC:DD:EE:FF"
            autoConnect = false
            helpShown = true
        }
        val again = SettingsStore(context)
        assertEquals("AA:BB:CC:DD:EE:FF", again.lastPcAddress)
        assertFalse(again.autoConnect)
        assertTrue(again.helpShown)
    }

    // ---- screens -----------------------------------------------------------------------------

    @Test
    fun `touchpad screen starts and uses the saved strip height`() {
        app.settings.save(Settings(stripPercent = 30))
        val activity = Robolectric.buildActivity(TouchpadActivity::class.java).setup().get()
        val pad = activity.findViewById<TouchpadView>(R.id.pad)
        assertEquals(30, pad.stripPercent)
        val status = activity.findViewById<TextView>(R.id.status_text).text.toString()
        assertTrue("status: $status", status.isNotBlank())
        assertTrue(app.settings.helpShown) // first-run help was shown
    }

    @Test
    fun `connect screen starts and shows the support line`() {
        val activity = Robolectric.buildActivity(ConnectActivity::class.java).setup().get()
        val support = activity.findViewById<TextView>(R.id.support_text).text.toString()
        assertTrue("support: $support", support.startsWith("Mouse mode supported:"))
    }

    @Test
    fun `settings screen shows saved values and saves a change at once`() {
        app.settings.save(Settings(pointerSpeed = 8, vibration = true))
        val activity = Robolectric.buildActivity(SettingsActivity::class.java).setup().get()
        assertEquals(7, activity.findViewById<SeekBar>(R.id.pointer_speed).progress)
        assertEquals("8 of 10", activity.findViewById<TextView>(R.id.pointer_speed_value).text.toString())

        activity.findViewById<Switch>(R.id.vibration).performClick()
        assertFalse(app.settings.load().vibration)
        activity.findViewById<Switch>(R.id.reverse_scroll).performClick()
        assertTrue(app.settings.load().reverseScroll)
    }

    @Test
    fun `settings reset puts every default back`() {
        app.settings.save(Settings(pointerSpeed = 1, scrollSpeed = 10, reverseScroll = true, stripPercent = 35))
        val activity = Robolectric.buildActivity(SettingsActivity::class.java).setup().get()
        activity.findViewById<android.widget.Button>(R.id.reset_button).performClick()
        assertEquals(Settings(), app.settings.load())
        assertEquals(Settings.DEFAULT_LEVEL - 1, activity.findViewById<SeekBar>(R.id.pointer_speed).progress)
    }
}
