package com.halvopad.app.core

/** A report to send after waiting [delayMs] since the previous one. */
data class TimedReport(val delayMs: Long, val report: MouseReport)

/** What the Phase 1 test buttons send. */
object TestPatterns {
    /** Time between movement reports. Even steps at an even pace, so Windows pointer
     *  acceleration treats every side of the square the same. */
    const val MOVE_GAP_MS = 8L

    /** How long a test click holds the button down. */
    const val CLICK_HOLD_MS = 50L

    /** Time between wheel steps, long enough for the PC to see each step separately. */
    const val WHEEL_GAP_MS = 80L

    /** Right, down, left, up: ends where it started. */
    fun square(side: Int = 300, step: Int = 10): List<TimedReport> {
        require(step in 1..MouseReport.LIMIT) { "step must be 1..${MouseReport.LIMIT}" }
        require(side > 0 && side % step == 0) { "side must be a positive multiple of step" }
        val perSide = side / step
        val directions = listOf(step to 0, 0 to step, -step to 0, 0 to -step)
        return directions.flatMap { (x, y) ->
            List(perSide) { TimedReport(MOVE_GAP_MS, MouseReport(dx = x, dy = y)) }
        }
    }

    /** Button down, then up after [CLICK_HOLD_MS]. */
    fun click(button: Int): List<TimedReport> {
        require(button == Buttons.LEFT || button == Buttons.RIGHT) { "left or right only" }
        return listOf(
            TimedReport(0, MouseReport(buttons = button)),
            TimedReport(CLICK_HOLD_MS, MouseReport(buttons = Buttons.NONE)),
        )
    }

    /** One report per wheel step. Positive = up, negative = down. */
    fun scroll(steps: Int): List<TimedReport> {
        require(steps != 0) { "steps must not be 0" }
        val one = if (steps > 0) 1 else -1
        return List(kotlin.math.abs(steps)) { i ->
            TimedReport(if (i == 0) 0 else WHEEL_GAP_MS, MouseReport(wheel = one))
        }
    }
}
