package com.halvopad.app.core

import com.halvopad.app.core.LinkEvent.BluetoothOff
import com.halvopad.app.core.LinkEvent.ConnectRefused
import com.halvopad.app.core.LinkEvent.ConnectRequested
import com.halvopad.app.core.LinkEvent.ConnectTimedOut
import com.halvopad.app.core.LinkEvent.HostState
import com.halvopad.app.core.LinkEvent.NoBluetoothHardware
import com.halvopad.app.core.LinkEvent.PermissionMissing
import com.halvopad.app.core.LinkEvent.ProfileArrived
import com.halvopad.app.core.LinkEvent.ProfileLost
import com.halvopad.app.core.LinkEvent.ProfileRefused
import com.halvopad.app.core.LinkEvent.ProfileRequested
import com.halvopad.app.core.LinkEvent.ProfileTimedOut
import com.halvopad.app.core.LinkEvent.RegisterRefused
import com.halvopad.app.core.LinkEvent.RegisterRequested
import com.halvopad.app.core.LinkEvent.RegisterTimedOut
import com.halvopad.app.core.LinkEvent.Registered
import com.halvopad.app.core.LinkEvent.Reset
import com.halvopad.app.core.LinkEvent.Stopped
import com.halvopad.app.core.LinkPhase.BLUETOOTH_OFF
import com.halvopad.app.core.LinkPhase.CONNECTED
import com.halvopad.app.core.LinkPhase.CONNECTING
import com.halvopad.app.core.LinkPhase.ERROR
import com.halvopad.app.core.LinkPhase.NOT_SUPPORTED
import com.halvopad.app.core.LinkPhase.NO_PERMISSION
import com.halvopad.app.core.LinkPhase.PROFILE_PENDING
import com.halvopad.app.core.LinkPhase.READY
import com.halvopad.app.core.LinkPhase.REGISTERING
import com.halvopad.app.core.LinkPhase.STOPPED
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Connection state rules, driven the way the Bluetooth code drives them: a fake sequence of
 * Android callbacks in, the screen state out.
 */
class ConnectionTest {

    private val desktop = Pc("DESKTOP-1", "AA:BB:CC:00:00:01")
    private val laptop = Pc("LAPTOP-2", "AA:BB:CC:00:00:02")

    private fun run(vararg events: LinkEvent, from: LinkState = LinkState()) =
        events.fold(from) { state, event -> Connection.next(state, event) }

    private val ready = run(ProfileRequested, ProfileArrived, Registered(true))
    private val connected = run(ConnectRequested(desktop), HostState(desktop, HostConnection.CONNECTED), from = ready)

    // ---- getting ready (the Phase 0 support check) --------------------------------------------

    @Test
    fun `ready and YES only after the profile arrives and registration is confirmed`() {
        assertEquals(Support.CHECKING, run(ProfileRequested).support)
        assertEquals(PROFILE_PENDING, run(ProfileRequested).phase)
        assertEquals(REGISTERING, run(ProfileRequested, ProfileArrived).phase)
        assertEquals(READY, ready.phase)
        assertEquals(Support.YES, ready.support)
        assertTrue(ready.canConnect)
    }

    @Test
    fun `registration confirmed without the profile ever arriving is ignored`() {
        val state = run(ProfileRequested, Registered(true))
        assertEquals(PROFILE_PENDING, state.phase)
        assertEquals(Support.CHECKING, state.support)
    }

    @Test
    fun `NO when Android refuses the profile request`() {
        val state = run(ProfileRequested, ProfileRefused)
        assertEquals(NOT_SUPPORTED, state.phase)
        assertEquals(Support.NO, state.support)
        assertTrue(state.message.contains("getProfileProxy"))
    }

    @Test
    fun `NO when the profile never arrives`() {
        val state = run(ProfileRequested, ProfileTimedOut)
        assertEquals(Support.NO, state.support)
        assertTrue(state.message.contains("never arrived"))
    }

    @Test
    fun `registerApp refused means another app holds controller mode - an error to retry, not NO`() {
        val state = run(ProfileRequested, ProfileArrived, RegisterRefused)
        assertEquals(ERROR, state.phase)
        assertEquals(Support.CANNOT_CHECK, state.support)
        assertTrue(state.message.contains("registerApp"))
        assertTrue(state.message.contains("Another app"))
        assertTrue(state.message.contains("Try again"))
    }

