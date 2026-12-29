package com.airmouse

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.airmouse.service.HidService
import org.json.JSONObject

/**
 * Signed local bridge receiver for Nova Watch Hub (com.nova.watchhub).
 * Allows S21 FE Hub to inspect/update AirMouse settings, shortcuts, and Now Bar state.
 */
class HubBridgeReceiver : BroadcastReceiver() {

    companion object {
        private const val TAG = "AirMouseHubBridge"
        private const val HUB_PKG = "com.nova.watchhub"
        private const val ACTION_TO_WATCH_APP = "com.nova.watchhub.ACTION_TO_WATCH_APP"
        private const val ACTION_FROM_WATCH_APP = "com.nova.watchhub.ACTION_FROM_WATCH_APP"
        private const val BRIDGE_PERMISSION = "com.nova.watchhub.permission.BRIDGE"
        private const val EXTRA_PATH = "hub_path"
        private const val EXTRA_PAYLOAD = "hub_payload"
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_TO_WATCH_APP) return
        val path = intent.getStringExtra(EXTRA_PATH) ?: return
        val payload = intent.getStringExtra(EXTRA_PAYLOAD).orEmpty()
        Log.d(TAG, "Hub cmd: path=$path")

        val settings = SettingsManager(context.applicationContext)
        when (path) {
            "/hub/airmouse/get_config" -> {
                replyConfig(context, settings)
            }
            "/hub/airmouse/set_config" -> {
                try {
                    settings.applyConfigJson(JSONObject(payload))
                } catch (e: Exception) {
                    Log.w(TAG, "Failed to apply AirMouse config", e)
                }
                replyConfig(context, settings)
            }
            "/hub/nowbar" -> {
                try {
                    val enabled = JSONObject(payload).optBoolean("enabled", false)
                    if (enabled) HidService.startNowBar(context.applicationContext)
                    else HidService.stopNowBar(context.applicationContext)
                } catch (e: Exception) {
                    Log.w(TAG, "Failed to toggle Now Bar", e)
                }
                replyConfig(context, settings)
            }
        }
    }

    private fun replyConfig(context: Context, settings: SettingsManager) {
        val json = settings.exportConfigJson(HidService.isNowBarEnabled(context.applicationContext))
        val out = Intent(ACTION_FROM_WATCH_APP).apply {
            setPackage(HUB_PKG)
            putExtra(EXTRA_PATH, "/hub/airmouse/config_res")
            putExtra(EXTRA_PAYLOAD, json.toString())
        }
        context.sendBroadcast(out, BRIDGE_PERMISSION)
    }
}
