package com.halvopad.app.core

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.ZoneOffset

class LogBufferTest {

    @Test
    fun `lines get a timestamp and keep their order`() {
        val log = LogBuffer(capacity = 10, zone = ZoneOffset.UTC)
        // 1970-01-01 01:02:03.456 UTC
        val t = ((1 * 60 + 2) * 60 + 3) * 1000L + 456
        assertEquals("01:02:03.456  first", log.add(t, "first"))
        log.add(t + 1, "second")
        assertEquals(listOf("01:02:03.456  first", "01:02:03.457  second"), log.lines())
    }

    @Test
    fun `text joins lines for the Copy button`() {
        val log = LogBuffer(capacity = 10, zone = ZoneOffset.UTC)
        log.add(0, "a")
        log.add(0, "b")
        assertEquals("00:00:00.000  a\n00:00:00.000  b", log.text())
    }

    @Test
    fun `oldest lines are dropped past capacity`() {
        val log = LogBuffer(capacity = 3, zone = ZoneOffset.UTC)
        (1..5).forEach { log.add(0, "line $it") }
        assertEquals(
            listOf("line 3", "line 4", "line 5"),
            log.lines().map { it.substringAfter("  ") },
        )
    }

    @Test
    fun `clear empties the log`() {
        val log = LogBuffer(capacity = 3, zone = ZoneOffset.UTC)
        log.add(0, "x")
        log.clear()
        assertEquals("", log.text())
    }
}
