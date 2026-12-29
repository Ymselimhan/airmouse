[🇬🇧 English](README.md) | [🇹🇷 Türkçe](README.tr.md)

# AirMouse for Wear OS

![Version](https://img.shields.io/badge/version-v1.7.4-00D2FF)
![Platform](https://img.shields.io/badge/platform-Wear%20OS%203%2B-brightgreen)
![Min SDK](https://img.shields.io/badge/minSdk-30-blue)
![Target SDK](https://img.shields.io/badge/targetSdk-36-blue)
![Kotlin](https://img.shields.io/badge/Kotlin-2.1.20-purple)

**AirMouse** is a standalone Wear OS application that turns your smartwatch into a hardware-level **Bluetooth HID Mouse, Keyboard, Media & Shortcut Controller** using Android's native `BluetoothHidDevice` API. No USB dongle, companion server, or host-side software is required.

### What's New in `v1.7.4`
- **100Hz Low-Latency Cursor:** Dedicated `GyroSensorThread` at 100Hz (`maxReportLatencyUs = 0`), adaptive EMA smoothing (`0.35 → 0.85`), and `6ms` zero-jitter HID reporting.
- **2x / 3x Pinch Clicks:** Isolated `PinchSensorThread` (`2x Pinch → Left Click`, `3x Pinch → Right Click` with `320ms` rhythm window and `320ms` micro-tremor damping).
- **Palm-Up Drag & Drop:** Flip wrist palm-up (`TYPE_GRAVITY` hysteresis) to hold left click and drag windows/files with automatic axis inversion; flip back to release.
- **Live Keyboard (TR-Q / EN):** Real-time Wear OS IME to PC Bluetooth HID keystroke streaming with Turkish-Q/US-EN layout toggle, unlimited Backspace, and Enter.
- **WowMouse-Style Live Ring GUI:** Minimalist OLED mouse screen with live outer status ring (green connected, cyan click, amber drag), interactive left/right mouse graphic, and one-tap classic controls toggle.
- **Nova Watch Hub Bridge:** Signature-protected `HubBridgeReceiver` for live DPI, sensitivity, Now Bar, and shortcut sync from the paired Android phone.

---

## ✨ Features

- **Composite Bluetooth HID Profile**: Registers as a single composite HID device combining a 5-button mouse, standard keyboard, and consumer control (media keys).
- **Gyroscope Air Mouse**: Samples the watch gyroscope at ~60 Hz on a dedicated background thread with an Exponential Moving Average (EMA) smoothing filter and dead-zone suppression (throttled up to ~83 Hz HID reports) for smooth cursor movement.
- **On-Screen Mouse Controls & Gesture Support**:
  - Dedicated **Left Click**, **Right Click**, **Double Click (`2x`)**, **Browser Back**, and **Browser Forward** buttons with haptic & visual feedback.
  - Optional **Universal Gestures** key-event interception (Single Pinch → Left Click, Double Pinch → Right Click, Fist → Browser Back, Double Fist → Browser Forward).
  - Live **DPI sensitivity** stepper (`5`–`50`) directly on the Mouse screen and in Settings.
- **Rotary Bezel / Crown Scroll**: Use the physical or capacitive rotating bezel/crown as a mouse scroll wheel, with configurable scroll speed and **Invert Scroll** option.
- **Long-Press Show Desktop**: Long-press anywhere on the Mouse screen to send `Super+D` (`Win+D`) to the host.
- **3-Page Shortcuts, App Launcher & Media Remote**:
  - **Shortcuts (`3-5-3` grid)**: 11 customizable shortcut slots (modifiers + keys, media keys, or text/password macros — long-press any slot to customize).
  - **Apps (`3-3` grid)**: 6 customizable app-launcher macro slots (`Super` → type app name → `Enter`).
  - **Media & Presentation**: Dedicated controls for Volume Down/Up, Play/Pause, Previous/Next track, and Presentation Slide Forward (`Right Arrow`).
- **Wear OS Tile & Now Bar (Ongoing Activity)**:
  - Quick-launch **Wear OS Tile** (`AirMouseTileService`) for instant access from your watch face carousel.
  - Persistent **Ongoing Activity / Now Bar** notification (`HidService`) displaying live connection status with an easy toggle on the Home screen.
- **Accessibility & Comfort**: Includes **Left-Handed Mode** and **Quick Connect** to automatically reconnect to your last paired host.

---

## 📋 Requirements

### Smartwatch
- **Wear OS 3.0 or higher** (Android API 30+)
- Built-in **Gyroscope** sensor (`android.hardware.sensor.gyroscope`)
- Bluetooth hardware with **Bluetooth HID Device** profile support

### Host Device
- Any device supporting standard Bluetooth HID mice & keyboards: **Windows**, **Linux**, **macOS**, or **Android**

### Build Environment (from source)
- **JDK 17**
- **Android SDK** (`compileSdk = 36`, `minSdk = 30`, `targetSdk = 36`)
- **Gradle Wrapper** (included: Gradle `9.7.1`, Android Gradle Plugin `9.3.0`)

---

## 🛠️ Build & Install from Scratch

### 1. Clone the Repository
```bash
git clone <repository-url>
cd airmouse
```

### 2. Build the Release APK
The release build type is preconfigured so you can compile directly with the Gradle wrapper:
```bash
./gradlew assembleRelease
```
The generated APK will be located at:
```text
app/build/outputs/apk/release/app-release.apk
```

### 3. Enable ADB / Wireless Debugging on Your Watch
1. On your watch, open **Settings > About watch > Software info**.
2. Tap **Software version** (Build number) 7 times to enable **Developer options**.
3. Go back to **Settings > Developer options**.
4. Enable **ADB debugging** and **Wireless debugging**.

### 4. Connect and Install via ADB
Connect your watch over Wi-Fi (replace `<WATCH_IP>` and `<PORT>` with the values shown under Wireless debugging):
```bash
# First-time pairing (if not already paired)
adb pair <WATCH_IP>:<PAIRING_PORT>

# Connect to the watch
adb connect <WATCH_IP>:<PORT>

# Install the APK
adb install -r app/build/outputs/apk/release/app-release.apk
```

---

## 🔗 Bluetooth Pairing & Permissions

### Runtime Permissions
On first launch, AirMouse requests the permissions needed to register as a Bluetooth HID device and display the Ongoing Activity indicator:
- **Nearby Devices** (`BLUETOOTH_CONNECT`, `BLUETOOTH_ADVERTISE`, `BLUETOOTH_SCAN` on Android 12+)
- **Notifications** (`POST_NOTIFICATIONS` on Android 13+, required for the Now Bar / foreground service)
- **High Sampling Rate Sensors** (`HIGH_SAMPLING_RATE_SENSORS`, declared in manifest for ~60 Hz gyroscope access)

### Pairing & Connection Steps
1. Open **AirMouse** on your watch and grant all requested permissions.
2. On your host computer or tablet, open **Bluetooth Settings** and scan for new devices.
3. Select your watch from the available devices list and complete Bluetooth pairing.
4. On the watch, tap **Device Selection** (or **Quick Connect** if previously paired) and select your host device.
5. Once the top status indicator turns green (**Connected**), move your wrist to control the cursor.

> **Tip:** If your watch has system **Universal Gestures** enabled under Accessibility settings and you experience unintended system actions while clicking, either disable system gestures or adjust them to avoid input conflicts.

---

## 🗂️ Project Structure

```text
app/src/main/java/com/airmouse/
├── AirMouseApp.kt               # Compose UI (Home, Device Selection, Mouse, Shortcuts, Settings, Guide)
├── MainActivity.kt              # Permission flow, service binding, KeyEvent interception
├── SettingsManager.kt           # SharedPreferences & StateFlow settings persistence
├── gesture/
│   ├── CustomShortcut.kt        # Shortcut & macro data model + JSON serialization
│   └── GestureHandler.kt        # Click, scroll, shortcut & Universal Gestures mapping
├── hid/
│   ├── HidDescriptors.kt        # Composite HID report descriptor (Mouse + Keyboard + Consumer)
│   ├── HidManager.kt            # BluetoothHidDevice registration & host connection lifecycle
│   └── HidReportSender.kt       # Thread-safe HID report & macro sender
├── sensor/
│   └── GyroscopeManager.kt      # ~60 Hz background gyroscope sampling & EMA smoothing
├── service/
│   └── HidService.kt            # Foreground service & Wear OS Ongoing Activity (Now Bar)
└── tile/
    └── AirMouseTileService.kt   # Wear OS Tile for quick launching from the watch face
```

---

## 📦 Version

- **Current Version**: `v1.1.1` (`versionCode = 3`, `versionName = "1.1.1"`)
