package com.halvopad.app.ui

import android.Manifest
import android.app.AlertDialog
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.pm.PackageInfo
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import com.halvopad.app.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowDialog

/**
 * ZORIN (another Bluetooth controller app on the same phone) clashes with Halvopad; the Connect
 * screen explains it when ZORIN is installed and says nothing when it is not.
 */
@RunWith(RobolectricTestRunner::class)
class ZorinClashTest {

    private val context get() = RuntimeEnvironment.getApplication()
    private val adapter: BluetoothAdapter
        get() = context.getSystemService(BluetoothManager::class.java).adapter

    @Before
    fun bluetoothOn() {
        shadowOf(adapter).setEnabled(true)
        shadowOf(context).grantPermissions(Manifest.permission.BLUETOOTH_CONNECT)
    }

    private fun installZorin() {
        shadowOf(context.packageManager).installPackage(PackageInfo().apply { packageName = "com.ps2gamepad" })
    }

    private fun connectScreen() = Robolectric.buildActivity(ConnectActivity::class.java).setup().get()

    @Test
    fun `ZORIN is detected when installed`() {
        assertEquals(emptyList<String>(), OtherControllerApps.installed(context))
        installZorin()
        assertEquals(listOf("ZORIN"), OtherControllerApps.installed(context))
    }

    @Test
    fun `without ZORIN there is no clash note`() {
        val note = connectScreen().findViewById<TextView>(R.id.other_apps_note)
        assertEquals(View.GONE, note.visibility)
    }

    @Test
    fun `with ZORIN the Connect screen explains the clash`() {
        installZorin()
        val note = connectScreen().findViewById<TextView>(R.id.other_apps_note)
        assertEquals(View.VISIBLE, note.visibility)
        val text = note.text.toString()
        assertTrue(text, text.contains("ZORIN is installed"))
        assertTrue(text, text.contains("Only one of them works at a time"))
        assertTrue(text, text.contains("ZORIN gamepad"))
    }

    @Test
    fun `with ZORIN a PC paired earlier is marked as maybe paired by ZORIN`() {
        installZorin()
        val pc = adapter.getRemoteDevice("AA:BB:CC:00:00:07")
        shadowOf(pc).setName("GAMING-PC")
        shadowOf(adapter).setBondedDevices(setOf(pc))
        val rows = connectScreen().findViewById<LinearLayout>(R.id.paired_list)
        val label = (rows.getChildAt(0) as LinearLayout).getChildAt(0) as LinearLayout
        val line = (label.getChildAt(1) as TextView).text.toString()
        assertTrue(line, line.contains("maybe by ZORIN"))
    }

    @Test
    fun `with ZORIN the pointer-not-moving help names it`() {
        installZorin()
        val activity = connectScreen()
        activity.findViewById<Button>(R.id.repair_button).performClick()
        val message = shadowOf(ShadowDialog.getLatestDialog() as AlertDialog).message.toString()
        assertTrue(message, message.contains("Used ZORIN with this PC?"))
        assertTrue(message, message.contains("ZORIN needs pairing again"))
    }
}
