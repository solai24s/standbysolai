package com.example.standbysolai.music

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.media.AudioManager
import android.provider.Settings
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.core.graphics.drawable.toBitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay

sealed interface MusicState {
    data object NoAccess : MusicState
    data object Idle : MusicState
    data class Playing(val track: NowPlaying) : MusicState
}

/** Tracks media sessions while on screen; re-checks notification access on every resume. */
@Composable
fun rememberMusicState(): MusicState {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var hasAccess by remember { mutableStateOf(MediaRepository.hasAccess(context)) }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) hasAccess = MediaRepository.hasAccess(context)
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    DisposableEffect(hasAccess) {
        val started = MediaRepository.start(context)
        onDispose { if (started) MediaRepository.stop() }
    }
    val track by MediaRepository.nowPlaying.collectAsStateWithLifecycle()
    return when {
        !hasAccess -> MusicState.NoAccess
        track == null -> MusicState.Idle
        else -> MusicState.Playing(track!!)
    }
}

private val CardShape = RoundedCornerShape(36.dp)
private val CardColor = Color(0xFF141414)
private val Secondary = Color.White.copy(alpha = 0.65f)

// ---------------------------------------------------------------------------------------------
// Full-screen player (page 2)
// ---------------------------------------------------------------------------------------------

/** Full-screen player. Landscape: art left, details right. Portrait: art on top. */
@Composable
fun MediaScreen(state: MusicState, modifier: Modifier = Modifier) {
    when (state) {
        MusicState.NoAccess -> AccessPrompt(modifier.padding(48.dp))
        MusicState.Idle -> NothingPlaying(modifier.padding(48.dp), large = true)
        is MusicState.Playing -> FullPlayer(state.track, modifier)
    }
}

