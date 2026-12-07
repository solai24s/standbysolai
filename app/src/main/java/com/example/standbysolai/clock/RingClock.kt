package com.example.standbysolai.clock

import android.text.format.DateFormat
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.sp
import java.time.format.DateTimeFormatter
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/** Warm off-white for the digits: softer than pure white on black. */
private val Putty = Color(0xFFD8D4CF)
private val TickDim = Color(0xFF3A3A3A)
private val TickLit = Color(0xFFE6E3DF)
private val DateGrey = Color(0xFFBDBAB6)

/**
 * Big rounded digits in the middle of a ring of 60 second ticks that sits on the edge of the
 * box. Every tick points at the centre, so on a rectangle the sides fan out. The ticks light
 * up clockwise from 12 o'clock as the seconds pass.
 *
 * Wide box: "12:22" on one line. Tall box: "12" over "22" with no colon.
 */
@Composable
fun RingClock(showSeconds: Boolean, modifier: Modifier = Modifier) {
    val now = rememberNow(everySecond = showSeconds)
    val context = LocalContext.current
    val h24 = remember(context) { DateFormat.is24HourFormat(context) }
    val hours = now.format(DateTimeFormatter.ofPattern(if (h24) "HH" else "h"))
    val minutes = now.format(DateTimeFormatter.ofPattern("mm"))
    val day = now.format(DateTimeFormatter.ofPattern("EEE")).uppercase()
    val date = now.dayOfMonth.toString()
    val measurer = rememberTextMeasurer()
    val battery = rememberBattery()

    Canvas(modifier) {
        val minDim = size.minDimension
        drawTickRing(if (showSeconds) now.second else -1, minDim)

        // Room inside the ring for the digits.
        val inset = minDim * 0.16f
        val inner = Rect(inset, inset, size.width - inset, size.height - inset)
        val tall = size.height > size.width * 1.1f

        val digitH: Float
        val rows: List<String>
        if (tall) {
            rows = listOf(hours, minutes)
            digitH = minOf(inner.height * 0.34f, inner.width * 0.92f / textWidth(maxOf(hours, minutes, compareBy { it.length })))
        } else {
            rows = listOf("$hours:$minutes")
            digitH = minOf(inner.height * 0.62f, inner.width * 0.96f / textWidth(rows[0]))
        }
        val rowGap = digitH * 0.28f
        val dateSize = digitH * 0.17f

        val dateLayout = measurer.measure(
            buildAnnotatedString {
                withStyle(SpanStyle(color = ClockRed, fontWeight = FontWeight.Black)) { append(day) }
                append(" ")
                withStyle(SpanStyle(color = DateGrey, fontWeight = FontWeight.Thin)) { append(date) }
            },
            TextStyle(fontSize = dateSize.toSp().coerceAtLeastSp(12f), letterSpacing = 1.sp),
        )
        // Battery ring + level after the date, the whole line centred.
        val pctLayout = battery?.let {
            measurer.measure(
                "${it.percent}%",
                TextStyle(
                    color = it.ringColor(), fontWeight = FontWeight.Medium,
                    fontSize = dateSize.toSp().coerceAtLeastSp(12f) * 0.8f,
                ),
            )
        }
        val ring = dateLayout.size.height * 0.62f
        val gapBig = ring * 0.8f
        val gapSmall = ring * 0.3f
        val lineW = dateLayout.size.width +
            (if (pctLayout != null) gapBig + ring + gapSmall + pctLayout.size.width else 0f)

        val blockH = dateLayout.size.height + digitH * 0.22f + rows.size * digitH + (rows.size - 1) * rowGap
        var y = center.y - blockH / 2f
        val lineLeft = center.x - lineW / 2f
        drawText(dateLayout, topLeft = Offset(lineLeft, y))
        if (battery != null && pctLayout != null) {
            val midY = y + dateLayout.size.height / 2f
            val ringLeft = lineLeft + dateLayout.size.width + gapBig
            drawBatteryRing(battery, Offset(ringLeft, midY - ring / 2f), ring)
            drawText(pctLayout, topLeft = Offset(ringLeft + ring + gapSmall, midY - pctLayout.size.height / 2f))
        }
        y += dateLayout.size.height + digitH * 0.22f
        for (row in rows) {
            val w = textWidth(row) * digitH
            drawDigits(row, Offset(center.x - w / 2f, y), digitH, Putty)
            y += digitH + rowGap
        }
    }
}

private fun androidx.compose.ui.unit.TextUnit.coerceAtLeastSp(min: Float) = if (value < min) min.sp else this

