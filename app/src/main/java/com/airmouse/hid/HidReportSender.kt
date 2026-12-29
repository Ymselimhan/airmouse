package com.airmouse.hid

import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothHidDevice
import android.util.Log

/**
 * Builds and sends HID reports (Mouse / Keyboard) over BluetoothHidDevice.
 *
 * Mouse report  (ID 1): [Buttons(1), X(1), Y(1), Wheel(1)]  = 4 bytes
 * Keyboard report (ID 2): [Modifiers(1), Reserved(1), Key1..Key6(6)] = 8 bytes
 * Consumer report (ID 3): [Usage(2)] = 2 bytes
 */
class HidReportSender {

    companion object {
        private const val TAG = "HidReportSender"
    }

    @Volatile
    var hidDevice: BluetoothHidDevice? = null

    @Volatile
    var hostDevice: BluetoothDevice? = null

    private val sequenceLock = Any()

    @Volatile
    private var activeClickButtons: Int = 0

    /**
     * Send a mouse HID report.
     *
     * @param buttons  Bitmask of pressed buttons (use HidDescriptors.BUTTON_*)
     * @param dx       Relative X movement (-127..127)
     * @param dy       Relative Y movement (-127..127)
     * @param wheel    Wheel scroll delta (-127..127)
     * @return true if report was sent successfully
     */
    fun sendMouseReport(buttons: Int, dx: Int, dy: Int, wheel: Int): Boolean {
        val device = hidDevice
        val host = hostDevice
        if (device == null || host == null) return false

        val report = ByteArray(4)
        val mergedButtons = (buttons or activeClickButtons) and 0x1F
        report[0] = mergedButtons.toByte()      // 5 buttons
        report[1] = dx.coerceIn(-127, 127).toByte()
        report[2] = dy.coerceIn(-127, 127).toByte()
        report[3] = wheel.coerceIn(-127, 127).toByte()

        return try {
            device.sendReport(host, HidDescriptors.REPORT_ID_MOUSE, report)
        } catch (e: SecurityException) {
            Log.e(TAG, "SecurityException sending mouse report", e)
            false
        } catch (e: Exception) {
            Log.e(TAG, "Error sending mouse report", e)
            false
        }
    }

    /**
     * Send a keyboard HID report.
     *
     * @param modifiers  Modifier bitmask (use HidDescriptors.MOD_*)
     * @param keys       Array of HID key codes (max 6). Empty/null = key release.
     * @return true if report was sent successfully
     */
    fun sendKeyboardReport(modifiers: Int, keys: IntArray? = null): Boolean {
        val device = hidDevice
        val host = hostDevice
        if (device == null || host == null) return false

        val report = ByteArray(8)
        report[0] = modifiers.toByte()   // Modifier byte
        report[1] = 0x00                 // Reserved

        // Fill up to 6 key slots
        keys?.forEachIndexed { index, key ->
            if (index < 6) {
                report[2 + index] = key.toByte()
            }
        }

        return try {
            device.sendReport(host, HidDescriptors.REPORT_ID_KEYBOARD, report)
        } catch (e: SecurityException) {
            Log.e(TAG, "SecurityException sending keyboard report", e)
            false
        } catch (e: Exception) {
            Log.e(TAG, "Error sending keyboard report", e)
            false
        }
    }

    /**
     * Send "Show Desktop" shortcut.
     *
     * For Linux/Windows: Super + D  (press then release)
     * Sends key-down report, then key-up report (empty).
     */
    fun sendShowDesktop() {
        synchronized(sequenceLock) {
            // Press: Left GUI (Super) + D
            sendKeyboardReport(
                modifiers = HidDescriptors.MOD_LEFT_GUI,
                keys = intArrayOf(HidDescriptors.KEY_D)
            )

            // Release all keys after a short delay
            Thread.sleep(50)
            sendKeyboardReport(modifiers = 0, keys = null)
        }
    }

