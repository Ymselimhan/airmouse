package com.airmouse.sensor

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Handler
import android.os.HandlerThread
import android.os.Process
import android.os.SystemClock
import android.util.Log
import com.airmouse.SettingsManager
import com.airmouse.hid.HidReportSender
import kotlin.math.abs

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
    private val currentButtons: () -> Int = { 0 }
) : SensorEventListener {

    companion object {
        private const val TAG = "GyroscopeManager"
        private const val DEAD_ZONE = 0.03f    // Düşük ölü bölge (sola dönüşlerdeki fiziksel kısıtı aşmak için)
    }

    private var sensorManager: SensorManager? = null
    private var gyroscope: Sensor? = null
    private var sensorThread: HandlerThread? = null
    private var sensorHandler: Handler? = null

    // Smoothing filter variables (Exponential Moving Average)
    private var smoothedX = 0f
    private var smoothedZ = 0f
    private val ALPHA = 0.15f // Düşük alpha = yüksek pürüzsüzlük, az titreme (tıklama hassasiyeti için)

    private var lastEventTimestamp: Long = 0
    private var lastReportTime: Long = 0
    private val MIN_REPORT_INTERVAL_MS = 12L // ~83Hz limit for Bluetooth HID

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

        // Dedicated background thread for sensor processing
        val thread = HandlerThread("GyroSensorThread", Process.THREAD_PRIORITY_MORE_FAVORABLE).apply {
            start()
        }
        sensorThread = thread
        val handler = Handler(thread.looper)
        sensorHandler = handler

        val registered = sensorManager?.registerListener(
            this,
            gyroscope,
            SensorManager.SENSOR_DELAY_GAME,
            handler
        ) ?: false

        if (registered) {
            isActive = true
            Log.i(TAG, "Gyroscope listener registered on background thread at SENSOR_DELAY_GAME")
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
        sensorThread?.quitSafely()
        sensorThread = null
        sensorHandler = null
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

        // Apply dead zone
        val filteredX = if (abs(gyroX) > DEAD_ZONE) gyroX else 0f
        val filteredZ = if (abs(gyroZ) > DEAD_ZONE) gyroZ else 0f

        // Apply Exponential Moving Average (EMA) filter for smoothing
        smoothedX += ALPHA * (filteredX - smoothedX)
        smoothedZ += ALPHA * (filteredZ - smoothedZ)

        // Read settings dynamically
        val isLefty = settingsManager.leftHandedMode.value
        val currentDpi = settingsManager.sensitivity.value

        // Eksen hızlarını dt'ye göre ayarlıyoruz.
        // Eski kodda dt (yaklaşık 0.02s) implisit olarak dahildi. 
        // Aynı hızı korumak için eski çarpanları 50 ile çarptık.
        val xMultiplier = 100.0f // 2.0 * 50
        val yMultiplier = 125.0f // 2.5 * 50
        
        // Calculate raw deltas
        // X EKSENİ TERS ÇEVRİLDİ (-smoothedZ): Doğal sağ-sol hareketi için.
        var rawDx = -smoothedZ * currentDpi * xMultiplier * dt
        var rawDy = smoothedX * currentDpi * yMultiplier * dt
        
        // Invert Y axis if Left Handed Mode is enabled (Z-axis yaw is unaffected by wrist flip)
        if (isLefty) {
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

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
        Log.d(TAG, "Gyroscope accuracy changed: $accuracy")
    }
}
