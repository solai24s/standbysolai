package com.example.standbysolai.aod

import android.graphics.Bitmap
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.SystemClock
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.foundation.Canvas
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.standbysolai.settings.SleepAction
import com.example.standbysolai.settings.StandbySettings
import kotlinx.coroutines.delay
import java.time.LocalTime
import kotlin.random.Random

private const val IDLE_DIM_AFTER_MS = 30_000L
private const val IDLE_ALPHA = 0.45f
private const val SLEEP_DIM_ALPHA = 0.12f
private const val MAX_SHIFT_DP = 8
private const val NIGHT_DEBOUNCE_MS = 5_000L

/** Ambient light in lux, or null if not requested or the phone has no light sensor. */
@Composable
fun rememberAmbientLux(enabled: Boolean): Float? {
    val context = LocalContext.current
    var lux by remember { mutableStateOf<Float?>(null) }
    DisposableEffect(enabled) {
        val sensors = context.getSystemService(SensorManager::class.java)
        val sensor = sensors?.getDefaultSensor(Sensor.TYPE_LIGHT)
        if (!enabled || sensor == null) {
            lux = null
            return@DisposableEffect onDispose {}
        }
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) { lux = event.values[0] }
            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        sensors.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_NORMAL)
        onDispose { sensors.unregisterListener(listener) }
    }
    return lux
}

/** Ticks once at every wall-clock minute. */
@Composable
fun rememberMinuteTick(): Int {
    val tick by produceState(0) {
        while (true) {
            val ms = System.currentTimeMillis()
            delay(60_000 - ms % 60_000)
            value++
        }
    }
    return tick
}

private fun inWindow(hour: Int, start: Int, end: Int): Boolean =
    if (start <= end) hour in start until end else hour >= start || hour < end

/** Whether night mode should be on now: manual, scheduled, or auto with the light sensor. */
@Composable
fun rememberNightMode(settings: StandbySettings): Boolean {
    val lux = rememberAmbientLux(settings.autoNight && !settings.forceNight)
    var dark by remember { mutableStateOf(false) }
    val on = settings.nightLuxThreshold.toFloat()
    // Hysteresis: needs noticeably more light to switch back off.
    val wantDark = lux != null && lux <= if (dark) on * 2f + 2f else on
    LaunchedEffect(wantDark) {
        if (wantDark != dark) {
            delay(NIGHT_DEBOUNCE_MS)
            dark = wantDark
        }
    }
    val minute = rememberMinuteTick()
    val scheduled = remember(minute, settings.scheduledNight, settings.nightStartHour, settings.nightEndHour) {
        settings.scheduledNight &&
            inWindow(LocalTime.now().hour, settings.nightStartHour, settings.nightEndHour)
    }
    return settings.forceNight || scheduled || (settings.autoNight && dark)
}

/**
 * A paint that tiles a 2×2 checkerboard (one black, one clear pixel per row, alternating) with
 * filtering off, so each black square lands on exactly one physical pixel and turns it fully
 * off on OLED instead of blending into grey.
 */
private fun checkerPaint(inverted: Boolean): android.graphics.Paint {
    val on = android.graphics.Color.BLACK
    val off = android.graphics.Color.TRANSPARENT
    val pixels = if (inverted) intArrayOf(off, on, on, off) else intArrayOf(on, off, off, on)
    val bitmap = Bitmap.createBitmap(pixels, 2, 2, Bitmap.Config.ARGB_8888)
    return android.graphics.Paint().apply {
        shader = android.graphics.BitmapShader(
            bitmap, android.graphics.Shader.TileMode.REPEAT, android.graphics.Shader.TileMode.REPEAT,
        )
        isFilterBitmap = false
        isAntiAlias = false
        isDither = false
    }
}

/**
 * The always-on-display layer around the standby UI. It provides:
 * - burn-in shift: moves content up to 8dp in a random direction each minute
 * - idle dim: fades down 30 s after the last touch; the content gets `dimmed = true`
 * - sleep timer: after N minutes the screen goes black (or minimum) until tapped
 * - night mode: colour tint (the hosting window also lowers brightness)
 * - pixel dimmer: a checkerboard of black pixels, flipped each minute so no pixel stays lit
 */
@Composable
fun AodContainer(
    settings: StandbySettings,
    night: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable (dimmed: Boolean) -> Unit,
) {
    var lastTouch by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    val idle by produceState(false, lastTouch, settings.dimWhenIdle) {
        value = false
        if (settings.dimWhenIdle) {
            delay(IDLE_DIM_AFTER_MS)
            value = true
        }
    }
    val asleep by produceState(false, lastTouch, settings.sleepTimerMinutes) {
        value = false
        if (settings.sleepTimerMinutes > 0) {
            delay(settings.sleepTimerMinutes * 60_000L)
            value = true
        }
    }

    val minute = rememberMinuteTick()
    val target = remember(minute, settings.burnInShift) {
        if (settings.burnInShift) {
            Random.nextInt(-MAX_SHIFT_DP, MAX_SHIFT_DP + 1) to Random.nextInt(-MAX_SHIFT_DP, MAX_SHIFT_DP + 1)
        } else 0 to 0
    }
    val shiftX by animateDpAsState(target.first.dp, tween(3_000), label = "shiftX")
    val shiftY by animateDpAsState(target.second.dp, tween(3_000), label = "shiftY")
    val alphaTarget = when {
        asleep && settings.sleepAction == SleepAction.BlackScreen -> 0f
        asleep -> SLEEP_DIM_ALPHA
        idle -> IDLE_ALPHA
        else -> 1f
    }
    val alpha by animateFloatAsState(alphaTarget, tween(1_500), label = "dim")
    val tint = lerp(Color.White, settings.nightColor.color, settings.nightTintStrength.coerceIn(0f, 1f))
    val checkers = remember { checkerPaint(false) to checkerPaint(true) }

    Box(
        modifier
            .fillMaxSize()
            .background(Color.Black)
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        awaitPointerEvent(PointerEventPass.Initial)
                        lastTouch = SystemClock.elapsedRealtime()
                    }
                }
            }
    ) {
        Box(
            Modifier
                .fillMaxSize()
                // Whole pixels only, so the shift never smears anything across two pixels.
                .offset { IntOffset(shiftX.roundToPx(), shiftY.roundToPx()) }
                .graphicsLayer {
                    this.alpha = alpha
                    compositingStrategy = CompositingStrategy.Offscreen
                }
                .drawWithContent {
                    drawContent()
                    // Modulate keeps transparent areas transparent (unlike Multiply).
                    if (night) drawRect(tint, blendMode = BlendMode.Modulate)
                }
        ) {
            content(idle || asleep)
        }
        // Pixel dimmer: drawn over everything at a fixed position (not shifted), so the grid
        // stays locked to the physical pixels. It swaps every minute so each pixel rests half
        // the time.
        if (settings.pixelDimmer) {
            Canvas(Modifier.fillMaxSize()) {
                val paint = if (minute % 2 == 0) checkers.first else checkers.second
                paint.alpha = (settings.pixelDimmerStrength.coerceIn(0f, 1f) * 255).toInt()
                drawIntoCanvas { it.nativeCanvas.drawRect(0f, 0f, size.width, size.height, paint) }
            }
        }
        // While asleep, the first tap only wakes the screen; it doesn't reach the UI.
        if (asleep) {
            Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { } })
        }
    }
}
