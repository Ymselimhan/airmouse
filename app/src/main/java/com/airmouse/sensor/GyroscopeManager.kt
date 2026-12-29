package com.airmouse.sensor

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.Process
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import com.airmouse.SettingsManager
import com.airmouse.hid.HidReportSender
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * Reads gyroscope data at ~60Hz and converts angular velocity
 * into relative mouse cursor movement.
 *
 * Axis mapping:
 *   Gyro Z-axis (rotation around Z) → Mouse X (horizontal)
 *   Gyro X-axis (rotation around X) → Mouse Y (vertical)
 *
 * A configurable [sensitivity] multiplier (DPI) scales the output.
 * A dead zone filter suppresses jitter from small hand tremors.
 */
class GyroscopeManager(
    private val context: Context,
    private val reportSender: HidReportSender,
    private val settingsManager: SettingsManager,
    private val currentButtons: () -> Int = { 0 },
    private val onDoublePinch: () -> Unit = {},
    private val onTriplePinch: () -> Unit = {},
    private val onPalmDragChanged: (Boolean) -> Unit = {}
) : SensorEventListener {

    companion object {
        private const val TAG = "GyroscopeManager"
        private const val DEAD_ZONE = 0.025f   // Düşük ölü bölge (hassas tepki)

        // Sensor-based Double/Triple Pinch (WowMouse-style micro-impulse) constants
        private const val PINCH_GYRO_LOCK_RAD_S = 1.6f   // Hızlı bilek savurma dışında çimdik algıla (Pinch #1 imleci dondurmadığı için takılma yapmaz)
        private const val MIN_PINCH_GAP_MS = 100L        // Tek çimdik yankı debounce süresi
        private const val MAX_PINCH_INTERVAL_MS = 650L   // Ardışık çimdikler arası azami süre
        private const val TRIPLE_PINCH_WAIT_MS = 320L    // 2. çimdikten sonra 3. çimdik (Sağ Tık) için ideal bekleme (~300ms gerçek parmak ritmi)
        private const val PINCH_COOLDOWN_MS = 250L       // Tetikleme sonrası kısa bekleme (seri tıklama için)
        private const val PINCH_DAMP_WINDOW_MS = 320L    // 1. çimdik sonrası mikro-titreme bastırma penceresi
        private const val PINCH_DAMP_DEADZONE_RAD_S = 0.55f // Bu hızın altındaki çimdik titremesini yut, üstünde akıcı geç

        // 100Hz gyro sampling (10,000 us) with 0 hardware batching latency
        private const val GYRO_SAMPLING_PERIOD_US = 10_000

        // Palm-Up (wrist flip, watch face down) Drag-and-Drop hysteresis thresholds (m/s²)
        private const val PALM_UP_ENTER_Z = -5.5f  // Avuç yukarı çevrildi → Sürükle Başlat
        private const val PALM_UP_EXIT_Z = -2.0f   // El normale döndü → Bırak
    }

    private var sensorManager: SensorManager? = null
    private var gyroscope: Sensor? = null
    private var linearAccel: Sensor? = null
    private var gravitySensor: Sensor? = null
    private var sensorThread: HandlerThread? = null
    private var sensorHandler: Handler? = null
    private var pinchThread: HandlerThread? = null
    private var pinchHandler: Handler? = null

    @Volatile
    private var isPalmDragging = false

    // Double/Triple-pinch micro-impulse state (runs on isolated PinchSensorThread)
    private var hasPrevAccel = false
    private var prevAx = 0f
    private var prevAy = 0f
    private var prevAz = 0f
    private var pinchCount = 0
    private var lastImpulseTimeMs = 0L
    private var lastTriggerTimeMs = 0L
    @Volatile
    private var cursorFreezeUntilMs = 0L
    @Volatile
    private var pinchDampUntilMs = 0L
    @Volatile
    private var lastGyroMagnitude = 0f

    private val pendingLeftClickRunnable = Runnable {
        if (pinchCount == 2) {
            pinchCount = 0
            val now = SystemClock.elapsedRealtime()
            lastTriggerTimeMs = now
            cursorFreezeUntilMs = now + 120L
            Log.i(TAG, "Double pinch confirmed → Left Click")
            vibratePinchFeedback(isRightClick = false)
            onDoublePinch()
        }
    }

    // Separate SensorEventListener instance so Android actually dispatches pinch & gravity events on PinchSensorThread
    private val pinchListener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent?) {
            if (event == null || !reportSender.isReady()) return
            if (event.sensor.type == Sensor.TYPE_GRAVITY) {
                handleGravityForPalmDrag(event)
            } else {
                handlePinchSensor(event)
            }
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
            Log.d(TAG, "Pinch sensor accuracy changed: $accuracy")
        }
    }

    // Adaptive Exponential Moving Average (low lag on fast moves, smooth on fine aim)
    private var smoothedX = 0f
    private var smoothedZ = 0f
    private val ALPHA_SLOW = 0.35f  // Yavaş/ince hedeflemede titreme süzme
    private val ALPHA_FAST = 0.85f  // Hızlı harekette anında tepki (sıfır lag)

    private var lastEventTimestamp: Long = 0
    private var lastReportTime: Long = 0
    private val MIN_REPORT_INTERVAL_MS = 6L // 100Hz sensörle 1:1 sıfır-jitter HID rapor gönderimi

    private var accumulatedDx = 0f
    private var accumulatedDy = 0f

    @Volatile
    var isActive: Boolean = false
        private set

    /**
     * Set to true when the Mouse screen is visible.
     * gyro will only run when this is true AND the device is connected.
     */
    @Volatile
    var isMouseScreenActive: Boolean = false

    /**
     * Start reading gyroscope sensor at SENSOR_DELAY_GAME (~60Hz) on a background thread.
     * Only starts if [isMouseScreenActive] is true.
     */
    fun start() {
        if (isActive) return
        if (!isMouseScreenActive) {
            Log.d(TAG, "Gyro start skipped — Mouse screen is not active")
            return
        }

        sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        gyroscope = sensorManager?.getDefaultSensor(Sensor.TYPE_GYROSCOPE)
        linearAccel = sensorManager?.getDefaultSensor(Sensor.TYPE_LINEAR_ACCELERATION)
            ?: sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        gravitySensor = sensorManager?.getDefaultSensor(Sensor.TYPE_GRAVITY)

        if (gyroscope == null) {
            Log.e(TAG, "Gyroscope sensor not available on this device")
            return
        }

        // Reset state before starting
        lastEventTimestamp = 0L
        lastReportTime = 0L
        accumulatedDx = 0f
        accumulatedDy = 0f
        smoothedX = 0f
        smoothedZ = 0f
        hasPrevAccel = false
        pinchCount = 0
        lastImpulseTimeMs = 0L
        lastTriggerTimeMs = 0L
        cursorFreezeUntilMs = 0L
        pinchDampUntilMs = 0L
        lastGyroMagnitude = 0f
        isPalmDragging = false

        // Dedicated high-priority thread ONLY for gyroscope cursor smoothness
        val thread = HandlerThread("GyroSensorThread", Process.THREAD_PRIORITY_MORE_FAVORABLE).apply {
            start()
        }
        sensorThread = thread
        val handler = Handler(thread.looper)
        sensorHandler = handler

        val registered = sensorManager?.registerListener(
            this,
            gyroscope,
            GYRO_SAMPLING_PERIOD_US,
            0, // maxReportLatencyUs = 0 → sıfır donanım batching gecikmesi
            handler
        ) ?: false

        if (registered) {
            // Register pinch accel + gravity (palm-up drag) on a SEPARATE background thread
            // so they never compete with gyroscope cursor updates
            if (linearAccel != null || gravitySensor != null) {
                val pThread = HandlerThread("PinchSensorThread", Process.THREAD_PRIORITY_BACKGROUND).apply {
                    start()
                }
                pinchThread = pThread
                val pHandler = Handler(pThread.looper)
                pinchHandler = pHandler
                linearAccel?.let { accel ->
                    sensorManager?.registerListener(
                        pinchListener,
                        accel,
                        SensorManager.SENSOR_DELAY_GAME,
                        pHandler
                    )
                }
                gravitySensor?.let { grav ->
                    sensorManager?.registerListener(
                        pinchListener,
                        grav,
                        SensorManager.SENSOR_DELAY_UI,
                        pHandler
                    )
                }
            }
            isActive = true
            Log.i(TAG, "Gyroscope (dedicated thread) + pinch accel (isolated thread) registered")
        } else {
            Log.e(TAG, "Failed to register gyroscope listener")
            thread.quitSafely()
            sensorThread = null
            sensorHandler = null
        }
    }

    /**
     * Stop reading gyroscope data and terminate background thread.
     */
    fun stop() {
        if (!isActive) return

        sensorManager?.unregisterListener(this)
        sensorManager?.unregisterListener(pinchListener)
        pinchHandler?.removeCallbacks(pendingLeftClickRunnable)
        pinchCount = 0
        if (isPalmDragging) {
            isPalmDragging = false
            onPalmDragChanged(false)
        }
        sensorThread?.quitSafely()
        sensorThread = null
        sensorHandler = null
        pinchThread?.quitSafely()
        pinchThread = null
        pinchHandler = null
        isActive = false
        Log.i(TAG, "Gyroscope listener unregistered and background thread stopped")
    }

    // ------------------------------------------------------------------
    // SensorEventListener
    // ------------------------------------------------------------------

    override fun onSensorChanged(event: SensorEvent?) {
        if (event == null || event.sensor.type != Sensor.TYPE_GYROSCOPE) return
        if (!reportSender.isReady()) return

        val currentTimestamp = event.timestamp
        if (lastEventTimestamp == 0L) {
            lastEventTimestamp = currentTimestamp
            return
        }
        
        // Calculate dt in seconds (timestamp is in nanoseconds)
        val dt = (currentTimestamp - lastEventTimestamp) / 1_000_000_000f
        lastEventTimestamp = currentTimestamp
        
        // Ignore invalid or uncharacteristically large dt (e.g. paused app)
        if (dt <= 0 || dt > 0.1f) return 

        // event.values: [0]=X rotation, [1]=Y rotation, [2]=Z rotation (rad/s)
        val gyroX = event.values[0]  // Rotation around X → vertical tilt → mouse Y
        val gyroZ = event.values[2]  // Rotation around Z → horizontal twist → mouse X
        val gyroMag = hypot(gyroX, gyroZ)
        lastGyroMagnitude = gyroMag

        // 2x/3x çimdik anında kısa sabitleme; bilek oynarsa sadece imleç serbest kalır, bekleyen tıklama ASLA iptal edilmez
        val nowMs = SystemClock.elapsedRealtime()
        if (nowMs < cursorFreezeUntilMs) {
            if (gyroMag > PINCH_GYRO_LOCK_RAD_S) {
                cursorFreezeUntilMs = 0L
            } else {
                accumulatedDx = 0f
                accumulatedDy = 0f
                smoothedX = 0f
                smoothedZ = 0f
                return
            }
        }

        // 1. çimdik sonrası kısa mikro-titreme bastırma: ufak parmak sarsıntısında imleç kaymaz,
        // ama gerçek bilek hareketinde (> 0.55 rad/s) kasmadan anında devam eder.
        val activeDeadZone = if (nowMs < pinchDampUntilMs) PINCH_DAMP_DEADZONE_RAD_S else DEAD_ZONE
        val filteredX = if (abs(gyroX) > activeDeadZone) gyroX else 0f
        val filteredZ = if (abs(gyroZ) > activeDeadZone) gyroZ else 0f

        // Adaptive EMA: yavaşta 0.35 (pürüzsüz), hızlıda 0.85 (sıfır lag)
        val alpha = ALPHA_SLOW + ((gyroMag - 0.25f) / 0.75f).coerceIn(0f, 1f) * (ALPHA_FAST - ALPHA_SLOW)
        smoothedX += alpha * (filteredX - smoothedX)
        smoothedZ += alpha * (filteredZ - smoothedZ)

        // Read settings dynamically
        val isLefty = settingsManager.leftHandedMode.value
        val currentDpi = settingsManager.sensitivity.value
        val useAcceleration = settingsManager.mouseAcceleration.value

        // İvme eğrisi (Mouse Acceleration — Ayarlar'dan isteğe bağlı):
        // Yumuşak geçiş: yavaşta 0.85x, hızlıda max 1.65x
        val accelFactor = if (useAcceleration) {
            val angularSpeed = hypot(smoothedX, smoothedZ)
            (0.85f + 0.35f * angularSpeed.pow(0.75f)).coerceIn(0.85f, 1.65f)
        } else {
            1.0f
        }

        // Eksen hızlarını dt'ye göre ayarlıyoruz.
        // Eski kodda dt (yaklaşık 0.02s) implisit olarak dahildi. 
        // Aynı hızı korumak için eski çarpanları 50 ile çarptık.
        val xMultiplier = 100.0f // 2.0 * 50
        val yMultiplier = 125.0f // 2.5 * 50
        
        // Calculate raw deltas
        // X EKSENİ TERS ÇEVRİLDİ (-smoothedZ): Doğal sağ-sol hareketi için.
        var rawDx = -smoothedZ * currentDpi * accelFactor * xMultiplier * dt
        var rawDy = smoothedX * currentDpi * accelFactor * yMultiplier * dt
        
        // Invert Y axis if Left Handed Mode is enabled (Z-axis yaw is unaffected by wrist flip)
        if (isLefty) {
            rawDy = -rawDy
        }

        // Palm-Up Drag mode: watch is flipped 180° face-down, so invert X & Y to keep natural screen direction
        if (isPalmDragging) {
            rawDx = -rawDx
            rawDy = -rawDy
        }
        
        accumulatedDx += rawDx
        accumulatedDy += rawDy

        val currentTimeMs = SystemClock.elapsedRealtime()
        if (currentTimeMs - lastReportTime >= MIN_REPORT_INTERVAL_MS) {
            val dx = accumulatedDx.toInt()
            val dy = accumulatedDy.toInt()
            
            if (dx != 0 || dy != 0) {
                val clampedDx = dx.coerceIn(-127, 127)
                val clampedDy = dy.coerceIn(-127, 127)
                
                reportSender.sendMouseReport(buttons = currentButtons(), dx = clampedDx, dy = clampedDy, wheel = 0)
                
                // Subtract sent integer amounts, keep fractional remainder; reset excess when clamped at ±127
                accumulatedDx = if (dx != clampedDx) 0f else accumulatedDx - clampedDx
                accumulatedDy = if (dy != clampedDy) 0f else accumulatedDy - clampedDy
                lastReportTime = currentTimeMs
            } else if (abs(smoothedX) < 0.01f && abs(smoothedZ) < 0.01f) {
                // Clear accumulator if we are practically still
                accumulatedDx = 0f
                accumulatedDy = 0f
            }
        }
    }

    private fun handleGravityForPalmDrag(event: SensorEvent) {
        if (!settingsManager.pinchClickEnabled.value) {
            if (isPalmDragging) {
                isPalmDragging = false
                onPalmDragChanged(false)
            }
            return
        }

        val gz = event.values[2]
        if (!isPalmDragging && gz < PALM_UP_ENTER_Z) {
            isPalmDragging = true
            Log.i(TAG, "Palm-Up detected (gz=${"%.2f".format(gz)}) → Start Drag")
            vibratePinchFeedback(isRightClick = false)
            onPalmDragChanged(true)
        } else if (isPalmDragging && gz > PALM_UP_EXIT_Z) {
            isPalmDragging = false
            Log.i(TAG, "Palm-Down detected (gz=${"%.2f".format(gz)}) → Stop Drag")
            vibratePinchFeedback(isRightClick = false)
            onPalmDragChanged(false)
        }
    }

    private fun handlePinchSensor(event: SensorEvent) {
        if (!settingsManager.pinchClickEnabled.value) return

        val ax = event.values[0]
        val ay = event.values[1]
        val az = event.values[2]

        if (!hasPrevAccel) {
            prevAx = ax
            prevAy = ay
            prevAz = az
            hasPrevAccel = true
            return
        }

        // High-pass impulse (jerk magnitude) isolates sharp finger-tap tendon shocks
        val dx = ax - prevAx
        val dy = ay - prevAy
        val dz = az - prevAz
        prevAx = ax
        prevAy = ay
        prevAz = az

        val impulse = sqrt(dx * dx + dy * dy + dz * dz)
        val threshold = when (settingsManager.pinchSensitivity.value) {
            1 -> 2.0f   // Sert (50Hz kalibreli)
            3 -> 0.95f  // Hafif
            else -> 1.4f // Orta (varsayılan)
        }

        if (impulse < threshold) return

        // Ignore impulses while actively swinging the wrist to move the cursor
        if (lastGyroMagnitude > PINCH_GYRO_LOCK_RAD_S) return

        val now = SystemClock.elapsedRealtime()
        if (now - lastTriggerTimeMs < PINCH_COOLDOWN_MS) return
        if (now - lastImpulseTimeMs < MIN_PINCH_GAP_MS) return

        val gap = now - lastImpulseTimeMs
        lastImpulseTimeMs = now

        if (pinchCount > 0 && gap > MAX_PINCH_INTERVAL_MS) {
            pinchHandler?.removeCallbacks(pendingLeftClickRunnable)
            pinchCount = 0
        }

        pinchCount++
        when (pinchCount) {
            1 -> {
                // 1. çimdikte imleci dondurma; sadece 320ms mikro-titreme ölü bölgesi aç (hedeften kaymayı önler)
                pinchDampUntilMs = now + PINCH_DAMP_WINDOW_MS
                Log.d(TAG, "Pinch #1 detected (impulse=${"%.2f".format(impulse)}, thr=$threshold)")
            }
            2 -> {
                cursorFreezeUntilMs = now + TRIPLE_PINCH_WAIT_MS
                pinchHandler?.removeCallbacks(pendingLeftClickRunnable)
                pinchHandler?.postDelayed(pendingLeftClickRunnable, TRIPLE_PINCH_WAIT_MS)
                Log.d(TAG, "Pinch #2 detected (impulse=${"%.2f".format(impulse)}) — waiting for optional #3")
            }
            else -> {
                // Triple pinch confirmed → Right Click!
                pinchHandler?.removeCallbacks(pendingLeftClickRunnable)
                pinchCount = 0
                lastTriggerTimeMs = now
                cursorFreezeUntilMs = now + 120L
                Log.i(TAG, "Triple pinch confirmed → Right Click (impulse=${"%.2f".format(impulse)})")
                vibratePinchFeedback(isRightClick = true)
                onTriplePinch()
            }
        }
    }

    private fun vibratePinchFeedback(isRightClick: Boolean) {
        try {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
            val effect = if (isRightClick) {
                VibrationEffect.createWaveform(longArrayOf(0L, 25L, 45L, 25L), -1)
            } else {
                VibrationEffect.createOneShot(25L, VibrationEffect.DEFAULT_AMPLITUDE)
            }
            vibrator?.vibrate(effect)
        } catch (_: Exception) {}
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
        Log.d(TAG, "Sensor accuracy changed: $accuracy")
    }
}
