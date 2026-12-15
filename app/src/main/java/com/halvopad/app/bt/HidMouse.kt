package com.halvopad.app.bt

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothHidDevice
import android.bluetooth.BluetoothHidDeviceAppQosSettings
import android.bluetooth.BluetoothHidDeviceAppSdpSettings
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.os.SystemClock
import com.halvopad.app.core.AutoConnect
import com.halvopad.app.core.Connection
import com.halvopad.app.core.HostConnection
import com.halvopad.app.core.LinkEvent
import com.halvopad.app.core.LinkPhase
import com.halvopad.app.core.LinkState
import com.halvopad.app.core.MouseDescriptor
import com.halvopad.app.core.MouseReport
import com.halvopad.app.core.MouseSink
import com.halvopad.app.core.Pc
import com.halvopad.app.core.PcMemory
import com.halvopad.app.core.RegisterRetry
import com.halvopad.app.core.ReportMerger
import com.halvopad.app.core.TimedReport
import java.util.concurrent.atomic.AtomicBoolean

/**
 * The real [MouseSink]: the phone as a Bluetooth mouse, built on [BluetoothHidDevice].
 *
 * Gets the HID device profile, registers a mouse, connects to and disconnects from a paired
 * PC, connects to the last PC by itself, and sends reports. What happens is reported to
 * [Connection] as [LinkEvent]s, which decides [state].
 *
 * Threads: everything except sending runs on the main thread (Android delivers the Bluetooth
 * callbacks there). Reports go through a [ReportMerger] to one background sender thread, so
 * the touch thread never waits and movement that piles up is merged.
 *
 * Permission: [start] does nothing without BLUETOOTH_CONNECT, and Android stops the app if
 * that permission is taken away, so the Bluetooth calls below always have it.
 */
