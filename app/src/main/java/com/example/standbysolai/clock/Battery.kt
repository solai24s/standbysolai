package com.example.standbysolai.clock

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import kotlinx.coroutines.delay
import kotlin.math.abs

/**
 * @param fast true while charging at high power (e.g. SuperVOOC). Apps can't read the
 *   charger type on OnePlus/OPPO, so this is measured: battery current × voltage ≥ 20 W.
 */
data class BatteryInfo(val percent: Int, val charging: Boolean, val fast: Boolean = false)

/** Charging power at or above this counts as fast charging. Plain USB / 10 W chargers stay below. */
private const val FAST_CHARGE_WATTS = 20f

val ChargeGreen = Color(0xFF34C759)
val FastChargeBlue = Color(0xFF2F9BFF)
private val LowRed = Color(0xFFFF453A)

private fun Intent.toBatteryInfo(): BatteryInfo? {
    val level = getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
    val scale = getIntExtra(BatteryManager.EXTRA_SCALE, -1)
    if (level < 0 || scale <= 0) return null
    val status = getIntExtra(BatteryManager.EXTRA_STATUS, -1)
    val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
        status == BatteryManager.BATTERY_STATUS_FULL ||
        getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0
    return BatteryInfo(level * 100 / scale, charging)
}

/** Battery-side charging power in watts, or 0 if unknown. */
private fun chargingWatts(context: Context, voltageMv: Int): Float {
    val bm = context.getSystemService(BatteryManager::class.java) ?: return 0f
    val raw = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW)
    if (raw == Int.MIN_VALUE || raw == 0 || voltageMv <= 0) return 0f
    // Should be microamps, but some OEM kernels report milliamps; the sign also varies.
    val amps = if (abs(raw) > 20_000) abs(raw) / 1_000_000f else abs(raw) / 1_000f
    return amps * voltageMv / 1000f
}

/** Live battery level, charging state and fast-charge detection. */
@Composable
fun rememberBattery(): BatteryInfo? {
    val context = LocalContext.current
    var info by remember { mutableStateOf<BatteryInfo?>(null) }
    var voltageMv by remember { mutableStateOf(0) }
    // Once fast charging is seen, stay "fast" until unplugged: power naturally tapers near full.
    var sawFast by remember { mutableStateOf(false) }

    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context, intent: Intent) {
                voltageMv = intent.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0)
                info = intent.toBatteryInfo()?.let { it.copy(fast = it.charging && sawFast) }
            }
        }
        // BATTERY_CHANGED is sticky, so registering returns the current state immediately.
        val sticky = ContextCompat.registerReceiver(
            context, receiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        if (sticky != null) receiver.onReceive(context, sticky)
        onDispose { context.unregisterReceiver(receiver) }
    }

    val charging = info?.charging == true
    LaunchedEffect(charging) {
        if (!charging) {
            sawFast = false
            info = info?.copy(fast = false)
            return@LaunchedEffect
        }
        while (true) {
            if (chargingWatts(context, voltageMv) >= FAST_CHARGE_WATTS) sawFast = true
            info = info?.copy(fast = sawFast)
            delay(3_000)
        }
    }
    return info
}

/** Ring colour: blue when fast charging, green when charging, red when low, else soft white. */
fun BatteryInfo.ringColor(): Color = when {
    charging && fast -> FastChargeBlue
    charging -> ChargeGreen
    percent <= 15 -> LowRed
    else -> Color.White.copy(alpha = 0.8f)
}

/**
 * A circle whose arc fills clockwise with the charge level, with a small lightning bolt in
 * the middle while charging. [diameter] is the whole icon's size in px.
 */
fun DrawScope.drawBatteryRing(info: BatteryInfo, topLeft: Offset, diameter: Float) {
    val color = info.ringColor()
    val stroke = diameter * 0.12f
    val arcSize = Size(diameter - stroke, diameter - stroke)
    val arcTopLeft = topLeft + Offset(stroke / 2f, stroke / 2f)
    drawArc(color.copy(alpha = 0.25f), 0f, 360f, false, arcTopLeft, arcSize, style = Stroke(stroke))
    drawArc(
        color, -90f, 360f * info.percent.coerceIn(0, 100) / 100f, false, arcTopLeft, arcSize,
        style = Stroke(stroke, cap = StrokeCap.Round),
    )
    if (info.charging) {
        // Small bolt, about 40% of the ring.
        val s = diameter * 0.42f
        val o = topLeft + Offset((diameter - s) / 2f, (diameter - s) / 2f)
        val bolt = Path().apply {
            moveTo(o.x + s * 0.58f, o.y)
            lineTo(o.x + s * 0.12f, o.y + s * 0.58f)
            lineTo(o.x + s * 0.46f, o.y + s * 0.58f)
            lineTo(o.x + s * 0.38f, o.y + s)
            lineTo(o.x + s * 0.88f, o.y + s * 0.4f)
            lineTo(o.x + s * 0.54f, o.y + s * 0.4f)
            close()
        }
        drawPath(bolt, color)
    }
}

/** [drawBatteryRing] as a standalone composable, sized by [modifier]. */
@Composable
fun BatteryRing(info: BatteryInfo, modifier: Modifier) {
    Canvas(modifier) { drawBatteryRing(info, Offset.Zero, size.minDimension) }
}
