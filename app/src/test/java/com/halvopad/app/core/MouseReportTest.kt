package com.halvopad.app.core

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MouseReportTest {

    private fun bytes(vararg values: Int) = ByteArray(values.size) { values[it].toByte() }

    // ---- encoding ----------------------------------------------------------------------------

    @Test
    fun `encodes 4 bytes in the order buttons, x, y, wheel`() {
        assertArrayEquals(bytes(0, 5, 6, 7), MouseReport(dx = 5, dy = 6, wheel = 7).encode())
        assertEquals(MouseDescriptor.REPORT_SIZE_BYTES, MouseReport().encode().size)
    }

    @Test
    fun `button bits - left is bit 0, right is bit 1, middle is bit 2`() {
        assertEquals(0x01, MouseReport(buttons = Buttons.LEFT).encode()[0].toInt())
        assertEquals(0x02, MouseReport(buttons = Buttons.RIGHT).encode()[0].toInt())
        assertEquals(0x04, MouseReport(buttons = Buttons.MIDDLE).encode()[0].toInt())
        assertEquals(0x03, MouseReport(buttons = Buttons.LEFT or Buttons.RIGHT).encode()[0].toInt())
        assertEquals(0x00, MouseReport().encode()[0].toInt())
    }

    @Test
    fun `negative values are two's complement bytes`() {
        assertArrayEquals(bytes(0, 0xFF, 0x81, 0xFF), MouseReport(dx = -1, dy = -127, wheel = -1).encode())
    }

    @Test
    fun `limits are accepted`() {
        assertArrayEquals(bytes(7, 127, -127, 127), MouseReport(Buttons.ALL, 127, -127, 127).encode())
    }

    @Test
    fun `values outside the limits are rejected`() {
        assertRejected { MouseReport(dx = 128) }
        assertRejected { MouseReport(dx = -128) }
        assertRejected { MouseReport(dy = 200) }
        assertRejected { MouseReport(wheel = -128) }
        assertRejected { MouseReport(buttons = 8) }
        assertRejected { MouseReport(buttons = -1) }
    }

    private fun assertRejected(block: () -> Unit) {
        val failed = try {
            block()
            false
        } catch (e: IllegalArgumentException) {
            true
        }
        assertTrue("expected IllegalArgumentException", failed)
    }

    // ---- splitting ---------------------------------------------------------------------------

    @Test
    fun `small movement is one report`() {
        assertEquals(listOf(MouseReport(dx = 10, dy = -20)), MouseReport.split(0, 10, -20))
    }

    @Test
    fun `no movement still gives one report, so a button change is sent`() {
        assertEquals(listOf(MouseReport(buttons = Buttons.LEFT)), MouseReport.split(Buttons.LEFT, 0, 0))
    }

    @Test
    fun `exactly the limit is one report`() {
        assertEquals(1, MouseReport.split(0, 127, -127, 127).size)
    }

    @Test
    fun `large movement is split into reports within the limits that add up exactly`() {
        for ((dx, dy) in listOf(128 to 0, 300 to -45, -1000 to 999, 0 to -254, 12345 to 1)) {
            val parts = MouseReport.split(0, dx, dy)
            assertTrue(parts.all { it.dx in -127..127 && it.dy in -127..127 })
            assertEquals("dx for $dx,$dy", dx, parts.sumOf { it.dx })
            assertEquals("dy for $dx,$dy", dy, parts.sumOf { it.dy })
        }
    }

    @Test
    fun `split uses as few reports as possible`() {
        assertEquals(2, MouseReport.split(0, 128, 0).size)
        assertEquals(2, MouseReport.split(0, 254, 0).size)
        assertEquals(3, MouseReport.split(0, 255, 0).size)
        assertEquals(8, MouseReport.split(0, 0, -1000).size)
    }

    @Test
    fun `split spreads movement evenly so the pointer goes in a straight line`() {
        assertEquals(listOf(100, 100, 100), MouseReport.split(0, 300, 0).map { it.dx })
        val parts = MouseReport.split(0, 300, 30)
        assertEquals(listOf(10, 10, 10), parts.map { it.dy })
    }

    @Test
    fun `every split piece keeps the held buttons`() {
        val parts = MouseReport.split(Buttons.LEFT, 500, 0)
        assertTrue(parts.size > 1)
        assertTrue(parts.all { it.buttons == Buttons.LEFT })
    }

    @Test
    fun `wheel is split too`() {
        val parts = MouseReport.split(0, 0, 0, wheel = -300)
        assertTrue(parts.all { it.wheel in -127..127 })
        assertEquals(-300, parts.sumOf { it.wheel })
    }

    @Test
    fun `huge movement does not overflow`() {
        val parts = MouseReport.split(0, Int.MAX_VALUE / 1000, Int.MIN_VALUE / 1000)
        assertEquals(Int.MAX_VALUE / 1000, parts.sumOf { it.dx })
        assertEquals(Int.MIN_VALUE / 1000, parts.sumOf { it.dy })
    }
}
