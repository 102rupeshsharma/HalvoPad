package com.halvopad.app.core

/** The answer on the "Mouse mode supported" line. */
enum class Support { CHECKING, YES, NO, CANNOT_CHECK }

/** The states from PLAN.md Phase 1. PROFILE_PENDING and REGISTERING are both "getting ready". */
enum class LinkPhase {
    STOPPED,
    BLUETOOTH_OFF,
    NO_PERMISSION,
    NOT_SUPPORTED,
    PROFILE_PENDING,
    REGISTERING,
    READY,
    CONNECTING,
    CONNECTED,
    ERROR;

    val isGettingReady: Boolean get() = this == PROFILE_PENDING || this == REGISTERING
}

/** A PC, as Bluetooth names it. */
data class Pc(val name: String, val address: String)

/** What Android's onConnectionStateChanged reports about a PC. */
enum class HostConnection { CONNECTING, CONNECTED, DISCONNECTING, DISCONNECTED }

data class LinkState(
    val phase: LinkPhase = LinkPhase.STOPPED,
    val message: String = "Not started.",
    /** The PC being connected or connected; null in every other phase. */
    val pc: Pc? = null,
    /** Android accepted the mouse at least once since the last Reset. */
    val everRegistered: Boolean = false,
) {
    val support: Support
        get() = when {
            everRegistered -> Support.YES
            phase == LinkPhase.NOT_SUPPORTED -> Support.NO
            phase.isGettingReady -> Support.CHECKING
            else -> Support.CANNOT_CHECK
        }

    val canConnect: Boolean get() = phase == LinkPhase.READY
    val canDisconnect: Boolean get() = phase == LinkPhase.CONNECTING || phase == LinkPhase.CONNECTED
    val canSend: Boolean get() = phase == LinkPhase.CONNECTED
}

sealed class LinkEvent {
    object NoBluetoothHardware : LinkEvent()
    object BluetoothOff : LinkEvent()
    object PermissionMissing : LinkEvent()

    /** getProfileProxy was called. */
    object ProfileRequested : LinkEvent()
    /** getProfileProxy returned false. */
    object ProfileRefused : LinkEvent()
    object ProfileArrived : LinkEvent()
    object ProfileTimedOut : LinkEvent()
    /** onServiceDisconnected without us asking. */
    object ProfileLost : LinkEvent()

    /** registerApp is being called again with a profile we already hold. */
    object RegisterRequested : LinkEvent()
    /** registerApp returned false. */
    object RegisterRefused : LinkEvent()
    data class Registered(val registered: Boolean) : LinkEvent()
    object RegisterTimedOut : LinkEvent()

    data class ConnectRequested(val pc: Pc) : LinkEvent()
    /** connect() returned false. */
    data class ConnectRefused(val pc: Pc) : LinkEvent()
    object ConnectTimedOut : LinkEvent()
    data class HostState(val pc: Pc, val state: HostConnection) : LinkEvent()

    /** The app gave the mouse back on purpose. */
    object Stopped : LinkEvent()
    /** "Try again": forget everything, including a NOT_SUPPORTED answer. */
    object Reset : LinkEvent()

    override fun toString(): String = javaClass.simpleName
}

/**
 * Connection state rules. Pure: the Bluetooth code reports what happened as [LinkEvent]s, and
 * this decides what the screen says. Events that do not fit the current state (late timers,
 * callbacks after we gave up) leave it unchanged.
 */
object Connection {
    const val PROFILE_TIMEOUT_MS = 6_000L
    const val REGISTER_TIMEOUT_MS = 6_000L
    const val CONNECT_TIMEOUT_MS = 15_000L

    private val ACTIVE = setOf(
        LinkPhase.PROFILE_PENDING, LinkPhase.REGISTERING,
        LinkPhase.READY, LinkPhase.CONNECTING, LinkPhase.CONNECTED,
    )

