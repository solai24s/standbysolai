package com.example.standbysolai.ui

import android.content.Intent
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.standbysolai.aod.AodContainer
import com.example.standbysolai.aod.rememberNightMode
import com.example.standbysolai.clock.StandbyClock
import com.example.standbysolai.music.MediaCard
import com.example.standbysolai.music.MediaScreen
import com.example.standbysolai.music.MusicState
import com.example.standbysolai.music.rememberMusicState
import com.example.standbysolai.settings.ClockStyle
import com.example.standbysolai.settings.Orientation
import com.example.standbysolai.settings.StandbySettings

private const val PAGE_COUNT = 3

/**
 * Three swipeable pages, each laid out for both portrait and landscape:
 *  0. Clock (full screen)
 *  1. Media player (full screen)
 *  2. Clock + media together
 *
 * Tap a clock to change its style. Long-press anywhere calls [onLongPress].
 * [onOpenSettings] adds a settings button that hides when the screen dims (null = no button).
 */
@Composable
fun StandbyScreen(
    settings: StandbySettings,
    onNightModeChanged: (Boolean) -> Unit,
    onLongPress: () -> Unit,
    onOpenSettings: (() -> Unit)? = null,
) {
    val night = rememberNightMode(settings)
    val currentOnNight by rememberUpdatedState(onNightModeChanged)
    LaunchedEffect(night) { currentOnNight(night) }

    val music = rememberMusicState()
    val pager = rememberPagerState(initialPage = settings.lastPage.coerceIn(0, PAGE_COUNT - 1)) { PAGE_COUNT }
    LaunchedEffect(pager.currentPage) { settings.lastPage = pager.currentPage }

    AodContainer(settings, night) { dimmed ->
        Box(
            Modifier
                .fillMaxSize()
                .pointerInput(onLongPress) { detectTapGestures(onLongPress = { onLongPress() }) }
        ) {
            HorizontalPager(pager, Modifier.fillMaxSize()) { page ->
                when (page) {
                    0 -> ClockPage(settings, dimmed, onLongPress)
                    1 -> MediaScreen(music, Modifier.fillMaxSize())
                    else -> CombinedPage(settings, music, dimmed, onLongPress)
                }
            }

            AnimatedVisibility(
                visible = !dimmed,
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 10.dp),
                enter = fadeIn(), exit = fadeOut(),
            ) {
                PageDots(pager.currentPage, PAGE_COUNT)
            }
            if (onOpenSettings != null) {
                AnimatedVisibility(
                    visible = !dimmed,
                    modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
                    enter = fadeIn(), exit = fadeOut(),
                ) {
                    SettingsButton(onOpenSettings)
                }
            }
        }
    }
}

@Composable
private fun clockModifier(settings: StandbySettings, onLongPress: () -> Unit) =
    Modifier.combinedClickable(
        interactionSource = null,
        indication = null,
        onLongClick = onLongPress,
        onClick = settings::nextClockStyle,
    )

@Composable
private fun ClockPage(settings: StandbySettings, dimmed: Boolean, onLongPress: () -> Unit) {
    // The ring style runs right to the screen edge; the others get breathing room.
    val edgeToEdge = settings.clockStyle == ClockStyle.Digital
    Box(Modifier.fillMaxSize()) {
        StandbyClock(
            style = settings.clockStyle,
            dimmed = dimmed,
            modifier = Modifier
                .fillMaxSize()
                .padding(
                    horizontal = if (edgeToEdge) 8.dp else 32.dp,
                    vertical = if (edgeToEdge) 8.dp else 36.dp,
                )
                .then(clockModifier(settings, onLongPress)),
        )
        // Which clock style this is: one dot per style down the right edge.
        AnimatedVisibility(
            visible = !dimmed,
            modifier = Modifier.align(Alignment.CenterEnd).padding(end = 6.dp),
            enter = fadeIn(), exit = fadeOut(),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                ClockStyle.entries.forEach { style ->
                    val current = style == settings.clockStyle
                    Box(
                        Modifier
                            .size(if (current) 10.dp else 8.dp)
                            .clip(CircleShape)
                            .background(if (current) Color.White else Color.White.copy(alpha = 0.35f))
                            .clickable(onClickLabel = style.label) { settings.clockStyle = style }
                    )
                }
            }
        }
    }
}

/** Landscape: clock | media side by side. Portrait: clock above media. */
@Composable
private fun CombinedPage(settings: StandbySettings, music: MusicState, dimmed: Boolean, onLongPress: () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize().padding(horizontal = 28.dp, vertical = 32.dp)) {
        val clock = clockModifier(settings, onLongPress)
        if (maxWidth > maxHeight) {
            Row(
                Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(28.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                StandbyClock(settings.clockStyle, dimmed, Modifier.weight(1f).fillMaxHeight().then(clock))
                MediaCard(music, Modifier.weight(1f).fillMaxHeight())
            }
        } else {
            Column(
                Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                StandbyClock(settings.clockStyle, dimmed, Modifier.weight(1.1f).fillMaxWidth().then(clock))
                MediaCard(music, Modifier.weight(1f).fillMaxWidth())
            }
        }
    }
}

@Composable
private fun PageDots(current: Int, count: Int) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        repeat(count) { i ->
            val color by animateColorAsState(
                if (i == current) Color.White else Color.White.copy(alpha = 0.3f), label = "dot",
            )
            Box(Modifier.size(7.dp).clip(CircleShape).background(color))
        }
    }
}

@Composable
private fun SettingsButton(onClick: () -> Unit) {
    Box(
        Modifier
            .size(48.dp)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.12f))
            .clickable(onClickLabel = "Settings", onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(22.dp)) {
            val c = Color.White.copy(alpha = 0.85f)
            val r = size.minDimension / 2f
            repeat(8) { i ->
                rotate(i * 45f) {
                    drawRect(c, Offset(center.x - r * 0.14f, 0f), Size(r * 0.28f, r * 0.5f))
                }
            }
            drawCircle(c, r * 0.68f, style = Stroke(width = r * 0.26f))
        }
    }
}

