package com.halvopad.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * One or more tests per rule in PLAN.md "Gesture rules", each named with the rule ID.
 *
 * Pad: 1000 x 2000 px at density 1 (1 px = 1 dp), click strip from y = 1600 down.
 */
class GestureEngineTest {

    private class FakeSink : MouseSink {
        val reports = mutableListOf<MouseReport>()
        override fun send(report: MouseReport) {
            reports += report
        }

        val dx get() = reports.sumOf { it.dx }
        val dy get() = reports.sumOf { it.dy }
        val wheel get() = reports.sumOf { it.wheel }
        val moves get() = reports.filter { it.dx != 0 || it.dy != 0 }
        fun clear() = reports.clear()
    }

    private val sink = FakeSink()
    private val feedback = mutableListOf<GestureFeedback>()
    private val layout = Layout(width = 1000f, height = 2000f, stripTop = 1600f)

    private val leftMove = 250f to 800f
    private val rightMove = 750f to 800f
    private val rightMove2 = 850f to 900f
    private val leftButton = 250f to 1800f
    private val rightButton = 750f to 1800f

    private var time = 0L

    private fun engine(config: GestureConfig = GestureConfig(density = 1f)) =
        GestureEngine(sink, config) { feedback += it }.also { it.layout = layout }

    private fun GestureEngine.down(id: Int, at: Pair<Float, Float>) = down(id, at.first, at.second, time)

    /** Moves the given fingers together by (dx, dy) per step, [stepMs] apart. */
    private fun GestureEngine.slide(
        positions: MutableMap<Int, Pair<Float, Float>>,
        moving: Set<Int>,
        dx: Float,
        dy: Float,
        steps: Int,
        stepMs: Long = 10,
    ) {
        repeat(steps) {
            time += stepMs
            for (id in moving) {
                val (x, y) = positions.getValue(id)
                positions[id] = (x + dx) to (y + dy)
            }
            move(positions.map { (id, p) -> FingerAt(id, p.first, p.second) }, time)
        }
    }

    private fun GestureEngine.up(id: Int) = up(id, time)

    /** Gain for steady movement of [stepPx] every 10 ms at density 1. */
    private fun steadyGain(stepPx: Float, level: Int = Settings.DEFAULT_LEVEL) =
        PointerSpeed.gain(level, abs(stepPx) / 10f)

    // ---- G1 ----------------------------------------------------------------------------------

    @Test
    fun `G1 - a move finger that slides into the click strip keeps moving the pointer`() {
        val e = engine()
        val at = mutableMapOf(1 to leftMove)
        e.down(1, leftMove)
        e.slide(at, setOf(1), 0f, 100f, steps = 12) // ends at y = 2000, inside the strip
        assertEquals(Buttons.NONE, e.heldButtons)
        assertTrue(sink.reports.all { it.buttons == Buttons.NONE })
        assertTrue(sink.dy > 0)
    }

    @Test
    fun `G1 - a button finger that slides into the move area stays a button and moves nothing`() {
        val e = engine()
        val at = mutableMapOf(1 to leftButton)
        e.down(1, leftButton)
        sink.clear()
        e.slide(at, setOf(1), 30f, -100f, steps = 10)
        assertEquals(Buttons.LEFT, e.heldButtons)
        assertTrue(sink.reports.isEmpty())
    }

    // ---- G2, G3, G4 ------------------------------------------------------------------------

    @Test
    fun `G2 - left click area presses the left button at once and releases it on lift`() {
        val e = engine()
        e.down(1, leftButton)
        assertEquals(listOf(MouseReport(buttons = Buttons.LEFT)), sink.reports)
        e.up(1)
        assertEquals(MouseReport(buttons = Buttons.NONE), sink.reports.last())
        assertEquals(2, sink.reports.size)
    }

    @Test
    fun `G3 - right click area presses the right button at once and releases it on lift`() {
        val e = engine()
        e.down(1, rightButton)
        assertEquals(listOf(MouseReport(buttons = Buttons.RIGHT)), sink.reports)
        e.up(1)
        assertEquals(listOf(MouseReport(buttons = Buttons.RIGHT), MouseReport()), sink.reports)
    }

    @Test
    fun `G4 - two fingers on one click area press once and release after the last lifts`() {
        val e = engine()
        e.down(1, leftButton)
        e.down(2, leftButton.first + 100f to leftButton.second)
        assertEquals(1, sink.reports.size)
        e.up(1)
        assertEquals(Buttons.LEFT, e.heldButtons)
        assertEquals(1, sink.reports.size)
        e.up(2)
        assertEquals(listOf(MouseReport(buttons = Buttons.LEFT), MouseReport()), sink.reports)
    }

