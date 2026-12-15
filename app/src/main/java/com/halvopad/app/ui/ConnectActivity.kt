package com.halvopad.app.ui

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.app.AlertDialog
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.ActivityNotFoundException
import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import com.halvopad.app.HalvopadApp
import com.halvopad.app.R
import com.halvopad.app.bt.HidMouse
import com.halvopad.app.core.BluetoothNaming
import com.halvopad.app.core.Buttons
import com.halvopad.app.core.LinkPhase
import com.halvopad.app.core.LinkState
import com.halvopad.app.core.Support
import com.halvopad.app.core.TestPatterns
import com.halvopad.app.core.TimedReport

/**
 * Connect screen (PLAN.md Phase 1): status, pairing help, paired PCs with Connect, Disconnect, the test
 * buttons, and the in-app log.
 *
 * Bluetooth calls here run only after [HidMouse.hasConnectPermission] says yes.
 */
@SuppressLint("MissingPermission")
class ConnectActivity : Activity() {

    private val app get() = application as HalvopadApp
    private val mouse: HidMouse get() = app.mouse
    private val adapter: BluetoothAdapter? by lazy {
        getSystemService(BluetoothManager::class.java)?.adapter
    }

    private lateinit var phoneText: TextView
    private lateinit var androidText: TextView
    private lateinit var bluetoothText: TextView
    private lateinit var permissionText: TextView
    private lateinit var supportText: TextView
    private lateinit var statusTitle: TextView
    private lateinit var statusDetail: TextView
    private lateinit var grantButton: Button
    private lateinit var retryButton: Button
    private lateinit var pairHelp: TextView
    private lateinit var visibleButton: Button
    private lateinit var pairedList: LinearLayout
    private lateinit var pairedEmpty: TextView
    private lateinit var disconnectButton: Button
    private lateinit var testButtons: List<Button>
    private lateinit var logText: TextView
    private lateinit var logScroll: ScrollView

    private var askedForPermission = false
    private var permissionBlocked = false

    private val stateListener: (LinkState) -> Unit = { refresh() }
    private val logListener: (String) -> Unit = { line -> appendLogLine(line) }

