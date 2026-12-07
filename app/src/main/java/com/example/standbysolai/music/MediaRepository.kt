package com.example.standbysolai.music

import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.service.notification.NotificationListenerService
import androidx.core.app.NotificationManagerCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Exists only so the user can grant "notification access", which is what Android requires
 * before an app may read other apps' media sessions. It doesn't read notifications.
 */
class MediaListenerService : NotificationListenerService()

/** An app-specific button the session offers (YouTube Music: like, shuffle, repeat, dislike…). */
data class SessionAction(val id: String, val name: String, val iconRes: Int)

data class NowPlaying(
    val packageName: String,
    val customActions: List<SessionAction>,
    val title: String,
    val artist: String,
    val art: Bitmap?,
    val isPlaying: Boolean,
    val canSeek: Boolean,
    val durationMs: Long,
    private val positionMs: Long,
    private val positionTimestamp: Long,
    private val speed: Float,
) {
    /** Playback position extrapolated from the last report, like the system media player does. */
    fun positionAt(elapsedRealtime: Long = SystemClock.elapsedRealtime()): Long {
        val p = if (isPlaying) positionMs + ((elapsedRealtime - positionTimestamp) * speed).toLong()
        else positionMs
        return if (durationMs > 0) p.coerceIn(0, durationMs) else p.coerceAtLeast(0)
    }
}

/** Follows whichever media session on the phone is playing (or was last active). */
object MediaRepository {
    private val _nowPlaying = MutableStateFlow<NowPlaying?>(null)
    val nowPlaying: StateFlow<NowPlaying?> = _nowPlaying.asStateFlow()

    private val main = Handler(Looper.getMainLooper())
    private var manager: MediaSessionManager? = null
    private var listenerComponent: ComponentName? = null
    private var controller: MediaController? = null
    private var users = 0

    private val controllerCallback = object : MediaController.Callback() {
        override fun onMetadataChanged(metadata: MediaMetadata?) = publish()
        override fun onPlaybackStateChanged(state: PlaybackState?) {
            // If this one paused, another app might have started playing.
            if (state?.state == PlaybackState.STATE_PLAYING) publish() else refresh()
        }
        override fun onSessionDestroyed() = refresh()
    }

    private val sessionsListener =
        MediaSessionManager.OnActiveSessionsChangedListener { pick(it.orEmpty()) }

    fun hasAccess(context: Context): Boolean =
        NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)

    /** Start tracking. Returns false (and needs no [stop]) if access isn't granted. */
    fun start(context: Context): Boolean {
        val app = context.applicationContext
        if (!hasAccess(app)) return false
        if (users++ > 0) return true
        val mgr = app.getSystemService(MediaSessionManager::class.java)
        val component = ComponentName(app, MediaListenerService::class.java)
        return try {
            mgr.addOnActiveSessionsChangedListener(sessionsListener, component, main)
            manager = mgr
            listenerComponent = component
            pick(mgr.getActiveSessions(component))
            true
        } catch (_: SecurityException) {
            users--
            false
        }
    }

    fun stop() {
        if (users == 0 || --users > 0) return
        manager?.removeOnActiveSessionsChangedListener(sessionsListener)
        controller?.unregisterCallback(controllerCallback)
        manager = null
        listenerComponent = null
        controller = null
        _nowPlaying.value = null
    }

    fun togglePlayPause() {
        val c = controller ?: return
        if (c.playbackState?.state == PlaybackState.STATE_PLAYING) c.transportControls.pause()
        else c.transportControls.play()
    }

    fun next() { controller?.transportControls?.skipToNext() }
    fun previous() { controller?.transportControls?.skipToPrevious() }
    fun seekTo(ms: Long) { controller?.transportControls?.seekTo(ms) }

    fun sendCustomAction(id: String) {
        val c = controller ?: return
        val action = c.playbackState?.customActions?.firstOrNull { it.action == id } ?: return
        c.transportControls.sendCustomAction(action, action.extras)
    }

    private fun refresh() {
        val mgr = manager ?: return
        val component = listenerComponent ?: return
        try {
            pick(mgr.getActiveSessions(component))
        } catch (_: SecurityException) {
            // Access was revoked while running.
        }
    }

    private fun pick(sessions: List<MediaController>) {
        val current = controller
        val best = sessions.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING }
            ?: current?.takeIf { c -> sessions.any { it.sessionToken == c.sessionToken } }
            ?: sessions.firstOrNull()
        if (best?.sessionToken != current?.sessionToken) {
            current?.unregisterCallback(controllerCallback)
            controller = best
            best?.registerCallback(controllerCallback, main)
        }
        publish()
    }

    private fun publish() {
        val c = controller
        val md = c?.metadata
        if (c == null || md == null) {
            _nowPlaying.value = null
            return
        }
        val state = c.playbackState
        _nowPlaying.value = NowPlaying(
            packageName = c.packageName,
            customActions = state?.customActions.orEmpty().map {
                SessionAction(it.action, it.name.toString(), it.icon)
            },
            title = md.getString(MediaMetadata.METADATA_KEY_TITLE)
                ?: md.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE).orEmpty(),
            artist = md.getString(MediaMetadata.METADATA_KEY_ARTIST)
                ?: md.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)
                ?: md.getString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE).orEmpty(),
            art = md.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
                ?: md.getBitmap(MediaMetadata.METADATA_KEY_ART)
                ?: md.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON),
            isPlaying = state?.state == PlaybackState.STATE_PLAYING,
            canSeek = (state?.actions ?: 0L) and PlaybackState.ACTION_SEEK_TO != 0L,
            durationMs = md.getLong(MediaMetadata.METADATA_KEY_DURATION),
            positionMs = state?.position ?: 0L,
            positionTimestamp = state?.lastPositionUpdateTime ?: SystemClock.elapsedRealtime(),
            speed = state?.playbackSpeed?.takeIf { it > 0f } ?: 1f,
        )
    }
}
