package com.halvopad.app.core

/** What the app remembers about the PC between runs (PLAN.md Phase 5: connect by itself). */
interface PcMemory {
    /** Bluetooth address of the last PC that connected, or null. */
    var lastPcAddress: String?

    /** False after an explicit Disconnect, true again after Connect or a PC connecting. */
    var autoConnect: Boolean
}
