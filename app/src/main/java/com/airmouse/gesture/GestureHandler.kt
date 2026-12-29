package com.airmouse.gesture

import android.view.KeyEvent
import com.airmouse.SettingsManager
import com.airmouse.hid.HidDescriptors
import com.airmouse.hid.HidReportSender
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Maps Samsung Universal Gestures (via KeyEvent interception) and
 * on-screen button taps to HID mouse button reports.
 *
 * Supports two control modes:
 *   - "buttons": On-screen buttons for clicking. KeyEvents are NOT intercepted.
 *   - "gestures": Samsung Universal Gestures for clicking. KeyEvents ARE intercepted.
 *
 * Gesture → KeyEvent → HID mapping (Gestures mode):
 *   KEYCODE_VOLUME_UP         (Tek Sıkıştırma / Single Pinch) → Sol Tık (Left Click, Button 1)
 *   KEYCODE_MEDIA_PLAY_PAUSE  (Çift Sıkıştırma / Double Pinch) → Sağ Tık (Right Click, Button 2)
 *   KEYCODE_MEDIA_PREVIOUS    (Yumruk / Single Fist)  → Geri (Browser Back, Button 4)
 *   KEYCODE_MEDIA_NEXT        (Çift Yumruk / Double Fist)  → İleri (Browser Forward, Button 5)
 */
