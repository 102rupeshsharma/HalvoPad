package com.halvopad.app.core

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Walks the HID report descriptor item by item, the way the PC reads it, and checks that it
 * describes exactly the 4-byte report in PLAN.md.
 */
class MouseDescriptorTest {

    private class Summary(
        val inputBits: Int,
        val reportIds: List<Int>,
        val openCollections: Int,
        val usagePageThenUsage: Pair<Int, Int>,
    )

    private fun walk(bytes: ByteArray): Summary {
        var i = 0
        var reportSize = 0
        var reportCount = 0
        var inputBits = 0
        var depth = 0
        val reportIds = mutableListOf<Int>()
        val firstTwo = mutableListOf<Int>()
        while (i < bytes.size) {
            val prefix = bytes[i].toInt() and 0xFF
            val size = when (prefix and 0x03) { 3 -> 4; else -> prefix and 0x03 }
            var data = 0
            for (k in 0 until size) data = data or ((bytes[i + 1 + k].toInt() and 0xFF) shl (8 * k))
            if (firstTwo.size < 2) firstTwo += data
            when (prefix and 0xFC) {
                0x74 -> reportSize = data
                0x94 -> reportCount = data
                0x84 -> reportIds += data
                0x80 -> inputBits += reportSize * reportCount
                0xA0 -> depth++
                0xC0 -> depth--
            }
            i += 1 + size
        }
        return Summary(inputBits, reportIds, depth, firstTwo[0] to firstTwo[1])
    }

    @Test
    fun `descriptor describes a 4-byte mouse report`() {
        val summary = walk(MouseDescriptor.bytes)
        assertEquals(MouseDescriptor.REPORT_SIZE_BYTES * 8, summary.inputBits)
        assertEquals(32, summary.inputBits)
    }

    @Test
    fun `descriptor is a Generic Desktop mouse with one report ID`() {
        val summary = walk(MouseDescriptor.bytes)
        assertEquals(0x01 to 0x02, summary.usagePageThenUsage)
        assertEquals(listOf(MouseDescriptor.REPORT_ID), summary.reportIds)
    }

    @Test
    fun `report ID does not clash with the ZORIN gamepad on the same phone`() {
        assertEquals(false, MouseDescriptor.REPORT_ID in MouseDescriptor.ZORIN_REPORT_IDS)
        assertEquals(listOf(3), walk(MouseDescriptor.bytes).reportIds)
    }

    @Test
    fun `every collection is closed`() {
        assertEquals(0, walk(MouseDescriptor.bytes).openCollections)
    }

    @Test
    fun `bytes returns a copy that callers cannot change`() {
        val first = MouseDescriptor.bytes
        first[0] = 0
        assertEquals(0x05, MouseDescriptor.bytes[0].toInt())
    }
}