    @Test
    fun `G4 - one press gives one Pressed feedback, for the vibration`() {
        val e = engine()
        e.down(1, leftButton)
        e.down(2, leftButton.first + 50f to leftButton.second)
        assertEquals(1, feedback.count { it == GestureFeedback.Pressed(Buttons.LEFT) })
    }

    // ---- G5 ----------------------------------------------------------------------------------

    @Test
    fun `G5 - touching down sends no movement`() {
        val e = engine()
        e.down(1, leftMove)
        assertTrue(sink.reports.isEmpty())
    }

    @Test
    fun `G5 - one finger moves the pointer by movement times speed`() {
        val e = engine()
        val at = mutableMapOf(1 to leftMove)
        e.down(1, leftMove)
        e.slide(at, setOf(1), 5f, -3f, steps = 20)
        val gain = PointerSpeed.gain(Settings.DEFAULT_LEVEL, kotlin.math.hypot(5f, 3f) / 10f)
        assertEquals((100 * gain).toDouble(), sink.dx.toDouble(), 1.0)
        assertEquals((-60 * gain).toDouble(), sink.dy.toDouble(), 1.0)
    }

    @Test
    fun `G5 - a higher pointer speed setting moves further`() {
        val slow = engine(GestureConfig(density = 1f, pointerSpeed = 2))
        slow.down(1, leftMove)
        slow.slide(mutableMapOf(1 to leftMove), setOf(1), 5f, 0f, steps = 20)
        val slowDx = sink.dx
        sink.clear()

        val fast = engine(GestureConfig(density = 1f, pointerSpeed = 9))
        fast.down(1, leftMove)
        fast.slide(mutableMapOf(1 to leftMove), setOf(1), 5f, 0f, steps = 20)
        assertTrue("fast ${sink.dx} vs slow $slowDx", sink.dx > slowDx * 3)
    }

    @Test
    fun `G5 - the same distance moved slowly gives finer control than moved fast`() {
        val e = engine()
        e.down(1, leftMove)
        e.slide(mutableMapOf(1 to leftMove), setOf(1), 1f, 0f, steps = 200, stepMs = 20) // 200 px slowly
        val slowDx = sink.dx
        e.up(1)
        sink.clear()
        e.down(2, leftMove)
        e.slide(mutableMapOf(2 to leftMove), setOf(2), 20f, 0f, steps = 10, stepMs = 10) // 200 px fast
        assertTrue("fast ${sink.dx} vs slow $slowDx", sink.dx > slowDx * 2)
    }

    @Test
    fun `G5 - density turns pixels into dp, so phones with denser screens move the same`() {
        val dense = engine(GestureConfig(density = 3f))
        dense.down(1, leftMove)
        dense.slide(mutableMapOf(1 to leftMove), setOf(1), 15f, 0f, steps = 20) // 5 dp per step
        val denseDx = sink.dx
        sink.clear()
        val plain = engine(GestureConfig(density = 1f))
        plain.down(1, leftMove)
        plain.slide(mutableMapOf(1 to leftMove), setOf(1), 5f, 0f, steps = 20)
        assertEquals(plain.let { sink.dx }.toDouble(), denseDx.toDouble(), 1.0)
    }

    // ---- G6 ----------------------------------------------------------------------------------

    @Test
    fun `G6 - movement over 127 in one step is split into several reports and nothing is lost`() {
        val e = engine()
        val at = mutableMapOf(1 to leftMove)
        e.down(1, leftMove)
        e.slide(at, setOf(1), 0f, 500f, steps = 1)
        val expected = (500f * PointerSpeed.gain(Settings.DEFAULT_LEVEL, 50f)).toInt()
        assertTrue(expected > 127)
        assertTrue(sink.reports.size > 1)
        assertTrue(sink.reports.all { it.dy in -127..127 && it.dx in -127..127 })
        assertEquals(expected, sink.dy)
    }

    @Test
    fun `G6 - fractions are carried, so many tiny movements add up`() {
        val e = engine()
        val at = mutableMapOf(1 to leftMove)
        e.down(1, leftMove)
        // 0.25 px steps are exact in floating point; each step alone is less than one count.
        e.slide(at, setOf(1), 0.25f, 0f, steps = 410)
        val gain = steadyGain(0.25f)
        assertTrue(0.25f * gain < 1f)
        // Everything was sent except the carried remainder, which is always under one count.
        val total = 410 * 0.25f * gain
        val unsent = total - sink.dx
        assertTrue("total $total, sent ${sink.dx}", unsent > -0.01f && unsent < 1f)
    }