class GestureHandler(
    private val reportSender: HidReportSender,
    private val settingsManager: SettingsManager
) {

    companion object {
        private const val TAG = "GestureHandler"
    }

    data class ClickFeedback(val type: String = "", val seq: Long = 0L)

    private val job = kotlinx.coroutines.SupervisorJob()
    private val scope = CoroutineScope(Dispatchers.IO + job)

    private val _lastClickFeedback = MutableStateFlow(ClickFeedback())
    val lastClickFeedback: StateFlow<ClickFeedback> = _lastClickFeedback.asStateFlow()

    private fun emitClickFeedback(type: String) {
        _lastClickFeedback.value = ClickFeedback(type, _lastClickFeedback.value.seq + 1L)
    }

    /**
     * Cancel the internal coroutine scope.
     * Call this when the owning Service is destroyed.
     */
    fun cancel() {
        job.cancel()
    }

    // Current button state for key-down / key-up tracking
    @Volatile
    private var currentButtons: Int = 0

    private val _isDragging = MutableStateFlow(false)
    val isDragging: StateFlow<Boolean> = _isDragging.asStateFlow()

    fun getCurrentButtons(): Int = currentButtons

    /**
     * Start holding left mouse button for drag-and-drop.
     */
    fun startDrag() {
        if (!reportSender.isReady() || _isDragging.value) return
        currentButtons = currentButtons or HidDescriptors.BUTTON_LEFT
        _isDragging.value = true
        scope.launch {
            reportSender.sendMouseReport(buttons = currentButtons, dx = 0, dy = 0, wheel = 0)
        }
    }

    /**
     * Toggle left mouse button hold for drag-and-drop (window/file dragging).
     */
    fun toggleDrag(): Boolean {
        if (!reportSender.isReady()) return false
        return if (_isDragging.value) {
            stopDrag()
            false
        } else {
            startDrag()
            true
        }
    }

    /**
     * Release drag hold if currently active.
     */
    fun stopDrag() {
        if (!_isDragging.value && (currentButtons and HidDescriptors.BUTTON_LEFT) == 0) return
        currentButtons = currentButtons and HidDescriptors.BUTTON_LEFT.inv()
        _isDragging.value = false
        if (reportSender.isReady()) {
            scope.launch {
                reportSender.sendMouseReport(buttons = currentButtons, dx = 0, dy = 0, wheel = 0)
            }
        }
    }

    /**
     * Stream live typed text to the connected host via HID keyboard.
     */
    fun sendLiveText(text: String, turkishLayout: Boolean = true) {
        if (!reportSender.isReady() || text.isEmpty()) return
        scope.launch {
            reportSender.sendLiveText(text, turkishLayout)
        }
    }

    /**
     * Send a single HID key tap (e.g., Backspace, Enter, Escape).
     */
    fun sendKeyTap(keyCode: Int, modifiers: Int = 0) {
        if (!reportSender.isReady()) return
        scope.launch {
            reportSender.sendKeyTap(modifiers, keyCode)
        }
    }

    /**
     * Handle a key down event. Returns true if the key was consumed
     * (i.e., should NOT propagate to the system).
     *
     * In "buttons" mode, KeyEvents are NOT intercepted — returns false.
     * In "gestures" mode, mapped KeyEvents are consumed and sent as HID reports.
     */
    fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        val button = mapKeyToButton(keyCode) ?: return false
        if (!reportSender.isReady()) return false

        currentButtons = currentButtons or button
        reportSender.sendMouseReport(
            buttons = currentButtons,
            dx = 0, dy = 0, wheel = 0
        )
        return true  // Consume the event
    }

    /**
     * Handle a key up event. Returns true if the key was consumed.
     *
     * In "buttons" mode, KeyEvents are NOT intercepted — returns false.
     * In "gestures" mode, mapped KeyEvents are consumed and sent as HID reports.
     */
    fun onKeyUp(keyCode: Int, event: KeyEvent?): Boolean {
        val button = mapKeyToButton(keyCode) ?: return false
        if (!reportSender.isReady()) return false

        currentButtons = currentButtons and button.inv()
        reportSender.sendMouseReport(
            buttons = currentButtons,
            dx = 0, dy = 0, wheel = 0
        )
        return true  // Consume the event
    }

    /**
     * Trigger a left click programmatically.
     * Used by on-screen button in "buttons" mode.
     */
    fun triggerLeftClick() {
        if (!reportSender.isReady()) return
        if (_isDragging.value) {
            stopDrag()
            return
        }
        emitClickFeedback("LEFT")
        scope.launch {
            reportSender.sendMouseClick(HidDescriptors.BUTTON_LEFT)
        }
    }

    /**
     * Trigger a double left click programmatically.
     */
    fun triggerDoubleClick() {
        if (!reportSender.isReady()) return
        emitClickFeedback("DOUBLE")
        scope.launch {
            reportSender.sendMouseClick(HidDescriptors.BUTTON_LEFT)
            kotlinx.coroutines.delay(50)
            reportSender.sendMouseClick(HidDescriptors.BUTTON_LEFT)
        }
    }

    /**
     * Trigger a right click programmatically.
     * Used by on-screen button in "buttons" mode.
     */
    fun triggerRightClick() {
        if (!reportSender.isReady()) return
        emitClickFeedback("RIGHT")
        scope.launch {
            reportSender.sendMouseClick(HidDescriptors.BUTTON_RIGHT)
        }
    }

    /**
     * Trigger a back button click (Button 4 = Browser Back).
     * Used by on-screen Back button in "buttons" mode.
     */
    fun triggerBackClick() {
        if (!reportSender.isReady()) return
        scope.launch {
            reportSender.sendMouseClick(HidDescriptors.BUTTON_BACK)
        }
    }

    /**
     * Trigger a forward button click (Button 5 = Browser Forward).
     * Used by on-screen Forward button in "buttons" mode.
     */
    fun triggerForwardClick() {
        if (!reportSender.isReady()) return
        scope.launch {
            reportSender.sendMouseClick(HidDescriptors.BUTTON_FORWARD)
        }
    }

    /**
     * Trigger "Show Desktop" keyboard shortcut.
     * Sends Super+D on a background thread.
     */
    fun triggerShowDesktop() {
        if (!reportSender.isReady()) return
        scope.launch {
            reportSender.sendShowDesktop()
        }
    }

    /**
     * Trigger a general custom shortcut.
     */
    fun triggerShortcut(shortcut: com.airmouse.gesture.CustomShortcut) {
        if (!reportSender.isReady()) return
        scope.launch {
            reportSender.sendCustomShortcut(shortcut)
        }
    }

    /**
     * Send a scroll (wheel) delta.
     * Positive = scroll up, negative = scroll down.
     */
    fun sendScroll(delta: Int) {
        if (!reportSender.isReady() || delta == 0) return

        val speed = settingsManager.scrollSpeed.value / 10f
        var finalDelta = (delta * speed).toInt().coerceIn(-127, 127)
        if (finalDelta == 0) {
            finalDelta = if (delta > 0) 1 else -1
        }

        if (settingsManager.invertScroll.value) {
            finalDelta = -finalDelta
        }

        reportSender.sendMouseReport(
            buttons = currentButtons,
            dx = 0, dy = 0,
            wheel = finalDelta
        )
    }

    // ------------------------------------------------------------------
    // Internal
    // ------------------------------------------------------------------

    /**
     * Map Android KeyCode to HID mouse button.
     * Returns null if the key is not mapped.
     *
     * Samsung Universal Gestures → KeyEvent mapping:
     *   Tek Sıkıştırma (Single Pinch) → KEYCODE_VOLUME_UP    → Sol Tık
     *   Çift Sıkıştırma (Double Pinch) → KEYCODE_MEDIA_PLAY_PAUSE → Sağ Tık
     *   Yumruk (Single Fist) → KEYCODE_MEDIA_PREVIOUS → Geri
     *   Çift Yumruk (Double Fist) → KEYCODE_MEDIA_NEXT  → İleri
     */
    private fun mapKeyToButton(keyCode: Int): Int? {
        return when (keyCode) {
            KeyEvent.KEYCODE_VOLUME_UP        -> HidDescriptors.BUTTON_LEFT     // Tek Sıkıştırma → Sol Tık
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> HidDescriptors.BUTTON_RIGHT    // Çift Sıkıştırma → Sağ Tık
            KeyEvent.KEYCODE_MEDIA_PREVIOUS   -> HidDescriptors.BUTTON_BACK     // Yumruk → Geri
            KeyEvent.KEYCODE_MEDIA_NEXT       -> HidDescriptors.BUTTON_FORWARD  // Çift Yumruk → İleri
            else -> null
        }
    }
}
