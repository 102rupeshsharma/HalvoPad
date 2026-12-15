package com.halvopad.app.core

/**
 * The queue between the touch thread and the Bluetooth sender thread (PLAN.md "Speed").
 *
 * Reports that arrive while the sender is busy are merged: consecutive reports with the same
 * buttons add up their movement and wheel. A button change is never merged away, so every
 * press and release reaches the PC, in order. Totals are kept exactly.
 *
 * Safe to use from two threads.
 */
class ReportMerger {

    private class Pending(val buttons: Int, var dx: Int, var dy: Int, var wheel: Int)

    private val queue = ArrayDeque<Pending>()

    @Synchronized
    fun push(report: MouseReport) {
        val last = queue.lastOrNull()
        if (last != null && last.buttons == report.buttons) {
            last.dx += report.dx
            last.dy += report.dy
            last.wheel += report.wheel
        } else {
            queue.addLast(Pending(report.buttons, report.dx, report.dy, report.wheel))
        }
    }

    /** Everything queued, as reports within the limits; the queue is left empty. */
    @Synchronized
    fun drain(): List<MouseReport> {
        val out = queue.flatMap { MouseReport.split(it.buttons, it.dx, it.dy, it.wheel) }
        queue.clear()
        return out
    }

    @Synchronized
    fun clear() = queue.clear()

    val isEmpty: Boolean
        @Synchronized get() = queue.isEmpty()
}