@Composable
private fun FullPlayer(track: NowPlaying, modifier: Modifier) {
    val art = rememberArt(track)
    Box(modifier) {
        BlurredBackdrop(art, Modifier.matchParentSize())
        BoxWithConstraints(Modifier.fillMaxSize().padding(horizontal = 40.dp, vertical = 32.dp)) {
            if (maxWidth > maxHeight) {
                val artSize = minOf(maxHeight * 0.88f, maxWidth * 0.38f)
                Row(
                    Modifier.fillMaxSize(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(48.dp),
                ) {
                    ArtTile(art, track, artSize, corner = 28.dp)
                    Column(
                        Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        TrackText(track, 26.sp, 17.sp, TextAlign.Center)
                        SourceButton(track)
                        Controls(track.isPlaying, 64.dp)
                        if (track.durationMs > 0) Progress(track)
                        SessionActions(track, 24.dp, leading = { VolumeButton() })
                    }
                }
            } else {
                val artSize = minOf(maxWidth, maxHeight * 0.44f)
                Column(
                    Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterVertically),
                ) {
                    ArtTile(art, track, artSize, corner = 28.dp)
                    TrackText(track, 28.sp, 18.sp, TextAlign.Center)
                    Controls(track.isPlaying, 80.dp)
                    if (track.durationMs > 0) Progress(track)
                    SessionActions(track, 30.dp)
                    BottomBar(track)
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Compact card (page 3, next to the clock)
// ---------------------------------------------------------------------------------------------

@Composable
fun MediaCard(state: MusicState, modifier: Modifier = Modifier) {
    Box(modifier.clip(CardShape).background(CardColor)) {
        when (state) {
            MusicState.NoAccess -> AccessPrompt(Modifier.fillMaxSize().padding(24.dp))
            MusicState.Idle -> NothingPlaying(Modifier.fillMaxSize().padding(24.dp), large = false)
            is MusicState.Playing -> CardPlayer(state.track)
        }
    }
}

@Composable
private fun CardPlayer(track: NowPlaying) {
    val art = rememberArt(track)
    Box(Modifier.fillMaxSize()) {
        // The album art fills the whole card, faded under a dark gradient.
        if (art != null) {
            Image(art, null, Modifier.matchParentSize().graphicsLayer { alpha = 0.55f },
                contentScale = ContentScale.Crop)
        }
        Box(
            Modifier.matchParentSize().background(
                Brush.verticalGradient(
                    0f to Color.Black.copy(alpha = 0.55f),
                    0.4f to Color.Black.copy(alpha = 0.25f),
                    1f to Color.Black.copy(alpha = 0.8f),
                )
            )
        )
        BoxWithConstraints(Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 16.dp)) {
            val button = minOf(maxHeight * 0.2f, 64.dp)
            val roomy = maxHeight > 260.dp
            Column(
                Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceEvenly,
            ) {
                TrackText(track, 20.sp, 14.sp, TextAlign.Center)
                Controls(track.isPlaying, button)
                if (track.durationMs > 0) Progress(track)
                if (roomy) SessionActions(track, 20.dp)
                SourceButton(track)
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Shared pieces
// ---------------------------------------------------------------------------------------------

@Composable
private fun rememberArt(track: NowPlaying): ImageBitmap? =
    remember(track.art) { track.art?.asImageBitmap() }

/** The album art's average colour, darkened so white text stays readable on it. */
private fun averageColor(art: Bitmap): Color {
    val px = Bitmap.createScaledBitmap(art.copy(Bitmap.Config.ARGB_8888, false), 1, 1, true).getPixel(0, 0)
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(px, hsv)
    hsv[1] = (hsv[1] * 1.2f).coerceAtMost(0.85f)
    hsv[2] = hsv[2].coerceIn(0.25f, 0.55f)
    return Color(android.graphics.Color.HSVToColor(hsv))
}

/** Black at the top fading into the art's colour at the bottom, with a soft blurred copy of the art. */
@Composable
private fun BlurredBackdrop(art: ImageBitmap?, modifier: Modifier) {
    val tone = remember(art) {
        art?.let { runCatching { averageColor(it.asAndroidBitmap()) }.getOrNull() } ?: Color(0xFF1C1C1C)
    }
    Box(modifier.background(Color.Black)) {
        if (art != null) {
            Image(
                art, contentDescription = null, contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().blur(90.dp).graphicsLayer { alpha = 0.35f },
            )
        }
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    0f to Color.Black.copy(alpha = 0.85f),
                    0.45f to Color.Black.copy(alpha = 0.35f),
                    1f to tone.copy(alpha = 0.85f),
                )
            )
        )
    }
}

/** The app's own extra buttons (like, shuffle, repeat, dislike…), drawn with the app's icons. */
@Composable
private fun SessionActions(track: NowPlaying, iconSize: Dp, leading: (@Composable () -> Unit)? = null) {
    if (track.customActions.isEmpty() && leading == null) return
    val context = LocalContext.current
    Row(
        Modifier.widthIn(max = 420.dp).fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        leading?.invoke()
        track.customActions.take(5).forEach { action ->
            val icon = remember(track.packageName, action.iconRes) {
                loadForeignIcon(context, track.packageName, action.iconRes)
            }
            Box(
                Modifier
                    .size(iconSize + 20.dp)
                    .clip(CircleShape)
                    .clickable(onClickLabel = action.name) { MediaRepository.sendCustomAction(action.id) },
                contentAlignment = Alignment.Center,
            ) {
                if (icon != null) {
                    Image(
                        icon, action.name, Modifier.size(iconSize),
                        colorFilter = ColorFilter.tint(Color.White.copy(alpha = 0.85f)),
                    )
                } else {
                    Text(action.name.take(1), color = Color.White.copy(alpha = 0.85f), fontSize = 16.sp)
                }
            }
        }
    }
}

/** Icons for custom actions live in the other app's resources. */
private fun loadForeignIcon(context: Context, packageName: String, resId: Int): ImageBitmap? =
    if (resId == 0) null else runCatching {
        val res = context.packageManager.getResourcesForApplication(packageName)
        res.getDrawable(resId, null).toBitmap(96, 96).asImageBitmap()
    }.getOrNull()

/** Volume button on the left, "▲ YOUTUBE MUSIC" (opens the app) in the middle. */
@Composable
private fun BottomBar(track: NowPlaying) {
    Box(Modifier.widthIn(max = 560.dp).fillMaxWidth()) {
        Box(Modifier.align(Alignment.CenterStart)) { VolumeButton() }
        Box(Modifier.align(Alignment.Center)) { SourceButton(track) }
    }
}

/** Shows the system volume panel for media. */
@Composable
private fun VolumeButton() {
    val context = LocalContext.current
    Box(
        Modifier
            .size(44.dp)
            .clip(CircleShape)
            .clickable(onClickLabel = "Volume") {
                context.getSystemService(AudioManager::class.java)?.adjustStreamVolume(
                    AudioManager.STREAM_MUSIC, AudioManager.ADJUST_SAME, AudioManager.FLAG_SHOW_UI,
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(20.dp)) { drawSpeaker(Color.White.copy(alpha = 0.6f)) }
    }
}

/** "▲ YOUTUBE MUSIC"; tap to open the app that's playing. */
@Composable
private fun SourceButton(track: NowPlaying) {
    val context = LocalContext.current
    Box(
        Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable { openApp(context, track.packageName) }
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        SourceLabel(track, prefix = "▲  ")
    }
}

private fun DrawScope.drawSpeaker(color: Color) {
    val w = size.width
    val h = size.height
    val body = Path().apply {
        moveTo(0f, h * 0.35f); lineTo(w * 0.28f, h * 0.35f); lineTo(w * 0.6f, h * 0.08f)
        lineTo(w * 0.6f, h * 0.92f); lineTo(w * 0.28f, h * 0.65f); lineTo(0f, h * 0.65f); close()
    }
    drawPath(body, color)
    drawArc(color, -45f, 90f, false, Offset(w * 0.5f, h * 0.25f), Size(w * 0.45f, h * 0.5f),
        style = Stroke(width = w * 0.08f))
}

/** Album art; tapping it opens the app that's playing. */
@Composable
private fun ArtTile(art: ImageBitmap?, track: NowPlaying, size: Dp, corner: Dp) {
    val context = LocalContext.current
    Box(
        Modifier
            .size(size)
            .clip(RoundedCornerShape(corner))
            .background(Color(0xFF2A2A2A))
            .clickable(onClickLabel = "Open app") { openApp(context, track.packageName) },
        contentAlignment = Alignment.Center,
    ) {
        if (art != null) {
            Image(art, "Album art", Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        } else {
            Canvas(Modifier.size(size * 0.35f)) { drawNote(Color.White.copy(alpha = 0.5f)) }
        }
    }
}

private fun openApp(context: Context, packageName: String) {
    context.packageManager.getLaunchIntentForPackage(packageName)
        ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        ?.let(context::startActivity)
}

@Composable
private fun TrackText(track: NowPlaying, titleSize: TextUnit, artistSize: TextUnit, align: TextAlign) {
    Column(
        Modifier.widthIn(max = 640.dp),
        horizontalAlignment = if (align == TextAlign.Center) Alignment.CenterHorizontally else Alignment.Start,
    ) {
        Text(
            track.title.ifBlank { "Unknown title" }, color = Color.White,
            fontSize = titleSize, lineHeight = titleSize * 1.15f, fontWeight = FontWeight.SemiBold,
            textAlign = align, maxLines = 2, overflow = TextOverflow.Ellipsis,
        )
        if (track.artist.isNotBlank()) {
            Text(
                track.artist, color = Secondary, fontSize = artistSize, textAlign = align,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** "YOUTUBE MUSIC": the name of the app that's playing. */
@Composable
private fun SourceLabel(track: NowPlaying, prefix: String = "") {
    val context = LocalContext.current
    val label = remember(track.packageName) {
        runCatching {
            val pm = context.packageManager
            pm.getApplicationLabel(pm.getApplicationInfo(track.packageName, 0)).toString()
        }.getOrNull()
    } ?: return
    Text(
        prefix + label.uppercase(), color = Color.White.copy(alpha = 0.45f), fontSize = 12.sp,
        letterSpacing = 2.sp, maxLines = 1,
    )
}

@Composable
private fun Progress(track: NowPlaying) {
    val position by produceState(track.positionAt(), track) {
        while (true) {
            value = track.positionAt()
            if (!track.isPlaying) break
            delay(500)
        }
    }
    val fraction = (position.toFloat() / track.durationMs).coerceIn(0f, 1f)
    Column(Modifier.widthIn(max = 720.dp)) {
        Box(
            Modifier.fillMaxWidth().height(20.dp).pointerInput(track.canSeek, track.durationMs) {
                if (!track.canSeek) return@pointerInput
                detectTapGestures { offset ->
                    MediaRepository.seekTo((offset.x / size.width * track.durationMs).toLong())
                }
            },
            contentAlignment = Alignment.CenterStart,
        ) {
            Box(Modifier.fillMaxWidth().height(4.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.25f)))
            Box(Modifier.fillMaxWidth(fraction).height(4.dp).clip(CircleShape).background(Color.White))
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(formatTime(position), color = Secondary, fontSize = 13.sp)
            Text("-" + formatTime(track.durationMs - position), color = Secondary, fontSize = 13.sp)
        }
    }
}

private fun formatTime(ms: Long): String {
    val total = (ms / 1000).coerceAtLeast(0)
    val h = total / 3600
    val m = total % 3600 / 60
    val s = total % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}

@Composable
private fun NothingPlaying(modifier: Modifier, large: Boolean) {
    Column(
        modifier,
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Canvas(Modifier.size(if (large) 72.dp else 44.dp)) { drawNote(Color.White.copy(alpha = 0.35f)) }
        Text("Nothing playing", color = Secondary, fontSize = if (large) 24.sp else 18.sp)
        Text("Play something in any music app", color = Color.White.copy(alpha = 0.4f),
            fontSize = if (large) 16.sp else 13.sp, textAlign = TextAlign.Center)
    }
}

@Composable
private fun AccessPrompt(modifier: Modifier) {
    val context = LocalContext.current
    Column(
        modifier,
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("Show what's playing", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
        Text(
            "Android only lets apps see music from other apps with notification access. " +
                "StandBy doesn't read your notifications.",
            color = Secondary, fontSize = 15.sp, textAlign = TextAlign.Center,
        )
        Button(onClick = {
            context.startActivity(
                Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }) { Text("Allow notification access") }
    }
}

private enum class Glyph { Previous, Play, Pause, Next }

/** Previous / play-pause / next as bare white glyphs; [size] is the play button's touch size. */
@Composable
private fun Controls(isPlaying: Boolean, size: Dp) {
    Row(
        Modifier.widthIn(max = 420.dp).fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ControlButton(Glyph.Previous, "Previous", size * 0.8f, glyphScale = 0.5f) { MediaRepository.previous() }
        ControlButton(
            if (isPlaying) Glyph.Pause else Glyph.Play,
            if (isPlaying) "Pause" else "Play", size, glyphScale = 0.55f,
        ) { MediaRepository.togglePlayPause() }
        ControlButton(Glyph.Next, "Next", size * 0.8f, glyphScale = 0.5f) { MediaRepository.next() }
    }
}

@Composable
private fun ControlButton(glyph: Glyph, label: String, size: Dp, glyphScale: Float, onClick: () -> Unit) {
    Box(
        Modifier.size(size).clip(CircleShape).clickable(onClickLabel = label, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(size * glyphScale)) { drawGlyph(glyph, Color.White) }
    }
}

private fun DrawScope.drawGlyph(glyph: Glyph, color: Color) {
    val w = size.width
    val h = size.height
    fun triangle(left: Float, right: Float, top: Float = 0f, bottom: Float = h) = Path().apply {
        moveTo(left, top); lineTo(right, (top + bottom) / 2f); lineTo(left, bottom); close()
    }
    when (glyph) {
        Glyph.Play -> drawPath(triangle(w * 0.15f, w * 0.95f), color)
        Glyph.Pause -> {
            val bar = Size(w * 0.26f, h)
            val radius = CornerRadius(w * 0.05f)
            drawRoundRect(color, Offset(w * 0.14f, 0f), bar, radius)
            drawRoundRect(color, Offset(w * 0.6f, 0f), bar, radius)
        }
        // Two overlapping triangles (fast-forward style), vertically centred at 70% height.
        Glyph.Next -> {
            val top = h * 0.15f
            val bottom = h * 0.85f
            drawPath(triangle(0f, w * 0.5f, top, bottom), color)
            drawPath(triangle(w * 0.5f, w, top, bottom), color)
        }
        Glyph.Previous -> scale(-1f, 1f) { drawGlyph(Glyph.Next, color) }
    }
}

private fun DrawScope.drawNote(color: Color) {
    val w = size.width
    val h = size.height
    drawCircle(color, w * 0.2f, Offset(w * 0.3f, h * 0.78f))
    drawRect(color, Offset(w * 0.42f, h * 0.1f), Size(w * 0.1f, h * 0.68f))
    drawRect(color, Offset(w * 0.42f, h * 0.1f), Size(w * 0.4f, h * 0.12f))
}
