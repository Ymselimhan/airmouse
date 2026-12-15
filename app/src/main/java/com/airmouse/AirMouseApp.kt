package com.airmouse

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.activity.compose.BackHandler
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Done
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Warning
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue

import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.rotary.onRotaryScrollEvent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import android.annotation.SuppressLint
import android.content.Context
import android.bluetooth.BluetoothDevice
import android.content.Intent
import android.provider.Settings
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.foundation.gestures.scrollBy
import kotlinx.coroutines.launch
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.foundation.lazy.ScalingLazyColumnDefaults
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.airmouse.hid.getDisplayName
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import com.airmouse.gesture.GestureHandler
import com.airmouse.hid.HidManager
import com.airmouse.sensor.GyroscopeManager
import com.airmouse.ui.components.StatusIndicator
import com.airmouse.ui.theme.AirMouseTheme
import kotlin.math.roundToInt

// Reusable static shapes and borders to prevent GC churn and Skia re-tessellation
private val RoundButtonShape = RoundedCornerShape(18.dp)
private val RoundCardShape = RoundedCornerShape(12.dp)
private val RoundDeviceShape = RoundedCornerShape(10.dp)
private val RoundSmallShape = RoundedCornerShape(16.dp)
private val CircleButtonShape = androidx.compose.foundation.shape.CircleShape

private val BorderGray33 = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF333333))
private val BorderGray2E = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF2E2E2E))
private val BorderGray22 = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF222222))
private val BorderGray44 = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF444444))
private val BorderCyan = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF00D2FF))
private val BorderCyanMuted = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF0088AA))

private val WearScalingParams = ScalingLazyColumnDefaults.scalingParams(
    edgeScale = 0.85f,
    edgeAlpha = 0.7f,
    minTransitionArea = 0.2f,
    maxTransitionArea = 0.2f
)

/**
 * Screen enum for navigation between Home and Mouse screens.
 */
private enum class Screen {
    HOME, DEVICE_SELECTION, MOUSE, SETTINGS, SHORTCUTS, GUIDE
}

/**
 * Main Compose entry point for AirMouse on Wear OS.
 *
 * Shows a Home screen with 3 buttons on launch:
 * 1. Cihaz Seçimi — opens in-app Device Selection Screen
 * 2. Kılavuz — shows the gesture guide dialog
 *
 * Mouse screen retains full functionality:
 * - Connection status indicator (top)
 * - Long press → Show Desktop
 * - Rotary input → Mouse wheel scroll
 * - DPI sensitivity display
 */
@Composable
fun AirMouseApp(
    hidManager: HidManager,
    gyroscopeManager: GyroscopeManager,
    gestureHandler: GestureHandler,
    settingsManager: SettingsManager
) {
    AirMouseTheme {
        var currentScreen by remember { mutableStateOf(Screen.HOME) }

        // System & Hardware Back Button Handling
        BackHandler(enabled = currentScreen != Screen.HOME) {
            currentScreen = when (currentScreen) {
                Screen.SHORTCUTS -> Screen.MOUSE
                Screen.GUIDE -> Screen.HOME
                Screen.SETTINGS -> Screen.HOME
                Screen.DEVICE_SELECTION -> Screen.HOME
                Screen.MOUSE -> Screen.HOME
                Screen.HOME -> Screen.HOME
            }
        }

        AnimatedContent(
            targetState = currentScreen,
            transitionSpec = {
                fadeIn(animationSpec = androidx.compose.animation.core.tween(100)) togetherWith
                        fadeOut(animationSpec = androidx.compose.animation.core.tween(100))
            },
            label = "screenTransition"
        ) { screen ->
            when (screen) {
                Screen.HOME -> HomeScreen(
                    hidManager = hidManager,
                    settingsManager = settingsManager,
                    onQuickConnect = { currentScreen = Screen.MOUSE },
                    onDeviceSelect = { currentScreen = Screen.DEVICE_SELECTION },
                    onShowGuide = { currentScreen = Screen.GUIDE },
                    onShowSettings = { currentScreen = Screen.SETTINGS }
                )
                Screen.DEVICE_SELECTION -> DeviceSelectionScreen(
                    hidManager = hidManager,
                    settingsManager = settingsManager,
                    onDeviceSelected = { currentScreen = Screen.MOUSE },
                    onNavigateBack = { currentScreen = Screen.HOME }
                )
                Screen.MOUSE -> MouseScreen(
                    hidManager = hidManager,
                    gyroscopeManager = gyroscopeManager,
                    gestureHandler = gestureHandler,
                    settingsManager = settingsManager,
                    onNavigateBack = { currentScreen = Screen.HOME },
                    onOpenShortcuts = { currentScreen = Screen.SHORTCUTS }
                )
                Screen.SETTINGS -> SettingsScreen(
                    settingsManager = settingsManager,
                    onNavigateBack = { currentScreen = Screen.HOME }
                )
                Screen.SHORTCUTS -> ShortcutsScreen(
                    settingsManager = settingsManager,
                    gestureHandler = gestureHandler,
                    onNavigateBack = { currentScreen = Screen.MOUSE }
                )
                Screen.GUIDE -> GuideScreen(
                    onNavigateBack = { currentScreen = Screen.HOME }
                )
            }
        }
    }
}

// ==================================================================
// Home Screen — 3-button launcher
// ==================================================================

