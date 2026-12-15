package com.halvopad.app.bt

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.location.LocationManager
import android.os.Build
import com.halvopad.app.core.FoundPc
import com.halvopad.app.core.NearbyPcs

/**
 * "Find my PC": the phone searches for nearby devices and pairs with the one the person taps,
 * instead of waiting to be picked in the PC's own list. Works while the PC's Bluetooth settings
 * page is open (that is when Windows can be found).
 *
 * Pairing while the mouse is registered lets the PC read the mouse from the phone, the same way
 * Google's WearMouse sample pairs from the watch.
 *
 * The caller checks [canSearch] first; the Bluetooth calls below then have their permission.
 */
@SuppressLint("MissingPermission")
class PcFinder(
    context: Context,
    private val log: (String) -> Unit,
    private val onChange: () -> Unit,
    private val onPaired: (BluetoothDevice) -> Unit,
) {
    private val appContext = context.applicationContext
    private val adapter: BluetoothAdapter? =
        appContext.getSystemService(BluetoothManager::class.java)?.adapter

    private val found = LinkedHashMap<String, FoundPc>()
    private var registered = false

    var searching = false
        private set

    /** True after a search has run, so "nothing found" can be told apart from "not searched". */
    var searched = false
        private set

    /** Address of the device a pairing was started with, until that pairing ends. */
    var pairingWith: String? = null
        private set

    val results: List<FoundPc> get() = NearbyPcs.forPairing(found.values)

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                BluetoothDevice.ACTION_FOUND -> onFound(intent)
                BluetoothAdapter.ACTION_DISCOVERY_STARTED -> {
                    searching = true
                    onChange()
                }
                BluetoothAdapter.ACTION_DISCOVERY_FINISHED -> {
                    if (searching) log("Search finished: ${results.size} device(s) found to pair with")
                    searching = false
                    onChange()
                }
                BluetoothDevice.ACTION_BOND_STATE_CHANGED -> onBond(intent)
            }
        }
    }

    fun register() {
        if (registered) return
        appContext.registerReceiver(
            receiver,
            IntentFilter().apply {
                addAction(BluetoothDevice.ACTION_FOUND)
                addAction(BluetoothAdapter.ACTION_DISCOVERY_STARTED)
                addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED)
                addAction(BluetoothDevice.ACTION_BOND_STATE_CHANGED)
            },
        )
        registered = true
    }

    fun unregister() {
        stop()
        if (registered) appContext.unregisterReceiver(receiver)
        registered = false
    }

    /** Why searching cannot start right now, or null if it can. */
    fun blocker(): Blocker? = when {
        adapter == null -> Blocker.NO_BLUETOOTH
        !hasScanPermission(appContext) -> Blocker.PERMISSION
        // Android 9-11 search only with Location on.
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S && !locationOn() -> Blocker.LOCATION_OFF
        else -> null
    }

    fun start(): Boolean {
        val bt = adapter ?: return false
        found.clear()
        val ok = try {
            if (bt.isDiscovering) bt.cancelDiscovery()
            bt.startDiscovery()
        } catch (e: SecurityException) {
            log("Search: no permission (${e.message})")
            false
        }
        log("Searching for PCs: startDiscovery returned $ok")
        searching = ok
        searched = true
        onChange()
        return ok
    }

    fun stop() {
        val bt = adapter ?: return
        try {
            if (bt.isDiscovering) bt.cancelDiscovery()
        } catch (e: SecurityException) {
            // Nothing to stop without the permission.
        }
        searching = false
    }

    fun pair(address: String): Boolean {
        val bt = adapter ?: return false
        stop() // searching slows pairing down
        val device = bt.getRemoteDevice(address)
        // The name came with the search result; Android may not have stored it on the device yet.
        val label = found[address]?.name?.let { "$it ($address)" } ?: HidMouse.describe(device)
        val ok = try {
            device.createBond()
        } catch (e: SecurityException) {
            false
        }
        log("Pairing with $label from the phone: createBond returned $ok")
        if (ok) pairingWith = address
        onChange()
        return ok
    }

    private fun onFound(intent: Intent) {
        val device = intent.bluetoothDevice() ?: return
        val name = intent.getStringExtra(BluetoothDevice.EXTRA_NAME) ?: try {
            device.name
        } catch (e: SecurityException) {
            null
        }
        val bluetoothClass = intent.bluetoothClass()
        val pc = FoundPc(
            address = device.address,
            name = name,
            isComputer = bluetoothClass?.majorDeviceClass == BluetoothClass.Device.Major.COMPUTER,
            alreadyPaired = device.bondState == BluetoothDevice.BOND_BONDED,
        )
        found[device.address] = NearbyPcs.merge(found[device.address], pc)
        onChange()
    }

    private fun onBond(intent: Intent) {
        val device = intent.bluetoothDevice() ?: return
        if (device.address != pairingWith) return
        when (intent.getIntExtra(BluetoothDevice.EXTRA_BOND_STATE, BluetoothDevice.ERROR)) {
            BluetoothDevice.BOND_BONDED -> {
                pairingWith = null
                found.remove(device.address)
                log("Paired with ${HidMouse.describe(device)} from the phone")
                onChange()
                onPaired(device)
            }
            BluetoothDevice.BOND_NONE -> {
                pairingWith = null
                log("Pairing with ${HidMouse.describe(device)} did not finish (declined, timed out or codes did not match)")
                onChange()
            }
        }
    }

    private fun locationOn(): Boolean =
        appContext.getSystemService(LocationManager::class.java)?.isLocationEnabled ?: false

    enum class Blocker { NO_BLUETOOTH, PERMISSION, LOCATION_OFF }

    companion object {
        /** The permission searching needs: BLUETOOTH_SCAN on Android 12+, location before. */
        val scanPermission: String
            get() = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) Manifest.permission.BLUETOOTH_SCAN
            else Manifest.permission.ACCESS_FINE_LOCATION

        fun hasScanPermission(context: Context): Boolean =
            context.checkSelfPermission(scanPermission) == PackageManager.PERMISSION_GRANTED
    }
}
