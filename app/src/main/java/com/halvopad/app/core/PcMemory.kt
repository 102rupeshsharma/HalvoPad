package com.halvopad.app.core

/** What the app remembers about PCs between runs. */
interface PcMemory {
    /** Bluetooth address of the last PC that connected, or null (Phase 5: connect by itself). */
    var lastPcAddress: String?

    /** False after an explicit Disconnect, true again after Connect or a PC connecting. */
    var autoConnect: Boolean

    /**
     * A PC paired while Halvopad's mouse was registered. Windows reads what a phone can do only
     * when it pairs, so only these PCs know the phone is a mouse. A PC paired before has to be
     * paired again.
     */
    fun rememberHalvopadPairing(address: String)

    fun pairedWithHalvopad(address: String): Boolean
}

/** The phone's own Bluetooth name, kept while it is called "Halvopad" (see [BluetoothNaming]). */
interface NameMemory {
    var originalBluetoothName: String?
}
