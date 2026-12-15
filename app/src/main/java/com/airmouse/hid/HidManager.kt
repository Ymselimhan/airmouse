package com.airmouse.hid

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothHidDevice
import android.bluetooth.BluetoothHidDeviceAppQosSettings
import android.bluetooth.BluetoothHidDeviceAppSdpSettings
import android.bluetooth.BluetoothProfile
import android.bluetooth.BluetoothManager
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException

/**
 * Returns a human-friendly display name for the Bluetooth device,
 * prioritizing user-assigned alias on Android 11+ (API 30+).
 */
@SuppressLint("MissingPermission")
fun BluetoothDevice.getDisplayName(): String {
    return try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            alias?.takeIf { it.isNotBlank() } ?: name ?: "Cihaz"
        } else {
            name ?: "Cihaz"
        }
    } catch (e: SecurityException) {
        "Cihaz"
    } catch (e: Exception) {
        "Cihaz"
    }
}

/**
 * Manages the Bluetooth HID Device profile lifecycle:
 * - Obtains the BluetoothHidDevice proxy via getProfileProxy()
 * - Registers the app as a composite Mouse+Keyboard HID device
 * - Handles connection state changes
 * - Provides [connectionState] as a reactive StateFlow
 */
class HidManager(
    private val context: Context,
    val reportSender: HidReportSender = HidReportSender()
) {

    companion object {
        private const val TAG = "HidManager"
    }

    enum class ConnectionState {
        DISCONNECTED,
        REGISTERING,
        WAITING_FOR_CONNECTION,
        CONNECTING,
        CONNECTED,
        ERROR
    }

    private val _connectionState = MutableStateFlow(ConnectionState.DISCONNECTED)
    val connectionState: StateFlow<ConnectionState> = _connectionState.asStateFlow()

    private val _connectedDeviceName = MutableStateFlow<String?>(null)
    val connectedDeviceName: StateFlow<String?> = _connectedDeviceName.asStateFlow()

    private var bluetoothAdapter: BluetoothAdapter? = null
    @Volatile
    private var hidDevice: BluetoothHidDevice? = null
    @Volatile
    private var hostDevice: BluetoothDevice? = null
    @Volatile
    private var pendingConnectDevice: BluetoothDevice? = null

    val connectedDeviceAddress: String?
        get() = hostDevice?.address

    var onDeviceConnectedListener: ((BluetoothDevice) -> Unit)? = null

    private val mainHandler = Handler(Looper.getMainLooper())
    private val connectTimeoutRunnable = Runnable {
        val target = pendingConnectDevice
        if (target != null) {
            Log.w(TAG, "Device switch disconnect timeout, forcing connect to ${target.address}")
            pendingConnectDevice = null
            connectInternal(target)
        }
    }

    private var executor: ExecutorService = Executors.newSingleThreadExecutor()

    @Volatile
    private var isStopping = false

    @SuppressLint("MissingPermission")
    private fun safeDeviceName(device: BluetoothDevice?): String? {
        return try {
            device?.name
        } catch (_: SecurityException) {
            null
        }
    }

    // ------------------------------------------------------------------
    // Profile proxy listener
    // ------------------------------------------------------------------
    private val profileListener = object : BluetoothProfile.ServiceListener {

        @SuppressLint("MissingPermission")
        override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
            if (profile != BluetoothProfile.HID_DEVICE) return

            val hidProxy = proxy as BluetoothHidDevice
            if (isStopping || executor.isShutdown) {
                Log.w(TAG, "HID_DEVICE profile proxy connected after stop() — closing proxy")
                try {
                    bluetoothAdapter?.closeProfileProxy(BluetoothProfile.HID_DEVICE, hidProxy)
                } catch (_: Exception) {
                }
                return
            }

            hidDevice = hidProxy
            Log.i(TAG, "HID_DEVICE profile proxy connected")

            registerHidApp()
        }

        override fun onServiceDisconnected(profile: Int) {
            if (profile != BluetoothProfile.HID_DEVICE) return

            Log.w(TAG, "HID_DEVICE profile proxy disconnected")
            mainHandler.removeCallbacks(connectTimeoutRunnable)
            pendingConnectDevice = null
            hostDevice = null
            hidDevice = null
            reportSender.hidDevice = null
            reportSender.hostDevice = null
            _connectedDeviceName.value = null
            _connectionState.value = ConnectionState.DISCONNECTED
        }
    }

    // ------------------------------------------------------------------
    // HID device callback
    // ------------------------------------------------------------------
    @SuppressLint("MissingPermission")
    private val hidCallback = object : BluetoothHidDevice.Callback() {

        override fun onAppStatusChanged(pluggedDevice: BluetoothDevice?, registered: Boolean) {
            Log.i(TAG, "onAppStatusChanged: registered=$registered, device=${safeDeviceName(pluggedDevice)}")
            if (registered) {
                _connectionState.value = ConnectionState.WAITING_FOR_CONNECTION
                // If a device was already connected when we registered
                if (pluggedDevice != null) {
                    onConnectionStateChanged(pluggedDevice, BluetoothProfile.STATE_CONNECTED)
                }
            } else if (!isStopping) {
                _connectionState.value = ConnectionState.ERROR
            }
        }

        override fun onConnectionStateChanged(device: BluetoothDevice?, state: Int) {
            when (state) {
                BluetoothProfile.STATE_CONNECTED -> {
                    Log.i(TAG, "HID connected to: ${safeDeviceName(device)}")
                    hostDevice = device
                    reportSender.hidDevice = hidDevice
                    reportSender.hostDevice = device
                    val resolvedName = device?.getDisplayName() ?: "Bilinmeyen Cihaz"
                    _connectedDeviceName.value = resolvedName
                    _connectionState.value = ConnectionState.CONNECTED
                    if (device != null) {
                        onDeviceConnectedListener?.invoke(device)
                    }
                }
                BluetoothProfile.STATE_DISCONNECTED -> {
                    Log.i(TAG, "HID disconnected from: ${safeDeviceName(device)}")
                    if (hostDevice == null || hostDevice?.address == device?.address) {
                        hostDevice = null
                        reportSender.hidDevice = null
                        reportSender.hostDevice = null
                        _connectedDeviceName.value = null
                        _connectionState.value = ConnectionState.WAITING_FOR_CONNECTION
                    }
                    val target = pendingConnectDevice
                    if (target != null) {
                        pendingConnectDevice = null
                        mainHandler.removeCallbacks(connectTimeoutRunnable)
                        connectInternal(target)
                    }
                }
                BluetoothProfile.STATE_CONNECTING -> {
                    Log.d(TAG, "HID connecting to: ${safeDeviceName(device)}")
                    _connectionState.value = ConnectionState.CONNECTING
                    if (device != null) {
                        _connectedDeviceName.value = device.getDisplayName()
                    }
                }
                BluetoothProfile.STATE_DISCONNECTING -> {
                    Log.d(TAG, "HID disconnecting from: ${safeDeviceName(device)}")
                }
            }
        }

        override fun onGetReport(device: BluetoothDevice?, type: Byte, id: Byte, bufferSize: Int) {
            Log.d(TAG, "onGetReport: type=$type, id=$id, bufferSize=$bufferSize")
            // Respond with an empty report for the requested ID
            val hid = hidDevice ?: return
            try {
                if (type != BluetoothHidDevice.REPORT_TYPE_INPUT) {
                    hid.reportError(device, BluetoothHidDevice.ERROR_RSP_INVALID_PARAM)
                    return
                }
                when (id.toInt()) {
                    HidDescriptors.REPORT_ID_MOUSE -> {
                        hid.replyReport(device, type, id, ByteArray(4))
                    }
                    HidDescriptors.REPORT_ID_KEYBOARD -> {
                        hid.replyReport(device, type, id, ByteArray(8))
                    }
                    HidDescriptors.REPORT_ID_CONSUMER -> {
                        hid.replyReport(device, type, id, ByteArray(2))
                    }
                    else -> {
                        hid.reportError(device, BluetoothHidDevice.ERROR_RSP_INVALID_RPT_ID)
                    }
                }
            } catch (_: SecurityException) {
            }
        }

        override fun onSetReport(device: BluetoothDevice?, type: Byte, id: Byte, data: ByteArray?) {
            Log.d(TAG, "onSetReport: type=$type, id=$id")
            try {
                hidDevice?.reportError(device, BluetoothHidDevice.ERROR_RSP_SUCCESS)
            } catch (_: SecurityException) {
            }
        }

        override fun onInterruptData(device: BluetoothDevice?, reportId: Byte, data: ByteArray?) {
            Log.d(TAG, "onInterruptData: reportId=$reportId")
        }

        override fun onVirtualCableUnplug(device: BluetoothDevice?) {
            Log.i(TAG, "onVirtualCableUnplug: device=${safeDeviceName(device)}")
            if (hostDevice == null || hostDevice?.address == device?.address) {
                hostDevice = null
                reportSender.hidDevice = null
                reportSender.hostDevice = null
                _connectedDeviceName.value = null
                if (!isStopping) {
                    _connectionState.value = ConnectionState.WAITING_FOR_CONNECTION
                }
            }
        }
    }

    // ------------------------------------------------------------------
    // Public API
    // ------------------------------------------------------------------

    /**
     * Initialize the HID profile proxy and start registration flow.
     * Call this after Bluetooth permissions are granted.
     */
    @SuppressLint("MissingPermission")
    fun start() {
        isStopping = false
        if (executor.isShutdown) {
            executor = Executors.newSingleThreadExecutor()
        }

        val bluetoothManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        bluetoothAdapter = bluetoothManager?.adapter
        if (bluetoothAdapter == null) {
            Log.e(TAG, "BluetoothAdapter is null — device doesn't support Bluetooth")
            _connectionState.value = ConnectionState.ERROR
            return
        }

        if (bluetoothAdapter?.isEnabled != true) {
            Log.e(TAG, "Bluetooth is not enabled")
            _connectionState.value = ConnectionState.ERROR
            return
        }

        _connectionState.value = ConnectionState.REGISTERING
        try {
            val proxyOk = bluetoothAdapter?.getProfileProxy(context, profileListener, BluetoothProfile.HID_DEVICE) ?: false
            if (!proxyOk) {
                _connectionState.value = ConnectionState.ERROR
            }
        } catch (_: SecurityException) {
            Log.e(TAG, "SecurityException getting HID_DEVICE profile proxy")
            _connectionState.value = ConnectionState.ERROR
        }
    }

    /**
     * Unregister the HID app and close the profile proxy.
     */
    @SuppressLint("MissingPermission")
    fun stop() {
        isStopping = true
        mainHandler.removeCallbacks(connectTimeoutRunnable)
        pendingConnectDevice = null

        try {
            hidDevice?.unregisterApp()
        } catch (_: SecurityException) {
            Log.e(TAG, "SecurityException unregistering HID app")
        } catch (e: Exception) {
            Log.e(TAG, "Error unregistering HID app", e)
        }

        try {
            bluetoothAdapter?.closeProfileProxy(BluetoothProfile.HID_DEVICE, hidDevice)
        } catch (_: SecurityException) {
            Log.e(TAG, "SecurityException closing profile proxy")
        } catch (e: Exception) {
            Log.e(TAG, "Error closing profile proxy", e)
        }

        hidDevice = null
        hostDevice = null
        reportSender.hidDevice = null
        reportSender.hostDevice = null
        _connectionState.value = ConnectionState.DISCONNECTED
        _connectedDeviceName.value = null

        executor.shutdown()
    }

    /**
     * Cleanly disconnects the current active host device if connected.
     */
    @SuppressLint("MissingPermission")
    fun disconnect() {
        mainHandler.removeCallbacks(connectTimeoutRunnable)
        pendingConnectDevice = null
        val current = hostDevice
        if (current != null) {
            try {
                hidDevice?.disconnect(current)
            } catch (_: SecurityException) {
                Log.e(TAG, "SecurityException disconnecting host")
            } catch (e: Exception) {
                Log.e(TAG, "Error disconnecting host", e)
            }
        }
        hostDevice = null
        reportSender.hidDevice = null
        reportSender.hostDevice = null
        _connectedDeviceName.value = null
        _connectionState.value = ConnectionState.WAITING_FOR_CONNECTION
    }

    /**
     * Attempt to connect to a specific Bluetooth device.
     * If currently connected to another host, cleanly disconnects first
     * to prevent Bluetooth HID profile conflict and ensure the new host connects.
     */
    @SuppressLint("MissingPermission")
    fun connect(device: BluetoothDevice) {
        val hid = hidDevice
        if (hid == null) {
            Log.w(TAG, "Cannot connect: hidDevice is null")
            return
        }

        val displayName = device.getDisplayName()

        // If already connected to this exact device
        if (hostDevice?.address == device.address && _connectionState.value == ConnectionState.CONNECTED) {
            Log.i(TAG, "Already connected to ${device.address}")
            return
        }

        // If connected to a different host, disconnect first and queue connection
        val previousHost = hostDevice
        if (previousHost != null && previousHost.address != device.address) {
            Log.i(TAG, "Switching host from ${previousHost.address} to ${device.address}")
            hostDevice = null
            reportSender.hidDevice = null
            reportSender.hostDevice = null
            pendingConnectDevice = device
            _connectedDeviceName.value = displayName
            _connectionState.value = ConnectionState.CONNECTING
            try {
                hid.disconnect(previousHost)
            } catch (_: SecurityException) {
                Log.e(TAG, "SecurityException disconnecting previous host")
            } catch (e: Exception) {
                Log.e(TAG, "Error disconnecting previous host", e)
            }
            mainHandler.removeCallbacks(connectTimeoutRunnable)
            mainHandler.postDelayed(connectTimeoutRunnable, 1500L)
            return
        }

        connectInternal(device)
    }

    @SuppressLint("MissingPermission")
    private fun connectInternal(device: BluetoothDevice) {
        val hid = hidDevice ?: return
        val displayName = device.getDisplayName()
        _connectedDeviceName.value = displayName
        _connectionState.value = ConnectionState.CONNECTING
        Log.i(TAG, "Initiating HID connection to $displayName (${device.address})")
        val initiated = try {
            hid.connect(device)
        } catch (_: SecurityException) {
            Log.e(TAG, "SecurityException initiating HID connection")
            false
        } catch (e: Exception) {
            Log.e(TAG, "Error initiating HID connection", e)
            false
        }
        if (!initiated) {
            Log.w(TAG, "hid.connect($displayName) returned false, resetting state")
            _connectedDeviceName.value = null
            _connectionState.value = ConnectionState.WAITING_FOR_CONNECTION
        }
    }

    // ------------------------------------------------------------------
    // Internal
    // ------------------------------------------------------------------

    @SuppressLint("MissingPermission")
    private fun registerHidApp() {
        if (isStopping || executor.isShutdown) return
        val hid = hidDevice ?: return

        val sdpSettings = BluetoothHidDeviceAppSdpSettings(
            "AirMouse",
            "Bluetooth Air Mouse & Keyboard",
            "AirMouse",
            BluetoothHidDevice.SUBCLASS1_COMBO,
            HidDescriptors.REPORT_MAP
        )

        val qosOut = BluetoothHidDeviceAppQosSettings(
            BluetoothHidDeviceAppQosSettings.SERVICE_BEST_EFFORT,
            800,
            9,
            0,
            11250,
            BluetoothHidDeviceAppQosSettings.MAX
        )

        val result = try {
            hid.registerApp(
                sdpSettings,
                null,  // QoS IN — null for default
                qosOut,  // QoS OUT
                executor,
                hidCallback
            )
        } catch (_: SecurityException) {
            Log.e(TAG, "SecurityException registering HID app")
            false
        } catch (_: RejectedExecutionException) {
            Log.w(TAG, "Executor shut down while registering HID app")
            return
        }

        if (!result) {
            Log.e(TAG, "Failed to register HID app — another app may be using HID profile")
            _connectionState.value = ConnectionState.ERROR
        } else {
            Log.i(TAG, "HID app registration initiated successfully")
        }
    }
}
