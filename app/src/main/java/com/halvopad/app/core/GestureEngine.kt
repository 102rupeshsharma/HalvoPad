package com.halvopad.app.core

/** What the engine needs from the settings. */
data class GestureConfig(
    /** Screen pixels per dp. */
    val density: Float,
    val pointerSpeed: Int = Settings.DEFAULT_LEVEL,
    val scrollStepDp: Float = Settings().scrollStepDp,
    val reverseScroll: Boolean = false,
) {
    companion object {
        fun from(settings: Settings, density: Float) = GestureConfig(
            density = density,
            pointerSpeed = settings.pointerSpeed,
            scrollStepDp = settings.scrollStepDp,
            reverseScroll = settings.reverseScroll,
        )
    }
}

/** A finger's position in one move event. */
data class FingerAt(val id: Int, val x: Float, val y: Float)

/** Things the screen reacts to: lighting the click areas and the short vibration. */
sealed class GestureFeedback {
    /** A button went down (once per press, not per finger). */
    data class Pressed(val button: Int) : GestureFeedback()

    /** The set of held buttons changed. */
    data class Buttons(val held: Int) : GestureFeedback()

    data class Scrolling(val active: Boolean) : GestureFeedback()
}

/**
 * Turns plain touch input into mouse reports, following PLAN.md "Gesture rules" G1 to G16.
 * Pure: no Android. Not thread-safe; call it from one thread (the touch thread).
 */
