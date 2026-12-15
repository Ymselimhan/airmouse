# AirMouse ProGuard Rules

# Keep HID Descriptors (byte arrays accessed via reflection by BT stack)
-keep class com.airmouse.hid.HidDescriptors { *; }

# Keep Bluetooth callbacks (called by framework via reflection)
-keep class * extends android.bluetooth.BluetoothHidDevice$Callback { *; }

# Keep Service binder
-keep class com.airmouse.service.HidForegroundService$LocalBinder { *; }
