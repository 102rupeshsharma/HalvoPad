package com.halvopad.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TestPatternsTest {

    @Test
    fun `square ends exactly where it started`() {
        val square = TestPatterns.square()
        assertEquals(0, square.sumOf { it.report.dx })
        assertEquals(0, square.sumOf { it.report.dy })
    }

    @Test
    fun `square goes right, down, left, up with even steps and no buttons`() {
        val square = TestPatterns.square(side = 300, step = 10).map { it.report }
        assertEquals(120, square.size)
        assertEquals(MouseReport(dx = 10), square.first())
        assertEquals(MouseReport(dy = 10), square[30])
        assertEquals(MouseReport(dx = -10), square[60])
        assertEquals(MouseReport(dy = -10), square.last())
        assertTrue(square.all { it.buttons == Buttons.NONE && it.wheel == 0 })
    }

    @Test
    fun `square is paced evenly`() {
        assertTrue(TestPatterns.square().all { it.delayMs == TestPatterns.MOVE_GAP_MS })
    }

    @Test
    fun `left click presses then releases the left button without moving`() {
        val click = TestPatterns.click(Buttons.LEFT)
        assertEquals(listOf(MouseReport(buttons = Buttons.LEFT), MouseReport()), click.map { it.report })
        assertEquals(TestPatterns.CLICK_HOLD_MS, click[1].delayMs)
    }

    @Test
    fun `right click presses then releases the right button`() {
        val click = TestPatterns.click(Buttons.RIGHT).map { it.report }
        assertEquals(listOf(MouseReport(buttons = Buttons.RIGHT), MouseReport()), click)
    }

    @Test
    fun `a click always ends with no button held`() {
        for (button in listOf(Buttons.LEFT, Buttons.RIGHT)) {
            assertEquals(Buttons.NONE, TestPatterns.click(button).last().report.buttons)
        }
    }

    @Test
    fun `scroll up 3 is three separate wheel steps up`() {
        val up = TestPatterns.scroll(3).map { it.report }
        assertEquals(List(3) { MouseReport(wheel = 1) }, up)
    }

    @Test
    fun `scroll down 3 is three separate wheel steps down`() {
        val down = TestPatterns.scroll(-3)
        assertEquals(List(3) { MouseReport(wheel = -1) }, down.map { it.report })
        assertTrue(down.drop(1).all { it.delayMs == TestPatterns.WHEEL_GAP_MS })
    }
}