    fun next(s: LinkState, e: LinkEvent): LinkState {
        if (e == LinkEvent.Reset) return LinkState()
        // A "not supported" answer stays until Reset.
        if (s.phase == LinkPhase.NOT_SUPPORTED) return s

        return when (e) {
            LinkEvent.NoBluetoothHardware ->
                s.to(LinkPhase.NOT_SUPPORTED, "This phone has no Bluetooth.")

            LinkEvent.BluetoothOff ->
                s.to(LinkPhase.BLUETOOTH_OFF, "Bluetooth is off. Turn it on to use the mouse.")

            LinkEvent.PermissionMissing ->
                s.to(
                    LinkPhase.NO_PERMISSION,
                    "Bluetooth permission not given, so the mouse cannot start. " +
                        "Tap \"Grant permission\".",
                )

            LinkEvent.ProfileRequested ->
                if (s.phase in RESTARTABLE) {
                    s.to(LinkPhase.PROFILE_PENDING, "Asking Android for the Bluetooth mouse profile...")
                } else s

            LinkEvent.ProfileRefused ->
                if (s.phase == LinkPhase.PROFILE_PENDING) {
                    failed(s, "Android refused to give the Bluetooth mouse profile (getProfileProxy returned false).")
                } else s

            LinkEvent.ProfileArrived ->
                if (s.phase == LinkPhase.PROFILE_PENDING) {
                    s.to(LinkPhase.REGISTERING, "Registering as a Bluetooth mouse...")
                } else s

            LinkEvent.ProfileTimedOut ->
                if (s.phase == LinkPhase.PROFILE_PENDING) {
                    failed(
                        s,
                        "The Bluetooth mouse profile never arrived (waited ${PROFILE_TIMEOUT_MS / 1000} s). " +
                            "The phone maker may have switched it off.",
                    )
                } else s

            LinkEvent.ProfileLost ->
                if (s.phase in ACTIVE) {
                    s.to(LinkPhase.ERROR, "The Bluetooth service stopped. Tap \"Try again\".")
                } else s

            LinkEvent.RegisterRequested ->
                if (s.phase == LinkPhase.STOPPED || s.phase == LinkPhase.ERROR) {
                    s.to(LinkPhase.REGISTERING, "Registering as a Bluetooth mouse...")
                } else s

            LinkEvent.RegisterRefused ->
                if (s.phase == LinkPhase.REGISTERING) {
                    busy(s, "Android refused to register the mouse (registerApp returned false).")
                } else s

            is LinkEvent.Registered -> registered(s, e.registered)

            LinkEvent.RegisterTimedOut ->
                if (s.phase == LinkPhase.REGISTERING) {
                    busy(s, "Registration was never confirmed (waited ${REGISTER_TIMEOUT_MS / 1000} s).")
                } else s

            is LinkEvent.ConnectRequested ->
                if (s.phase == LinkPhase.READY) {
                    s.copy(phase = LinkPhase.CONNECTING, message = "Connecting to ${e.pc.name}...", pc = e.pc)
                } else s

            is LinkEvent.ConnectRefused ->
                if (s.phase == LinkPhase.CONNECTING && s.pc?.address == e.pc.address) {
                    s.to(
                        LinkPhase.READY,
                        "Could not start connecting to ${e.pc.name}. Is it still paired with this phone?",
                    )
                } else s

            LinkEvent.ConnectTimedOut ->
                if (s.phase == LinkPhase.CONNECTING) {
                    s.to(
                        LinkPhase.READY,
                        "${s.pc?.name ?: "The PC"} did not answer within ${CONNECT_TIMEOUT_MS / 1000} s. " +
                            "Is its Bluetooth on, and is it near?",
                    )
                } else s

            is LinkEvent.HostState -> host(s, e.pc, e.state)

            LinkEvent.Stopped -> s.to(LinkPhase.STOPPED, "Stopped.")

            LinkEvent.Reset -> LinkState() // handled above
        }
    }

    /** Phases from which a fresh start (profile request) is allowed. */
    private val RESTARTABLE = setOf(
        LinkPhase.STOPPED, LinkPhase.BLUETOOTH_OFF, LinkPhase.NO_PERMISSION, LinkPhase.ERROR,
    )

    private fun registered(s: LinkState, registered: Boolean): LinkState = when {
        registered && s.phase == LinkPhase.REGISTERING ->
            s.copy(
                phase = LinkPhase.READY,
                message = "Ready. Waiting for the PC to connect.",
                pc = null,
                everRegistered = true,
            )

        !registered && s.phase == LinkPhase.REGISTERING ->
            busy(s, "Android rejected the mouse registration (onAppStatusChanged registered=false).")

        // Android took the mouse away, for example because the app left the screen.
        !registered && (s.phase == LinkPhase.READY || s.canDisconnect) ->
            s.to(LinkPhase.STOPPED, "Android stopped the mouse. It starts again when Halvopad is on screen.")

        else -> s
    }

    private fun host(s: LinkState, pc: Pc, state: HostConnection): LinkState = when (state) {
        HostConnection.CONNECTING ->
            if (s.phase == LinkPhase.READY ||
                (s.phase == LinkPhase.CONNECTING && s.pc?.address == pc.address)
            ) {
                s.copy(phase = LinkPhase.CONNECTING, message = "Connecting to ${pc.name}...", pc = pc)
            } else s

        HostConnection.CONNECTED ->
            // Accept whichever PC really connected, unless one is already connected
            // (more than one PC at a time is not in this version).
            if (s.phase == LinkPhase.READY || s.phase == LinkPhase.REGISTERING ||
                s.phase == LinkPhase.CONNECTING
            ) {
                s.copy(
                    phase = LinkPhase.CONNECTED,
                    message = "Connected to ${pc.name}.",
                    pc = pc,
                    everRegistered = true,
                )
            } else s

        HostConnection.DISCONNECTING -> s

        HostConnection.DISCONNECTED ->
            if (s.canDisconnect && s.pc?.address == pc.address) {
                s.to(LinkPhase.READY, "Disconnected from ${pc.name}. Ready for the PC to connect again.")
            } else s
    }

    /**
     * The profile is there, but registering failed. Android lets only one app at a time be a
     * Bluetooth mouse, keyboard or controller, so this almost always means another app (such as
     * the ZORIN gamepad) holds that slot. It is not proof that the phone cannot do it: an error
     * that "Try again" can clear, never "not supported".
     */
    private fun busy(s: LinkState, what: String): LinkState =
        s.to(
            LinkPhase.ERROR,
            "$what Another app is probably using Bluetooth controller mode (for example ZORIN). " +
                "Close that app, then tap \"Try again\".",
        )

    /** Before the first registration a failure means "not supported"; after it, just an error. */
    private fun failed(s: LinkState, reason: String): LinkState =
        if (s.everRegistered) s.to(LinkPhase.ERROR, reason) else s.to(LinkPhase.NOT_SUPPORTED, reason)

    /** Change phase and message. The PC is kept only while connecting or connected. */
    private fun LinkState.to(phase: LinkPhase, message: String): LinkState =
        copy(
            phase = phase,
            message = message,
            pc = if (phase == LinkPhase.CONNECTING || phase == LinkPhase.CONNECTED) pc else null,
        )
}