@SuppressLint("MissingPermission")
@Composable
private fun HomeScreen(
    hidManager: com.airmouse.hid.HidManager,
    settingsManager: SettingsManager,
    onQuickConnect: () -> Unit,
    onDeviceSelect: () -> Unit,
    onShowGuide: () -> Unit,
    onShowSettings: () -> Unit
) {
    val context = LocalContext.current
    val bluetoothManager = context.getSystemService(android.content.Context.BLUETOOTH_SERVICE) as? android.bluetooth.BluetoothManager
    val bluetoothAdapter = bluetoothManager?.adapter

    fun getBondedList(): List<BluetoothDevice> {
        return try {
            bluetoothAdapter?.bondedDevices?.toList() ?: emptyList()
        } catch (e: SecurityException) {
            emptyList()
        } catch (e: Exception) {
            emptyList()
        }
    }

    val connectionState by hidManager.connectionState.collectAsStateWithLifecycle()
    val connectedDeviceName by hidManager.connectedDeviceName.collectAsStateWithLifecycle()
    val lastAddress by settingsManager.lastConnectedDeviceAddress.collectAsStateWithLifecycle()
    val lastSavedName by settingsManager.lastConnectedDeviceName.collectAsStateWithLifecycle()

    var bondedDevices by remember {
        mutableStateOf(getBondedList())
    }

    // Refresh bonded devices automatically on activity RESUME without polling
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                bondedDevices = getBondedList()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val isAlreadyConnected = connectionState == HidManager.ConnectionState.CONNECTED
    val isConnecting = connectionState == HidManager.ConnectionState.CONNECTING
    val isRegistering = connectionState == HidManager.ConnectionState.REGISTERING

    val quickConnectDevice = remember(bondedDevices, lastAddress) {
        (if (lastAddress != null) bondedDevices.find { it.address == lastAddress } else null)
            ?: bondedDevices.firstOrNull()
    }

    val displayDeviceName = when {
        isAlreadyConnected && !connectedDeviceName.isNullOrBlank() -> connectedDeviceName
        quickConnectDevice != null -> quickConnectDevice.getDisplayName()
        !lastSavedName.isNullOrBlank() -> lastSavedName
        else -> "Cihaz"
    }

    val listState = rememberScalingLazyListState()
    val coroutineScope = rememberCoroutineScope()
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black),
        contentAlignment = Alignment.Center
    ) {
        ScalingLazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .focusRequester(focusRequester)
                .focusable()
                .onRotaryScrollEvent { event ->
                    coroutineScope.launch {
                        listState.scrollBy(event.verticalScrollPixels)
                    }
                    true
                },
            state = listState,
            horizontalAlignment = Alignment.CenterHorizontally,
            contentPadding = PaddingValues(top = 18.dp, bottom = 22.dp, start = 6.dp, end = 6.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
            scalingParams = WearScalingParams,
            autoCentering = null
        ) {
            // Title
            item(key = "home_title") {
                Text(
                    text = "AirMouse",
                    style = MaterialTheme.typography.titleSmall,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp
                )
            }

            // Quick Connect / Connected Device Button
            if (quickConnectDevice != null || isAlreadyConnected) {
                item(key = "home_quick_connect") {
                    val label = when {
                        isAlreadyConnected -> "Fare Ekranı"
                        isConnecting -> "Bağlanıyor…"
                        else -> "Hızlı Bağlan"
                    }
                    val icon = when {
                        isAlreadyConnected -> Icons.Default.Check
                        else -> Icons.Default.Bluetooth
                    }
                    val accentColor = when {
                        isAlreadyConnected -> Color(0xFF00E676)
                        isConnecting -> Color(0xFFFFA726)
                        else -> Color(0xFF00D2FF)
                    }
                    HomeButton(
                        icon = icon,
                        label = label,
                        subLabel = displayDeviceName,
                        contentColor = accentColor,
                        onClick = {
                            if (isRegistering) return@HomeButton
                            if (!isAlreadyConnected && quickConnectDevice != null) {
                                hidManager.connect(quickConnectDevice)
                                settingsManager.setLastConnectedDevice(
                                    quickConnectDevice.address,
                                    quickConnectDevice.getDisplayName()
                                )
                            }
                            onQuickConnect()
                        }
                    )
                }
            }

            // Device Selection
            item(key = "home_devices") {
                HomeButton(
                    icon = Icons.Default.Bluetooth,
                    label = if (quickConnectDevice != null || isAlreadyConnected) "Diğer Cihazlar" else "Cihaz Seçimi",
                    subLabel = null,
                    contentColor = Color.White,
                    onClick = onDeviceSelect
                )
            }

            // Guide
            item(key = "home_guide") {
                HomeButton(
                    icon = Icons.Default.Info,
                    label = "Kılavuz",
                    subLabel = null,
                    contentColor = Color.White,
                    onClick = onShowGuide
                )
            }

            // Settings
            item(key = "home_settings") {
                HomeButton(
                    icon = Icons.Default.Settings,
                    label = "Ayarlar",
                    subLabel = null,
                    contentColor = Color.White,
                    onClick = onShowSettings
                )
            }

            // Now Bar Toggle
            item(key = "home_nowbar") {
                val nowBarOn by com.airmouse.service.HidService.nowBarActive.collectAsStateWithLifecycle()
                HomeButton(
                    icon = if (nowBarOn) Icons.Default.Check else Icons.Default.Clear,
                    label = if (nowBarOn) "Now Bar: Açık" else "Now Bar: Kapalı",
                    subLabel = if (nowBarOn) "Kapatmak için dokun" else "Sabitlemek için dokun",
                    contentColor = if (nowBarOn) Color.White else Color.Gray,
                    onClick = {
                        if (nowBarOn) com.airmouse.service.HidService.stopNowBar(context)
                        else com.airmouse.service.HidService.startNowBar(context)
                    }
                )
            }
        }
    }
}

// ==================================================================
// Device Selection Screen
// ==================================================================

