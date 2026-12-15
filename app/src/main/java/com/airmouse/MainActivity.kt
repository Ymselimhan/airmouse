package com.airmouse

import android.Manifest
import android.annotation.SuppressLint
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.provider.Settings
import android.util.Log
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import com.airmouse.service.HidService
import androidx.compose.runtime.mutableStateOf
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material3.Text

/**
 * Main Activity for the AirMouse Wear OS app.
 *
 * Responsibilities:
 * - Request Bluetooth & sensor permissions
 * - Bind the HidService
 * - Intercept KeyEvents for gesture → mouse click mapping
 * - Check for system gesture conflicts
 * - Host the Compose UI
 */
class MainActivity : ComponentActivity() {

    companion object {
        private const val TAG = "MainActivity"

        private val REQUIRED_PERMISSIONS = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                add(Manifest.permission.BLUETOOTH_CONNECT)
                add(Manifest.permission.BLUETOOTH_ADVERTISE)
                add(Manifest.permission.BLUETOOTH_SCAN)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }.toTypedArray()
    }

    private var service: HidService? = null
    private val serviceState = mutableStateOf<HidService?>(null)
    private var isBound = false
    private var serviceStartRequested = false

    private val serviceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            val localBinder = binder as? HidService.LocalBinder ?: return
            val svc = localBinder.getService()
            service = svc
            serviceState.value = svc
            isBound = true
            Log.i(TAG, "Bound to HidService")
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            service = null
            serviceState.value = null
            isBound = false
            Log.w(TAG, "Disconnected from HidService")
        }
    }

    // Permission request launcher
    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val allGranted = results.values.all { it }
        if (allGranted) {
            Log.i(TAG, "All permissions granted")
            startAndBindService()
        } else {
            Log.w(TAG, "Some permissions denied: ${results.filter { !it.value }.keys}")
            // Still try to start — some features may work without all permissions
            startAndBindService()
        }
    }

    // ------------------------------------------------------------------
    // Lifecycle
    // ------------------------------------------------------------------

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Log.i(TAG, "onCreate")

        // Single setContent root: smooth transition from loading to AirMouseApp without composition recreation
        setContent {
            val currentService = serviceState.value
            if (currentService != null) {
                AirMouseApp(
                    hidManager = currentService.hidManager,
                    gyroscopeManager = currentService.gyroscopeManager,
                    gestureHandler = currentService.gestureHandler,
                    settingsManager = currentService.settingsManager
                )
            } else {
                Box(
                    modifier = Modifier.fillMaxSize().background(Color.Black),
                    contentAlignment = Alignment.Center
                ) {
                    Text("AirMouse...", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        // Always start and bind service immediately if Bluetooth permissions are granted
        if (hasBluetoothPermissions()) {
            startAndBindService()
        }
        if (!hasAllPermissions()) {
            permissionLauncher.launch(REQUIRED_PERMISSIONS)
        }
    }

    override fun onDestroy() {
        if (isBound) {
            unbindService(serviceConnection)
            isBound = false
        }
        super.onDestroy()
    }

    // ------------------------------------------------------------------
    // KeyEvent Interception (Gesture → Mouse Click fallback)
    // ------------------------------------------------------------------

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        val handler = service?.gestureHandler
        if (handler != null && handler.onKeyDown(keyCode, event)) {
            return true  // Consumed — prevent system action
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent?): Boolean {
        val handler = service?.gestureHandler
        if (handler != null && handler.onKeyUp(keyCode, event)) {
            return true  // Consumed — prevent system action
        }
        return super.onKeyUp(keyCode, event)
    }

    // ------------------------------------------------------------------
    // Service Management
    // ------------------------------------------------------------------

    private fun startAndBindService() {
        if (serviceStartRequested) return
        serviceStartRequested = true
        if (hasBluetoothPermissions()) {
            HidService.startNowBarIfEnabled(this)
        }
        val intent = Intent(this, HidService::class.java)

        // Bind to access components
        bindService(intent, serviceConnection, Context.BIND_AUTO_CREATE)
    }

    // ------------------------------------------------------------------
    // Permissions
    // ------------------------------------------------------------------

    private fun hasBluetoothPermissions(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        return ContextCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_ADVERTISE) == PackageManager.PERMISSION_GRANTED
    }

    private fun hasAllPermissions(): Boolean {
        return REQUIRED_PERMISSIONS.all { permission ->
            ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED
        }
    }
}