    @Test
    fun `G6 - back and forth movement ends where it started`() {
        val e = engine()
        val at = mutableMapOf(1 to leftMove)
        e.down(1, leftMove)
        e.slide(at, setOf(1), 7.3f, 0f, steps = 30)
        e.slide(at, setOf(1), -7.3f, 0f, steps = 30)
        assertTrue("ended ${sink.dx} counts away", abs(sink.dx) <= 1)
    }

    // ---- G7 ----------------------------------------------------------------------------------

    @Test
    fun `G7 - movement while the left button is held carries the left bit, which is drag`() {
        val e = engine()
        e.down(1, leftButton)
        e.down(2, leftMove)
        e.slide(mutableMapOf(1 to leftButton, 2 to leftMove), setOf(2), 10f, 10f, steps = 10)
        assertTrue(sink.moves.isNotEmpty())
        assertTrue(sink.moves.all { it.buttons == Buttons.LEFT })
        e.up(1)
        assertEquals(MouseReport(), sink.reports.last())
    }

    @Test
    fun `G7 - movement while the right button is held carries the right bit`() {
        val e = engine()
        e.down(1, rightButton)
        e.down(2, rightMove)
        e.slide(mutableMapOf(1 to rightButton, 2 to rightMove), setOf(2), -10f, 0f, steps = 5)
        assertTrue(sink.moves.isNotEmpty())
        assertTrue(sink.moves.all { it.buttons == Buttons.RIGHT })
    }

    // ---- G8, G9, G10 -----------------------------------------------------------------------

    @Test
    fun `G8 - two fingers that both touch down in the right half start scroll mode and the pointer stays still`() {
        val e = engine()
        e.down(1, rightMove)
        e.down(2, rightMove2)
        assertTrue(e.isScrolling)
        e.slide(mutableMapOf(1 to rightMove, 2 to rightMove2), setOf(1, 2), 3f, -10f, steps = 10)
        assertTrue(sink.moves.isEmpty())
        assertTrue(sink.wheel != 0)
        assertTrue(feedback.contains(GestureFeedback.Scrolling(true)))
    }

    @Test
    fun `G8 - once scroll starts, the first finger stops moving the pointer`() {
        val e = engine()
        val at = mutableMapOf(1 to rightMove)
        e.down(1, rightMove)
        e.slide(at, setOf(1), 5f, 0f, steps = 5)
        val movedBefore = sink.dx
        assertTrue(movedBefore > 0)
        e.down(2, rightMove2)
        at[2] = rightMove2
        e.slide(at, setOf(1, 2), 5f, 0f, steps = 5)
        assertEquals(movedBefore, sink.dx)
    }

    @Test
    fun `G9 - fingers moving up give wheel steps up, one per 24dp`() {
        val e = engine()
        e.down(1, rightMove)
        e.down(2, rightMove2)
        e.slide(mutableMapOf(1 to rightMove, 2 to rightMove2), setOf(1, 2), 0f, -12f, steps = 4) // 48 dp up
        assertEquals(2, sink.wheel)
        assertTrue(sink.reports.all { it.wheel >= 0 })
    }

    @Test
    fun `G9 - fingers moving down give wheel steps down`() {
        val e = engine()
        e.down(1, rightMove)
        e.down(2, rightMove2)
        e.slide(mutableMapOf(1 to rightMove, 2 to rightMove2), setOf(1, 2), 0f, 24f, steps = 3) // 72 dp down
        assertEquals(-3, sink.wheel)
    }

    @Test
    fun `G9 - the remainder is carried to the next step`() {
        val e = engine()
        val at = mutableMapOf(1 to rightMove, 2 to rightMove2)
        e.down(1, rightMove)
        e.down(2, rightMove2)
        e.slide(at, setOf(1, 2), 0f, -10f, steps = 5) // 50 dp: 2 steps, 2 dp left over
        assertEquals(2, sink.wheel)
        e.slide(at, setOf(1, 2), 0f, -11f, steps = 2) // 22 dp more: 24 dp -> third step
        assertEquals(3, sink.wheel)
    }

    @Test
    fun `G9 - the average of the two fingers counts, so one finger moving alone scrolls half as much`() {
        val e = engine()
        e.down(1, rightMove)
        e.down(2, rightMove2)
        e.slide(mutableMapOf(1 to rightMove, 2 to rightMove2), setOf(1), 0f, -12f, steps = 8) // 96 dp, avg 48
        assertEquals(2, sink.wheel)
    }