@SuppressLint("MissingPermission")
@Composable
private fun DeviceSelectionScreen(
    hidManager: HidManager,
    settingsManager: SettingsManager,
    onDeviceSelected: () -> Unit,
    onNavigateBack: () -> Unit
) {
    val context = LocalContext.current
    val bluetoothManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? android.bluetooth.BluetoothManager
    val bluetoothAdapter = bluetoothManager?.adapter

    fun getBondedList(): List<BluetoothDevice> {
        return try {
            bluetoothAdapter?.bondedDevices?.toList() ?: emptyList()
        } catch (e: SecurityException) {
            emptyList()
        } catch (e: Exception) {
            emptyList()
        }
    }

    var bondedDevices by remember {
        mutableStateOf(getBondedList())
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                bondedDevices = getBondedList()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val connectionState by hidManager.connectionState.collectAsStateWithLifecycle()
    val lastAddress by settingsManager.lastConnectedDeviceAddress.collectAsStateWithLifecycle()

    val listState = rememberScalingLazyListState()
    val coroutineScope = rememberCoroutineScope()
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black),
        contentAlignment = Alignment.Center
    ) {
        ScalingLazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .focusRequester(focusRequester)
                .focusable()
                .onRotaryScrollEvent { event ->
                    coroutineScope.launch {
                        listState.scrollBy(event.verticalScrollPixels)
                    }
                    true
                },
            state = listState,
            horizontalAlignment = Alignment.CenterHorizontally,
            contentPadding = PaddingValues(top = 18.dp, bottom = 22.dp, start = 6.dp, end = 6.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
            scalingParams = WearScalingParams,
            autoCentering = null
        ) {
            item(key = "devices_title") {
                Text(
                    text = "Kayıtlı Cihazlar",
                    style = MaterialTheme.typography.titleSmall,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp
                )
            }

            if (bondedDevices.isEmpty()) {
                item(key = "devices_empty") {
                    Text(
                        text = "Eşlenmiş cihaz yok.",
                        color = Color.Gray,
                        fontSize = 12.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(vertical = 8.dp)
                    )
                }
            } else {
                items(bondedDevices, key = { it.address }) { device ->
                    val isThisConnected = connectionState == HidManager.ConnectionState.CONNECTED &&
                            hidManager.connectedDeviceAddress == device.address
                    val isLastDevice = device.address == lastAddress
                    val deviceDisplayName = device.getDisplayName()

                    Button(
                        onClick = {
                            val displayName = device.getDisplayName()
                            settingsManager.setLastConnectedDevice(device.address, displayName)
                            hidManager.connect(device)
                            onDeviceSelected()
                        },
                        modifier = Modifier
                            .fillMaxWidth(0.92f)
                            .height(36.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isThisConnected) Color(0xFF002233) else Color(0xFF141414),
                            contentColor = if (isThisConnected) Color(0xFF00D2FF) else Color.White
                        ),
                        border = if (isThisConnected) BorderCyan else if (isLastDevice) BorderCyanMuted else BorderGray2E,
                        shape = RoundDeviceShape
                    ) {
                        Row(
                            modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Bluetooth,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                    tint = if (isThisConnected) Color(0xFF00D2FF) else Color(0xFFAAAAAA)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = deviceDisplayName,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (isThisConnected) {
                                Text(
                                    text = "Bağlı",
                                    fontSize = 10.sp,
                                    color = Color(0xFF00E676),
                                    fontWeight = FontWeight.Bold
                                )
                            } else if (isLastDevice) {
                                Text(
                                    text = "Son",
                                    fontSize = 10.sp,
                                    color = Color(0xFF00D2FF),
                                    fontWeight = FontWeight.Normal
                                )
                            }
                        }
                    }
                }
            }

            item(key = "devices_add_new") {
                Button(
                    onClick = {
                        try {
                            val intent = Intent(Settings.ACTION_BLUETOOTH_SETTINGS)
                            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            context.startActivity(intent)
                        } catch (e: Exception) {
                            e.printStackTrace()
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth(0.92f)
                        .height(36.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF141414),
                        contentColor = Color.White
                    ),
                    border = BorderGray2E,
                    shape = RoundDeviceShape
                ) {
                    Row(
                        modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(imageVector = Icons.Default.Add, contentDescription = "Ekle", modifier = Modifier.size(14.dp), tint = Color(0xFF00D2FF))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Yeni Eşleştir", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
            
            item(key = "devices_back_btn") {
                Button(
                    onClick = onNavigateBack,
                    modifier = Modifier
                        .fillMaxWidth(0.92f)
                        .height(32.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color.Black,
                        contentColor = Color(0xFFAAAAAA)
                    ),
                    shape = RoundDeviceShape
                ) {
                    Text("Geri", fontSize = 11.sp)
                }
            }
        }
    }
}

/**
 * A styled home-screen button with an emoji icon and label,
 * designed for Wear OS round displays.
 */
@Composable
private fun HomeButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    subLabel: String? = null,
    contentColor: Color,
    onClick: () -> Unit
) {
    Button(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth(0.92f)
            .height(36.dp),
        shape = RoundButtonShape,
        colors = ButtonDefaults.buttonColors(
            containerColor = Color(0xFF111111),
            contentColor = contentColor
        ),
        border = BorderGray33,
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Start
        ) {
            Box(
                modifier = Modifier.size(20.dp),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    modifier = Modifier.size(16.dp),
                    tint = contentColor
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.Start
            ) {
                Text(
                    text = label,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                )
                if (subLabel != null) {
                    Text(
                        text = subLabel,
                        fontSize = 9.sp,
                        color = Color(0xFFAAAAAA),
                        maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

// ==================================================================
// Mouse Screen — redesigned with on-screen click buttons
// ==================================================================

@Composable
private fun MouseScreen(
    hidManager: HidManager,
    gyroscopeManager: GyroscopeManager,
    gestureHandler: GestureHandler,
    settingsManager: SettingsManager,
    onNavigateBack: () -> Unit,
    onOpenShortcuts: () -> Unit
) {
    val connectionState by hidManager.connectionState.collectAsStateWithLifecycle()
    val deviceName by hidManager.connectedDeviceName.collectAsStateWithLifecycle()
    val isConnected = connectionState == HidManager.ConnectionState.CONNECTED

    val sensitivity by settingsManager.sensitivity.collectAsStateWithLifecycle()

    // Flash state for button press feedback
    var leftClickFlash by remember { mutableStateOf(false) }
    var rightClickFlash by remember { mutableStateOf(false) }
    var backClickFlash by remember { mutableStateOf(false) }
    var forwardClickFlash by remember { mutableStateOf(false) }

    val view = LocalView.current

    // Keep screen on only while MouseScreen is active
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose {
            view.keepScreenOn = false
        }
    }

    // ── Gyroscope Screen Lifecycle ───────────────────────────────────
    // Start gyro when Mouse screen enters composition, stop when it pauses/stops or leaves.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        gyroscopeManager.isMouseScreenActive = true
        if (hidManager.connectionState.value == HidManager.ConnectionState.CONNECTED) {
            gyroscopeManager.start()
        }
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    gyroscopeManager.isMouseScreenActive = true
                    if (hidManager.connectionState.value == HidManager.ConnectionState.CONNECTED) {
                        gyroscopeManager.start()
                    }
                }
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> {
                    gyroscopeManager.isMouseScreenActive = false
                    gyroscopeManager.stop()
                }
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            gyroscopeManager.isMouseScreenActive = false
            gyroscopeManager.stop()
        }
    }

    // Also react if connection is established while already on this screen
    LaunchedEffect(connectionState) {
        if (connectionState == HidManager.ConnectionState.CONNECTED) {
            gyroscopeManager.start()
        }
    }

    // Focus requester for rotary input
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
    }


    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            // Rotary input → scroll wheel
            .onRotaryScrollEvent { event ->
                if (isConnected) {
                    val scrollDelta = (event.verticalScrollPixels / 10f).roundToInt()
                        .coerceIn(-127, 127)
                    if (scrollDelta != 0) {
                        gestureHandler.sendScroll(-scrollDelta)
                    }
                }
                true
            }
            .focusRequester(focusRequester)
            .focusable()
            // Full-screen long press → Show Desktop
            .pointerInput(isConnected) {
                detectTapGestures(
                    onLongPress = {
                        if (isConnected) {
                            view.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
                            gestureHandler.triggerShowDesktop()
                        }
                    }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = 10.dp, bottom = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // ── 1. TOP: Status Indicator ─────────────────────────────
            StatusIndicator(
                state = connectionState,
                deviceName = deviceName
            )

            if (isConnected) {
                // ── 2. TOOLBAR: Back, DPI Stepper, 2x Double Click, Shortcuts ──
                Row(
                    modifier = Modifier.fillMaxWidth(0.88f),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Home (Navigate Back) Button
                    Button(
                        onClick = {
                            view.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY)
                            onNavigateBack()
                        },
                        modifier = Modifier.size(26.dp),
                        shape = CircleButtonShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF141414),
                            contentColor = Color(0xFFAAAAAA)
                        ),
                        border = BorderGray33,
                        contentPadding = PaddingValues(0.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                            Text("◀", fontSize = 10.sp, textAlign = TextAlign.Center)
                        }
                    }

                    // DPI Stepper Pill
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier
                            .height(24.dp)
                            .background(Color(0xFF141414), CircleButtonShape)
                            .border(BorderGray33, CircleButtonShape)
                            .padding(horizontal = 4.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(20.dp)
                                .clickable {
                                    val newDpi = (sensitivity - 5f).coerceAtLeast(5f)
                                    settingsManager.setSensitivity(newDpi)
                                    view.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY)
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text("-", fontSize = 13.sp, color = Color.White, fontWeight = FontWeight.Bold)
                        }

                        Text(
                            text = "DPI ${sensitivity.toInt()}",
                            color = Color.White,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 4.dp)
                        )

                        Box(
                            modifier = Modifier
                                .size(20.dp)
                                .clickable {
                                    val newDpi = (sensitivity + 5f).coerceAtMost(50f)
                                    settingsManager.setSensitivity(newDpi)
                                    view.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY)
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text("+", fontSize = 13.sp, color = Color.White, fontWeight = FontWeight.Bold)
                        }
                    }

                    // Double Click Button
                    var doubleClickFlash by remember { mutableStateOf(false) }
                    LaunchedEffect(doubleClickFlash) {
                        if (doubleClickFlash) {
                            kotlinx.coroutines.delay(130)
                            doubleClickFlash = false
                        }
                    }
                    Button(
                        onClick = {
                            view.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY)
                            doubleClickFlash = true
                            gestureHandler.triggerDoubleClick()
                        },
                        modifier = Modifier.size(26.dp),
                        shape = CircleButtonShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (doubleClickFlash) Color(0xFF003366) else Color(0xFF141414),
                            contentColor = if (doubleClickFlash) Color(0xFF00D2FF) else Color.White
                        ),
                        border = if (doubleClickFlash) BorderCyan else BorderGray33,
                        contentPadding = PaddingValues(0.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                            Text("2x", fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    // Shortcuts Button
                    Button(
                        onClick = {
                            view.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY)
                            onOpenShortcuts()
                        },
                        modifier = Modifier.size(26.dp),
                        shape = CircleButtonShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF141414),
                            contentColor = Color(0xFF00D2FF)
                        ),
                        border = BorderGray33,
                        contentPadding = PaddingValues(0.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                            Icon(
                                imageVector = Icons.Default.Add,
                                contentDescription = "Kısayollar",
                                modifier = Modifier.size(14.dp),
                                tint = Color(0xFF00D2FF)
                            )
                        }
                    }
                }

                // ── 3. ROW 1: Back / Forward Buttons ─────────────────
                Row(
                    modifier = Modifier.fillMaxWidth(0.88f),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    MouseClickButton(
                        label = "◀ Geri",
                        subLabel = "Browser Back",
                        isFlashing = backClickFlash,
                        normalContainer = Color(0xFF111111),
                        flashContainer = Color(0xFF003366),
                        normalContent = Color.White,
                        flashContent = Color(0xFF00D2FF),
                        enabled = true,
                        modifier = Modifier.weight(1f).height(35.dp),
                        onClick = {
                            view.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY)
                            backClickFlash = true
                            gestureHandler.triggerBackClick()
                        },
                        onFlashReset = { backClickFlash = false }
                    )

                    MouseClickButton(
                        label = "İleri ▶",
                        subLabel = "Browser Fwd",
                        isFlashing = forwardClickFlash,
                        normalContainer = Color(0xFF111111),
                        flashContainer = Color(0xFF003366),
                        normalContent = Color.White,
                        flashContent = Color(0xFF00D2FF),
                        enabled = true,
                        modifier = Modifier.weight(1f).height(35.dp),
                        onClick = {
                            view.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY)
                            forwardClickFlash = true
                            gestureHandler.triggerForwardClick()
                        },
                        onFlashReset = { forwardClickFlash = false }
                    )
                }

                // ── 4. ROW 2: Left Click / Right Click Buttons ────────
                Row(
                    modifier = Modifier.fillMaxWidth(0.88f),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    MouseClickButton(
                        label = "Sol Tık",
                        subLabel = "L Click",
                        isFlashing = leftClickFlash,
                        normalContainer = Color(0xFF141414),
                        flashContainer = Color(0xFF003366),
                        normalContent = Color.White,
                        flashContent = Color(0xFF00D2FF),
                        enabled = true,
                        modifier = Modifier.weight(1f).height(42.dp),
                        onClick = {
                            view.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY)
                            leftClickFlash = true
                            gestureHandler.triggerLeftClick()
                        },
                        onFlashReset = { leftClickFlash = false }
                    )

                    MouseClickButton(
                        label = "Sağ Tık",
                        subLabel = "R Click",
                        isFlashing = rightClickFlash,
                        normalContainer = Color(0xFF141414),
                        flashContainer = Color(0xFF003366),
                        normalContent = Color.White,
                        flashContent = Color(0xFF00D2FF),
                        enabled = true,
                        modifier = Modifier.weight(1f).height(42.dp),
                        onClick = {
                            view.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY)
                            rightClickFlash = true
                            gestureHandler.triggerRightClick()
                        },
                        onFlashReset = { rightClickFlash = false }
                    )
                }

                // ── 5. BOTTOM: Control hints ──────────────────────────
                Text(
                    text = "Kadran: Scroll  ·  Uzun Bas: Win+D",
                    color = Color(0xFF4A5A65),
                    textAlign = TextAlign.Center,
                    fontSize = 8.sp,
                    maxLines = 1
                )
            } else {
                // Disconnected fallback state
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.Warning,
                        contentDescription = "Bağlı Değil",
                        modifier = Modifier.size(24.dp),
                        tint = Color(0xFFFFA726)
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Cihaz Bağlı Değil",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "Hedef cihazdan eşleştirin\nveya Hızlı Bağlan'ı kullanın",
                        color = Color.Gray,
                        fontSize = 9.sp,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Button(
                        onClick = {
                            view.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY)
                            onNavigateBack()
                        },
                        modifier = Modifier
                            .fillMaxWidth(0.7f)
                            .height(32.dp),
                        shape = RoundButtonShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF141414),
                            contentColor = Color.White
                        ),
                        border = BorderGray33
                    ) {
                        Text("Ana Sayfaya Dön", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }

    }
}