/** 60 ticks on the box edge, each pointing at the centre; ticks 0..[litUpTo] are bright. */
private fun DrawScope.drawTickRing(litUpTo: Int, minDim: Float) {
    val margin = minDim * 0.035f
    val halfW = size.width / 2f - margin
    val halfH = size.height / 2f - margin
    val len = minDim * 0.055f
    for (i in 0 until 60) {
        val rad = Math.toRadians(i * 6.0 - 90.0)
        val dir = Offset(cos(rad).toFloat(), sin(rad).toFloat())
        val toEdge = minOf(
            if (dir.x != 0f) halfW / abs(dir.x) else Float.MAX_VALUE,
            if (dir.y != 0f) halfH / abs(dir.y) else Float.MAX_VALUE,
        )
        val lit = i <= litUpTo
        val tickLen = if (i % 15 == 0) len * 1.25f else len
        drawLine(
            color = if (lit) TickLit else TickDim,
            start = center + dir * (toEdge - tickLen),
            end = center + dir * toEdge,
            strokeWidth = minDim * (if (lit) 0.009f else 0.007f),
            cap = StrokeCap.Round,
        )
    }
}

// ---------------------------------------------------------------------------------------------
// Stroke-drawn digits: every glyph is a line drawing in a 0.6 × 1 box, stroked with round
// caps and joins so no stroke has a sharp end.
// ---------------------------------------------------------------------------------------------

private const val DIGIT_W = 0.6f
private const val COLON_W = 0.2f
private const val GAP = 0.16f
private const val STROKE = 0.12f

/** Width of [text] in units of digit height. */
private fun textWidth(text: String): Float =
    text.sumOf { (if (it == ':') COLON_W else DIGIT_W).toDouble() }.toFloat() + GAP * (text.length - 1)

private fun DrawScope.drawDigits(text: String, topLeft: Offset, height: Float, color: Color) {
    var x = 0f
    translate(topLeft.x, topLeft.y) {
        scale(height, height, pivot = Offset.Zero) {
            for (ch in text) {
                if (ch == ':') {
                    val cx = x + COLON_W / 2f
                    drawCircle(color, STROKE * 0.75f, Offset(cx, 0.36f))
                    drawCircle(color, STROKE * 0.75f, Offset(cx, 0.86f))
                    x += COLON_W + GAP
                    continue
                }
                glyph(ch)?.let { path ->
                    translate(x, 0f) {
                        drawPath(path, color, style = Stroke(STROKE, cap = StrokeCap.Round, join = StrokeJoin.Round))
                    }
                }
                x += DIGIT_W + GAP
            }
        }
    }
}

private val glyphCache = HashMap<Char, Path>()

/** Centre-line of each digit, inset by half the stroke so the strokes stay inside 0.6 × 1. */
private fun glyph(c: Char): Path? = if (c !in '0'..'9') null else glyphCache.getOrPut(c) {
    val t = 0.06f // top
    val b = 0.94f // bottom
    val l = 0.06f // left
    val r = 0.54f // right
    Path().apply {
        when (c) {
            '0' -> addRoundRect(androidx.compose.ui.geometry.RoundRect(l, t, r, b, 0.24f, 0.26f))
            '1' -> { moveTo(0.1f, 0.24f); lineTo(0.36f, t); lineTo(0.36f, b) }
            '2' -> {
                moveTo(l + 0.01f, 0.24f)
                cubicTo(0.12f, 0.04f, r + 0.02f, 0.0f, r, 0.28f)
                cubicTo(r, 0.44f, 0.38f, 0.58f, l, b)
                lineTo(r + 0.02f, b)
            }
            '3' -> {
                moveTo(l + 0.02f, 0.2f)
                cubicTo(0.14f, 0.02f, r, 0.02f, r - 0.02f, 0.26f)
                cubicTo(r - 0.03f, 0.42f, 0.4f, 0.47f, 0.24f, 0.47f)
                cubicTo(0.44f, 0.47f, r + 0.02f, 0.56f, r + 0.02f, 0.71f)
                cubicTo(r + 0.02f, 1.0f, 0.1f, 1.0f, l, 0.8f)
            }
            '4' -> { moveTo(0.42f, b); lineTo(0.42f, t); lineTo(l, 0.68f); lineTo(r + 0.02f, 0.68f) }
            '5' -> {
                moveTo(r, t); lineTo(0.12f, t); lineTo(0.09f, 0.45f)
                cubicTo(0.22f, 0.36f, r + 0.02f, 0.36f, r + 0.02f, 0.67f)
                cubicTo(r + 0.02f, 1.0f, 0.1f, 1.0f, l, 0.8f)
            }
            '6' -> {
                moveTo(0.44f, t); cubicTo(0.3f, 0.18f, l, 0.42f, l, 0.68f)
                addOval(Rect(l, 0.44f, r, b))
            }
            '7' -> { moveTo(l, t); lineTo(r, t); lineTo(0.2f, b) }
            '8' -> { addOval(Rect(0.09f, t, r - 0.03f, 0.48f)); addOval(Rect(l, 0.48f, r, b)) }
            '9' -> {
                addOval(Rect(l, t, r, 0.56f))
                moveTo(r, 0.32f); cubicTo(r, 0.58f, 0.3f, 0.8f, 0.16f, b)
            }
        }
    }
}
