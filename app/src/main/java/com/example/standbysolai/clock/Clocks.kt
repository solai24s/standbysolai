package com.example.standbysolai.clock

import android.text.format.DateFormat
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.standbysolai.settings.ClockStyle
import kotlinx.coroutines.delay
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import kotlin.math.cos
import kotlin.math.sin

private val DateFormatter = DateTimeFormatter.ofPattern("EEE d")

/** Accent for the date, battery and second hand on every clock face. */
val ClockRed = Color(0xFFFF3B30)
private val TickGrey = Color(0xFF8A8A8A)
private val Numerals = TextStyle(fontFeatureSettings = "tnum")

/** Current time, refreshed exactly on the second (or minute) boundary. */
@Composable
fun rememberNow(everySecond: Boolean): LocalDateTime {
    val now by produceState(LocalDateTime.now(), everySecond) {
        while (true) {
            value = LocalDateTime.now()
            val ms = System.currentTimeMillis()
            delay(if (everySecond) 1_000 - ms % 1_000 else 60_000 - ms % 60_000)
        }
    }
    return now
}

@Composable
private fun is24Hour(): Boolean {
    val context = LocalContext.current
    return remember(context) { DateFormat.is24HourFormat(context) }
}

@Composable
private fun Dp.asSp(): TextUnit = with(LocalDensity.current) { this@asSp.toSp() }

/** Picks the clock style; every style fills whatever box it's given, portrait or landscape. */
@Composable
fun StandbyClock(style: ClockStyle, dimmed: Boolean, modifier: Modifier = Modifier) {
    when (style) {
        ClockStyle.Digital -> RingClock(showSeconds = !dimmed, modifier = modifier)
        ClockStyle.Stacked -> StackedClock(modifier)
        ClockStyle.Analog -> AnalogClock(showSeconds = !dimmed, modifier = modifier)
    }
}

/** "WED 25   (ring) 79%": the date in red, then the battery ring and level. */
@Composable
private fun InfoLine(now: LocalDateTime, fontSize: TextUnit) {
    val battery = rememberBattery()
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            now.format(DateFormatter).uppercase(),
            color = ClockRed,
            fontSize = fontSize,
            fontWeight = FontWeight.Medium,
            letterSpacing = 3.sp,
            maxLines = 1,
        )
        if (battery != null) {
            val ring = with(LocalDensity.current) { (fontSize * 1.15f).toDp() }
            Spacer(Modifier.width(ring))
            BatteryRing(battery, Modifier.size(ring))
            Spacer(Modifier.width(ring * 0.3f))
            Text(
                "${battery.percent}%",
                color = battery.ringColor(),
                fontSize = fontSize,
                fontWeight = FontWeight.Medium,
                letterSpacing = 1.sp,
                maxLines = 1,
            )
        }
    }
}

/** Heavy hours over accent-coloured minutes. */
@Composable
fun StackedClock(modifier: Modifier = Modifier) {
    val now = rememberNow(everySecond = false)
    val hours = now.format(DateTimeFormatter.ofPattern(if (is24Hour()) "HH" else "hh"))
    val minutes = now.format(DateTimeFormatter.ofPattern("mm"))
    val accent = ClockRed
    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        val size = minOf(maxHeight * 0.4f, maxWidth * 0.55f).asSp()
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy((-8).dp),
        ) {
            InfoLine(now, size * 0.12f)
            Text(hours, color = Color.White, fontSize = size, lineHeight = size,
                fontWeight = FontWeight.Black, style = Numerals)
            Text(minutes, color = accent, fontSize = size, lineHeight = size,
                fontWeight = FontWeight.Black, style = Numerals)
        }
    }
}

/** Analog dial with the date (left) and battery (right) set inside it. */
@Composable
fun AnalogClock(showSeconds: Boolean, modifier: Modifier = Modifier) {
    val now = rememberNow(everySecond = showSeconds)
    val accent = ClockRed
    val battery = rememberBattery()
    val measurer = rememberTextMeasurer()
    // No dial: the 60 ticks sit on the edges of the whole box, so the face stretches to fill
    // a landscape or portrait area; the hands are sized to the shorter side.
    Canvas(modifier) {
        val r = size.minDimension / 2f
        val halfW = size.width / 2f
        val halfH = size.height / 2f
        for (i in 0 until 60) {
            val major = i % 5 == 0
            val rad = Math.toRadians(i * 6.0 - 90.0)
            val dx = cos(rad).toFloat()
            val dy = sin(rad).toFloat()
            // Distance from the centre to the box edge along this direction.
            val toEdge = minOf(
                if (dx != 0f) halfW / kotlin.math.abs(dx) else Float.MAX_VALUE,
                if (dy != 0f) halfH / kotlin.math.abs(dy) else Float.MAX_VALUE,
            ) * 0.97f
            val len = r * if (major) 0.16f else 0.06f
            drawLine(
                color = if (major) Color.White else TickGrey,
                start = center + Offset(dx, dy) * (toEdge - len),
                end = center + Offset(dx, dy) * toEdge,
                strokeWidth = if (major) r * 0.018f else r * 0.007f,
                cap = StrokeCap.Round,
            )
        }
        val labelStyle = TextStyle(
            color = accent, fontSize = (r * 0.075f).toSp(), fontWeight = FontWeight.Medium,
            fontFeatureSettings = "tnum",
        )
        val date = measurer.measure(now.format(DateTimeFormatter.ofPattern("EEE d")).uppercase(), labelStyle)
        drawText(date, topLeft = center + Offset(-r * 0.45f - date.size.width / 2f, -date.size.height / 2f))
        if (battery != null) {
            val b = measurer.measure("${battery.percent}%", labelStyle.copy(color = battery.ringColor()))
            val ring = b.size.height * 1.05f
            val gap = ring * 0.3f
            val total = ring + gap + b.size.width
            val left = center.x + r * 0.45f - total / 2f
            drawBatteryRing(battery, Offset(left, center.y - ring / 2f), ring)
            drawText(b, topLeft = Offset(left + ring + gap, center.y - b.size.height / 2f))
        }
        val s = now.second
        val m = now.minute + s / 60f
        val h = now.hour % 12 + m / 60f
        hand(h * 30f, r * 0.5f, r * 0.04f, Color.White)
        hand(m * 6f, r * 0.82f, r * 0.03f, Color.White)
        if (showSeconds) hand(s * 6f, r * 0.9f, r * 0.008f, accent, tail = r * 0.18f)
        drawCircle(accent, r * 0.035f, style = androidx.compose.ui.graphics.drawscope.Stroke(r * 0.012f))
        drawCircle(Color.White, r * 0.012f)
    }
}


/** Point at [radius] from the centre; 0 degrees is 12 o'clock, clockwise. */
private fun DrawScope.polar(degrees: Float, radius: Float): Offset {
    val rad = Math.toRadians(degrees - 90.0)
    return center + Offset((cos(rad) * radius).toFloat(), (sin(rad) * radius).toFloat())
}

private fun DrawScope.hand(degrees: Float, length: Float, width: Float, color: Color, tail: Float = 0f) {
    drawLine(color, polar(degrees + 180f, tail), polar(degrees, length), width, StrokeCap.Round)
}