@SuppressLint("MissingPermission")
class HidMouse(
    context: Context,
    private val memory: PcMemory,
    private val log: (String) -> Unit,
) : MouseSink {

    private val appContext = context.applicationContext
    private val main = Handler(Looper.getMainLooper())
    private val adapter: BluetoothAdapter? =
        appContext.getSystemService(BluetoothManager::class.java)?.adapter

    private val sender = Handler(HandlerThread("halvopad-sender").apply { start() }.looper)

    /** Current state. Read and changed on the main thread only. */
    var state: LinkState = LinkState()
        private set

    private val listeners = mutableListOf<(LinkState) -> Unit>()

    /** True while Halvopad is on screen and wants to be a mouse. */
    private var wanted = false

    /** Bumped whenever we let go of the profile, so late callbacks from before are ignored. */
    private var generation = 0

    private var hid: BluetoothHidDevice? = null
    private var registerCalled = false

    /** The PC being connected or connected. */
    private var host: BluetoothDevice? = null

    private var profileTimeout: Runnable? = null
    private var registerTimeout: Runnable? = null
    private var connectTimeout: Runnable? = null
    private var autoConnectTry: Runnable? = null
    private var autoConnectFailures = 0
    private var registerRetry: Runnable? = null
    private var registerTries = 0

    /** Where the sender thread sends to; null when no PC is connected. */
    @Volatile
    private var target: Target? = null

    private class Target(val hid: BluetoothHidDevice, val device: BluetoothDevice)

    private val merger = ReportMerger()
    private val drainQueued = AtomicBoolean(false)
    private val drain = Runnable {
        drainQueued.set(false)
        merger.drain().forEach(::sendNow)
    }

    // Only touched on the sender thread.
    private var dropped = 0
    private var failed = 0
    private var patternsEndAt = 0L

    private val bluetoothReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == BluetoothDevice.ACTION_BOND_STATE_CHANGED) return onBondChanged(intent)
            when (intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.ERROR)) {
                BluetoothAdapter.STATE_TURNING_OFF, BluetoothAdapter.STATE_OFF -> {
                    if (state.phase == LinkPhase.BLUETOOTH_OFF) return
                    log("Bluetooth turned off")
                    release("Bluetooth off")
                    on(LinkEvent.BluetoothOff)
                }
                BluetoothAdapter.STATE_ON -> {
                    log("Bluetooth turned on")
                    if (wanted) start()
                }
            }
        }
    }

    init {
        appContext.registerReceiver(
            bluetoothReceiver,
            IntentFilter().apply {
                addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
                addAction(BluetoothDevice.ACTION_BOND_STATE_CHANGED)
            },
        )
    }

    /**
     * A PC that pairs while the mouse is registered reads the mouse from the phone, so it knows the
     * phone is a mouse. Remember it; the Connect screen warns about PCs paired before.
     */
    private fun onBondChanged(intent: Intent) {
        val bond = intent.getIntExtra(BluetoothDevice.EXTRA_BOND_STATE, BluetoothDevice.ERROR)
        val device = deviceFrom(intent) ?: return
        if (bond != BluetoothDevice.BOND_BONDED) return
        if (state.phase in REGISTERED_PHASES) {
            memory.rememberHalvopadPairing(device.address)
            log("Paired with ${describe(device)} while the mouse was ready: it knows the phone is a mouse")
        } else {
            log("Paired with ${describe(device)} while the mouse was NOT ready (${state.phase}): " +
                "it may not see the mouse; pair again with Halvopad open")
        }
    }

    private fun deviceFrom(intent: Intent): BluetoothDevice? = intent.bluetoothDevice()

    // ---- listeners ---------------------------------------------------------------------------

    fun addListener(listener: (LinkState) -> Unit) {
        listeners += listener
    }

    fun removeListener(listener: (LinkState) -> Unit) {
        listeners -= listener
    }

    // ---- on screen, start and stop -----------------------------------------------------------

    /**
     * Halvopad came on screen or left it. On screen: register (again) and connect to the last PC.
     * Off screen: Android takes the mouse away by itself (PLAN.md "Background"); stop trying.
     */
    fun setOnScreen(onScreen: Boolean) {
        if (onScreen) {
            registerTries = 0
            autoConnectFailures = 0
            start()
        } else {
            wanted = false
            cancel(autoConnectTry)
            autoConnectTry = null
        }
    }

    /** Become a mouse: get the profile and register. Does nothing if already on the way. */
    fun start() {
        wanted = true
        val bt = adapter ?: return on(LinkEvent.NoBluetoothHardware)
        if (!hasConnectPermission(appContext)) return on(LinkEvent.PermissionMissing)
        if (!isOn(bt)) return on(LinkEvent.BluetoothOff)

        when (state.phase) {
            LinkPhase.NOT_SUPPORTED,
            LinkPhase.PROFILE_PENDING,
            LinkPhase.REGISTERING,
            LinkPhase.CONNECTING,
            LinkPhase.CONNECTED -> return
            LinkPhase.READY -> return scheduleAutoConnect()
            else -> Unit
        }
        val proxy = hid
        if (proxy == null) requestProfile(bt) else register(proxy)
    }

    /** Give the mouse back to Android: unregister and release the profile. */
    fun stop() {
        wanted = false
        release("stopped")
        on(LinkEvent.Stopped)
    }

    /** "Try again": forget everything, including a "not supported" answer, and start over. */
    fun reset() {
        log("Try again")
        registerTries = 0
        release("restarting")
        on(LinkEvent.Reset)
        start()
    }

    private fun release(why: String) {
        generation++
        cancelTimeouts()
        stopSending()
        val proxy = hid
        hid = null
        host = null
        if (proxy != null) {
            if (registerCalled) log("unregisterApp returned ${proxy.unregisterApp()}")
            closeProxy(proxy)
            log("Mouse released ($why)")
        }
        registerCalled = false
    }

    // ---- profile and registration ------------------------------------------------------------

    private fun requestProfile(bt: BluetoothAdapter) {
        on(LinkEvent.ProfileRequested)
        val gen = generation
        val listener = object : BluetoothProfile.ServiceListener {
            override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
                if (profile != BluetoothProfile.HID_DEVICE) return
                if (gen != generation || hid != null) {
                    log("HID device profile arrived late; releasing it")
                    closeProxy(proxy)
                    return
                }
                cancel(profileTimeout)
                log("HID device profile arrived")
                val device = proxy as BluetoothHidDevice
                hid = device
                on(LinkEvent.ProfileArrived)
                register(device)
            }

            override fun onServiceDisconnected(profile: Int) {
                if (profile != BluetoothProfile.HID_DEVICE || gen != generation) return
                log("HID device profile lost")
                generation++
                cancelTimeouts()
                stopSending()
                hid = null
                host = null
                registerCalled = false
                on(LinkEvent.ProfileLost)
            }
        }
        log("Requesting the HID device profile")
        val accepted = try {
            bt.getProfileProxy(appContext, listener, BluetoothProfile.HID_DEVICE)
        } catch (e: SecurityException) {
            log("getProfileProxy: no permission (${e.message})")
            return on(LinkEvent.PermissionMissing)
        }
        log("getProfileProxy returned $accepted")
        if (!accepted) return on(LinkEvent.ProfileRefused)
        profileTimeout = timeout(Connection.PROFILE_TIMEOUT_MS) {
            log("No HID device profile after ${Connection.PROFILE_TIMEOUT_MS} ms")
            on(LinkEvent.ProfileTimedOut)
        }
    }

    private fun register(proxy: BluetoothHidDevice) {
        if (state.phase != LinkPhase.REGISTERING) on(LinkEvent.RegisterRequested)
        val sdp = BluetoothHidDeviceAppSdpSettings(
            "Halvopad",
            "Halvopad touchpad mouse",
            "Halvopad",
            BluetoothHidDevice.SUBCLASS1_MOUSE,
            MouseDescriptor.bytes,
        )
        log("registerApp (subclass MOUSE, ${MouseDescriptor.bytes.size}-byte descriptor)")
        val accepted = proxy.registerApp(sdp, null, OUT_QOS, appContext.mainExecutor, Callback(generation))
        log("registerApp returned $accepted")
        if (!accepted) return on(LinkEvent.RegisterRefused)
        registerCalled = true
        registerTimeout = timeout(Connection.REGISTER_TIMEOUT_MS) {
            log("Registration not confirmed after ${Connection.REGISTER_TIMEOUT_MS} ms")
            on(LinkEvent.RegisterTimedOut)
        }
    }

    private inner class Callback(private val gen: Int) : BluetoothHidDevice.Callback() {

        private fun current() = gen == generation

        override fun onAppStatusChanged(pluggedDevice: BluetoothDevice?, registered: Boolean) {
            log(
                "HID: registered=$registered, remembered PC=" +
                    (pluggedDevice?.let { describe(it) } ?: "none")
            )
            if (!current()) return
            cancel(registerTimeout)
            if (!registered) {
                registerCalled = false
                host = null
                stopSending()
            }
            on(LinkEvent.Registered(registered))
        }

        override fun onConnectionStateChanged(device: BluetoothDevice?, state: Int) {
            if (device == null) return
            val pc = pcOf(device)
            log("HID: ${describe(device)} is ${connectionName(state)}")
            if (!current()) return
            // The PC opening the mouse connection itself proves it knows the phone is a mouse.
            val byThePc = this@HidMouse.state.phase == LinkPhase.READY ||
                this@HidMouse.state.phase == LinkPhase.REGISTERING
            if (byThePc && (state == BluetoothProfile.STATE_CONNECTING || state == BluetoothProfile.STATE_CONNECTED)) {
                memory.rememberHalvopadPairing(device.address)
            }
            when (state) {
                BluetoothProfile.STATE_CONNECTING -> {
                    if (host == null) host = device
                    on(LinkEvent.HostState(pc, HostConnection.CONNECTING))
                }
                BluetoothProfile.STATE_CONNECTED -> {
                    cancel(connectTimeout)
                    val proxy = hid
                    val accepted = this@HidMouse.state.phase in ACCEPTS_CONNECTED
                    // Set the target before announcing CONNECTED, so the first reports go out.
                    if (proxy != null && accepted) {
                        host = device
                        target = Target(proxy, device)
                    }
                    on(LinkEvent.HostState(pc, HostConnection.CONNECTED))
                    if (!accepted) log("Ignored: another PC is already connected, or the mouse is not ready")
                }
                BluetoothProfile.STATE_DISCONNECTING ->
                    on(LinkEvent.HostState(pc, HostConnection.DISCONNECTING))
                BluetoothProfile.STATE_DISCONNECTED -> {
                    if (host?.address == device.address) {
                        cancel(connectTimeout)
                        host = null
                        stopSending()
                    }
                    on(LinkEvent.HostState(pc, HostConnection.DISCONNECTED))
                }
            }
        }

        override fun onGetReport(device: BluetoothDevice?, type: Byte, id: Byte, bufferSize: Int) {
            log("HID: PC asked for report type=$type id=$id; answering with an empty report")
            hid?.replyReport(device, type, id, MouseReport().encode())
        }

        override fun onSetReport(device: BluetoothDevice?, type: Byte, id: Byte, data: ByteArray?) {
            log("HID: PC set report type=$type id=$id (${data?.size ?: 0} bytes)")
            hid?.reportError(device, BluetoothHidDevice.ERROR_RSP_SUCCESS)
        }

        override fun onSetProtocol(device: BluetoothDevice?, protocol: Byte) {
            val name = if (protocol == BluetoothHidDevice.PROTOCOL_BOOT_MODE) "BOOT" else "REPORT"
            log("HID: PC set protocol $name")
        }

        override fun onInterruptData(device: BluetoothDevice?, reportId: Byte, data: ByteArray?) {
            log("HID: data from PC, report id=$reportId (${data?.size ?: 0} bytes)")
        }

        override fun onVirtualCableUnplug(device: BluetoothDevice?) {
            log("HID: ${device?.let { describe(it) } ?: "PC"} removed the pairing (virtual cable unplug)")
        }
    }

    // ---- connect and disconnect --------------------------------------------------------------

    /** The person tapped Connect: connect, and allow connecting by itself again later. */
    fun connect(device: BluetoothDevice) {
        memory.autoConnect = true
        autoConnectFailures = 0
        connectNow(device)
    }

    private fun connectNow(device: BluetoothDevice) {
        val proxy = hid
        if (proxy == null || !state.canConnect) {
            log("Connect ignored: not ready (${state.phase})")
            return
        }
        cancel(autoConnectTry)
        val pc = pcOf(device)
        on(LinkEvent.ConnectRequested(pc))
        host = device
        val accepted = proxy.connect(device)
        log("connect(${describe(device)}) returned $accepted")
        if (!accepted) {
            host = null
            return on(LinkEvent.ConnectRefused(pc))
        }
        connectTimeout = timeout(Connection.CONNECT_TIMEOUT_MS) {
            log("${pc.name} did not answer within ${Connection.CONNECT_TIMEOUT_MS} ms")
            host = null
            on(LinkEvent.ConnectTimedOut)
        }
    }

    /** The person tapped Disconnect: disconnect, and stop connecting by itself. */
    fun disconnect() {
        memory.autoConnect = false
        cancel(autoConnectTry)
        val proxy = hid
        val device = host
        if (proxy == null || device == null) {
            log("Disconnect ignored: no PC")
            return
        }
        cancel(connectTimeout)
        // Let go of every button before going, so nothing stays held on the PC.
        val last = target
        stopSending()
        sender.post {
            last?.let { sendTo(it, MouseReport()) }
            main.post {
                target = null
                log("disconnect(${describe(device)}) returned ${proxy.disconnect(device)}")
            }
        }
    }

    // ---- connect by itself (Phase 5) ---------------------------------------------------------

    private fun afterStateChange(before: LinkState, after: LinkState) {
        if (after.phase == LinkPhase.CONNECTED && before.phase != LinkPhase.CONNECTED) {
            autoConnectFailures = 0
            after.pc?.let { memory.lastPcAddress = it.address }
            memory.autoConnect = true
        }
        if (before.phase == LinkPhase.CONNECTING && after.phase == LinkPhase.READY) autoConnectFailures++
        if (before.phase == LinkPhase.REGISTERING && after.phase == LinkPhase.READY) registerTries = 0
        if (before.phase == LinkPhase.REGISTERING && after.phase == LinkPhase.ERROR) scheduleRegisterRetry()
        scheduleAutoConnect()
    }

    /**
     * Registering was refused, most likely because another controller app (ZORIN) has not let
     * go yet. Try again a moment later, a few times (see [RegisterRetry]).
     */
    private fun scheduleRegisterRetry() {
        cancel(registerRetry)
        registerRetry = null
        val delay = RegisterRetry.delayMs(registerTries)
        if (delay == null) {
            log("Registering still refused after ${RegisterRetry.MAX_TRIES} tries. Close the other app, then tap Try again.")
            return
        }
        registerTries++
        log("Registering again in ${delay / 1000} s (another app may still be letting go), try $registerTries of ${RegisterRetry.MAX_TRIES}")
        registerRetry = timeout(delay) {
            registerRetry = null
            val proxy = hid
            if (!wanted || state.phase != LinkPhase.ERROR || proxy == null) return@timeout
            if (registerCalled) {
                log("unregisterApp before trying again returned ${proxy.unregisterApp()}")
                registerCalled = false
            }
            register(proxy)
        }
    }

    private fun scheduleAutoConnect() {
        cancel(autoConnectTry)
        autoConnectTry = null
        if (!AutoConnect.shouldTry(state, wanted, memory.autoConnect, memory.lastPcAddress)) return
        val delay = AutoConnect.delayMs(autoConnectFailures)
        autoConnectTry = timeout(delay) {
            autoConnectTry = null
            if (!AutoConnect.shouldTry(state, wanted, memory.autoConnect, memory.lastPcAddress)) return@timeout
            val device = pairedDevice(memory.lastPcAddress)
            if (device == null) {
                log("The last PC is no longer paired; not connecting by itself")
                memory.lastPcAddress = null
                return@timeout
            }
            log("Connecting by itself to ${describe(device)} (try ${autoConnectFailures + 1})")
            connectNow(device)
        }
    }

    private fun pairedDevice(address: String?): BluetoothDevice? =
        if (address == null) null else adapter?.bondedDevices.orEmpty().firstOrNull { it.address == address }

    // ---- sending -----------------------------------------------------------------------------

    /** Queue a report. Never blocks: movement that piles up is merged (PLAN.md "Speed"). */
    override fun send(report: MouseReport) {
        if (target == null) {
            sender.post { noteDropped() }
            return
        }
        merger.push(report)
        if (drainQueued.compareAndSet(false, true)) sender.postDelayed(drain, SEND_TOKEN, 0)
    }

    /**
     * Send reports one after another, waiting each one's delay first. A pattern starts only
     * after the previous one has finished, so two quick taps on "Left click" give two clicks.
     */
    fun play(steps: List<TimedReport>) {
        sender.postDelayed({
            var at = maxOf(SystemClock.uptimeMillis(), patternsEndAt)
            for (step in steps) {
                at += step.delayMs
                sender.postAtTime({ sendNow(step.report) }, SEND_TOKEN, at)
            }
            patternsEndAt = at + PATTERN_GAP_MS
        }, SEND_TOKEN, 0)
    }

    private fun stopSending() {
        target = null
        merger.clear()
        sender.removeCallbacksAndMessages(SEND_TOKEN)
        drainQueued.set(false)
    }

    /** Sender thread only. */
    private fun sendNow(report: MouseReport) {
        val t = target ?: return noteDropped()
        sendTo(t, report)
    }

    /** Sender thread only. */
    private fun noteDropped() {
        dropped++
        if (dropped == 1 || dropped % 200 == 0) log("Send: no PC connected, $dropped report(s) dropped")
    }

    /** Sender thread only. */
    private fun sendTo(t: Target, report: MouseReport) {
        val ok = try {
            t.hid.sendReport(t.device, MouseDescriptor.REPORT_ID, report.encode())
        } catch (e: SecurityException) {
            false
        }
        if (!ok) {
            failed++
            if (failed == 1 || failed % 50 == 0) log("Send: sendReport failed ($failed so far)")
        }
    }

    // ---- helpers -----------------------------------------------------------------------------

    private fun on(event: LinkEvent) {
        val before = state
        state = Connection.next(state, event)
        if (state != before) {
            val pc = state.pc?.let { " ${it.name}" } ?: ""
            log("State: ${state.phase}$pc - ${state.message} (after $event)")
            afterStateChange(before, state)
            listeners.toList().forEach { it(state) }
        }
    }

    private fun timeout(delayMs: Long, block: () -> Unit): Runnable {
        val gen = generation
        val runnable = Runnable { if (gen == generation) block() }
        main.postDelayed(runnable, delayMs)
        return runnable
    }

    private fun cancel(runnable: Runnable?) {
        runnable?.let(main::removeCallbacks)
    }

    private fun cancelTimeouts() {
        cancel(profileTimeout)
        cancel(registerTimeout)
        cancel(connectTimeout)
        cancel(autoConnectTry)
        autoConnectTry = null
        cancel(registerRetry)
        registerRetry = null
    }

    private fun closeProxy(proxy: BluetoothProfile) {
        adapter?.closeProfileProxy(BluetoothProfile.HID_DEVICE, proxy)
    }

    private fun isOn(bt: BluetoothAdapter): Boolean = try {
        bt.isEnabled
    } catch (e: SecurityException) {
        false
    }

    private fun connectionName(state: Int) = when (state) {
        BluetoothProfile.STATE_CONNECTING -> "connecting"
        BluetoothProfile.STATE_CONNECTED -> "connected"
        BluetoothProfile.STATE_DISCONNECTING -> "disconnecting"
        BluetoothProfile.STATE_DISCONNECTED -> "disconnected"
        else -> "in state $state"
    }

    companion object {
        private val SEND_TOKEN = Any()

        /** Pause between two test patterns, so the PC sees them as separate actions. */
        private const val PATTERN_GAP_MS = 40L

        /**
         * Quality of service for reports to the PC: the values Google's WearMouse sample uses,
         * which work as a mouse on Windows, macOS and ChromeOS.
         */
        private val OUT_QOS = BluetoothHidDeviceAppQosSettings(
            BluetoothHidDeviceAppQosSettings.SERVICE_BEST_EFFORT, 800, 9, 0, 11250,
            BluetoothHidDeviceAppQosSettings.MAX,
        )

        /** Phases in which the mouse is registered with Android. */
        private val REGISTERED_PHASES = setOf(LinkPhase.READY, LinkPhase.CONNECTING, LinkPhase.CONNECTED)

        /** Phases in which [Connection] accepts a PC connecting (see its host rules). */
        private val ACCEPTS_CONNECTED = setOf(LinkPhase.READY, LinkPhase.REGISTERING, LinkPhase.CONNECTING)

        fun pcOf(device: BluetoothDevice): Pc = Pc(nameOf(device), device.address)

        fun nameOf(device: BluetoothDevice): String =
            try {
                device.name
            } catch (e: SecurityException) {
                null
            } ?: device.address

        fun describe(device: BluetoothDevice) = "${nameOf(device)} (${device.address})"

        fun hasConnectPermission(context: Context): Boolean {
            val permission =
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) Manifest.permission.BLUETOOTH_CONNECT
                else Manifest.permission.BLUETOOTH
            return context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED
        }

        fun hasAdvertisePermission(context: Context): Boolean {
            val permission =
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) Manifest.permission.BLUETOOTH_ADVERTISE
                else Manifest.permission.BLUETOOTH_ADMIN
            return context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED
        }
    }
}
