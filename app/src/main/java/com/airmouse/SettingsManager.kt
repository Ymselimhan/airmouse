package com.airmouse

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import com.airmouse.gesture.CustomShortcut
import org.json.JSONArray
import org.json.JSONObject

class SettingsManager(context: Context) {

    private val prefs: SharedPreferences = context.getSharedPreferences("airmouse_settings", Context.MODE_PRIVATE)

    private val prefListener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
        reloadFromPrefs()
    }

    companion object {
        const val KEY_SENSITIVITY = "sensitivity"
        const val KEY_LEFT_HANDED = "left_handed"
        const val KEY_SCROLL_SPEED = "scroll_speed"
        const val KEY_TARGET_OS = "target_os"
        const val KEY_SHORTCUTS = "shortcuts"
        const val KEY_LAST_DEVICE = "last_connected_device_address"
        const val KEY_LAST_DEVICE_NAME = "last_connected_device_name"
        const val KEY_MOUSE_ACCELERATION = "mouse_acceleration"
        const val KEY_PINCH_CLICK_ENABLED = "pinch_click_enabled"
        const val KEY_PINCH_SENSITIVITY = "pinch_sensitivity"
        
        const val DEFAULT_SENSITIVITY = 15f
        const val DEFAULT_LEFT_HANDED = false
        const val DEFAULT_SCROLL_SPEED = 10
        const val DEFAULT_TARGET_OS = "WINDOWS"
        const val DEFAULT_MOUSE_ACCELERATION = false
        const val DEFAULT_PINCH_CLICK_ENABLED = true
        const val DEFAULT_PINCH_SENSITIVITY = 2 // 1=Düşük, 2=Orta, 3=Yüksek
        val DEFAULT_SHORTCUTS = CustomShortcut.defaultList()
        val DEFAULT_APP_SHORTCUTS = CustomShortcut.defaultAppList()
    }

    private val _sensitivity = MutableStateFlow(prefs.getFloat(KEY_SENSITIVITY, DEFAULT_SENSITIVITY))
    val sensitivity: StateFlow<Float> = _sensitivity.asStateFlow()

    private val _leftHandedMode = MutableStateFlow(prefs.getBoolean(KEY_LEFT_HANDED, DEFAULT_LEFT_HANDED))
    val leftHandedMode: StateFlow<Boolean> = _leftHandedMode.asStateFlow()

    private val _scrollSpeed = MutableStateFlow(prefs.getInt(KEY_SCROLL_SPEED, DEFAULT_SCROLL_SPEED))
    val scrollSpeed: StateFlow<Int> = _scrollSpeed.asStateFlow()

    private val _targetOS = MutableStateFlow(prefs.getString(KEY_TARGET_OS, DEFAULT_TARGET_OS) ?: DEFAULT_TARGET_OS)
    val targetOS: StateFlow<String> = _targetOS.asStateFlow()

    private val _invertScroll = MutableStateFlow(prefs.getBoolean("invert_scroll", false))
    val invertScroll: StateFlow<Boolean> = _invertScroll.asStateFlow()

    private val _mouseAcceleration = MutableStateFlow(prefs.getBoolean(KEY_MOUSE_ACCELERATION, DEFAULT_MOUSE_ACCELERATION))
    val mouseAcceleration: StateFlow<Boolean> = _mouseAcceleration.asStateFlow()

    private val _pinchClickEnabled = MutableStateFlow(prefs.getBoolean(KEY_PINCH_CLICK_ENABLED, DEFAULT_PINCH_CLICK_ENABLED))
    val pinchClickEnabled: StateFlow<Boolean> = _pinchClickEnabled.asStateFlow()

    private val _pinchSensitivity = MutableStateFlow(prefs.getInt(KEY_PINCH_SENSITIVITY, DEFAULT_PINCH_SENSITIVITY))
    val pinchSensitivity: StateFlow<Int> = _pinchSensitivity.asStateFlow()

    private val _shortcuts = MutableStateFlow(loadShortcuts())
    val shortcuts: StateFlow<List<CustomShortcut>> = _shortcuts.asStateFlow()

    private val _appShortcuts = MutableStateFlow(loadAppShortcuts())
    val appShortcuts: StateFlow<List<CustomShortcut>> = _appShortcuts.asStateFlow()

    private val _lastConnectedDeviceAddress = MutableStateFlow(prefs.getString(KEY_LAST_DEVICE, null))
    val lastConnectedDeviceAddress: StateFlow<String?> = _lastConnectedDeviceAddress.asStateFlow()

    private val _lastConnectedDeviceName = MutableStateFlow(prefs.getString(KEY_LAST_DEVICE_NAME, null))
    val lastConnectedDeviceName: StateFlow<String?> = _lastConnectedDeviceName.asStateFlow()

    init {
        prefs.registerOnSharedPreferenceChangeListener(prefListener)
    }

    fun reloadFromPrefs() {
        _sensitivity.value = prefs.getFloat(KEY_SENSITIVITY, DEFAULT_SENSITIVITY)
        _leftHandedMode.value = prefs.getBoolean(KEY_LEFT_HANDED, DEFAULT_LEFT_HANDED)
        _scrollSpeed.value = prefs.getInt(KEY_SCROLL_SPEED, DEFAULT_SCROLL_SPEED)
        _invertScroll.value = prefs.getBoolean("invert_scroll", false)
        _mouseAcceleration.value = prefs.getBoolean(KEY_MOUSE_ACCELERATION, DEFAULT_MOUSE_ACCELERATION)
        _pinchClickEnabled.value = prefs.getBoolean(KEY_PINCH_CLICK_ENABLED, DEFAULT_PINCH_CLICK_ENABLED)
        _pinchSensitivity.value = prefs.getInt(KEY_PINCH_SENSITIVITY, DEFAULT_PINCH_SENSITIVITY)
        _targetOS.value = prefs.getString(KEY_TARGET_OS, DEFAULT_TARGET_OS) ?: DEFAULT_TARGET_OS
        _shortcuts.value = loadShortcuts()
        _appShortcuts.value = loadAppShortcuts()
    }

    fun exportConfigJson(nowBarEnabled: Boolean): JSONObject {
        val scArr = JSONArray().apply { _shortcuts.value.forEach { put(it.toJson()) } }
        val appArr = JSONArray().apply { _appShortcuts.value.forEach { put(it.toJson()) } }
        return JSONObject().apply {
            put("sensitivity", _sensitivity.value.toDouble())
            put("leftHanded", _leftHandedMode.value)
            put("scrollSpeed", _scrollSpeed.value)
            put("invertScroll", _invertScroll.value)
            put("mouseAcceleration", _mouseAcceleration.value)
            put("pinchClickEnabled", _pinchClickEnabled.value)
            put("pinchSensitivity", _pinchSensitivity.value)
            put("nowBarEnabled", nowBarEnabled)
            put("shortcuts", scArr)
            put("appShortcuts", appArr)
        }
    }

    fun applyConfigJson(json: JSONObject) {
        if (json.has("sensitivity")) setSensitivity(json.optDouble("sensitivity", DEFAULT_SENSITIVITY.toDouble()).toFloat().coerceIn(5f, 50f))
        if (json.has("leftHanded")) setLeftHandedMode(json.optBoolean("leftHanded", DEFAULT_LEFT_HANDED))
        if (json.has("scrollSpeed")) setScrollSpeed(json.optInt("scrollSpeed", DEFAULT_SCROLL_SPEED).coerceIn(1, 30))
        if (json.has("invertScroll")) setInvertScroll(json.optBoolean("invertScroll", false))
        if (json.has("mouseAcceleration")) setMouseAcceleration(json.optBoolean("mouseAcceleration", DEFAULT_MOUSE_ACCELERATION))
        if (json.has("pinchClickEnabled")) setPinchClickEnabled(json.optBoolean("pinchClickEnabled", DEFAULT_PINCH_CLICK_ENABLED))
        if (json.has("pinchSensitivity")) setPinchSensitivity(json.optInt("pinchSensitivity", DEFAULT_PINCH_SENSITIVITY))
        json.optJSONArray("shortcuts")?.let { arr ->
            val list = buildList {
                for (i in 0 until arr.length()) {
                    CustomShortcut.fromJson(arr.getJSONObject(i))?.let { add(it) }
                }
            }
            if (list.isNotEmpty()) {
                saveShortcuts(list)
                _shortcuts.value = list
            }
        }
        json.optJSONArray("appShortcuts")?.let { arr ->
            val list = buildList {
                for (i in 0 until arr.length()) {
                    CustomShortcut.fromJson(arr.getJSONObject(i))?.let { add(it) }
                }
            }
            if (list.isNotEmpty()) {
                val out = JSONArray().apply { list.forEach { put(it.toJson()) } }
                prefs.edit().putString("app_shortcuts", out.toString()).apply()
                _appShortcuts.value = list
            }
        }
    }

    fun setSensitivity(value: Float) {
        prefs.edit().putFloat(KEY_SENSITIVITY, value).apply()
        _sensitivity.value = value
    }

    fun setLeftHandedMode(value: Boolean) {
        prefs.edit().putBoolean(KEY_LEFT_HANDED, value).apply()
        _leftHandedMode.value = value
    }

    fun setScrollSpeed(value: Int) {
        prefs.edit().putInt(KEY_SCROLL_SPEED, value).apply()
        _scrollSpeed.value = value
    }

    fun setInvertScroll(value: Boolean) {
        prefs.edit().putBoolean("invert_scroll", value).apply()
        _invertScroll.value = value
    }

    fun setMouseAcceleration(value: Boolean) {
        prefs.edit().putBoolean(KEY_MOUSE_ACCELERATION, value).apply()
        _mouseAcceleration.value = value
    }

    fun setPinchClickEnabled(value: Boolean) {
        prefs.edit().putBoolean(KEY_PINCH_CLICK_ENABLED, value).apply()
        _pinchClickEnabled.value = value
    }

    fun setPinchSensitivity(value: Int) {
        val clamped = value.coerceIn(1, 3)
        prefs.edit().putInt(KEY_PINCH_SENSITIVITY, clamped).apply()
        _pinchSensitivity.value = clamped
    }

    fun setTargetOS(value: String) {
        prefs.edit().putString(KEY_TARGET_OS, value).apply()
        _targetOS.value = value
    }

    fun getLastConnectedDeviceAddress(): String? {
        return _lastConnectedDeviceAddress.value
    }

    fun getLastConnectedDeviceName(): String? {
        return _lastConnectedDeviceName.value
    }

    fun setLastConnectedDevice(address: String, name: String? = null) {
        val editor = prefs.edit().putString(KEY_LAST_DEVICE, address)
        if (name != null) {
            editor.putString(KEY_LAST_DEVICE_NAME, name)
            _lastConnectedDeviceName.value = name
        }
        editor.apply()
        _lastConnectedDeviceAddress.value = address
    }

    fun setLastConnectedDeviceAddress(address: String) {
        setLastConnectedDevice(address, null)
    }

    fun setShortcut(index: Int, shortcut: CustomShortcut) {
        val currentList = _shortcuts.value.toMutableList()
        if (index in currentList.indices) {
            currentList[index] = shortcut
            saveShortcuts(currentList)
            _shortcuts.value = currentList
        }
    }

    private fun loadShortcuts(): List<CustomShortcut> {
        return parseShortcutList(prefs.getString(KEY_SHORTCUTS, null), DEFAULT_SHORTCUTS)
    }

    private fun loadAppShortcuts(): List<CustomShortcut> {
        return parseShortcutList(prefs.getString("app_shortcuts", null), DEFAULT_APP_SHORTCUTS)
    }

    private fun parseShortcutList(savedStr: String?, fallback: List<CustomShortcut>): List<CustomShortcut> {
        if (savedStr.isNullOrEmpty()) return fallback
        val trimmed = savedStr.trimStart()
        if (trimmed.startsWith("[")) {
            return try {
                val arr = JSONArray(trimmed)
                val list = buildList {
                    for (i in 0 until arr.length()) {
                        CustomShortcut.fromJson(arr.getJSONObject(i))?.let { add(it) }
                    }
                }
                if (list.isNotEmpty()) list else fallback
            } catch (_: Exception) {
                fallback
            }
        }
        val delimiter = if (savedStr.contains(";;;")) ";;;" else ","
        val items = savedStr.split(delimiter)
        val deserialized = items.mapNotNull { CustomShortcut.deserialize(it) }
        return if (deserialized.isNotEmpty()) deserialized else fallback
    }

    fun setAppShortcut(index: Int, shortcut: CustomShortcut) {
        val currentList = _appShortcuts.value.toMutableList()
        if (index in currentList.indices) {
            currentList[index] = shortcut
            val arr = JSONArray().apply { currentList.forEach { put(it.toJson()) } }
            prefs.edit().putString("app_shortcuts", arr.toString()).apply()
            _appShortcuts.value = currentList
        }
    }

    private fun saveShortcuts(list: List<CustomShortcut>) {
        val arr = JSONArray().apply { list.forEach { put(it.toJson()) } }
        prefs.edit().putString(KEY_SHORTCUTS, arr.toString()).apply()
    }
}