    @Test
    fun `G9 - reverse scroll setting flips the direction`() {
        val e = engine(GestureConfig(density = 1f, reverseScroll = true))
        e.down(1, rightMove)
        e.down(2, rightMove2)
        e.slide(mutableMapOf(1 to rightMove, 2 to rightMove2), setOf(1, 2), 0f, -12f, steps = 4)
        assertEquals(-2, sink.wheel)
    }

    @Test
    fun `G9 - the scroll step size is adjustable`() {
        val e = engine(GestureConfig(density = 1f, scrollStepDp = 12f))
        e.down(1, rightMove)
        e.down(2, rightMove2)
        e.slide(mutableMapOf(1 to rightMove, 2 to rightMove2), setOf(1, 2), 0f, -12f, steps = 4)
        assertEquals(4, sink.wheel)
    }

    @Test
    fun `G9 - a fast scroll gives many steps, split so no report is over the limit`() {
        val e = engine(GestureConfig(density = 1f, scrollStepDp = 1f))
        e.down(1, rightMove)
        e.down(2, rightMove2)
        e.slide(mutableMapOf(1 to rightMove, 2 to rightMove2), setOf(1, 2), 0f, -400f, steps = 1)
        assertEquals(400, sink.wheel)
        assertTrue(sink.reports.all { it.wheel in -127..127 })
    }

    @Test
    fun `G10 - lifting either finger ends scroll and the other finger does nothing until it lifts`() {
        val e = engine()
        val at = mutableMapOf(1 to rightMove, 2 to rightMove2)
        e.down(1, rightMove)
        e.down(2, rightMove2)
        e.up(1)
        at.remove(1)
        assertFalse(e.isScrolling)
        sink.clear()
        e.slide(at, setOf(2), 10f, -30f, steps = 10)
        assertTrue("left-over finger sent ${sink.reports}", sink.reports.isEmpty())
        e.up(2)
        // After both are up, a new finger moves the pointer again.
        e.down(3, leftMove)
        e.slide(mutableMapOf(3 to leftMove), setOf(3), 5f, 0f, steps = 5)
        assertTrue(sink.dx > 0)
    }

    @Test
    fun `G10 - it works the same when the second finger lifts first`() {
        val e = engine()
        val at = mutableMapOf(1 to rightMove, 2 to rightMove2)
        e.down(1, rightMove)
        e.down(2, rightMove2)
        e.up(2)
        at.remove(2)
        sink.clear()
        e.slide(at, setOf(1), 10f, -30f, steps = 10)
        assertTrue(sink.reports.isEmpty())
        assertTrue(feedback.contains(GestureFeedback.Scrolling(false)))
    }

    // ---- G11, G12 ----------------------------------------------------------------------------

    @Test
    fun `G11 - a second finger when the first started in the left half is ignored and the first keeps moving`() {
        val e = engine()
        val at = mutableMapOf(1 to leftMove, 2 to rightMove)
        e.down(1, leftMove)
        e.down(2, rightMove)
        assertFalse(e.isScrolling)
        e.slide(at, setOf(1), 5f, 0f, steps = 10)
        val firstOnly = sink.dx
        assertTrue(firstOnly > 0)
        e.slide(at, setOf(2), 50f, 50f, steps = 10) // the ignored finger moving does nothing
        assertEquals(firstOnly, sink.dx)
        assertEquals(0, sink.wheel)
    }

    @Test
    fun `G11 - two fingers in the left half do not scroll`() {
        val e = engine()
        val second = 150f to 900f
        e.down(1, leftMove)
        e.down(2, second)
        e.slide(mutableMapOf(1 to leftMove, 2 to second), setOf(1, 2), 0f, -30f, steps = 5)
        assertFalse(e.isScrolling)
        assertEquals(0, sink.wheel)
    }

    @Test
    fun `G11 - first finger on the right and second on the left is not scroll either`() {
        val e = engine()
        e.down(1, rightMove)
        e.down(2, leftMove)
        assertFalse(e.isScrolling)
        e.slide(mutableMapOf(1 to rightMove, 2 to leftMove), setOf(1), 0f, -30f, steps = 5)
        assertEquals(0, sink.wheel)
        assertTrue(sink.dy < 0)
    }

    @Test
    fun `G12 - a tap in the move area does nothing`() {
        val e = engine()
        repeat(10) { i ->
            e.down(i, leftMove)
            time += 60
            e.up(i)
            e.down(100 + i, rightMove)
            time += 60
            e.up(100 + i)
        }
        assertTrue(sink.reports.isEmpty())
    }

    // ---- G13, G14 ----------------------------------------------------------------------------

