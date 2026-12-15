package com.halvopad.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LayoutAndSpeedTest {

    // ---- layout ------------------------------------------------------------------------------

    @Test
    fun `strip is the bottom 22 percent by default`() {
        val l = Layout.of(width = 1080f, height = 2000f, density = 2.75f, stripPercent = 22)
        assertEquals(2000f - 440f, l.stripTop, 0.01f)
        assertEquals(540f, l.centreX, 0.01f)
    }

    @Test
    fun `strip is never shorter than 96dp`() {
        val l = Layout.of(width = 600f, height = 800f, density = 3f, stripPercent = 15) // 15% = 120 px
        assertEquals(96f * 3f, l.stripHeight, 0.01f)
    }

    @Test
    fun `strip is never more than half the pad`() {
        val l = Layout.of(width = 600f, height = 400f, density = 3f, stripPercent = 35) // 96dp = 288 px
        assertEquals(200f, l.stripHeight, 0.01f)
    }

    @Test
    fun `regions - centre line splits halves, strip splits buttons`() {
        val l = Layout(width = 1000f, height = 2000f, stripTop = 1600f)
        assertEquals(Region.MOVE_LEFT, l.regionAt(10f, 10f))
        assertEquals(Region.MOVE_LEFT, l.regionAt(499f, 1599f))
        assertEquals(Region.MOVE_RIGHT, l.regionAt(500f, 0f))
        assertEquals(Region.MOVE_RIGHT, l.regionAt(999f, 1599f))
        assertEquals(Region.LEFT_BUTTON, l.regionAt(0f, 1600f))
        assertEquals(Region.LEFT_BUTTON, l.regionAt(499f, 2000f))
        assertEquals(Region.RIGHT_BUTTON, l.regionAt(500f, 1600f))
        assertEquals(Region.RIGHT_BUTTON, l.regionAt(1000f, 1999f))
        assertEquals(Region.NONE, l.regionAt(-1f, 100f))
        assertEquals(Region.NONE, l.regionAt(100f, 2001f))
    }

    // ---- pointer speed -----------------------------------------------------------------------

    @Test
    fun `acceleration is mild, bounded and grows with finger speed`() {
        assertEquals(PointerSpeed.SLOW_FACTOR, PointerSpeed.acceleration(0f), 1e-6f)
        assertEquals(PointerSpeed.FAST_FACTOR, PointerSpeed.acceleration(10f), 1e-6f)
        var previous = 0f
        for (i in 0..40) {
            val a = PointerSpeed.acceleration(i * 0.05f)
            assertTrue(a >= previous)
            assertTrue(a in PointerSpeed.SLOW_FACTOR..PointerSpeed.FAST_FACTOR)
            previous = a
        }
    }

    @Test
    fun `speed setting scales the gain and is clamped to 1 to 10`() {
        assertTrue(PointerSpeed.gain(10, 0.5f) > PointerSpeed.gain(5, 0.5f))
        assertTrue(PointerSpeed.gain(5, 0.5f) > PointerSpeed.gain(1, 0.5f))
        assertEquals(PointerSpeed.gain(10, 0.5f), PointerSpeed.gain(99, 0.5f), 1e-6f)
        assertEquals(PointerSpeed.gain(1, 0.5f), PointerSpeed.gain(-3, 0.5f), 1e-6f)
    }

    @Test
    fun `slow finger at default speed is about one count per dp for fine control`() {
        val g = PointerSpeed.gain(Settings.DEFAULT_LEVEL, 0.02f)
        assertTrue("gain $g", g in 0.7f..1.2f)
    }

    @Test
    fun `fast swipe across the pad covers a full PC screen width`() {
        // A fast 300 dp swipe at default speed: at least ~1000 counts before Windows' own acceleration.
        val counts = 300f * PointerSpeed.gain(Settings.DEFAULT_LEVEL, 2f)
        assertTrue("counts $counts", counts >= 900f)
    }

    // ---- report merging ----------------------------------------------------------------------

    @Test
    fun `merger adds up movement with the same buttons`() {
        val m = ReportMerger()
        m.push(MouseReport(dx = 100, dy = 1))
        m.push(MouseReport(dx = 100, dy = 2))
        m.push(MouseReport(dx = 100, wheel = -1))
        val out = m.drain()
        assertEquals(300, out.sumOf { it.dx })
        assertEquals(3, out.sumOf { it.dy })
        assertEquals(-1, out.sumOf { it.wheel })
        assertTrue(out.all { it.dx in -127..127 })
        assertTrue(m.isEmpty)
    }

    @Test
    fun `merger never merges away a button change and keeps the order`() {
        val m = ReportMerger()
        m.push(MouseReport(dx = 5))
        m.push(MouseReport(buttons = Buttons.LEFT))
        m.push(MouseReport(buttons = Buttons.LEFT, dx = 7))
        m.push(MouseReport(buttons = Buttons.NONE))
        m.push(MouseReport(buttons = Buttons.LEFT))
        m.push(MouseReport(buttons = Buttons.NONE))
        assertEquals(
            listOf(
                MouseReport(dx = 5),
                MouseReport(buttons = Buttons.LEFT, dx = 7),
                MouseReport(),
                MouseReport(buttons = Buttons.LEFT),
                MouseReport(),
            ),
            m.drain(),
        )
    }

    @Test
    fun `merger clear drops everything`() {
        val m = ReportMerger()
        m.push(MouseReport(buttons = Buttons.LEFT))
        m.clear()
        assertEquals(emptyList<MouseReport>(), m.drain())
    }

    @Test
    fun `merger is safe with two threads`() {
        val m = ReportMerger()
        val drained = java.util.concurrent.atomic.AtomicInteger()
        val writer = Thread { repeat(20_000) { m.push(MouseReport(dx = 1)) } }
        val reader = Thread { while (writer.isAlive || !m.isEmpty) drained.addAndGet(m.drain().sumOf { it.dx }) }
        writer.start()
        reader.start()
        writer.join()
        reader.join()
        drained.addAndGet(m.drain().sumOf { it.dx })
        assertEquals(20_000, drained.get())
    }
}
