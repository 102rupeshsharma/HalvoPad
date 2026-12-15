package com.halvopad.app.core

/**
 * HID report descriptor for a standard 3-button mouse with a wheel.
 *
 * Each input report has [REPORT_ID] and then 4 data bytes, as in PLAN.md:
 *   byte 0 = buttons (bit 0 left, bit 1 right, bit 2 middle), then 5 padding bits
 *   byte 1 = X, byte 2 = Y, byte 3 = wheel, each relative, -127..127
 */
object MouseDescriptor {
    /**
     * 3, not 1: the ZORIN gamepad app on the same phone uses report IDs 1 (input) and 2 (rumble).
     * A PC that still knows the phone as the ZORIN gamepad then never reads Halvopad's mouse data
     * as gamepad buttons. Windows caches the descriptor at pairing, so changing this needs pairing
     * again.
     */
    const val REPORT_ID = 3

    /** Report IDs the ZORIN gamepad uses; [REPORT_ID] must stay clear of them. */
    val ZORIN_REPORT_IDS = setOf(1, 2)

    /** Data bytes per input report, not counting the report ID. */
    const val REPORT_SIZE_BYTES = 4

    private val raw = intArrayOf(
        0x05, 0x01,       // Usage Page (Generic Desktop)
        0x09, 0x02,       // Usage (Mouse)
        0xA1, 0x01,       // Collection (Application)
        0x85, REPORT_ID,  //   Report ID
        0x09, 0x01,       //   Usage (Pointer)
        0xA1, 0x00,       //   Collection (Physical)
        0x05, 0x09,       //     Usage Page (Button)
        0x19, 0x01,       //     Usage Minimum (1)
        0x29, 0x03,       //     Usage Maximum (3)
        0x15, 0x00,       //     Logical Minimum (0)
        0x25, 0x01,       //     Logical Maximum (1)
        0x95, 0x03,       //     Report Count (3)
        0x75, 0x01,       //     Report Size (1)
        0x81, 0x02,       //     Input (Data, Variable, Absolute): 3 buttons
        0x95, 0x01,       //     Report Count (1)
        0x75, 0x05,       //     Report Size (5)
        0x81, 0x03,       //     Input (Constant): 5 padding bits
        0x05, 0x01,       //     Usage Page (Generic Desktop)
        0x09, 0x30,       //     Usage (X)
        0x09, 0x31,       //     Usage (Y)
        0x09, 0x38,       //     Usage (Wheel)
        0x15, 0x81,       //     Logical Minimum (-127)
        0x25, 0x7F,       //     Logical Maximum (127)
        0x75, 0x08,       //     Report Size (8)
        0x95, 0x03,       //     Report Count (3)
        0x81, 0x06,       //     Input (Data, Variable, Relative): X, Y, wheel
        0xC0,             //   End Collection
        0xC0,             // End Collection
    )

    /** A fresh copy each time, so nobody can change the shared bytes. */
    val bytes: ByteArray get() = ByteArray(raw.size) { raw[it].toByte() }
}
