package com.halvopad.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsAndAutoConnectTest {

    // ---- settings ----------------------------------------------------------------------------

    @Test
    fun `defaults match the plan`() {
        val s = Settings()
        assertEquals(22, s.stripPercent)
        assertEquals(24f, s.scrollStepDp, 1e-6f) // 1 step per 24dp
        assertFalse(s.reverseScroll)
        assertTrue(s.vibration)
        assertEquals(5, s.pointerSpeed)
    }

    @Test
    fun `faster scroll setting means less finger travel per step`() {
        assertTrue(Settings(scrollSpeed = 10).scrollStepDp < Settings(scrollSpeed = 5).scrollStepDp)
        assertTrue(Settings(scrollSpeed = 1).scrollStepDp > Settings(scrollSpeed = 5).scrollStepDp)
    }

    @Test
    fun `settings save and load round trip`() {
        val s = Settings(pointerSpeed = 8, scrollSpeed = 3, reverseScroll = true, vibration = false, stripPercent = 30)
        assertEquals(s, SettingsCodec.decode(SettingsCodec.encode(s)))
    }

    @Test
    fun `show as Halvopad is on by default and its off choice is saved`() {
        assertTrue(Settings().showAsHalvopad)
        val off = Settings(showAsHalvopad = false)
        assertFalse(SettingsCodec.decode(SettingsCodec.encode(off)).showAsHalvopad)
    }

    @Test
    fun `nothing saved yet gives the defaults`() {
        assertEquals(Settings(), SettingsCodec.decode(emptyMap<String, Any>()))
    }

    @Test
    fun `out of range or wrong type values fall back safely`() {
        val loaded = SettingsCodec.decode(
            mapOf(
                SettingsCodec.POINTER_SPEED to 99,
                SettingsCodec.SCROLL_SPEED to "fast",
                SettingsCodec.STRIP_PERCENT to 2,
                SettingsCodec.VIBRATION to "yes",
            ),
        )
        assertEquals(Settings.MAX_LEVEL, loaded.pointerSpeed)
        assertEquals(Settings.DEFAULT_LEVEL, loaded.scrollSpeed)
        assertEquals(Settings.MIN_STRIP_PERCENT, loaded.stripPercent)
        assertTrue(loaded.vibration)
    }

    @Test
    fun `gesture config follows the settings`() {
        val c = GestureConfig.from(Settings(pointerSpeed = 7, scrollSpeed = 10, reverseScroll = true), density = 2f)
        assertEquals(7, c.pointerSpeed)
        assertEquals(12f, c.scrollStepDp, 1e-6f)
        assertTrue(c.reverseScroll)
        assertEquals(2f, c.density, 1e-6f)
    }

    // ---- auto-connect ------------------------------------------------------------------------

    private val ready = LinkState(phase = LinkPhase.READY, everRegistered = true)

    @Test
    fun `auto-connect tries when ready, on screen, enabled and a PC is remembered`() {
        assertTrue(AutoConnect.shouldTry(ready, onScreen = true, enabled = true, lastPcAddress = "AA"))
    }

    @Test
    fun `auto-connect does not try off screen, when disabled, or with no remembered PC`() {
        assertFalse(AutoConnect.shouldTry(ready, onScreen = false, enabled = true, lastPcAddress = "AA"))
        assertFalse(AutoConnect.shouldTry(ready, onScreen = true, enabled = false, lastPcAddress = "AA"))
        assertFalse(AutoConnect.shouldTry(ready, onScreen = true, enabled = true, lastPcAddress = null))
        assertFalse(AutoConnect.shouldTry(ready, onScreen = true, enabled = true, lastPcAddress = ""))
    }

    @Test
    fun `auto-connect only tries from ready`() {
        for (phase in LinkPhase.values().filter { it != LinkPhase.READY }) {
            assertFalse(
                phase.name,
                AutoConnect.shouldTry(ready.copy(phase = phase), onScreen = true, enabled = true, lastPcAddress = "AA"),
            )
        }
    }

    @Test
    fun `auto-connect waits longer after each failure, up to 30 s`() {
        assertEquals(300L, AutoConnect.delayMs(0))
        assertEquals(2_000L, AutoConnect.delayMs(1))
        assertEquals(4_000L, AutoConnect.delayMs(2))
        assertEquals(16_000L, AutoConnect.delayMs(4))
        assertEquals(30_000L, AutoConnect.delayMs(5))
        assertEquals(30_000L, AutoConnect.delayMs(500))
    }

    // ---- registering again after another app (ZORIN) let go ---------------------------------

    @Test
    fun `refused registration is retried after 1, 2, 4 and 8 seconds, then it stops`() {
        assertEquals(listOf(1_000L, 2_000L, 4_000L, 8_000L), (0 until 4).map { RegisterRetry.delayMs(it) })
        assertEquals(null, RegisterRetry.delayMs(RegisterRetry.MAX_TRIES))
        assertEquals(null, RegisterRetry.delayMs(-1))
    }

    // ---- interruptions (PLAN.md Phase 5), as connection states ------------------------------

    private val pc = Pc("DESKTOP-1", "AA:BB")
    private val connected = Connection.next(
        Connection.next(ready, LinkEvent.ConnectRequested(pc)),
        LinkEvent.HostState(pc, HostConnection.CONNECTED),
    )

    private fun after(vararg events: LinkEvent) = events.fold(connected) { s, e -> Connection.next(s, e) }

    @Test
    fun `PC asleep or out of range - disconnected, back to ready, auto-connect will retry`() {
        val s = after(LinkEvent.HostState(pc, HostConnection.DISCONNECTED))
        assertEquals(LinkPhase.READY, s.phase)
        assertTrue(AutoConnect.shouldTry(s, onScreen = true, enabled = true, lastPcAddress = pc.address))
    }

    @Test
    fun `app in background, phone locked or incoming call - Android unregisters, then ready again on return`() {
        val away = after(LinkEvent.Registered(false))
        assertEquals(LinkPhase.STOPPED, away.phase)
        val back = Connection.next(Connection.next(away, LinkEvent.RegisterRequested), LinkEvent.Registered(true))
        assertEquals(LinkPhase.READY, back.phase)
        assertTrue(AutoConnect.shouldTry(back, onScreen = true, enabled = true, lastPcAddress = pc.address))
    }

    @Test
    fun `Bluetooth turned off - explained, then ready again when it comes back`() {
        val off = after(LinkEvent.BluetoothOff)
        assertEquals(LinkPhase.BLUETOOTH_OFF, off.phase)
        assertTrue(off.message.contains("Bluetooth is off"))
        val back = listOf(LinkEvent.ProfileRequested, LinkEvent.ProfileArrived, LinkEvent.Registered(true))
            .fold(off) { s, e -> Connection.next(s, e) }
        assertEquals(LinkPhase.READY, back.phase)
    }

    @Test
    fun `permission removed - explained with a fix, no verdict lost`() {
        val s = after(LinkEvent.PermissionMissing)
        assertEquals(LinkPhase.NO_PERMISSION, s.phase)
        assertTrue(s.message.contains("Grant permission"))
        assertEquals(Support.YES, s.support)
    }
}
