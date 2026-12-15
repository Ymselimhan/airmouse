package com.airmouse.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import com.airmouse.hid.HidManager

/**
 * Displays the current Bluetooth connection status
 * with a pulsing colored indicator dot and text.
 */
@Composable
fun StatusIndicator(
    state: HidManager.ConnectionState,
    deviceName: String?,
    modifier: Modifier = Modifier
) {
    val (color, text) = when (state) {
        HidManager.ConnectionState.CONNECTED -> {
            Color(0xFF00E676) to (deviceName ?: "Bağlı") // Green
        }
        HidManager.ConnectionState.CONNECTING -> {
            Color(0xFF00D2FF) to (if (!deviceName.isNullOrBlank()) "$deviceName Bağlanıyor…" else "Bağlanıyor…") // Cyan
        }
        HidManager.ConnectionState.WAITING_FOR_CONNECTION -> {
            Color(0xFFFFA726) to "Bağlantı Bekleniyor" // Orange
        }
        HidManager.ConnectionState.REGISTERING -> {
            Color(0xFF42A5F5) to "HID Kaydediliyor…" // Blue
        }
        HidManager.ConnectionState.ERROR -> {
            Color(0xFFFF5252) to "Hata" // Red
        }
        HidManager.ConnectionState.DISCONNECTED -> {
            Color(0xFF757575) to "Bağlantı Kesildi" // Gray
        }
    }

    val isConnected = state == HidManager.ConnectionState.CONNECTED
    val animatedAlpha = if (!isConnected) {
        val transition = rememberInfiniteTransition(label = "pulse")
        val alpha by transition.animateFloat(
            initialValue = 0.35f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1000),
                repeatMode = RepeatMode.Reverse
            ),
            label = "pulseAlpha"
        )
        alpha
    } else {
        1f
    }

    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Indicator dot
        Box(
            modifier = Modifier
                .size(8.dp)
                .alpha(animatedAlpha)
                .background(color = color, shape = CircleShape)
        )

        // Status text
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = color,
            fontSize = 11.sp,
            maxLines = 1
        )
    }
}