// ==================================================================
// Mouse Click Button — with press-flash visual feedback
// ==================================================================

@Composable
private fun MouseClickButton(
    label: String,
    subLabel: String,
    isFlashing: Boolean,
    normalContainer: Color,
    flashContainer: Color,
    normalContent: Color,
    flashContent: Color,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onFlashReset: () -> Unit
) {
    // Auto-reset flash after 130ms
    LaunchedEffect(isFlashing) {
        if (isFlashing) {
            kotlinx.coroutines.delay(130)
            onFlashReset()
        }
    }

    val containerColor = if (isFlashing) flashContainer else normalContainer
    val contentColor = if (isFlashing) flashContent else normalContent

    Button(
        onClick = { if (enabled) onClick() },
        modifier = modifier,
        shape = RoundDeviceShape,
        colors = ButtonDefaults.buttonColors(
            containerColor = containerColor,
            contentColor = contentColor,
            disabledContainerColor = Color(0xFF0D0D0D),
            disabledContentColor = Color(0xFF333333)
        ),
        border = if (isFlashing) BorderCyan else BorderGray33,
        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = label,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                lineHeight = 14.sp
            )
            Text(
                text = subLabel,
                fontSize = 8.sp,
                fontWeight = FontWeight.Normal,
                lineHeight = 9.sp,
                color = if (isFlashing) Color(0xFF80E5FF) else Color(0xFF888888)
            )
        }
    }
}


// ==================================================================
// Guide Screen & Guide Card
// ==================================================================

private data class GuideItemData(
    val id: Int,
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
    val title: String,
    val description: String,
    val badgeColor: Color = Color(0xFF00D2FF)
)

private val GUIDE_ITEMS = listOf(
    GuideItemData(1, Icons.Default.PlayArrow, "Bilek Hareketi", "Fare imlecini serbestçe yönetir"),
    GuideItemData(2, Icons.Default.Check, "Sol & Sağ Tık", "Ekrandaki butonlarla tıklama"),
    GuideItemData(3, Icons.Default.Done, "Çift Tıklama [2x]", "Peş peşe hızlı iki sol tık"),
    GuideItemData(4, Icons.Default.Refresh, "Dönen Kadran", "Sayfayı yukarı/aşağı kaydırır"),
    GuideItemData(5, Icons.AutoMirrored.Filled.ArrowBack, "Geri & İleri [◀ ▶]", "Tarayıcıda sayfa geçişleri"),
    GuideItemData(6, Icons.Default.Add, "Kısayollar [+]", "Klavye, Medya & Sunum tuşları"),
    GuideItemData(7, Icons.Default.Settings, "Uzun Basma", "Masaüstünü gösterir (Win+D)"),
    GuideItemData(8, Icons.Default.Bluetooth, "Hızlı Bağlan", "Son cihaza tek tıkla bağlanır")
)

