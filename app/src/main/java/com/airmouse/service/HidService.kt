package com.airmouse.service

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Binder
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.wear.ongoing.OngoingActivity
import androidx.wear.ongoing.Status
import com.airmouse.MainActivity
import com.airmouse.R
import com.airmouse.SettingsManager
import com.airmouse.gesture.GestureHandler
import com.airmouse.hid.HidManager
import com.airmouse.hid.getDisplayName
import com.airmouse.sensor.GyroscopeManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class HidService : Service() {

    companion object {
        private const val TAG = "HidService"
        private const val CHANNEL_ID = "airmouse_ongoing_channel"
        private const val NOTIF_ID = 901
        const val ACTION_STOP_NOW_BAR = "com.airmouse.ACTION_STOP_NOW_BAR"

        private const val PREFS_NOW_BAR = "airmouse_nowbar_prefs"
        private const val KEY_NOW_BAR_ENABLED = "now_bar_enabled"

        private val _nowBarActive = MutableStateFlow(false)
        val nowBarActive: StateFlow<Boolean> = _nowBarActive

        fun isNowBarEnabled(context: Context): Boolean =
            context.applicationContext
                .getSharedPreferences(PREFS_NOW_BAR, Context.MODE_PRIVATE)
                .getBoolean(KEY_NOW_BAR_ENABLED, true)

        private fun saveNowBarEnabled(context: Context, enabled: Boolean) {
            context.applicationContext
                .getSharedPreferences(PREFS_NOW_BAR, Context.MODE_PRIVATE)
                .edit()
                .putBoolean(KEY_NOW_BAR_ENABLED, enabled)
                .apply()
        }

        fun hasBluetoothConnectPermission(context: Context): Boolean {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
            return ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.BLUETOOTH_CONNECT
            ) == PackageManager.PERMISSION_GRANTED
        }

        fun startNowBarIfEnabled(context: Context) {
            if (isNowBarEnabled(context)) {
                startNowBar(context)
            } else {
                _nowBarActive.value = false
            }
        }

        fun startNowBar(context: Context) {
            if (!hasBluetoothConnectPermission(context)) {
                Log.w(TAG, "BLUETOOTH_CONNECT permission missing; skipping foreground service start")
                _nowBarActive.value = false
                return
            }
            saveNowBarEnabled(context, true)
            val intent = Intent(context, HidService::class.java)
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to start foreground service", e)
                _nowBarActive.value = false
            }
        }

        fun stopNowBar(context: Context) {
            saveNowBarEnabled(context, false)
            _nowBarActive.value = false
            val intent = Intent(context, HidService::class.java).apply {
                action = ACTION_STOP_NOW_BAR
            }
            context.startService(intent)
        }
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    lateinit var hidManager: HidManager
        private set
    lateinit var gyroscopeManager: GyroscopeManager
        private set
    lateinit var gestureHandler: GestureHandler
        private set
    lateinit var settingsManager: SettingsManager
        private set

    inner class LocalBinder : Binder() {
        fun getService(): HidService = this@HidService
    }

    private val binder = LocalBinder()

    @SuppressLint("MissingPermission")
    override fun onCreate() {
        super.onCreate()
        Log.i(TAG, "Service created")
        createChannel()

        settingsManager = SettingsManager(applicationContext)
        hidManager = HidManager(applicationContext)
        gestureHandler = GestureHandler(hidManager.reportSender, settingsManager)
        gyroscopeManager = GyroscopeManager(
            context = applicationContext,
            reportSender = hidManager.reportSender,
            settingsManager = settingsManager,
            currentButtons = { gestureHandler.getCurrentButtons() },
            onDoublePinch = { gestureHandler.triggerLeftClick() },
            onTriplePinch = { gestureHandler.triggerRightClick() },
            onPalmDragChanged = { active ->
                if (active) gestureHandler.startDrag() else gestureHandler.stopDrag()
            }
        )

        hidManager.onDeviceConnectedListener = { device ->
            val name = device.getDisplayName()
            settingsManager.setLastConnectedDevice(device.address, name)
        }

        hidManager.start()
        if (isNowBarEnabled(this) && hasBluetoothConnectPermission(this)) {
            promoteForeground("AirMouse Hazır")
        } else {
            _nowBarActive.value = false
        }

        serviceScope.launch {
            hidManager.connectionState.collectLatest { state ->
                when (state) {
                    HidManager.ConnectionState.CONNECTED -> {
                        gyroscopeManager.start()
                        val dev = hidManager.connectedDeviceName.value ?: "Bağlı"
                        if (_nowBarActive.value) updateOngoing("AirMouse • $dev")
                    }
                    HidManager.ConnectionState.WAITING_FOR_CONNECTION -> {
                        gyroscopeManager.stop()
                        if (_nowBarActive.value) updateOngoing("AirMouse • Hazır")
                    }
                    else -> {
                        gyroscopeManager.stop()
                        if (_nowBarActive.value) updateOngoing("AirMouse")
                    }
                }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP_NOW_BAR) {
            _nowBarActive.value = false
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }
        if (!isNowBarEnabled(this) || !hasBluetoothConnectPermission(this)) {
            _nowBarActive.value = false
            return START_NOT_STICKY
        }
        val dev = hidManager.connectedDeviceName.value
        val status = if (hidManager.connectionState.value == HidManager.ConnectionState.CONNECTED && !dev.isNullOrBlank()) {
            "AirMouse • $dev"
        } else {
            "AirMouse Hazır"
        }
        promoteForeground(status)
        return START_STICKY
    }

    private fun promoteForeground(statusStr: String) {
        if (!hasBluetoothConnectPermission(this)) {
            Log.w(TAG, "BLUETOOTH_CONNECT permission missing; skipping startForeground")
            _nowBarActive.value = false
            return
        }
        val notif = buildNotification(statusStr)
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(NOTIF_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE)
            } else {
                startForeground(NOTIF_ID, notif)
            }
            _nowBarActive.value = true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to promote service to foreground", e)
            _nowBarActive.value = false
        }
    }

    private fun updateOngoing(statusStr: String) {
        val nm = getSystemService(NotificationManager::class.java)
        nm?.notify(NOTIF_ID, buildNotification(statusStr))
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java)
            val channel = NotificationChannel(
                CHANNEL_ID,
                "AirMouse Now Bar",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                setShowBadge(false)
            }
            nm?.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(statusStr: String): Notification {
        val openPi = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_minimal)
            .setContentTitle("AirMouse")
            .setContentText(statusStr)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setContentIntent(openPi)

        try {
            val ongoingStatus = Status.Builder()
                .addTemplate("#status#")
                .addPart("status", Status.TextPart(statusStr))
                .build()
            val ongoingActivity = OngoingActivity.Builder(applicationContext, NOTIF_ID, builder)
                .setStaticIcon(R.drawable.ic_launcher_minimal)
                .setTouchIntent(openPi)
                .setStatus(ongoingStatus)
                .build()
            ongoingActivity.apply(applicationContext)
        } catch (_: Exception) {}

        return builder.build()
    }

    override fun onDestroy() {
        Log.i(TAG, "Service destroyed")
        _nowBarActive.value = false
        hidManager.onDeviceConnectedListener = null
        gyroscopeManager.stop()
        gestureHandler.cancel()
        hidManager.stop()
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder = binder
}