class GestureEngine(
    private val sink: MouseSink,
    config: GestureConfig,
    private val feedback: (GestureFeedback) -> Unit = {},
) {
    var config: GestureConfig = config

    /** Set by the view whenever its size or the strip height changes. */
    var layout: Layout? = null

    private enum class Job { MOVE, LEFT, RIGHT, SCROLL, IGNORED }

    private class Finger(val job: Job, val region: Region, var x: Float, var y: Float, var time: Long)

    private val fingers = LinkedHashMap<Int, Finger>()
    private var mover: Int? = null
    private var scrollPair: Pair<Int, Int>? = null
    private var leftFingers = 0
    private var rightFingers = 0

    // G6: fractions of a count carried to the next report, per axis.
    private var carryX = 0f
    private var carryY = 0f

    // G9: finger travel (dp) not yet turned into a wheel step.
    private var scrollCarryDp = 0f

    /** Smoothed finger speed of the mover, dp per ms. */
    private var speed = 0f

    /** Buttons held right now: Buttons.LEFT, Buttons.RIGHT, both (G15) or none. */
    val heldButtons: Int
        get() = (if (leftFingers > 0) Buttons.LEFT else 0) or (if (rightFingers > 0) Buttons.RIGHT else 0)

    val isScrolling: Boolean get() = scrollPair != null

    val fingerCount: Int get() = fingers.size

    // ---- input -------------------------------------------------------------------------------

    fun down(id: Int, x: Float, y: Float, timeMs: Long) {
        if (fingers.containsKey(id)) return
        val region = layout?.regionAt(x, y) ?: Region.NONE
        val job = when (region) {
            Region.LEFT_BUTTON -> Job.LEFT                                    // G2
            Region.RIGHT_BUTTON -> Job.RIGHT                                  // G3
            Region.MOVE_LEFT, Region.MOVE_RIGHT -> moveAreaJob(id, region)    // G5, G8, G11, G16
            Region.NONE -> Job.IGNORED
        }
        fingers[id] = Finger(job, region, x, y, timeMs)                       // G1: job fixed here

        when (job) {
            Job.LEFT -> if (++leftFingers == 1) pressed(Buttons.LEFT)         // G4: once
            Job.RIGHT -> if (++rightFingers == 1) pressed(Buttons.RIGHT)
            Job.MOVE -> {
                mover = id
                carryX = 0f
                carryY = 0f
                speed = 0f
                // G5: touching down sends nothing, so the pointer never jumps.
            }
            Job.SCROLL, Job.IGNORED -> Unit
        }
    }

    private fun moveAreaJob(id: Int, region: Region): Job {
        if (scrollPair != null) return Job.IGNORED                            // G16
        val first = mover ?: return Job.MOVE                                  // G5
        val firstFinger = fingers.getValue(first)
        return if (region == Region.MOVE_RIGHT && firstFinger.region == Region.MOVE_RIGHT) {
            // G8: both fingers touched down in the right half: scroll mode.
            fingers[first] = Finger(Job.SCROLL, firstFinger.region, firstFinger.x, firstFinger.y, firstFinger.time)
            scrollPair = first to id
            mover = null
            scrollCarryDp = 0f
            feedback(GestureFeedback.Scrolling(true))
            Job.SCROLL
        } else {
            Job.IGNORED                                                       // G11
        }
    }

    /** All fingers' current positions (Android sends every finger in each move event). */
    fun move(positions: List<FingerAt>, timeMs: Long) {
        var moverDx = 0f
        var moverDy = 0f
        var moverDt = 0L
        var scrollDy = 0f
        var scrollFingersMoved = 0

        for (p in positions) {
            val f = fingers[p.id] ?: continue
            val dx = p.x - f.x
            val dy = p.y - f.y
            val dt = timeMs - f.time
            f.x = p.x
            f.y = p.y
            f.time = timeMs
            when (f.job) {
                Job.MOVE -> if (p.id == mover) {
                    moverDx = dx
                    moverDy = dy
                    moverDt = dt
                }
                Job.SCROLL -> {
                    scrollDy += dy
                    scrollFingersMoved++
                }
                // G1: button fingers and ignored fingers moving do nothing.
                Job.LEFT, Job.RIGHT, Job.IGNORED -> Unit
            }
        }

        if (moverDx != 0f || moverDy != 0f) movePointer(moverDx, moverDy, moverDt)
        if (scrollPair != null && scrollFingersMoved > 0) scroll(scrollDy / 2f)   // G9: average of two
    }

    fun up(id: Int, timeMs: Long) {
        val f = fingers.remove(id) ?: return
        when (f.job) {
            Job.LEFT -> if (--leftFingers == 0) released()                    // G2, G4: last finger
            Job.RIGHT -> if (--rightFingers == 0) released()                  // G3, G4
            Job.MOVE -> if (mover == id) mover = null                         // G12: no click on lift
            Job.SCROLL -> endScroll(id)                                       // G10
            Job.IGNORED -> Unit
        }
    }

    /**
     * G13 and G14: touches cancelled, screen left the foreground, or the connection dropped.
     * Releases every held button and forgets every finger. Fingers still on the glass are
     * ignored until they lift.
     */
    fun reset() {
        val wasHeld = heldButtons != 0
        val wasScrolling = scrollPair != null
        fingers.clear()
        mover = null
        scrollPair = null
        leftFingers = 0
        rightFingers = 0
        carryX = 0f
        carryY = 0f
        scrollCarryDp = 0f
        speed = 0f
        if (wasHeld) {
            sink.send(MouseReport(buttons = Buttons.NONE))
            feedback(GestureFeedback.Buttons(Buttons.NONE))
        }
        if (wasScrolling) feedback(GestureFeedback.Scrolling(false))
    }

    /** Same as [reset]: Android cancelled the touches (G13). */
    fun cancel() = reset()

    // ---- output ------------------------------------------------------------------------------

    private fun pressed(button: Int) {
        sink.send(MouseReport(buttons = heldButtons))                         // G2, G3, G15
        feedback(GestureFeedback.Pressed(button))
        feedback(GestureFeedback.Buttons(heldButtons))
    }

    private fun released() {
        sink.send(MouseReport(buttons = heldButtons))
        feedback(GestureFeedback.Buttons(heldButtons))
    }

    /** G5, G6, G7. */
    private fun movePointer(dxPx: Float, dyPx: Float, dtMs: Long) {
        val density = config.density
        val dxDp = dxPx / density
        val dyDp = dyPx / density
        if (dtMs > 0) {
            val now = kotlin.math.hypot(dxDp, dyDp) / dtMs
            speed = if (speed == 0f) now else 0.6f * now + 0.4f * speed
        }
        val gain = PointerSpeed.gain(config.pointerSpeed, speed)
        val x = carryX + dxDp * gain
        val y = carryY + dyDp * gain
        val wholeX = x.toInt()
        val wholeY = y.toInt()
        carryX = x - wholeX
        carryY = y - wholeY
        if (wholeX != 0 || wholeY != 0) {
            MouseReport.split(heldButtons, wholeX, wholeY).forEach(sink::send)
        }
    }

    /** G9: [averageDyPx] is the average vertical movement of the two scroll fingers. */
    private fun scroll(averageDyPx: Float) {
        // Fingers moving up (negative y) means wheel up (positive).
        scrollCarryDp += -averageDyPx / config.density
        val step = config.scrollStepDp
        val steps = (scrollCarryDp / step).toInt()
        if (steps == 0) return
        scrollCarryDp -= steps * step
        val wheel = if (config.reverseScroll) -steps else steps
        MouseReport.split(heldButtons, 0, 0, wheel).forEach(sink::send)
    }

    /** G10: scroll ends when either finger lifts; the other does nothing until it lifts too. */
    private fun endScroll(liftedId: Int) {
        val pair = scrollPair ?: return
        val other = if (pair.first == liftedId) pair.second else pair.first
        fingers[other]?.let { fingers[other] = Finger(Job.IGNORED, it.region, it.x, it.y, it.time) }
        scrollPair = null
        scrollCarryDp = 0f
        feedback(GestureFeedback.Scrolling(false))
    }
}