    @Test
    fun `registration rejected in the callback is also another app, not NO`() {
        val state = run(ProfileRequested, ProfileArrived, Registered(false))
        assertEquals(ERROR, state.phase)
        assertEquals(Support.CANNOT_CHECK, state.support)
    }

    @Test
    fun `registration never confirmed is an error to retry, not NO`() {
        val state = run(ProfileRequested, ProfileArrived, RegisterTimedOut)
        assertEquals(ERROR, state.phase)
        assertEquals(Support.CANNOT_CHECK, state.support)
    }

    @Test
    fun `after the other app lets go, trying again registers and gives YES`() {
        val busy = run(ProfileRequested, ProfileArrived, RegisterRefused)
        val again = run(RegisterRequested, Registered(true), from = busy)
        assertEquals(READY, again.phase)
        assertEquals(Support.YES, again.support)
    }

    @Test
    fun `NO when the phone has no Bluetooth`() {
        assertEquals(Support.NO, run(NoBluetoothHardware).support)
    }

    @Test
    fun `Bluetooth off or missing permission means not checked, not NO`() {
        val off = run(BluetoothOff)
        assertEquals(BLUETOOTH_OFF, off.phase)
        assertEquals(Support.CANNOT_CHECK, off.support)

        val noPermission = run(PermissionMissing)
        assertEquals(NO_PERMISSION, noPermission.phase)
        assertEquals(Support.CANNOT_CHECK, noPermission.support)
        assertTrue(noPermission.message.contains("permission"))
    }

    @Test
    fun `Bluetooth turned off while getting ready gives no verdict`() {
        val state = run(ProfileRequested, ProfileArrived, BluetoothOff)
        assertEquals(BLUETOOTH_OFF, state.phase)
        assertEquals(Support.CANNOT_CHECK, state.support)
    }

    @Test
    fun `losing the profile while getting ready is an error, not NO`() {
        val state = run(ProfileRequested, ProfileArrived, ProfileLost)
        assertEquals(ERROR, state.phase)
        assertEquals(Support.CANNOT_CHECK, state.support)
    }

    @Test
    fun `a start is allowed again after Bluetooth off, no permission or an error`() {
        assertEquals(PROFILE_PENDING, run(BluetoothOff, ProfileRequested).phase)
        assertEquals(PROFILE_PENDING, run(PermissionMissing, ProfileRequested).phase)
        assertEquals(PROFILE_PENDING, run(ProfileRequested, ProfileLost, ProfileRequested).phase)
    }

    @Test
    fun `NOT_SUPPORTED stays until Reset`() {
        val no = run(ProfileRequested, ProfileTimedOut)
        val after = run(ProfileRequested, ProfileArrived, Registered(true), BluetoothOff, from = no)
        assertEquals(NOT_SUPPORTED, after.phase)
        assertEquals(LinkState(), run(Reset, from = no))
    }

    @Test
    fun `Reset starts over from any state`() {
        assertEquals(LinkState(), run(Reset, from = connected))
        assertEquals(Support.CANNOT_CHECK, run(Reset, from = connected).support)
    }

    @Test
    fun `a late profile timeout during registration is ignored`() {
        assertEquals(REGISTERING, run(ProfileRequested, ProfileArrived, ProfileTimedOut).phase)
    }

    @Test
    fun `a late register timeout after ready is ignored`() {
        assertEquals(ready, run(RegisterTimedOut, from = ready))
    }

    @Test
    fun `asking again while getting ready or ready changes nothing`() {
        assertEquals(REGISTERING, run(ProfileRequested, ProfileArrived, ProfileRequested).phase)
        assertEquals(ready, run(ProfileRequested, from = ready))
        assertEquals(ready, run(RegisterRequested, from = ready))
    }

    // ---- connecting --------------------------------------------------------------------------

    @Test
    fun `connect - ready, connecting, connected with the PC name`() {
        val connecting = run(ConnectRequested(desktop), from = ready)
        assertEquals(CONNECTING, connecting.phase)
        assertEquals(desktop, connecting.pc)
        assertTrue(connecting.canDisconnect)
        assertFalse(connecting.canSend)

        assertEquals(CONNECTED, connected.phase)
        assertEquals(desktop, connected.pc)
        assertTrue(connected.message.contains("DESKTOP-1"))
        assertTrue(connected.canSend)
        assertFalse(connected.canConnect)
    }