    /**
     * Send a mouse click (press + release).
     *
     * @param button  Button bitmask (e.g. HidDescriptors.BUTTON_LEFT)
     */
    fun sendMouseClick(button: Int) {
        synchronized(sequenceLock) {
            activeClickButtons = activeClickButtons or button
            try {
                sendMouseReport(buttons = button, dx = 0, dy = 0, wheel = 0)
                Thread.sleep(50)
            } finally {
                activeClickButtons = activeClickButtons and button.inv()
                sendMouseReport(buttons = 0, dx = 0, dy = 0, wheel = 0)
            }
        }
    }

    /**
     * Send a consumer control HID report (for media keys).
     *
     * @param usage Usage ID (16-bit)
     * @return true if report was sent successfully
     */
    fun sendConsumerReport(usage: Int): Boolean {
        val device = hidDevice
        val host = hostDevice
        if (device == null || host == null) return false

        val report = ByteArray(2)
        report[0] = (usage and 0xFF).toByte()
        report[1] = ((usage shr 8) and 0xFF).toByte()

        return try {
            device.sendReport(host, HidDescriptors.REPORT_ID_CONSUMER, report)
        } catch (e: SecurityException) {
            Log.e(TAG, "SecurityException sending consumer report", e)
            false
        } catch (e: Exception) {
            Log.e(TAG, "Error sending consumer report", e)
            false
        }
    }

    /**
     * Send a dynamic CustomShortcut.
     */
    fun sendCustomShortcut(shortcut: com.airmouse.gesture.CustomShortcut) {
        if (!isReady()) return

        synchronized(sequenceLock) {
            if (shortcut.keyCode == -2 && !shortcut.macroString.isNullOrEmpty()) {
                // App Shortcut: Press Win, delay, type app name, delay, Enter
                // Press Win
                sendKeyboardReport(modifiers = HidDescriptors.MOD_LEFT_GUI, keys = null)
                Thread.sleep(100)
                sendKeyboardReport(modifiers = 0, keys = null)
                Thread.sleep(300) // Wait for Windows search to open

                // Type macroString
                shortcut.macroString.forEach { char ->
                    val hidMapping = charToHid(char)
                    if (hidMapping != null) {
                        sendKeyboardReport(modifiers = hidMapping.first, keys = intArrayOf(hidMapping.second))
                        Thread.sleep(15)
                        sendKeyboardReport(modifiers = 0, keys = null)
                        Thread.sleep(15)
                    }
                }
                Thread.sleep(300) // Wait for search results
                sendKeyboardReport(modifiers = 0, keys = intArrayOf(HidDescriptors.KEY_ENTER))
                Thread.sleep(15)
                sendKeyboardReport(modifiers = 0, keys = null)
                return
            }

            if (!shortcut.macroString.isNullOrEmpty() && shortcut.keyCode == -1) {
                shortcut.macroString.forEach { char ->
                    val hidMapping = charToHid(char)
                    if (hidMapping != null) {
                        sendKeyboardReport(modifiers = hidMapping.first, keys = intArrayOf(hidMapping.second))
                        Thread.sleep(15)
                        sendKeyboardReport(modifiers = 0, keys = null)
                        Thread.sleep(15)
                    }
                }
                sendKeyboardReport(modifiers = 0, keys = intArrayOf(HidDescriptors.KEY_ENTER))
                Thread.sleep(15)
                sendKeyboardReport(modifiers = 0, keys = null)
                return
            }

            if (shortcut.keyCode == 0 && shortcut.modifier == 0) return

            if (shortcut.isMediaKey) {
                sendConsumerReport(shortcut.keyCode)
                Thread.sleep(50)
                sendConsumerReport(0x00)
            } else {
                val keyArray = if (shortcut.keyCode != 0 && shortcut.keyCode != -1) intArrayOf(shortcut.keyCode) else null
                sendKeyboardReport(modifiers = shortcut.modifier, keys = keyArray)
                Thread.sleep(50)
                sendKeyboardReport(modifiers = 0, keys = null)
            }
        }
    }

    /**
     * Send a single keyboard key tap (press + release).
     */
    fun sendKeyTap(modifiers: Int, keyCode: Int) {
        if (!isReady()) return
        synchronized(sequenceLock) {
            sendKeyboardReport(modifiers = modifiers, keys = intArrayOf(keyCode))
            Thread.sleep(15)
            sendKeyboardReport(modifiers = 0, keys = null)
            Thread.sleep(12)
        }
    }