private val GuideCardShape = RoundedCornerShape(14.dp)
private val GuideCardBg = Color(0xFF141414)
private val GuideCardBorder = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF2A2A2A))
private val GuideIconBoxShape = RoundedCornerShape(8.dp)
private val GuideIconBoxBg = Color(0xFF222222)
private val GuideBackButtonShape = RoundedCornerShape(18.dp)
private val GuideBackButtonBg = Color(0xFF0A0A0A)
private val GuideBackButtonBorder = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF222222))

@Composable
private fun GuideScreen(
    onNavigateBack: () -> Unit
) {
    val listState = rememberScalingLazyListState()
    val coroutineScope = rememberCoroutineScope()
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black),
        contentAlignment = Alignment.Center
    ) {
        ScalingLazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .focusRequester(focusRequester)
                .focusable()
                .onRotaryScrollEvent { event ->
                    coroutineScope.launch {
                        listState.scrollBy(event.verticalScrollPixels)
                    }
                    true
                },
            state = listState,
            horizontalAlignment = Alignment.CenterHorizontally,
            contentPadding = PaddingValues(top = 18.dp, bottom = 22.dp, start = 6.dp, end = 6.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
            scalingParams = WearScalingParams,
            autoCentering = null
        ) {
            item(key = "guide_title") {
                Text(
                    text = "Kontrol Kılavuzu",
                    style = MaterialTheme.typography.titleSmall,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp
                )
            }

            items(GUIDE_ITEMS, key = { it.id }) { item ->
                GuideCard(
                    icon = item.icon,
                    title = item.title,
                    description = item.description,
                    badgeColor = item.badgeColor
                )
            }

            // Back Button
            item(key = "guide_back_btn") {
                Button(
                    onClick = onNavigateBack,
                    modifier = Modifier
                        .fillMaxWidth(0.92f)
                        .height(32.dp),
                    shape = GuideBackButtonShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = GuideBackButtonBg,
                        contentColor = Color(0xFFAAAAAA)
                    ),
                    border = GuideBackButtonBorder
                ) {
                    Text("Geri", fontSize = 11.sp, fontWeight = FontWeight.Medium)
                }
            }
        }
    }
}

@Composable
private fun GuideCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    description: String,
    badgeColor: Color = Color(0xFF00D2FF)
) {
    Row(
        modifier = Modifier
            .fillMaxWidth(0.92f)
            .height(36.dp)
            .background(GuideCardBg, GuideCardShape)
            .border(GuideCardBorder, GuideCardShape)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(26.dp)
                .background(GuideIconBoxBg, GuideIconBoxShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                modifier = Modifier.size(15.dp),
                tint = badgeColor
            )
        }
        Spacer(modifier = Modifier.width(9.dp))
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = title,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = description,
                fontSize = 9.sp,
                color = Color(0xFFAAAAAA),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

// ==================================================================
// Settings Screen
// ==================================================================

@Composable
private fun SettingsScreen(
    settingsManager: SettingsManager,
    onNavigateBack: () -> Unit
) {
    val sensitivity by settingsManager.sensitivity.collectAsStateWithLifecycle()
    val leftHandedMode by settingsManager.leftHandedMode.collectAsStateWithLifecycle()
    val scrollSpeed by settingsManager.scrollSpeed.collectAsStateWithLifecycle()
    val invertScroll by settingsManager.invertScroll.collectAsStateWithLifecycle()

    val listState = rememberScalingLazyListState()
    val coroutineScope = rememberCoroutineScope()
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black),
        contentAlignment = Alignment.Center
    ) {
        ScalingLazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .focusRequester(focusRequester)
                .focusable()
                .onRotaryScrollEvent { event ->
                    coroutineScope.launch {
                        listState.scrollBy(event.verticalScrollPixels)
                    }
                    true
                },
            state = listState,
            horizontalAlignment = Alignment.CenterHorizontally,
            contentPadding = PaddingValues(top = 18.dp, bottom = 22.dp, start = 6.dp, end = 6.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
            scalingParams = WearScalingParams,
            autoCentering = null
        ) {
            item(key = "settings_title") {
                Text(
                    text = "Ayarlar",
                    style = MaterialTheme.typography.titleSmall,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp
                )
            }

            // Sensitivity
            item(key = "settings_sensitivity") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.92f)
                        .height(36.dp)
                        .background(Color(0xFF141414), RoundButtonShape)
                        .border(BorderGray2E, RoundButtonShape)
                        .padding(horizontal = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        modifier = Modifier.fillMaxSize(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Fare Hızı",
                            fontSize = 12.sp,
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Button(
                                onClick = { settingsManager.setSensitivity((sensitivity - 5f).coerceAtLeast(5f)) },
                                modifier = Modifier.size(24.dp),
                                shape = CircleButtonShape,
                                contentPadding = PaddingValues(0.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color(0xFF222222),
                                    contentColor = Color.White
                                ),
                                border = BorderGray44
                            ) {
                                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                                    Text("-", fontSize = 16.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(bottom = 2.dp))
                                }
                            }
                            Text(
                                text = " ${sensitivity.toInt()} ",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF00D2FF),
                                modifier = Modifier.padding(horizontal = 4.dp)
                            )
                            Button(
                                onClick = { settingsManager.setSensitivity((sensitivity + 5f).coerceAtMost(50f)) },
                                modifier = Modifier.size(24.dp),
                                shape = CircleButtonShape,
                                contentPadding = PaddingValues(0.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color(0xFF222222),
                                    contentColor = Color.White
                                ),
                                border = BorderGray44
                            ) {
                                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                                    Text("+", fontSize = 16.sp, textAlign = TextAlign.Center)
                                }
                            }
                        }
                    }
                }
            }

            // Scroll Speed
            item(key = "settings_scroll_speed") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.92f)
                        .height(36.dp)
                        .background(Color(0xFF141414), RoundButtonShape)
                        .border(BorderGray2E, RoundButtonShape)
                        .padding(horizontal = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        modifier = Modifier.fillMaxSize(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Tekerlek Hızı",
                            fontSize = 12.sp,
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Button(
                                onClick = { settingsManager.setScrollSpeed((scrollSpeed - 5).coerceAtLeast(5)) },
                                modifier = Modifier.size(24.dp),
                                shape = CircleButtonShape,
                                contentPadding = PaddingValues(0.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color(0xFF222222),
                                    contentColor = Color.White
                                ),
                                border = BorderGray44
                            ) {
                                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                                    Text("-", fontSize = 16.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(bottom = 2.dp))
                                }
                            }
                            Text(
                                text = " $scrollSpeed ",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF00D2FF),
                                modifier = Modifier.padding(horizontal = 4.dp)
                            )
                            Button(
                                onClick = { settingsManager.setScrollSpeed((scrollSpeed + 5).coerceAtMost(50)) },
                                modifier = Modifier.size(24.dp),
                                shape = CircleButtonShape,
                                contentPadding = PaddingValues(0.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color(0xFF222222),
                                    contentColor = Color.White
                                ),
                                border = BorderGray44
                            ) {
                                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                                    Text("+", fontSize = 16.sp, textAlign = TextAlign.Center)
                                }
                            }
                        }
                    }
                }
            }

            // Left-Handed Mode
            item(key = "settings_left_handed") {
                Button(
                    onClick = { settingsManager.setLeftHandedMode(!leftHandedMode) },
                    modifier = Modifier
                        .fillMaxWidth(0.92f)
                        .height(36.dp),
                    shape = RoundButtonShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF141414),
                        contentColor = Color.White
                    ),
                    border = BorderGray2E,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxSize(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Solak Modu",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = if (leftHandedMode) "Açık" else "Kapalı",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (leftHandedMode) Color(0xFF00D2FF) else Color(0xFFAAAAAA)
                        )
                    }
                }
            }

            // Invert Scroll
            item(key = "settings_invert_scroll") {
                Button(
                    onClick = { settingsManager.setInvertScroll(!invertScroll) },
                    modifier = Modifier
                        .fillMaxWidth(0.92f)
                        .height(36.dp),
                    shape = RoundButtonShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF141414),
                        contentColor = Color.White
                    ),
                    border = BorderGray2E,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxSize(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Ters Kaydırma",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = if (invertScroll) "Açık" else "Kapalı",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (invertScroll) Color(0xFF00D2FF) else Color(0xFFAAAAAA)
                        )
                    }
                }
            }

            // Back Button
            item(key = "settings_back") {
                Button(
                    onClick = onNavigateBack,
                    modifier = Modifier
                        .fillMaxWidth(0.92f)
                        .height(32.dp),
                    shape = RoundSmallShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF0A0A0A),
                        contentColor = Color(0xFFAAAAAA)
                    ),
                    border = BorderGray22
                ) {
                    Text("Geri", fontSize = 12.sp, fontWeight = FontWeight.Medium)
                }
            }
        }
    }
}



