package com.airmouse.hid

/**
 * Composite HID Report Descriptor — Mouse (5-button) + Keyboard
 *
 * Report ID 1: Mouse — 4 bytes data (Buttons, X, Y, Wheel)
 * Report ID 2: Keyboard — 8 bytes data (Modifiers, Reserved, Key1..Key6)
 */
object HidDescriptors {

    const val REPORT_ID_MOUSE: Int = 1
    const val REPORT_ID_KEYBOARD: Int = 2

    // Mouse buttons bitmask
    const val BUTTON_LEFT: Int = 1 shl 0      // Bit 0 — Button 1
    const val BUTTON_RIGHT: Int = 1 shl 1      // Bit 1 — Button 2
    const val BUTTON_MIDDLE: Int = 1 shl 2     // Bit 2 — Button 3
    const val BUTTON_BACK: Int = 1 shl 3       // Bit 3 — Button 4 (Browser Back)
    const val BUTTON_FORWARD: Int = 1 shl 4    // Bit 4 — Button 5 (Browser Forward)

    // Keyboard modifier bitmask
    const val MOD_LEFT_CTRL: Int = 1 shl 0
    const val MOD_LEFT_SHIFT: Int = 1 shl 1
    const val MOD_LEFT_ALT: Int = 1 shl 2
    const val MOD_LEFT_GUI: Int = 1 shl 3      // Super/Windows key
    const val MOD_RIGHT_CTRL: Int = 1 shl 4
    const val MOD_RIGHT_SHIFT: Int = 1 shl 5
    const val MOD_RIGHT_ALT: Int = 1 shl 6
    const val MOD_RIGHT_GUI: Int = 1 shl 7

    // HID Keyboard Usage IDs (Standard keys)
    const val KEY_NONE: Int = 0x00
    // A-Z (0x04 to 0x1D)
    const val KEY_A: Int = 0x04; const val KEY_B: Int = 0x05; const val KEY_C: Int = 0x06; const val KEY_D: Int = 0x07
    const val KEY_E: Int = 0x08; const val KEY_F: Int = 0x09; const val KEY_G: Int = 0x0A; const val KEY_H: Int = 0x0B
    const val KEY_I: Int = 0x0C; const val KEY_J: Int = 0x0D; const val KEY_K: Int = 0x0E; const val KEY_L: Int = 0x0F
    const val KEY_M: Int = 0x10; const val KEY_N: Int = 0x11; const val KEY_O: Int = 0x12; const val KEY_P: Int = 0x13
    const val KEY_Q: Int = 0x14; const val KEY_R: Int = 0x15; const val KEY_S: Int = 0x16; const val KEY_T: Int = 0x17
    const val KEY_U: Int = 0x18; const val KEY_V: Int = 0x19; const val KEY_W: Int = 0x1A; const val KEY_X: Int = 0x1B
    const val KEY_Y: Int = 0x1C; const val KEY_Z: Int = 0x1D
    // 1-0 (0x1E to 0x27)
    const val KEY_1: Int = 0x1E; const val KEY_2: Int = 0x1F; const val KEY_3: Int = 0x20; const val KEY_4: Int = 0x21
    const val KEY_5: Int = 0x22; const val KEY_6: Int = 0x23; const val KEY_7: Int = 0x24; const val KEY_8: Int = 0x25
    const val KEY_9: Int = 0x26; const val KEY_0: Int = 0x27
    
    const val KEY_ENTER: Int = 0x28
    const val KEY_ESC: Int = 0x29
    const val KEY_BACKSPACE: Int = 0x2A
    const val KEY_TAB: Int = 0x2B
    const val KEY_SPACE: Int = 0x2C
    
    // F1-F12 (0x3A to 0x45)
    const val KEY_F1: Int = 0x3A; const val KEY_F2: Int = 0x3B; const val KEY_F3: Int = 0x3C; const val KEY_F4: Int = 0x3D
    const val KEY_F5: Int = 0x3E; const val KEY_F6: Int = 0x3F; const val KEY_F7: Int = 0x40; const val KEY_F8: Int = 0x41
    const val KEY_F9: Int = 0x42; const val KEY_F10: Int = 0x43; const val KEY_F11: Int = 0x44; const val KEY_F12: Int = 0x45

    const val KEY_HOME: Int = 0x4A
    const val KEY_PAUSE: Int = 0x48
    const val KEY_RIGHT: Int = 0x4F
    const val KEY_LEFT: Int = 0x50
    const val KEY_DOWN: Int = 0x51
    const val KEY_UP: Int = 0x52

    // HID Consumer Control Usage IDs (Report ID 3)
    const val REPORT_ID_CONSUMER: Int = 3
    const val KEY_PLAY_PAUSE: Int = 0xCD
    const val KEY_NEXT_TRACK: Int = 0xB5
    const val KEY_PREV_TRACK: Int = 0xB6
    const val KEY_MUTE: Int = 0xE2
    const val KEY_VOL_UP: Int = 0xE9
    const val KEY_VOL_DOWN: Int = 0xEA
    const val KEY_BROWSER_BACK: Int = 0x0224
    const val KEY_BROWSER_FORWARD: Int = 0x0225

