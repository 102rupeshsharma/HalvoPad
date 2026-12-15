package com.halvopad.app.bt

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.Context
import com.halvopad.app.core.BluetoothNaming
import com.halvopad.app.core.NameMemory

/**
 * Calls the phone "Halvopad" on Bluetooth while Halvopad is on screen, so the PC lists it by that
 * name, and gives the phone its own name back when Halvopad leaves the screen. The rules are in
 * [BluetoothNaming]; this only reads and writes the name.
 *
 * Needs BLUETOOTH_CONNECT (Android 12+) or BLUETOOTH_ADMIN (Android 9-11); without it, or with
 * Bluetooth off, it does nothing and tries again on the next [refresh].
 */
@SuppressLint("MissingPermission")
class BluetoothName(
    context: Context,
    private val memory: NameMemory,
    private val log: (String) -> Unit,
) {
    private val appContext = context.applicationContext
    private val adapter: BluetoothAdapter? =
        appContext.getSystemService(BluetoothManager::class.java)?.adapter

    private var onScreen = false

    /** The "Show as Halvopad on the PC" setting. */
    var enabled = true
        set(value) {
            field = value
            refresh()
        }

    fun setOnScreen(value: Boolean) {
        onScreen = value
        refresh()
    }

    /** Applies the rules now. Safe to call often (for example on every connection change). */
    fun refresh() {
        val bt = adapter ?: return
        if (!HidMouse.hasConnectPermission(appContext)) return
        val current = try {
            if (!bt.isEnabled) return
            bt.name
        } catch (e: SecurityException) {
            return
        }
        val change =
            if (onScreen && enabled) BluetoothNaming.whileInUse(current)
            else BluetoothNaming.whenAway(current, memory.originalBluetoothName)

        change.rememberOriginal?.let { memory.originalBluetoothName = it }
        var ok = true
        change.setTo?.let { name ->
            ok = try {
                bt.setName(name)
            } catch (e: SecurityException) {
                false
            }
            log("Phone's Bluetooth name set to \"$name\"" + if (ok) "" else " FAILED")
        }
        // Forget the phone's own name only once it is really back.
        if (change.forgetOriginal && ok) memory.originalBluetoothName = null
    }
}
