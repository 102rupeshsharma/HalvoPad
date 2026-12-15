package com.halvopad.app.ui

import android.app.Application
import android.os.Build
import android.view.InputDevice
import android.view.MotionEvent
import android.view.View.MeasureSpec
import com.halvopad.app.core.Buttons
import com.halvopad.app.core.GestureConfig
import com.halvopad.app.core.GestureEngine
import com.halvopad.app.core.GestureFeedback
import com.halvopad.app.core.Layout
import com.halvopad.app.core.MouseReport
import com.halvopad.app.core.MouseSink
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * Test level 2 (PLAN.md): real Android touch events into [TouchpadView], with a fake sink.
 * Checks region positions, several fingers at once, and cancel.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class TouchpadViewTest {

    private class Recorder : MouseSink {
        val reports = mutableListOf<MouseReport>()
        override fun send(report: MouseReport) {
            reports += report
        }
    }

    private val sink = Recorder()
    private lateinit var view: TouchpadView
    private var density = 1f
    private var time = 1_000L

    // A pad of 1080 x 2000 px.
    private val leftStrip = 200f to 1950f
    private val rightStrip = 900f to 1950f
    private val leftMove = 200f to 700f
    private val rightMove = 800f to 700f
    private val rightMove2 = 950f to 800f

    @Before
    fun setUp() {
        val context = RuntimeEnvironment.getApplication()
        density = context.resources.displayMetrics.density
        view = TouchpadView(context)
        view.engine = GestureEngine(sink, GestureConfig(density = density)) { f ->
            // Wired the same way as TouchpadActivity.
            when (f) {
                is GestureFeedback.Buttons -> view.heldButtons = f.held
                is GestureFeedback.Scrolling -> view.scrolling = f.active
                is GestureFeedback.Pressed -> Unit
            }
        }
        layOut(1080, 2000)
    }

    private fun layOut(w: Int, h: Int) {
        view.measure(
            MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY),
            MeasureSpec.makeMeasureSpec(h, MeasureSpec.EXACTLY),
        )
        view.layout(0, 0, w, h)
    }

    /** Sends one touch event with the given fingers (id to position). */
    private fun touch(action: Int, actionIndex: Int, vararg fingers: Pair<Int, Pair<Float, Float>>) {
        time += 16
        val props = fingers.map { (id, _) ->
            MotionEvent.PointerProperties().apply {
                this.id = id
                toolType = MotionEvent.TOOL_TYPE_FINGER
            }
        }.toTypedArray()
        val coords = fingers.map { (_, p) ->
            MotionEvent.PointerCoords().apply {
                x = p.first
                y = p.second
                pressure = 1f
                size = 1f
            }
        }.toTypedArray()
        val event = MotionEvent.obtain(
            0L, time, action or (actionIndex shl MotionEvent.ACTION_POINTER_INDEX_SHIFT),
            fingers.size, props, coords, 0, 0, 1f, 1f, 0, 0, InputDevice.SOURCE_TOUCHSCREEN, 0,
        )
        view.dispatchTouchEvent(event)
        event.recycle()
    }

    private fun tap(at: Pair<Float, Float>) {
        touch(MotionEvent.ACTION_DOWN, 0, 0 to at)
        touch(MotionEvent.ACTION_UP, 0, 0 to at)
    }

    // ---- region positions --------------------------------------------------------------------

    @Test
    fun `region positions - strip is the bottom 22 percent, the centre line splits the halves`() {
        val l = view.padLayout!!
        assertEquals(Layout.of(1080f, 2000f, density, 22).stripTop, l.stripTop, 0.5f)
        assertEquals(1560f, l.stripTop, 0.5f)
        assertEquals(540f, l.centreX, 0.5f)
    }

    @Test
    fun `region positions - taps land in the right place`() {
        tap(10f to 1990f)
        assertEquals(MouseReport(buttons = Buttons.LEFT), sink.reports[0])
        tap(1070f to 1570f)
        assertEquals(MouseReport(buttons = Buttons.RIGHT), sink.reports[2])
        sink.reports.clear()
        tap(500f to 1550f) // just above the strip: move area, a tap does nothing
        assertTrue(sink.reports.isEmpty())
    }

    @Test
    fun `region positions follow the strip height setting`() {
        view.stripPercent = 35
        assertEquals(2000f * 0.65f, view.padLayout!!.stripTop, 0.5f)
        tap(100f to 1400f) // was move area at 22%, is the left button at 35%
        assertEquals(MouseReport(buttons = Buttons.LEFT), sink.reports.first())
    }

    @Test
    fun `strip keeps its 96dp minimum on a short pad`() {
        view.stripPercent = 15
        layOut(1080, 400)
        val expected = minOf(maxOf(400 * 0.15f, 96f * density), 200f)
        assertEquals(expected, view.padLayout!!.stripHeight, 0.5f)
    }

    @Test
    fun `back-swipe protection covers both side edges of the move area`() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return
        val rects = view.systemGestureExclusionRects
        assertEquals(2, rects.size)
        val stripTop = view.padLayout!!.stripTop
        for (r in rects) {
            assertTrue(r.height() <= 200 * density + 1)
            assertTrue(r.bottom <= stripTop)
        }
        assertEquals(0, rects[0].left)
        assertEquals(1080, rects[1].right)
    }

    // ---- several fingers at once -------------------------------------------------------------

    @Test
    fun `two fingers down at once on both click areas hold left and right and light both`() {
        touch(MotionEvent.ACTION_DOWN, 0, 0 to leftStrip)
        touch(MotionEvent.ACTION_POINTER_DOWN, 1, 0 to leftStrip, 1 to rightStrip)
        assertEquals(MouseReport(buttons = Buttons.LEFT or Buttons.RIGHT), sink.reports.last())
        assertEquals(Buttons.LEFT or Buttons.RIGHT, view.heldButtons)
        touch(MotionEvent.ACTION_POINTER_UP, 0, 0 to leftStrip, 1 to rightStrip)
        assertEquals(MouseReport(buttons = Buttons.RIGHT), sink.reports.last())
        touch(MotionEvent.ACTION_UP, 0, 1 to rightStrip)
        assertEquals(MouseReport(), sink.reports.last())
        assertEquals(Buttons.NONE, view.heldButtons)
    }

    @Test
    fun `hold the left area and move another finger - drag`() {
        touch(MotionEvent.ACTION_DOWN, 0, 0 to leftStrip)
        touch(MotionEvent.ACTION_POINTER_DOWN, 1, 0 to leftStrip, 1 to leftMove)
        var p = leftMove
        repeat(10) {
            p = (p.first + 15f) to (p.second + 10f)
            touch(MotionEvent.ACTION_MOVE, 0, 0 to leftStrip, 1 to p)
        }
        val moves = sink.reports.filter { it.dx != 0 || it.dy != 0 }
        assertTrue(moves.isNotEmpty())
        assertTrue(moves.all { it.buttons == Buttons.LEFT && it.dx > 0 && it.dy > 0 })
        touch(MotionEvent.ACTION_POINTER_UP, 0, 0 to leftStrip, 1 to p)
        assertEquals(MouseReport(), sink.reports.last()) // drop
    }

    @Test
    fun `two fingers on the right half scroll and the pointer stays still`() {
        touch(MotionEvent.ACTION_DOWN, 0, 0 to rightMove)
        touch(MotionEvent.ACTION_POINTER_DOWN, 1, 0 to rightMove, 1 to rightMove2)
        assertTrue(view.scrolling)
        var a = rightMove
        var b = rightMove2
        repeat(10) {
            a = a.first to a.second - 12f * density
            b = b.first to b.second - 12f * density
            touch(MotionEvent.ACTION_MOVE, 0, 0 to a, 1 to b)
        }
        assertEquals(5, sink.reports.sumOf { it.wheel }) // 120 dp up = 5 steps of 24 dp
        assertTrue(sink.reports.all { it.dx == 0 && it.dy == 0 })
    }

    @Test
    fun `one finger alone on the right half moves the pointer and does not scroll`() {
        touch(MotionEvent.ACTION_DOWN, 0, 0 to rightMove)
        touch(MotionEvent.ACTION_MOVE, 0, 0 to (rightMove.first to rightMove.second - 200f))
        assertEquals(0, sink.reports.sumOf { it.wheel })
        assertTrue(sink.reports.sumOf { it.dy } < 0)
    }

    // ---- cancel ------------------------------------------------------------------------------

    @Test
    fun `cancel releases every held button and turns the lights off`() {
        touch(MotionEvent.ACTION_DOWN, 0, 0 to leftStrip)
        touch(MotionEvent.ACTION_POINTER_DOWN, 1, 0 to leftStrip, 1 to rightStrip)
        touch(MotionEvent.ACTION_CANCEL, 0, 0 to leftStrip, 1 to rightStrip)
        assertEquals(MouseReport(), sink.reports.last())
        assertEquals(Buttons.NONE, view.heldButtons)
        // Fingers that were down before the cancel do nothing when they lift.
        val before = sink.reports.size
        touch(MotionEvent.ACTION_UP, 0, 0 to leftStrip)
        assertEquals(before, sink.reports.size)
    }

    @Test
    fun `cancel during scroll ends scroll mode`() {
        touch(MotionEvent.ACTION_DOWN, 0, 0 to rightMove)
        touch(MotionEvent.ACTION_POINTER_DOWN, 1, 0 to rightMove, 1 to rightMove2)
        touch(MotionEvent.ACTION_CANCEL, 0, 0 to rightMove, 1 to rightMove2)
        assertEquals(false, view.scrolling)
    }
}