    /**
     * Stream live typed text as HID keystrokes (supports Turkish-Q and US-EN layouts).
     */
    fun sendLiveText(text: String, turkishLayout: Boolean = true) {
        if (!isReady() || text.isEmpty()) return
        synchronized(sequenceLock) {
            for (ch in text) {
                val mapping = when (ch) {
                    '\n' -> Pair(0, HidDescriptors.KEY_ENTER)
                    '\t' -> Pair(0, HidDescriptors.KEY_TAB)
                    '\b' -> Pair(0, HidDescriptors.KEY_BACKSPACE)
                    else -> if (turkishLayout) charToHidTrQ(ch) else charToHid(ch)
                }
                if (mapping != null) {
                    sendKeyboardReport(modifiers = mapping.first, keys = intArrayOf(mapping.second))
                    Thread.sleep(15)
                    sendKeyboardReport(modifiers = 0, keys = null)
                    Thread.sleep(12)
                }
            }
        }
    }

    private fun charToHidTrQ(c: Char): Pair<Int, Int>? {
        return when (c) {
            // Turkish-Q specific letters & punctuation
            'ğ' -> Pair(0, 0x2F)
            'Ğ' -> Pair(HidDescriptors.MOD_LEFT_SHIFT, 0x2F)
            'ü' -> Pair(0, 0x30)
            'Ü' -> Pair(HidDescriptors.MOD_LEFT_SHIFT, 0x30)
            'ş' -> Pair(0, 0x33)
            'Ş' -> Pair(HidDescriptors.MOD_LEFT_SHIFT, 0x33)
            'i' -> Pair(0, 0x34)
            'İ' -> Pair(HidDescriptors.MOD_LEFT_SHIFT, 0x34)
            'ı' -> Pair(0, HidDescriptors.KEY_I)
            'I' -> Pair(HidDescriptors.MOD_LEFT_SHIFT, HidDescriptors.KEY_I)
            'ö' -> Pair(0, 0x36)
            'Ö' -> Pair(HidDescriptors.MOD_LEFT_SHIFT, 0x36)
            'ç' -> Pair(0, 0x37)
            'Ç' -> Pair(HidDescriptors.MOD_LEFT_SHIFT, 0x37)
            '.' -> Pair(0, 0x38)
            ':' -> Pair(HidDescriptors.MOD_LEFT_SHIFT, 0x38)
            ',' -> Pair(0, 0x31)
            ';' -> Pair(HidDescriptors.MOD_LEFT_SHIFT, 0x31)
            '-' -> Pair(0, 0x2E)
            '_' -> Pair(HidDescriptors.MOD_LEFT_SHIFT, 0x2E)
            '*' -> Pair(0, 0x2D)
            '?' -> Pair(HidDescriptors.MOD_LEFT_SHIFT, 0x2D)
            '"' -> Pair(0, 0x35)
            '!' -> Pair(HidDescriptors.MOD_LEFT_SHIFT, HidDescriptors.KEY_1)
            '\'' -> Pair(HidDescriptors.MOD_LEFT_SHIFT, HidDescriptors.KEY_2)
            '^' -> Pair(HidDescriptors.MOD_LEFT_SHIFT, HidDescriptors.KEY_3)
            '+' -> Pair(HidDescriptors.MOD_LEFT_SHIFT, HidDescriptors.KEY_4)
            '%' -> Pair(HidDescriptors.MOD_LEFT_SHIFT, HidDescriptors.KEY_5)
            '&' -> Pair(HidDescriptors.MOD_LEFT_SHIFT, HidDescriptors.KEY_6)
            '/' -> Pair(HidDescriptors.MOD_LEFT_SHIFT, HidDescriptors.KEY_7)
            '(' -> Pair(HidDescriptors.MOD_LEFT_SHIFT, HidDescriptors.KEY_8)
            ')' -> Pair(HidDescriptors.MOD_LEFT_SHIFT, HidDescriptors.KEY_9)
            '=' -> Pair(HidDescriptors.MOD_LEFT_SHIFT, HidDescriptors.KEY_0)
            '@' -> Pair(HidDescriptors.MOD_RIGHT_ALT, HidDescriptors.KEY_Q)
            else -> charToHid(c)
        }
    }