// ==================================================================
// Shortcuts Screen
// ==================================================================

@Composable
private fun ShortcutsScreen(
    settingsManager: SettingsManager,
    gestureHandler: GestureHandler,
    onNavigateBack: () -> Unit
) {
    val shortcuts by settingsManager.shortcuts.collectAsStateWithLifecycle()
    val appShortcuts by settingsManager.appShortcuts.collectAsStateWithLifecycle()
    val view = LocalView.current
    var editingSlotIndex by remember { mutableStateOf<Int?>(null) }
    var editingAppSlotIndex by remember { mutableStateOf<Int?>(null) }
    
    val pagerState = androidx.compose.foundation.pager.rememberPagerState(pageCount = { 3 })

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black),
        contentAlignment = Alignment.Center
    ) {
        androidx.compose.foundation.pager.HorizontalPager(state = pagerState, modifier = Modifier.fillMaxSize()) { page ->
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (page > 0) Text("◀ ", fontSize = 10.sp, color = Color.Gray)
                    Text(
                        text = when (page) {
                            0 -> "Kısayollar"
                            1 -> "Uygulamalar"
                            else -> "Medya & Sunum"
                        }, 
                        fontSize = 12.sp, color = Color.White, fontWeight = FontWeight.Bold
                    )
                    if (page < 2) Text(" ▶", fontSize = 10.sp, color = Color.Gray)
                }
                Spacer(modifier = Modifier.height(2.dp))
                
                if (page == 0) {
                    // 3-5-3 Grid for normal shortcuts
                    val rowCounts = listOf(3, 5, 3)
                    var currentIndex = 0
                    for (count in rowCounts) {
                        Row(
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(vertical = 1.dp).fillMaxWidth()
                        ) {
                            for (i in 0 until count) {
                                val index = currentIndex++
                                if (index < shortcuts.size) {
                                    val slot = shortcuts[index]
                                    ShortcutGridButton(
                                        slot = slot,
                                        rowItemCount = count,
                                        modifier = Modifier.padding(horizontal = 2.dp),
                                        onClick = {
                                             view.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY)
                                            gestureHandler.triggerShortcut(slot)
                                        },
                                        onLongClick = {
                                            view.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
                                            editingSlotIndex = index
                                        }
                                    )
                                }
                            }
                        }
                    }
                } else if (page == 1) {
                    // 3-3 Grid for app shortcuts (6 items)
                    val rowCounts = listOf(3, 3)
                    var currentIndex = 0
                    for (count in rowCounts) {
                        Row(
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(vertical = 1.dp).fillMaxWidth()
                        ) {
                            for (i in 0 until count) {
                                val index = currentIndex++
                                if (index < appShortcuts.size) {
                                    val slot = appShortcuts[index]
                                    ShortcutGridButton(
                                        slot = slot,
                                        rowItemCount = 3,
                                        modifier = Modifier.padding(horizontal = 2.dp),
                                        onClick = {
                                            view.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY)
                                            gestureHandler.triggerShortcut(slot)
                                        },
                                        onLongClick = {
                                            view.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
                                            editingAppSlotIndex = index
                                        }
                                    )
                                }
                            }
                        }
                    }
                } else {
                    // Media & Presentation Mode
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp)
                    ) {
                        // Top Row: Vol Down, Play/Pause, Vol Up
                        Row(
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            modifier = Modifier.fillMaxWidth().padding(bottom = 3.dp)
                        ) {
                            MediaButton("🔉", "Ses Kıs", onClick = {
                                view.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY)
                                gestureHandler.triggerShortcut(com.airmouse.gesture.CustomShortcut(0, com.airmouse.hid.HidDescriptors.KEY_VOL_DOWN, true, "", ""))
                            })
                            MediaButton("▶/⏸", "Oynat", onClick = {
                                view.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY)
                                gestureHandler.triggerShortcut(com.airmouse.gesture.CustomShortcut(0, com.airmouse.hid.HidDescriptors.KEY_PLAY_PAUSE, true, "", ""))
                            })
                            MediaButton("🔊", "Ses Aç", onClick = {
                                view.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY)
                                gestureHandler.triggerShortcut(com.airmouse.gesture.CustomShortcut(0, com.airmouse.hid.HidDescriptors.KEY_VOL_UP, true, "", ""))
                            })
                        }
                        // Bottom Row: Prev, Next (Media & Slides)
                        Row(
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            MediaButton("⏮", "Önceki", onClick = {
                                view.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY)
                                gestureHandler.triggerShortcut(com.airmouse.gesture.CustomShortcut(0, com.airmouse.hid.HidDescriptors.KEY_PREV_TRACK, true, "", ""))
                            })
                            // Presentation Slide Forward (Right Arrow)
                            MediaButton("➡️", "Slayt", onClick = {
                                view.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY)
                                gestureHandler.triggerShortcut(com.airmouse.gesture.CustomShortcut(0, com.airmouse.hid.HidDescriptors.KEY_RIGHT, false, "", ""))
                            })
                            MediaButton("⏭", "Sonraki", onClick = {
                                view.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY)
                                gestureHandler.triggerShortcut(com.airmouse.gesture.CustomShortcut(0, com.airmouse.hid.HidDescriptors.KEY_NEXT_TRACK, true, "", ""))
                            })
                        }
                    }
                }

                Spacer(modifier = Modifier.height(3.dp))
                Button(
                    onClick = onNavigateBack,
                    modifier = Modifier.size(24.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color.DarkGray),
                    contentPadding = PaddingValues(0.dp)
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                        Text("◀", fontSize = 10.sp, textAlign = TextAlign.Center)
                    }
                }
            }
        }
    }

    // Editing Dialog for Normal Shortcuts
    editingSlotIndex?.let { slotIndex ->
        ShortcutSelectionDialog(
            currentSlot = shortcuts[slotIndex],
            onDismiss = { editingSlotIndex = null },
            onSave = { newSlot ->
                settingsManager.setShortcut(slotIndex, newSlot)
                editingSlotIndex = null
            }
        )
    }

    // Editing Dialog for App Shortcuts
    editingAppSlotIndex?.let { slotIndex ->
        ShortcutSelectionDialog(
            currentSlot = appShortcuts[slotIndex],
            onDismiss = { editingAppSlotIndex = null },
            onSave = { newSlot ->
                settingsManager.setAppShortcut(slotIndex, newSlot)
                editingAppSlotIndex = null
            }
        )
    }
}

