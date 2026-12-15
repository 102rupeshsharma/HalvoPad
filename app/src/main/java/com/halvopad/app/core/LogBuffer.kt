package com.halvopad.app.core

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * The text behind the in-app log. Keeps at most [capacity] lines; the oldest go first.
 * Safe to call from any thread.
 */
class LogBuffer(
    private val capacity: Int = 500,
    private val zone: ZoneId = ZoneId.systemDefault(),
) {
    init {
        require(capacity > 0) { "capacity must be positive" }
    }

    private val lines = ArrayDeque<String>()

    @Synchronized
    fun add(epochMillis: Long, message: String): String {
        val line = "${TIME.format(Instant.ofEpochMilli(epochMillis).atZone(zone))}  $message"
        lines.addLast(line)
        while (lines.size > capacity) lines.removeFirst()
        return line
    }

    @Synchronized
    fun lines(): List<String> = lines.toList()

    /** Everything, one entry per line: what the Copy button puts on the clipboard. */
    @Synchronized
    fun text(): String = lines.joinToString("\n")

    @Synchronized
    fun clear() = lines.clear()

    private companion object {
        val TIME: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm:ss.SSS")
    }
}
