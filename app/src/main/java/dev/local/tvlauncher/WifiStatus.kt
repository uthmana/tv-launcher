package dev.local.tvlauncher

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

/**
 * Network state for the status bar. [connected] means Wi-Fi is the active network, with [level] 0..3 signal bars;
 * [ethernet] means a cable connection is active instead (shown as a wired icon, not as "Offline").
 */
data class WifiState(val connected: Boolean, val level: Int, val ethernet: Boolean = false)

private const val LEVELS = 4

@Suppress("DEPRECATION") // connectionInfo / calculateSignalLevel are the right APIs on Android 9
fun readWifiState(ctx: Context): WifiState {
    val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    val caps = cm.activeNetwork?.let { cm.getNetworkCapabilities(it) }
    val onWifi = caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
    if (!onWifi) {
        val onEthernet = caps?.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) == true
        return WifiState(connected = false, level = 0, ethernet = onEthernet)
    }
    val wm = ctx.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
    val rssi = runCatching { wm.connectionInfo.rssi }.getOrDefault(-60)
    val level = WifiManager.calculateSignalLevel(rssi, LEVELS).coerceIn(0, LEVELS - 1)
    return WifiState(connected = true, level = level)
}

/**
 * Wi-Fi icon for the top bar. Refreshes every few seconds, but only while the launcher is visible (STARTED):
 * no polling while the user is in another app or watching an HDMI input.
 */
@Composable
fun WifiIndicator(color: Color, dimColor: Color, offlineColor: Color) {
    val ctx = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val state by produceState(readWifiState(ctx), lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (isActive) {
                value = readWifiState(ctx)
                delay(5_000)
            }
        }
    }
    if (state.ethernet) {
        EthernetGlyph(color)
        return
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        if (!state.connected) {
            BasicText("Offline", style = TextStyle(color = offlineColor, fontSize = 12.sp, fontWeight = FontWeight.Medium))
        }
        Canvas(Modifier.size(width = 22.dp, height = 18.dp)) {
            val stroke = 2.4.dp.toPx()
            val cx = size.width / 2f
            val baseY = size.height - stroke
            // Three arcs (small to large) above a dot; arcs up to the signal level are lit.
            for (i in 1..3) {
                val r = size.height * (0.28f * i + 0.04f)
                val lit = state.connected && state.level >= i
                drawArc(
                    color = if (lit) color else dimColor,
                    startAngle = 225f, sweepAngle = 90f, useCenter = false,
                    topLeft = Offset(cx - r, baseY - r), size = Size(r * 2, r * 2),
                    style = Stroke(width = stroke, cap = StrokeCap.Round),
                )
            }
            drawCircle(if (state.connected) color else dimColor, radius = stroke * 0.75f, center = Offset(cx, baseY))
            if (!state.connected) {
                drawLine(
                    offlineColor, Offset(size.width * 0.12f, size.height * 0.08f), Offset(size.width * 0.88f, size.height * 0.96f),
                    strokeWidth = stroke, cap = StrokeCap.Round,
                )
            }
        }
    }
}

/** Wired-network icon: a network port outline with three contacts, shown when on Ethernet. */
@Composable
private fun EthernetGlyph(color: Color) {
    Canvas(Modifier.size(width = 22.dp, height = 18.dp)) {
        val stroke = 2.2.dp.toPx()
        val w = size.width
        val h = size.height
        val port = androidx.compose.ui.graphics.Path().apply {
            moveTo(w * 0.1f, h * 0.3f)
            lineTo(w * 0.3f, h * 0.3f)
            lineTo(w * 0.3f, h * 0.1f)
            lineTo(w * 0.7f, h * 0.1f)
            lineTo(w * 0.7f, h * 0.3f)
            lineTo(w * 0.9f, h * 0.3f)
            lineTo(w * 0.9f, h * 0.92f)
            lineTo(w * 0.1f, h * 0.92f)
            close()
        }
        drawPath(port, color, style = Stroke(width = stroke, cap = StrokeCap.Round))
        for (x in listOf(0.35f, 0.5f, 0.65f)) {
            drawLine(color, Offset(w * x, h * 0.55f), Offset(w * x, h * 0.75f), strokeWidth = stroke * 0.8f, cap = StrokeCap.Round)
        }
    }
}
