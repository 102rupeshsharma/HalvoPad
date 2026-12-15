package com.halvopad.app.ui

import android.Manifest
import android.app.AlertDialog
import android.app.Application
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import com.halvopad.app.HalvopadApp
import com.halvopad.app.R
import com.halvopad.app.bt.BluetoothName
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog

/**
 * The PC sees the name "Halvopad", and PCs paired before Halvopad was ready are pointed out,
 * on Android's simulated Bluetooth adapter.
 */
@RunWith(RobolectricTestRunner::class)
class PairingAndNameTest {

    private val context get() = RuntimeEnvironment.getApplication()
    private val adapter: BluetoothAdapter
        get() = context.getSystemService(BluetoothManager::class.java).adapter

    @Before
    fun bluetoothOnWithPermission() {
        shadowOf(context).grantPermissions(Manifest.permission.BLUETOOTH_CONNECT)
        shadowOf(adapter).setEnabled(true)
    }

    // ---- the name the PC sees ----------------------------------------------------------------

    @Test
    @Config(application = Application::class)
    fun `on screen the phone is called Halvopad, and its own name comes back when away`() {
        adapter.setName("Galaxy A52")
        val store = SettingsStore(context)
        val name = BluetoothName(context, store) {}

        name.setOnScreen(true)
        assertEquals("Halvopad", adapter.name)
        assertEquals("Galaxy A52", store.originalBluetoothName)

        name.setOnScreen(false)
        assertEquals("Galaxy A52", adapter.name)
        assertNull(store.originalBluetoothName)
    }

    @Test
    @Config(application = Application::class)
    fun `turning the setting off gives the phone its own name back at once`() {
        adapter.setName("Pixel 8")
        val name = BluetoothName(context, SettingsStore(context)) {}
        name.setOnScreen(true)
        assertEquals("Halvopad", adapter.name)
        name.enabled = false
        assertEquals("Pixel 8", adapter.name)
    }

    @Test
    @Config(application = Application::class)
    fun `the phone's own name survives the app being stopped while it was called Halvopad`() {
        adapter.setName("Pixel 8")
        BluetoothName(context, SettingsStore(context)) {}.setOnScreen(true)
        // The app process is stopped here; a new one starts and leaves the screen.
        BluetoothName(context, SettingsStore(context)) {}.setOnScreen(false)
        assertEquals("Pixel 8", adapter.name)
    }

    @Test
    @Config(application = Application::class)
    fun `with Bluetooth off nothing is renamed or forgotten`() {
        adapter.setName("Pixel 8")
        shadowOf(adapter).setEnabled(false)
        BluetoothName(context, SettingsStore(context)) {}.setOnScreen(true)
        assertEquals("Pixel 8", adapter.name)
        assertNull(SettingsStore(context).originalBluetoothName)
    }

    // ---- PCs paired before Halvopad ----------------------------------------------------------

    @Test
    @Config(application = Application::class)
    fun `PCs paired with Halvopad are remembered`() {
        val store = SettingsStore(context)
        assertFalse(store.pairedWithHalvopad("AA:BB:CC:DD:EE:01"))
        store.rememberHalvopadPairing("AA:BB:CC:DD:EE:01")
        assertTrue(SettingsStore(context).pairedWithHalvopad("AA:BB:CC:DD:EE:01"))
        assertFalse(SettingsStore(context).pairedWithHalvopad("AA:BB:CC:DD:EE:02"))
    }

    @Test
    fun `connect screen marks a PC paired before Halvopad and one paired with it`() {
        val old = adapter.getRemoteDevice("AA:BB:CC:DD:EE:01")
        val fresh = adapter.getRemoteDevice("AA:BB:CC:DD:EE:02")
        shadowOf(old).setName("OLD-PC")
        shadowOf(fresh).setName("NEW-PC")
        shadowOf(adapter).setBondedDevices(setOf(old, fresh))
        (context as HalvopadApp).settings.rememberHalvopadPairing(fresh.address)

        val activity = Robolectric.buildActivity(ConnectActivity::class.java).setup().get()
        val rows = activity.findViewById<LinearLayout>(R.id.paired_list)
        val lines = (0 until rows.childCount).associate { i ->
            val label = (rows.getChildAt(i) as LinearLayout).getChildAt(0) as LinearLayout
            (label.getChildAt(0) as TextView).text.toString() to (label.getChildAt(1) as TextView).text.toString()
        }
        assertTrue(lines.getValue("OLD-PC"), lines.getValue("OLD-PC").contains("paired before Halvopad"))
        assertTrue(lines.getValue("NEW-PC"), lines.getValue("NEW-PC").contains("paired with Halvopad"))
    }

    @Test
    fun `pointer not moving button explains how to pair again`() {
        val activity = Robolectric.buildActivity(ConnectActivity::class.java).setup().get()
        activity.findViewById<Button>(R.id.repair_button).performClick()
        val dialog = ShadowDialog.getLatestDialog() as AlertDialog
        assertTrue(dialog.isShowing)
        val message = shadowOf(dialog).message.toString()
        assertTrue(message.contains("Remove device"))
        assertTrue(message.contains("Halvopad"))
    }

    @Test
    fun `pairing steps tell the person to pick Halvopad`() {
        val activity = Robolectric.buildActivity(ConnectActivity::class.java).setup().get()
        val help = activity.findViewById<TextView>(R.id.pair_help).text.toString()
        assertTrue(help, help.contains("Pick \"Halvopad\""))
    }
}