@Composable
private fun ShortcutGridButton(
    slot: com.airmouse.gesture.CustomShortcut,
    rowItemCount: Int = 3,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val buttonSize = if (rowItemCount == 5) 34.dp else 46.dp
    val textFontSize = if (rowItemCount == 5) 8.sp else 10.sp

    Box(
        modifier = modifier
            .size(buttonSize)
            .background(Color(0xFF1A1A1A), RoundedCornerShape(8.dp))
            .border(1.dp, Color(0xFF333333), RoundedCornerShape(8.dp))
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = { onClick() },
                    onLongPress = { onLongClick() }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = slot.name,
                fontSize = textFontSize,
                color = Color.White,
                maxLines = 2,
                lineHeight = textFontSize.times(1.1f),
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 2.dp)
            )
        }
    }
}

@Composable
private fun MediaButton(
    iconStr: String,
    label: String,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(46.dp)
            .background(Color(0xFF1A1A1A), RoundedCornerShape(8.dp))
            .border(1.dp, Color(0xFF333333), RoundedCornerShape(8.dp))
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = { onClick() }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(text = iconStr, fontSize = 16.sp, color = Color.White)
            Text(text = label, fontSize = 8.sp, color = Color(0xFFAAAAAA))
        }
    }
}

@Composable
private fun ShortcutSelectionDialog(
    currentSlot: com.airmouse.gesture.CustomShortcut,
    onDismiss: () -> Unit,
    onSave: (com.airmouse.gesture.CustomShortcut) -> Unit
) {
    // Current state of modifiers (bitmask)
    var selectedModifier by remember { mutableStateOf(currentSlot.modifier) }
    // Current selected main key
    var selectedKey by remember { mutableStateOf(currentSlot.keyCode) }
    var selectedIsMedia by remember { mutableStateOf(currentSlot.isMediaKey) }
    var customName by remember { mutableStateOf(currentSlot.name) }
    var iconString by remember { mutableStateOf(currentSlot.iconString) }
    var macroText by remember { mutableStateOf(currentSlot.macroString ?: "") }

    val modifiersList = listOf(
        Pair("Etkisiz", 0),
        Pair("Ctrl", com.airmouse.hid.HidDescriptors.MOD_LEFT_CTRL),
        Pair("Shift", com.airmouse.hid.HidDescriptors.MOD_LEFT_SHIFT),
        Pair("Alt", com.airmouse.hid.HidDescriptors.MOD_LEFT_ALT),
        Pair("Win", com.airmouse.hid.HidDescriptors.MOD_LEFT_GUI)
    )

    val keysList = listOf(
        Triple("Yok", 0, false),
        Triple("A", com.airmouse.hid.HidDescriptors.KEY_A, false),
        Triple("B", com.airmouse.hid.HidDescriptors.KEY_B, false),
        Triple("C", com.airmouse.hid.HidDescriptors.KEY_C, false),
        Triple("D", com.airmouse.hid.HidDescriptors.KEY_D, false),
        Triple("E", com.airmouse.hid.HidDescriptors.KEY_E, false),
        Triple("F", com.airmouse.hid.HidDescriptors.KEY_F, false),
        Triple("G", com.airmouse.hid.HidDescriptors.KEY_G, false),
        Triple("H", com.airmouse.hid.HidDescriptors.KEY_H, false),
        Triple("I", com.airmouse.hid.HidDescriptors.KEY_I, false),
        Triple("J", com.airmouse.hid.HidDescriptors.KEY_J, false),
        Triple("K", com.airmouse.hid.HidDescriptors.KEY_K, false),
        Triple("L", com.airmouse.hid.HidDescriptors.KEY_L, false),
        Triple("M", com.airmouse.hid.HidDescriptors.KEY_M, false),
        Triple("N", com.airmouse.hid.HidDescriptors.KEY_N, false),
        Triple("O", com.airmouse.hid.HidDescriptors.KEY_O, false),
        Triple("P", com.airmouse.hid.HidDescriptors.KEY_P, false),
        Triple("Q", com.airmouse.hid.HidDescriptors.KEY_Q, false),
        Triple("R", com.airmouse.hid.HidDescriptors.KEY_R, false),
        Triple("S", com.airmouse.hid.HidDescriptors.KEY_S, false),
        Triple("T", com.airmouse.hid.HidDescriptors.KEY_T, false),
        Triple("U", com.airmouse.hid.HidDescriptors.KEY_U, false),
        Triple("V", com.airmouse.hid.HidDescriptors.KEY_V, false),
        Triple("W", com.airmouse.hid.HidDescriptors.KEY_W, false),
        Triple("X", com.airmouse.hid.HidDescriptors.KEY_X, false),
        Triple("Y", com.airmouse.hid.HidDescriptors.KEY_Y, false),
        Triple("Z", com.airmouse.hid.HidDescriptors.KEY_Z, false),
        Triple("1", com.airmouse.hid.HidDescriptors.KEY_1, false),
        Triple("2", com.airmouse.hid.HidDescriptors.KEY_2, false),
        Triple("3", com.airmouse.hid.HidDescriptors.KEY_3, false),
        Triple("4", com.airmouse.hid.HidDescriptors.KEY_4, false),
        Triple("5", com.airmouse.hid.HidDescriptors.KEY_5, false),
        Triple("6", com.airmouse.hid.HidDescriptors.KEY_6, false),
        Triple("7", com.airmouse.hid.HidDescriptors.KEY_7, false),
        Triple("8", com.airmouse.hid.HidDescriptors.KEY_8, false),
        Triple("9", com.airmouse.hid.HidDescriptors.KEY_9, false),
        Triple("0", com.airmouse.hid.HidDescriptors.KEY_0, false),
        Triple("Space", com.airmouse.hid.HidDescriptors.KEY_SPACE, false),
        Triple("Enter", com.airmouse.hid.HidDescriptors.KEY_ENTER, false),
        Triple("Esc", com.airmouse.hid.HidDescriptors.KEY_ESC, false),
        Triple("Backspace", com.airmouse.hid.HidDescriptors.KEY_BACKSPACE, false),
        Triple("Tab", com.airmouse.hid.HidDescriptors.KEY_TAB, false),
        Triple("Home", com.airmouse.hid.HidDescriptors.KEY_HOME, false),
        Triple("Pause", com.airmouse.hid.HidDescriptors.KEY_PAUSE, false),
        Triple("Up", com.airmouse.hid.HidDescriptors.KEY_UP, false),
        Triple("Down", com.airmouse.hid.HidDescriptors.KEY_DOWN, false),
        Triple("Left", com.airmouse.hid.HidDescriptors.KEY_LEFT, false),
        Triple("Right", com.airmouse.hid.HidDescriptors.KEY_RIGHT, false),
        Triple("F1", com.airmouse.hid.HidDescriptors.KEY_F1, false),
        Triple("F2", com.airmouse.hid.HidDescriptors.KEY_F2, false),
        Triple("F3", com.airmouse.hid.HidDescriptors.KEY_F3, false),
        Triple("F4", com.airmouse.hid.HidDescriptors.KEY_F4, false),
        Triple("F5", com.airmouse.hid.HidDescriptors.KEY_F5, false),
        Triple("F6", com.airmouse.hid.HidDescriptors.KEY_F6, false),
        Triple("F7", com.airmouse.hid.HidDescriptors.KEY_F7, false),
        Triple("F8", com.airmouse.hid.HidDescriptors.KEY_F8, false),
        Triple("F9", com.airmouse.hid.HidDescriptors.KEY_F9, false),
        Triple("F10", com.airmouse.hid.HidDescriptors.KEY_F10, false),
        Triple("F11", com.airmouse.hid.HidDescriptors.KEY_F11, false),
        Triple("F12", com.airmouse.hid.HidDescriptors.KEY_F12, false),
        Triple("Ses Aç", com.airmouse.hid.HidDescriptors.KEY_VOL_UP, true),
        Triple("Ses Kıs", com.airmouse.hid.HidDescriptors.KEY_VOL_DOWN, true),
        Triple("Play/Pause", com.airmouse.hid.HidDescriptors.KEY_PLAY_PAUSE, true),
        Triple("Sustur", com.airmouse.hid.HidDescriptors.KEY_MUTE, true),
        Triple("Fare Geri", com.airmouse.hid.HidDescriptors.KEY_BROWSER_BACK, true),
        Triple("Fare İleri", com.airmouse.hid.HidDescriptors.KEY_BROWSER_FORWARD, true),
        Triple("Şifre (Makro)", -1, false),
        Triple("Uygulama Aç", -2, false)
    )

    Dialog(onDismissRequest = onDismiss) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .padding(4.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Name Input
                androidx.compose.foundation.text.BasicTextField(
                    value = customName,
                    onValueChange = { customName = it },
                    cursorBrush = androidx.compose.ui.graphics.SolidColor(Color.White),
                    textStyle = androidx.compose.ui.text.TextStyle(
                        color = Color.White,
                        fontSize = 12.sp,
                        textAlign = TextAlign.Center
                    ),
                    modifier = Modifier
                        .fillMaxWidth(0.9f)
                        .background(Color(0xFF222222), RoundedCornerShape(8.dp))
                        .padding(4.dp)
                )
                
                Spacer(modifier = Modifier.height(4.dp))

                // Dual Lists
                Row(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    // Left Column: Modifiers
                    androidx.compose.foundation.lazy.LazyColumn(
                        modifier = Modifier.weight(1f).fillMaxSize(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        items(modifiersList.size) { i ->
                            val mod = modifiersList[i]
                            val isChecked = if (mod.second == 0) selectedModifier == 0 else (selectedModifier and mod.second) != 0
                            Button(
                                onClick = {
                                    if (mod.second == 0) {
                                        selectedModifier = 0
                                    } else {
                                        selectedModifier = if (isChecked) {
                                            selectedModifier and mod.second.inv()
                                        } else {
                                            selectedModifier or mod.second
                                        }
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 2.dp, horizontal = 2.dp)
                                    .height(30.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (isChecked) Color(0xFF1E90FF) else Color(0xFF222222),
                                    contentColor = Color.White
                                ),
                                contentPadding = PaddingValues(0.dp)
                            ) {
                                Text(
                                    text = mod.first, 
                                    fontSize = 10.sp, 
                                    maxLines = 1, 
                                    color = Color.White,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }

                    // Right Column: Keys
                    androidx.compose.foundation.lazy.LazyColumn(
                        modifier = Modifier.weight(1f).fillMaxSize(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        items(keysList.size) { i ->
                            val keyItem = keysList[i]
                            val isSelected = selectedKey == keyItem.second && selectedIsMedia == keyItem.third
                            Button(
                                onClick = {
                                    selectedKey = keyItem.second
                                    selectedIsMedia = keyItem.third
                                    iconString = keyItem.first.take(2).uppercase()
                                    if (customName.isBlank() || customName == "Kısayol") customName = keyItem.first
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 2.dp, horizontal = 2.dp)
                                    .height(30.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (isSelected) Color(0xFF28A745) else Color(0xFF222222),
                                    contentColor = Color.White
                                ),
                                contentPadding = PaddingValues(0.dp)
                            ) {
                                Text(
                                    text = keyItem.first, 
                                    fontSize = 10.sp, 
                                    maxLines = 1, 
                                    color = Color.White,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                }

                if (selectedKey == -1 || selectedKey == -2) {
                    Spacer(modifier = Modifier.height(4.dp))
                    androidx.compose.foundation.text.BasicTextField(
                        value = macroText,
                        onValueChange = { macroText = it },
                        cursorBrush = androidx.compose.ui.graphics.SolidColor(Color.White),
                        textStyle = androidx.compose.ui.text.TextStyle(
                            color = Color.Green,
                            fontSize = 12.sp,
                            textAlign = TextAlign.Center
                        ),
                        modifier = Modifier
                            .fillMaxWidth(0.9f)
                            .background(Color(0xFF113311), RoundedCornerShape(8.dp))
                            .padding(4.dp),
                        decorationBox = { innerTextField ->
                            if (macroText.isEmpty()) {
                                Text(
                                    text = if (selectedKey == -2) "Uygulama Adı (örn: brave)" else "Şifre (Harf ve Sayı)",
                                    color = Color.Gray,
                                    fontSize = 10.sp,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                            innerTextField()
                        }
                    )
                }

                Spacer(modifier = Modifier.height(4.dp))
                
                // Bottom Buttons
                Row(
                    modifier = Modifier.fillMaxWidth(0.9f),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Button(
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f).height(30.dp).padding(end = 4.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color.Red,
                            contentColor = Color.White
                        ),
                        contentPadding = PaddingValues(0.dp)
                    ) {
                        Text(
                            text = "İptal", 
                            fontSize = 11.sp, 
                            color = Color.White,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    Button(
                        onClick = { 
                            onSave(com.airmouse.gesture.CustomShortcut(
                                modifier = selectedModifier,
                                keyCode = selectedKey,
                                isMediaKey = selectedIsMedia,
                                name = customName.ifBlank { "Kısayol" },
                                iconString = iconString,
                                macroString = if (selectedKey == -1 || selectedKey == -2) macroText else null
                            ))
                        },
                        modifier = Modifier.weight(1f).height(30.dp).padding(start = 4.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF006600),
                            contentColor = Color.White
                        ),
                        contentPadding = PaddingValues(0.dp)
                    ) {
                        Text(
                            text = "Kaydet", 
                            fontSize = 11.sp, 
                            color = Color.White,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }
    }
}