    @Test
    fun `G13 - cancelled touches release every held button and reset`() {
        val e = engine()
        e.down(1, leftButton)
        e.down(2, rightButton)
        e.down(3, leftMove)
        sink.clear()
        e.cancel()
        assertEquals(listOf(MouseReport(buttons = Buttons.NONE)), sink.reports)
        assertEquals(Buttons.NONE, e.heldButtons)
        assertEquals(0, e.fingerCount)
    }

    @Test
    fun `G13 - after a reset, fingers still on the screen are ignored until they lift`() {
        val e = engine()
        val at = mutableMapOf(1 to leftButton, 2 to leftMove)
        e.down(1, leftButton)
        e.down(2, leftMove)
        e.reset() // the screen left the foreground
        sink.clear()
        e.slide(at, setOf(2), 10f, 10f, steps = 5)
        e.up(1)
        e.up(2)
        assertTrue(sink.reports.isEmpty())
    }

    @Test
    fun `G13 - reset with nothing held sends nothing`() {
        val e = engine()
        e.down(1, leftMove)
        e.reset()
        assertTrue(sink.reports.isEmpty())
    }

    @Test
    fun `G13 - reset during scroll ends scroll mode`() {
        val e = engine()
        e.down(1, rightMove)
        e.down(2, rightMove2)
        e.reset()
        assertFalse(e.isScrolling)
        assertTrue(feedback.contains(GestureFeedback.Scrolling(false)))
    }

    @Test
    fun `G14 - connection drop while a button is held resets, and after reconnecting no button is down`() {
        val e = engine()
        e.down(1, leftButton)
        e.reset() // what the app does when the connection drops
        assertEquals(Buttons.NONE, e.heldButtons)
        sink.clear()
        // Reconnected. The finger that was holding the button lifts: nothing is sent.
        e.up(1)
        assertTrue(sink.reports.isEmpty())
        // Movement after reconnecting carries no button.
        e.down(2, leftMove)
        e.slide(mutableMapOf(2 to leftMove), setOf(2), 10f, 0f, steps = 5)
        assertTrue(sink.reports.all { it.buttons == Buttons.NONE })
        // And a fresh press works normally.
        e.down(3, leftButton)
        assertEquals(MouseReport(buttons = Buttons.LEFT), sink.reports.last())
    }

    // ---- G15, G16 ----------------------------------------------------------------------------

    @Test
    fun `G15 - left and right can be held at the same time`() {
        val e = engine()
        e.down(1, leftButton)
        e.down(2, rightButton)
        assertEquals(Buttons.LEFT or Buttons.RIGHT, e.heldButtons)
        assertEquals(MouseReport(buttons = Buttons.LEFT or Buttons.RIGHT), sink.reports.last())
        e.up(1)
        assertEquals(MouseReport(buttons = Buttons.RIGHT), sink.reports.last())
        e.up(2)
        assertEquals(MouseReport(), sink.reports.last())
    }

    @Test
    fun `G16 - a third finger during scroll mode is ignored`() {
        val e = engine()
        val third = 600f to 500f
        val at = mutableMapOf(1 to rightMove, 2 to rightMove2, 3 to third)
        e.down(1, rightMove)
        e.down(2, rightMove2)
        e.down(3, third)
        assertTrue(e.isScrolling)
        e.slide(at, setOf(3), 40f, -100f, steps = 5) // only the third finger moves
        assertTrue(sink.reports.isEmpty())
        e.up(3)
        assertTrue(e.isScrolling)
        e.slide(at, setOf(1, 2), 0f, -12f, steps = 2)
        assertEquals(1, sink.wheel)
    }

    // ---- edges -------------------------------------------------------------------------------

    @Test
    fun `touches outside the pad or before the layout is known are ignored`() {
        val noLayout = GestureEngine(sink, GestureConfig(density = 1f))
        noLayout.down(1, 10f, 10f, 0)
        noLayout.move(listOf(FingerAt(1, 50f, 50f)), 10)
        val e = engine()
        e.down(2, -5f, 100f, 0)
        e.move(listOf(FingerAt(2, 100f, 100f)), 10)
        assertTrue(sink.reports.isEmpty())
    }

    @Test
    fun `a settings change applies at once`() {
        val e = engine()
        e.config = e.config.copy(reverseScroll = true)
        e.down(1, rightMove)
        e.down(2, rightMove2)
        e.slide(mutableMapOf(1 to rightMove, 2 to rightMove2), setOf(1, 2), 0f, -24f, steps = 1)
        assertEquals(-1, sink.wheel)
    }
}