    @Test
    fun `the PC can connect on its own, for example right after pairing`() {
        val state = run(
            HostState(laptop, HostConnection.CONNECTING),
            HostState(laptop, HostConnection.CONNECTED),
            from = ready,
        )
        assertEquals(CONNECTED, state.phase)
        assertEquals(laptop, state.pc)
    }

    @Test
    fun `connect is only possible when ready`() {
        val gettingReady = run(ProfileRequested, ProfileArrived)
        assertEquals(gettingReady, run(ConnectRequested(desktop), from = gettingReady))
        assertEquals(connected, run(ConnectRequested(laptop), from = connected))
        assertFalse(LinkState().canConnect)
    }

    @Test
    fun `connect refused goes back to ready with an explanation`() {
        val state = run(ConnectRequested(desktop), ConnectRefused(desktop), from = ready)
        assertEquals(READY, state.phase)
        assertNull(state.pc)
        assertTrue(state.message.contains("DESKTOP-1"))
    }

    @Test
    fun `no answer from the PC goes back to ready`() {
        val state = run(ConnectRequested(desktop), ConnectTimedOut, from = ready)
        assertEquals(READY, state.phase)
        assertTrue(state.message.contains("did not answer"))
    }

    @Test
    fun `a late connect timeout after connecting is ignored`() {
        assertEquals(connected, run(ConnectTimedOut, from = connected))
    }

    @Test
    fun `disconnect goes back to ready and forgets the PC`() {
        val state = run(
            HostState(desktop, HostConnection.DISCONNECTING),
            HostState(desktop, HostConnection.DISCONNECTED),
            from = connected,
        )
        assertEquals(READY, state.phase)
        assertNull(state.pc)
        assertTrue(state.canConnect)
        assertEquals(Support.YES, state.support)
    }

    @Test
    fun `a failed connection attempt that ends in disconnected goes back to ready`() {
        val state = run(
            ConnectRequested(desktop),
            HostState(desktop, HostConnection.DISCONNECTED),
            from = ready,
        )
        assertEquals(READY, state.phase)
    }

    @Test
    fun `another PC disconnecting does not touch the connected one`() {
        assertEquals(connected, run(HostState(laptop, HostConnection.DISCONNECTED), from = connected))
    }

    @Test
    fun `a second PC connecting while one is connected is ignored`() {
        assertEquals(connected, run(HostState(laptop, HostConnection.CONNECTED), from = connected))
    }

    // ---- interruptions -----------------------------------------------------------------------

    @Test
    fun `Android unregistering the mouse while connected stops it, then it registers again`() {
        val stopped = run(Registered(false), from = connected)
        assertEquals(STOPPED, stopped.phase)
        assertNull(stopped.pc)
        assertEquals(Support.YES, stopped.support)

        val again = run(RegisterRequested, Registered(true), from = stopped)
        assertEquals(READY, again.phase)
    }

    @Test
    fun `Bluetooth off while connected, then on again`() {
        val off = run(BluetoothOff, from = connected)
        assertEquals(BLUETOOTH_OFF, off.phase)
        assertNull(off.pc)
        assertFalse(off.canSend)

        val back = run(ProfileRequested, ProfileArrived, Registered(true), from = off)
        assertEquals(READY, back.phase)
        assertEquals(Support.YES, back.support)
    }

    @Test
    fun `losing the profile while connected is an error`() {
        val state = run(ProfileLost, from = connected)
        assertEquals(ERROR, state.phase)
        assertNull(state.pc)
        assertFalse(state.canSend)
    }

    @Test
    fun `after a first success, a failed registration is an error, not NO`() {
        val state = run(
            BluetoothOff, ProfileRequested, ProfileArrived, RegisterRefused,
            from = ready,
        )
        assertEquals(ERROR, state.phase)
        assertEquals(Support.YES, state.support)
    }

    @Test
    fun `stopping on purpose forgets the PC`() {
        val state = run(Stopped, from = connected)
        assertEquals(STOPPED, state.phase)
        assertNull(state.pc)
        assertFalse(state.canSend)
    }

    @Test
    fun `our own unregister callback after stopping changes nothing`() {
        val stopped = run(Stopped, from = connected)
        assertEquals(stopped, run(Registered(false), ProfileLost, from = stopped))
    }
}
