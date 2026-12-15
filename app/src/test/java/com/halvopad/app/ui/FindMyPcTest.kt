package com.halvopad.app.ui

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.Intent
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
import org.robolectric.shadows.ShadowLooper
import org.robolectric.util.ReflectionHelpers

/** "Find my PC" and the visibility line on the Connect screen, on simulated Bluetooth. */
@RunWith(RobolectricTestRunner::class)
class FindMyPcTest {

    private val context get() = RuntimeEnvironment.getApplication()
    private val adapter: BluetoothAdapter
        get() = context.getSystemService(BluetoothManager::class.java).adapter

    @Before
    fun bluetoothOn() {
        shadowOf(adapter).setEnabled(true)
        shadowOf(context).grantPermissions(Manifest.permission.BLUETOOTH_CONNECT)
    }

    private fun connectScreen() = Robolectric.buildActivity(ConnectActivity::class.java).setup().get()

    /** What Android sends when a search finds a device. */
    private fun found(address: String, name: String, majorClass: Int) {
        val device = adapter.getRemoteDevice(address)
        val bluetoothClass = ReflectionHelpers.callConstructor(
            BluetoothClass::class.java,
            ReflectionHelpers.ClassParameter.from(Int::class.javaPrimitiveType, majorClass),
        )
        context.sendBroadcast(
            Intent(BluetoothDevice.ACTION_FOUND)
                .putExtra(BluetoothDevice.EXTRA_DEVICE, device)
                .putExtra(BluetoothDevice.EXTRA_NAME, name)
                .putExtra(BluetoothDevice.EXTRA_CLASS, bluetoothClass),
        )
        ShadowLooper.idleMainLooper()
    }

    private fun foundNames(activity: ConnectActivity): List<String> {
        val list = activity.findViewById<LinearLayout>(R.id.found_list)
        return (0 until list.childCount).map { i ->
            val label = (list.getChildAt(i) as LinearLayout).getChildAt(0) as LinearLayout
            (label.getChildAt(0) as TextView).text.toString()
        }
    }

    @Test
    fun `without the search permission, Find my PC asks for it`() {
        val activity = connectScreen()
        activity.findViewById<Button>(R.id.find_button).performClick()
        val asked = shadowOf(activity).lastRequestedPermission
        assertTrue(asked.requestedPermissions.contains(Manifest.permission.BLUETOOTH_SCAN))
    }

    @Test
    fun `found devices are listed with computers first, and Pair starts pairing from the phone`() {
        shadowOf(context).grantPermissions(Manifest.permission.BLUETOOTH_SCAN)
        val activity = connectScreen()
        activity.findViewById<Button>(R.id.find_button).performClick()
        assertTrue(AppLog.text().contains("startDiscovery returned"))

        found("AA:BB:CC:00:00:02", "Speaker", BluetoothClass.Device.Major.AUDIO_VIDEO)
        found("AA:BB:CC:00:00:01", "DESKTOP-1", BluetoothClass.Device.Major.COMPUTER)
        assertEquals(listOf("DESKTOP-1", "Speaker"), foundNames(activity))

        val list = activity.findViewById<LinearLayout>(R.id.found_list)
        val pair = (list.getChildAt(0) as LinearLayout).getChildAt(1) as Button
        assertEquals("Pair", pair.text.toString())
        pair.isEnabled = true // the simulated mouse is not registered, which normally disables it
        pair.performClick()
        assertTrue(AppLog.text().contains("Pairing with DESKTOP-1"))
        assertTrue(AppLog.text().contains("createBond returned"))
    }

    @Test
    fun `a PC that is already paired is not offered again`() {
        shadowOf(context).grantPermissions(Manifest.permission.BLUETOOTH_SCAN)
        val old = adapter.getRemoteDevice("AA:BB:CC:00:00:09")
        shadowOf(old).setBondState(BluetoothDevice.BOND_BONDED)
        val activity = connectScreen()
        activity.findViewById<Button>(R.id.find_button).performClick()
        found("AA:BB:CC:00:00:09", "OLD-PC", BluetoothClass.Device.Major.COMPUTER)
        assertEquals(emptyList<String>(), foundNames(activity))
    }

    @Test
    fun `the visibility line says when the phone is visible to PCs`() {
        shadowOf(context).grantPermissions(Manifest.permission.BLUETOOTH_SCAN)
        shadowOf(adapter).setScanMode(BluetoothAdapter.SCAN_MODE_CONNECTABLE_DISCOVERABLE)
        val activity = connectScreen()
        val line = activity.findViewById<TextView>(R.id.visible_state)
        assertEquals(View.VISIBLE, line.visibility)
        assertTrue(line.text.toString(), line.text.contains("Visible to PCs"))

        shadowOf(adapter).setScanMode(BluetoothAdapter.SCAN_MODE_CONNECTABLE)
        context.sendBroadcast(Intent(BluetoothAdapter.ACTION_SCAN_MODE_CHANGED))
        ShadowLooper.idleMainLooper()
        assertTrue(line.text.toString(), line.text.contains("Not visible"))
    }

    @Test
    fun `the Windows 11 tip is on the Connect screen`() {
        val activity = connectScreen()
        val root = activity.window.decorView
        val texts = mutableListOf<String>()
        fun walk(v: View) {
            if (v is TextView) texts += v.text.toString()
            if (v is android.view.ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
        }
        walk(root)
        assertTrue(texts.any { it.contains("Bluetooth devices discovery") && it.contains("Advanced") })
    }
}