    /** Keeps the Bluetooth line and the paired list current. */
    private val bluetoothReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == BluetoothDevice.ACTION_BOND_STATE_CHANGED) {
                val device = deviceFrom(intent)
                val bond = intent.getIntExtra(BluetoothDevice.EXTRA_BOND_STATE, BluetoothDevice.ERROR)
                AppLog.i("Pairing with ${device?.let(HidMouse::describe) ?: "a device"}: ${bondName(bond)}")
            }
            refresh()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_connect)

        phoneText = findViewById(R.id.phone_text)
        androidText = findViewById(R.id.android_text)
        bluetoothText = findViewById(R.id.bluetooth_text)
        permissionText = findViewById(R.id.permission_text)
        supportText = findViewById(R.id.support_text)
        statusTitle = findViewById(R.id.status_title)
        statusDetail = findViewById(R.id.status_detail)
        grantButton = findViewById(R.id.grant_button)
        retryButton = findViewById(R.id.retry_button)
        pairHelp = findViewById(R.id.pair_help)
        visibleButton = findViewById(R.id.visible_button)
        pairedList = findViewById(R.id.paired_list)
        pairedEmpty = findViewById(R.id.paired_empty)
        disconnectButton = findViewById(R.id.disconnect_button)
        logText = findViewById(R.id.log_text)
        logScroll = findViewById(R.id.log_scroll)

        askedForPermission = savedInstanceState?.getBoolean(KEY_ASKED) ?: false
        permissionBlocked = savedInstanceState?.getBoolean(KEY_BLOCKED) ?: false

        grantButton.setOnClickListener { onGrantClicked() }
        retryButton.setOnClickListener { mouse.reset() }
        visibleButton.setOnClickListener { makeVisible() }
        disconnectButton.setOnClickListener {
            AppLog.i("Disconnect tapped")
            mouse.disconnect()
        }
        findViewById<Button>(R.id.repair_button).setOnClickListener { showRepairHelp() }
        findViewById<Button>(R.id.copy_button).setOnClickListener { copyLog() }

        testButtons = listOf(
            testButton(R.id.square_button, "Move in a square") { TestPatterns.square() },
            testButton(R.id.left_button, "Left click") { TestPatterns.click(Buttons.LEFT) },
            testButton(R.id.right_button, "Right click") { TestPatterns.click(Buttons.RIGHT) },
            testButton(R.id.scroll_up_button, "Scroll up 3") { TestPatterns.scroll(3) },
            testButton(R.id.scroll_down_button, "Scroll down 3") { TestPatterns.scroll(-3) },
        )

        logText.text = AppLog.text()
        AppLog.addListener(logListener)
        scrollLogToEnd()
    }

    private fun testButton(
        id: Int,
        name: String,
        pattern: () -> List<TimedReport>,
    ): Button = findViewById<Button>(id).apply {
        setOnClickListener {
            AppLog.i("Test: $name")
            mouse.play(pattern())
        }
    }

    override fun onStart() {
        super.onStart()
        registerReceiver(
            bluetoothReceiver,
            IntentFilter().apply {
                addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
                addAction(BluetoothDevice.ACTION_BOND_STATE_CHANGED)
            },
        )
        mouse.addListener(stateListener)
        if (HidMouse.hasConnectPermission(this)) permissionBlocked = false
        if (!askedForPermission) askForPermissionsIfNeeded()
        mouse.start()
        refresh()
    }

    override fun onStop() {
        unregisterReceiver(bluetoothReceiver)
        mouse.removeListener(stateListener)
        super.onStop()
    }

    override fun onDestroy() {
        AppLog.removeListener(logListener)
        super.onDestroy()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(KEY_ASKED, askedForPermission)
        outState.putBoolean(KEY_BLOCKED, permissionBlocked)
    }

    // ---- permission --------------------------------------------------------------------------

    /** Android 12+: one "Nearby devices" dialog covers both permissions. */
    private fun askForPermissionsIfNeeded() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        val missing = listOf(Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.BLUETOOTH_ADVERTISE)
            .filter { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
        if (missing.isEmpty()) return
        askedForPermission = true
        AppLog.i("Asking for the Bluetooth (Nearby devices) permission")
        requestPermissions(missing.toTypedArray(), REQUEST_START)
    }

    private fun onGrantClicked() {
        if (permissionBlocked || Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            openAppSettings()
        } else {
            askedForPermission = false
            askForPermissionsIfNeeded()
        }
    }

    private fun openAppSettings() {
        AppLog.i("Opening app settings so the permission can be allowed there")
        startActivity(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                .setData(Uri.fromParts("package", packageName, null))
        )
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray,
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        when (requestCode) {
            REQUEST_START -> {
                if (HidMouse.hasConnectPermission(this)) {
                    AppLog.i("Bluetooth permission allowed")
                    permissionBlocked = false
                } else {
                    permissionBlocked = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                        !shouldShowRequestPermissionRationale(Manifest.permission.BLUETOOTH_CONNECT)
                    AppLog.i(
                        "Bluetooth permission denied" +
                            if (permissionBlocked) " (Android will not ask again)" else ""
                    )
                }
                mouse.start()
            }
            REQUEST_ADVERTISE -> {
                if (HidMouse.hasAdvertisePermission(this)) {
                    requestVisible()
                } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                    !shouldShowRequestPermissionRationale(Manifest.permission.BLUETOOTH_ADVERTISE)
                ) {
                    AppLog.i("Visibility permission denied; Android will not ask again")
                    Toast.makeText(this, R.string.permission_settings_hint, Toast.LENGTH_LONG).show()
                    openAppSettings()
                } else {
                    AppLog.i("Visibility permission denied")
                }
            }
        }
        refresh()
    }

    // ---- make visible ------------------------------------------------------------------------

    private fun makeVisible() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !HidMouse.hasAdvertisePermission(this)) {
            AppLog.i("Asking for the permission to make the phone visible")
            requestPermissions(arrayOf(Manifest.permission.BLUETOOTH_ADVERTISE), REQUEST_ADVERTISE)
            return
        }
        requestVisible()
    }

    private fun requestVisible() {
        AppLog.i("Asking Android to make the phone visible for $VISIBLE_SECONDS s")
        val intent = Intent(BluetoothAdapter.ACTION_REQUEST_DISCOVERABLE)
            .putExtra(BluetoothAdapter.EXTRA_DISCOVERABLE_DURATION, VISIBLE_SECONDS)
        try {
            startActivityForResult(intent, REQUEST_VISIBLE)
        } catch (e: ActivityNotFoundException) {
            AppLog.i("This phone has no screen for making it visible: ${e.message}")
        } catch (e: SecurityException) {
            AppLog.i("Make visible: no permission (${e.message})")
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != REQUEST_VISIBLE) return
        if (resultCode == RESULT_CANCELED) {
            AppLog.i("Make visible: declined")
        } else {
            AppLog.i("Phone is visible for $resultCode s. Now add it on the PC.")
        }
    }

    // ---- screen ------------------------------------------------------------------------------

    private fun refresh() {
        val state = mouse.state
        val bt = adapter
        val hasPermission = HidMouse.hasConnectPermission(this)

        phoneText.text = getString(R.string.phone_line, HalvopadApp.phoneName())
        androidText.text = getString(R.string.android_line, Build.VERSION.RELEASE, Build.VERSION.SDK_INT)
        bluetoothText.text = getString(
            R.string.bluetooth_line,
            when {
                bt == null -> getString(R.string.bluetooth_none)
                isOn(bt) -> getString(R.string.bluetooth_on)
                else -> getString(R.string.bluetooth_off)
            },
        )
        permissionText.text = getString(
            R.string.permission_line,
            when {
                !hasPermission -> getString(R.string.permission_missing)
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> getString(R.string.permission_allowed)
                else -> getString(R.string.permission_install_time)
            },
        )
        val (support, supportColor) = when (state.support) {
            Support.YES -> getString(R.string.support_yes) to R.color.yes
            Support.NO -> getString(R.string.support_no) to R.color.no
            Support.CHECKING -> getString(R.string.support_checking) to R.color.waiting
            Support.CANNOT_CHECK -> getString(R.string.support_unknown) to R.color.waiting
        }
        supportText.text = getString(R.string.support_line, support)
        supportText.setTextColor(getColor(supportColor))

        val pcName = state.pc?.name ?: ""
        val (title, color) = when (state.phase) {
            LinkPhase.STOPPED -> getString(R.string.status_stopped) to R.color.text_secondary
            LinkPhase.BLUETOOTH_OFF -> getString(R.string.status_bluetooth_off) to R.color.waiting
            LinkPhase.NO_PERMISSION -> getString(R.string.status_no_permission) to R.color.waiting
            LinkPhase.NOT_SUPPORTED -> getString(R.string.status_not_supported) to R.color.no
            LinkPhase.PROFILE_PENDING, LinkPhase.REGISTERING ->
                getString(R.string.status_getting_ready) to R.color.waiting
            LinkPhase.READY -> getString(R.string.status_ready) to R.color.accent
            LinkPhase.CONNECTING -> getString(R.string.status_connecting, pcName) to R.color.waiting
            LinkPhase.CONNECTED -> getString(R.string.status_connected, pcName) to R.color.yes
            LinkPhase.ERROR -> getString(R.string.status_error) to R.color.no
        }
        statusTitle.text = title
        statusTitle.setTextColor(getColor(color))
        statusDetail.text = when {
            !hasPermission && permissionBlocked -> getString(R.string.permission_blocked_help)
            state.phase == LinkPhase.CONNECTED -> state.message + "\n" + getString(R.string.connected_check)
            else -> state.message
        }

        grantButton.visibility = if (hasPermission) View.GONE else View.VISIBLE
        grantButton.setText(
            if (permissionBlocked || Build.VERSION.SDK_INT < Build.VERSION_CODES.S) R.string.open_app_settings
            else R.string.grant_permission
        )
        retryButton.visibility = when (state.phase) {
            LinkPhase.NOT_SUPPORTED, LinkPhase.ERROR, LinkPhase.STOPPED -> View.VISIBLE
            else -> View.GONE
        }

        pairHelp.text = getString(R.string.pair_help, phoneBluetoothName(bt, hasPermission))
        visibleButton.isEnabled = state.phase == LinkPhase.READY

        refreshPairedList(state, bt, hasPermission)
        disconnectButton.isEnabled = state.canDisconnect
        testButtons.forEach { it.isEnabled = state.canSend }
    }

    private fun refreshPairedList(state: LinkState, bt: BluetoothAdapter?, hasPermission: Boolean) {
        pairedList.removeAllViews()
        val devices = if (bt == null || !hasPermission || !isOn(bt)) emptyList() else {
            bt.bondedDevices.orEmpty()
                .sortedWith(compareBy({ !isComputer(it) }, { HidMouse.nameOf(it).lowercase() }))
        }
        pairedEmpty.visibility = if (devices.isEmpty()) View.VISIBLE else View.GONE
        for (device in devices) pairedList.addView(pairedRow(device, state))
    }

    private fun pairedRow(device: BluetoothDevice, state: LinkState): View {
        val isThisPc = state.pc?.address == device.address
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(4), 0, dp(4))
        }
        // A PC paired before Halvopad was ready does not know the phone is a mouse (PLAN.md "Pairing").
        val knowsMouse = app.settings.pairedWithHalvopad(device.address)
        val kind = getString(if (isComputer(device)) R.string.paired_computer else R.string.paired_other)
        val label = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            addView(TextView(context).apply {
                text = HidMouse.nameOf(device)
                setTextColor(getColor(R.color.text_primary))
                textSize = 15f
            })
            addView(TextView(context).apply {
                text = getString(if (knowsMouse) R.string.paired_ok else R.string.paired_old, kind)
                setTextColor(getColor(if (knowsMouse) R.color.text_secondary else R.color.waiting))
                textSize = 13f
            })
        }
        val action = Button(this).apply {
            when {
                isThisPc && state.phase == LinkPhase.CONNECTED -> {
                    setText(R.string.connected)
                    isEnabled = false
                }
                isThisPc && state.phase == LinkPhase.CONNECTING -> {
                    setText(R.string.connecting)
                    isEnabled = false
                }
                else -> {
                    setText(R.string.connect)
                    isEnabled = state.canConnect
                    setOnClickListener {
                        AppLog.i("Connect tapped for ${HidMouse.describe(device)}")
                        mouse.connect(device)
                    }
                }
            }
        }
        row.addView(label)
        row.addView(action)
        return row
    }

    private fun appendLogLine(line: String) {
        if (logText.text.isNotEmpty()) logText.append("\n")
        logText.append(line)
        scrollLogToEnd()
    }

    private fun scrollLogToEnd() {
        logScroll.post { logScroll.fullScroll(View.FOCUS_DOWN) }
    }

    private fun copyLog() {
        val clipboard = getSystemService(ClipboardManager::class.java)
        clipboard.setPrimaryClip(ClipData.newPlainText("Halvopad log", AppLog.text()))
        // Android 13 and newer show their own "copied" message.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            Toast.makeText(this, R.string.log_copied, Toast.LENGTH_SHORT).show()
        }
    }

    // ---- small helpers -----------------------------------------------------------------------

    /** The name to pick on the PC: "Halvopad" while the phone is called that, else its own name. */
    private fun phoneBluetoothName(bt: BluetoothAdapter?, hasPermission: Boolean): String =
        if (app.settings.load().showAsHalvopad) BluetoothNaming.NAME
        else (if (bt != null && hasPermission) bt.name else null) ?: getString(R.string.this_phone)

    /** Connected in the app but no mouse on the PC: the PC was paired before Halvopad was ready. */
    private fun showRepairHelp() {
        AppLog.i("Pointer-not-moving help opened")
        AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle(R.string.repair_title)
            .setMessage(R.string.repair_message)
            .setPositiveButton(R.string.repair_open_bluetooth) { _, _ ->
                try {
                    startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
                } catch (e: ActivityNotFoundException) {
                    AppLog.i("No Bluetooth settings screen: ${e.message}")
                }
            }
            .setNegativeButton(R.string.repair_close, null)
            .show()
    }

    private fun isComputer(device: BluetoothDevice): Boolean =
        device.bluetoothClass?.majorDeviceClass == BluetoothClass.Device.Major.COMPUTER

    private fun isOn(bt: BluetoothAdapter): Boolean = try {
        bt.isEnabled
    } catch (e: SecurityException) {
        false
    }

    private fun deviceFrom(intent: Intent): BluetoothDevice? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
        }

    private fun bondName(bond: Int) = when (bond) {
        BluetoothDevice.BOND_BONDED -> "paired"
        BluetoothDevice.BOND_BONDING -> "pairing..."
        BluetoothDevice.BOND_NONE -> "not paired"
        else -> "state $bond"
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private companion object {
        const val REQUEST_START = 1
        const val REQUEST_ADVERTISE = 2
        const val REQUEST_VISIBLE = 3
        const val VISIBLE_SECONDS = 120
        const val KEY_ASKED = "askedForPermission"
        const val KEY_BLOCKED = "permissionBlocked"
    }
}
