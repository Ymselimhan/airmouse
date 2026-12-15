package com.airmouse.gesture

import com.airmouse.hid.HidDescriptors
import org.json.JSONObject

data class CustomShortcut(
    val modifier: Int,
    val keyCode: Int,
    val isMediaKey: Boolean,
    val name: String,
    val iconString: String,
    val macroString: String? = null
) {
    fun toJson(): JSONObject {
        return JSONObject().apply {
            put("modifier", modifier)
            put("keyCode", keyCode)
            put("isMediaKey", isMediaKey)
            put("name", name)
            put("iconString", iconString)
            if (macroString != null) {
                put("macroString", macroString)
            }
        }
    }

    fun serialize(): String = toJson().toString()

    companion object {
        fun fromJson(json: JSONObject): CustomShortcut? {
            return try {
                val macro = if (json.has("macroString") && !json.isNull("macroString")) {
                    json.getString("macroString").takeIf { it.isNotEmpty() }
                } else {
                    null
                }
                CustomShortcut(
                    modifier = json.getInt("modifier"),
                    keyCode = json.getInt("keyCode"),
                    isMediaKey = json.getBoolean("isMediaKey"),
                    name = json.getString("name"),
                    iconString = json.getString("iconString"),
                    macroString = macro
                )
            } catch (_: Exception) {
                null
            }
        }

        fun deserialize(data: String): CustomShortcut? {
            val trimmed = data.trimStart()
            if (trimmed.startsWith("{")) {
                return try {
                    fromJson(JSONObject(trimmed))
                } catch (_: Exception) {
                    null
                }
            }
            // Legacy delimiter fallback: | or :
            val delimiter = if ('|' in data) "|" else ":"
            val parts = data.split(delimiter, limit = 6)
            if (parts.size >= 5) {
                return try {
                    val macro = if (parts.size == 6 && parts[5].isNotEmpty()) parts[5] else null
                    CustomShortcut(parts[0].toInt(), parts[1].toInt(), parts[2].toBoolean(), parts[3], parts[4], macro)
                } catch (_: Exception) {
                    null
                }
            }
            return null
        }

        fun defaultList(): List<CustomShortcut> {
            return listOf(
                CustomShortcut(0, HidDescriptors.KEY_BROWSER_BACK, true, "Geri", "<-"),
                CustomShortcut(HidDescriptors.MOD_LEFT_GUI, HidDescriptors.KEY_D, false, "Masaüstü", "D"),
                CustomShortcut(0, HidDescriptors.KEY_BROWSER_FORWARD, true, "İleri", "->"),

                CustomShortcut(0, HidDescriptors.KEY_ESC, false, "Esc", "ES"),
                CustomShortcut(HidDescriptors.MOD_LEFT_GUI, HidDescriptors.KEY_L, false, "Kilitle", "LK"),
                CustomShortcut(0, -1, false, "Kilidi Aç", "UN", ""),
                CustomShortcut(0, HidDescriptors.KEY_TAB, false, "Tab", "TB"),
                CustomShortcut(0, HidDescriptors.KEY_ENTER, false, "Enter", "EN"),

                CustomShortcut(0, HidDescriptors.KEY_VOL_DOWN, true, "Ses Kıs", "V-"),
                CustomShortcut(0, HidDescriptors.KEY_PLAY_PAUSE, true, "Play/Pause", "P/P"),
                CustomShortcut(0, HidDescriptors.KEY_VOL_UP, true, "Ses Aç", "V+")
            )
        }

        fun defaultAppList(): List<CustomShortcut> {
            return listOf(
                CustomShortcut(0, -2, false, "Brave", "BR", "brave"),
                CustomShortcut(0, -2, false, "AntiGravity", "AG", "antigravity"),
                CustomShortcut(0, -2, false, "Chrome", "CH", "chrome"),
                CustomShortcut(0, -2, false, "Spotify", "SP", "spotify"),
                CustomShortcut(0, -2, false, "VS Code", "VS", "code"),
                CustomShortcut(0, -2, false, "Terminal", "TR", "cmd")
            )
        }
    }
}