    private fun charToHid(c: Char): Pair<Int, Int>? {
        return when {
            c in 'a'..'z' -> Pair(0, HidDescriptors.KEY_A + (c - 'a'))
            c in 'A'..'Z' -> Pair(HidDescriptors.MOD_LEFT_SHIFT, HidDescriptors.KEY_A + (c - 'A'))
            c == '1' || c == '!' -> Pair(if (c == '!') HidDescriptors.MOD_LEFT_SHIFT else 0, HidDescriptors.KEY_1)
            c == '2' || c == '@' -> Pair(if (c == '@') HidDescriptors.MOD_LEFT_SHIFT else 0, HidDescriptors.KEY_2)
            c == '3' || c == '#' -> Pair(if (c == '#') HidDescriptors.MOD_LEFT_SHIFT else 0, HidDescriptors.KEY_3)
            c == '4' || c == '$' -> Pair(if (c == '$') HidDescriptors.MOD_LEFT_SHIFT else 0, HidDescriptors.KEY_4)
            c == '5' || c == '%' -> Pair(if (c == '%') HidDescriptors.MOD_LEFT_SHIFT else 0, HidDescriptors.KEY_5)
            c == '6' || c == '^' -> Pair(if (c == '^') HidDescriptors.MOD_LEFT_SHIFT else 0, HidDescriptors.KEY_6)
            c == '7' || c == '&' -> Pair(if (c == '&') HidDescriptors.MOD_LEFT_SHIFT else 0, HidDescriptors.KEY_7)
            c == '8' || c == '*' -> Pair(if (c == '*') HidDescriptors.MOD_LEFT_SHIFT else 0, HidDescriptors.KEY_8)
            c == '9' || c == '(' -> Pair(if (c == '(') HidDescriptors.MOD_LEFT_SHIFT else 0, HidDescriptors.KEY_9)
            c == '0' || c == ')' -> Pair(if (c == ')') HidDescriptors.MOD_LEFT_SHIFT else 0, HidDescriptors.KEY_0)
            c == ' ' -> Pair(0, HidDescriptors.KEY_SPACE)
            c == '-' || c == '_' -> Pair(if (c == '_') HidDescriptors.MOD_LEFT_SHIFT else 0, 0x2D)
            c == '=' || c == '+' -> Pair(if (c == '+') HidDescriptors.MOD_LEFT_SHIFT else 0, 0x2E)
            c == '[' || c == '{' -> Pair(if (c == '{') HidDescriptors.MOD_LEFT_SHIFT else 0, 0x2F)
            c == ']' || c == '}' -> Pair(if (c == '}') HidDescriptors.MOD_LEFT_SHIFT else 0, 0x30)
            c == '\\' || c == '|' -> Pair(if (c == '|') HidDescriptors.MOD_LEFT_SHIFT else 0, 0x31)
            c == ';' || c == ':' -> Pair(if (c == ':') HidDescriptors.MOD_LEFT_SHIFT else 0, 0x33)
            c == '\'' || c == '"' -> Pair(if (c == '"') HidDescriptors.MOD_LEFT_SHIFT else 0, 0x34)
            c == ',' || c == '<' -> Pair(if (c == '<') HidDescriptors.MOD_LEFT_SHIFT else 0, 0x36)
            c == '.' || c == '>' -> Pair(if (c == '>') HidDescriptors.MOD_LEFT_SHIFT else 0, 0x37)
            c == '/' || c == '?' -> Pair(if (c == '?') HidDescriptors.MOD_LEFT_SHIFT else 0, 0x38)
            else -> null
        }
    }

    /**
     * Check if a valid connection exists for sending reports.
     */
    fun isReady(): Boolean = hidDevice != null && hostDevice != null
}