    /**
     * Composite HID Report Map.
     *
     * Collection 1 (Application): Mouse with 5 buttons, relative X/Y, wheel
     * Collection 2 (Application): Keyboard with modifier byte + 6 keys
     * Collection 3 (Application): Consumer Control (Media keys)
     */
    val REPORT_MAP: ByteArray = byteArrayOf(
        // ========================
        // MOUSE — Report ID 1
        // ========================
        0x05, 0x01,              // Usage Page (Generic Desktop)
        0x09, 0x02,              // Usage (Mouse)
        0xA1.toByte(), 0x01,     // Collection (Application)
        0x85.toByte(), 0x01,     //   Report ID (1)
        0x09, 0x01,              //   Usage (Pointer)
        0xA1.toByte(), 0x00,     //   Collection (Physical)

        // 5 Buttons
        0x05, 0x09,              //     Usage Page (Button)
        0x19, 0x01,              //     Usage Minimum (Button 1)
        0x29, 0x05,              //     Usage Maximum (Button 5)
        0x15, 0x00,              //     Logical Minimum (0)
        0x25, 0x01,              //     Logical Maximum (1)
        0x95.toByte(), 0x05,     //     Report Count (5)
        0x75, 0x01,              //     Report Size (1)
        0x81.toByte(), 0x02,     //     Input (Data, Variable, Absolute)

        // 3-bit Padding
        0x95.toByte(), 0x01,     //     Report Count (1)
        0x75, 0x03,              //     Report Size (3)
        0x81.toByte(), 0x03,     //     Input (Constant, Variable, Absolute)

        // X Axis — Relative
        0x05, 0x01,              //     Usage Page (Generic Desktop)
        0x09, 0x30,              //     Usage (X)
        0x15, 0x81.toByte(),     //     Logical Minimum (-127)
        0x25, 0x7F,              //     Logical Maximum (127)
        0x75, 0x08,              //     Report Size (8)
        0x95.toByte(), 0x01,     //     Report Count (1)
        0x81.toByte(), 0x06,     //     Input (Data, Variable, Relative)

        // Y Axis — Relative
        0x09, 0x31,              //     Usage (Y)
        0x15, 0x81.toByte(),     //     Logical Minimum (-127)
        0x25, 0x7F,              //     Logical Maximum (127)
        0x75, 0x08,              //     Report Size (8)
        0x95.toByte(), 0x01,     //     Report Count (1)
        0x81.toByte(), 0x06,     //     Input (Data, Variable, Relative)

        // Wheel — Relative
        0x09, 0x38,              //     Usage (Wheel)
        0x15, 0x81.toByte(),     //     Logical Minimum (-127)
        0x25, 0x7F,              //     Logical Maximum (127)
        0x75, 0x08,              //     Report Size (8)
        0x95.toByte(), 0x01,     //     Report Count (1)
        0x81.toByte(), 0x06,     //     Input (Data, Variable, Relative)

        0xC0.toByte(),           //   End Collection (Physical)
        0xC0.toByte(),           // End Collection (Application)

        // ========================
        // KEYBOARD — Report ID 2
        // ========================
        0x05, 0x01,              // Usage Page (Generic Desktop)
        0x09, 0x06,              // Usage (Keyboard)
        0xA1.toByte(), 0x01,     // Collection (Application)
        0x85.toByte(), 0x02,     //   Report ID (2)

        // Modifier Byte (8 bits: LCtrl, LShift, LAlt, LGUI, RCtrl, RShift, RAlt, RGUI)
        0x05, 0x07,              //   Usage Page (Keyboard/Keypad)
        0x19, 0xE0.toByte(),     //   Usage Minimum (Left Control)
        0x29, 0xE7.toByte(),     //   Usage Maximum (Right GUI)
        0x15, 0x00,              //   Logical Minimum (0)
        0x25, 0x01,              //   Logical Maximum (1)
        0x75, 0x01,              //   Report Size (1)
        0x95.toByte(), 0x08,     //   Report Count (8)
        0x81.toByte(), 0x02,     //   Input (Data, Variable, Absolute)

        // Reserved Byte
        0x95.toByte(), 0x01,     //   Report Count (1)
        0x75, 0x08,              //   Report Size (8)
        0x81.toByte(), 0x03,     //   Input (Constant, Variable, Absolute)

        // 6 Key Codes
        0x95.toByte(), 0x06,     //   Report Count (6)
        0x75, 0x08,              //   Report Size (8)
        0x15, 0x00,              //   Logical Minimum (0)
        0x25, 0x65,              //   Logical Maximum (101)
        0x05, 0x07,              //   Usage Page (Keyboard/Keypad)
        0x19, 0x00,              //   Usage Minimum (0)
        0x29, 0x65,              //   Usage Maximum (101)
        0x81.toByte(), 0x00,     //   Input (Data, Array)

        0xC0.toByte(),           // End Collection (Application)

        // ========================
        // CONSUMER CONTROL — Report ID 3
        // ========================
        0x05, 0x0C,              // Usage Page (Consumer)
        0x09, 0x01,              // Usage (Consumer Control)
        0xA1.toByte(), 0x01,     // Collection (Application)
        0x85.toByte(), 0x03,     //   Report ID (3)

        // Media Keys (16-bit usage code)
        0x15, 0x00,              //   Logical Minimum (0)
        0x26, 0xFF.toByte(), 0x03, // Logical Maximum (0x03FF - 1023)
        0x19, 0x00,              //   Usage Minimum (0)
        0x2A, 0xFF.toByte(), 0x03, // Usage Maximum (0x03FF)
        0x75, 0x10,              //   Report Size (16)
        0x95.toByte(), 0x01,     //   Report Count (1)
        0x81.toByte(), 0x00,     //   Input (Data, Array, Absolute)

        0xC0.toByte()            // End Collection (Application)
    )
}
