package mx.isla.tv

import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSession
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import android.service.notification.NotificationListenerService
import android.view.KeyEvent

// Access to active sessions is granted through this component. Isla does not read notifications.
class MediaAccessService : NotificationListenerService()

internal enum class MediaCommand(val label: String) {
    PREVIOUS("Anterior"), PLAY("Reproducir"), PAUSE("Pausar"), NEXT("Siguiente"),
}

internal data class NowPlaying(
    val token: MediaSession.Token,
    val source: String,
    val title: String?,
    val artist: String?,
    val artwork: Bitmap?,
    val playing: Boolean,
    val commands: List<MediaCommand>,
)

internal data class MediaStatus(
    val accessGranted: Boolean = false,
    val audioActive: Boolean = false,
    val session: NowPlaying? = null,
)

internal class MediaMonitor(context: Context, private val onUpdate: (MediaStatus) -> Unit) {
    private val component = ComponentName(context, MediaAccessService::class.java)
    private val notificationManager = context.getSystemService(NotificationManager::class.java)
    private val audioManager = context.getSystemService(AudioManager::class.java)
    private val sessions = context.getSystemService(MediaSessionManager::class.java)
    private val packages = context.packageManager
    private val main = Handler(Looper.getMainLooper())
    private val sourceNames = mutableMapOf<String, String>()
    private val callbacks = mutableMapOf<MediaSession.Token, MediaController.Callback>()
    private var controllers = emptyList<MediaController>()
    private var observing = false
    private var status = MediaStatus()
    private val listener = MediaSessionManager.OnActiveSessionsChangedListener {
        if (observing) updateControllers(it.orEmpty())
    }

    fun sample() {
        val access = notificationManager.isNotificationListenerAccessGranted(component)
        val audio = audioManager.isMusicActive
        val audioChanged = status.audioActive != audio
        val accessChanged = status.accessGranted != access
        status = status.copy(accessGranted = access, audioActive = audio)

        if (!access && observing) stop()
        if (access && !observing) {
            try {
                sessions.addOnActiveSessionsChangedListener(listener, component, main)
                observing = true
                updateControllers(sessions.getActiveSessions(component))
            } catch (_: SecurityException) {
                status = status.copy(accessGranted = false)
                stop()
            }
        } else if (audioChanged || accessChanged) {
            updateStatus()
        }
    }

    fun stop() {
        if (observing) sessions.removeOnActiveSessionsChangedListener(listener)
        observing = false
        updateControllers(emptyList())
    }

    fun send(token: MediaSession.Token, command: MediaCommand) {
        if (!notificationManager.isNotificationListenerAccessGranted(component)) {
            sample()
            return
        }
        val controller = controllers.firstOrNull { it.sessionToken == token } ?: return
        val state = controller.playbackState ?: return
        if (command !in state.commands()) return
        try {
            val transport = controller.transportControls
            when (command) {
                MediaCommand.PREVIOUS -> transport.skipToPrevious()
                MediaCommand.NEXT -> transport.skipToNext()
                MediaCommand.PLAY -> {
                    if (state.supports(PlaybackState.ACTION_PLAY)) transport.play()
                    else controller.togglePlayback()
                }
                MediaCommand.PAUSE -> {
                    if (state.supports(PlaybackState.ACTION_PAUSE)) transport.pause()
                    else controller.togglePlayback()
                }
            }
        } catch (_: SecurityException) {
            sample()
        }
    }

    private fun updateControllers(active: List<MediaController>) {
        val activeTokens = active.mapTo(mutableSetOf()) { it.sessionToken }
        controllers.filter { it.sessionToken !in activeTokens }.forEach {
            callbacks.remove(it.sessionToken)?.let(it::unregisterCallback)
        }
        val existing = controllers.associateBy { it.sessionToken }
        controllers = active.distinctBy { it.sessionToken }.map { controller ->
            existing[controller.sessionToken] ?: controller.also { new ->
                val token = new.sessionToken
                val callback = object : MediaController.Callback() {
                    override fun onPlaybackStateChanged(state: PlaybackState?) = updateStatus()
                    override fun onMetadataChanged(metadata: MediaMetadata?) = updateStatus()
                    override fun onSessionDestroyed() {
                        updateControllers(controllers.filter { it.sessionToken != token })
                    }
                }
                callbacks[token] = callback
                new.registerCallback(callback, main)
            }
        }
        updateStatus()
    }

    private fun updateStatus() {
        val available = controllers.mapNotNull { controller ->
            controller.playbackState?.let { controller to it }
        }
        val playing = available.filter { (_, state) -> state.isPlaying }
        val selected = playing.firstOrNull { (controller, _) -> controller.packageName == SPOTIFY }
            ?: playing.firstOrNull()
            ?: available.firstOrNull { (_, state) ->
                !status.audioActive && state.state == PlaybackState.STATE_PAUSED
            }
        val session = selected?.let { (controller, state) ->
            val metadata = controller.metadata
            NowPlaying(
                token = controller.sessionToken,
                source = sourceNames.getOrPut(controller.packageName) {
                    labelFor(controller.packageName)
                },
                title = metadata?.getString(MediaMetadata.METADATA_KEY_TITLE).nonBlank()
                    ?: metadata?.description?.title?.toString().nonBlank(),
                artist = metadata?.getString(MediaMetadata.METADATA_KEY_ARTIST).nonBlank()
                    ?: metadata?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST).nonBlank()
                    ?: metadata?.description?.subtitle?.toString().nonBlank(),
                artwork = metadata?.description?.iconBitmap,
                playing = state.isPlaying,
                commands = state.commands(),
            )
        }
        status = status.copy(session = session)
        onUpdate(status)
    }

    private fun labelFor(packageName: String): String = when (packageName) {
        SPOTIFY -> "Spotify"
        else -> try {
            packages.getApplicationInfo(packageName, 0).loadLabel(packages).toString()
        } catch (_: PackageManager.NameNotFoundException) {
            "Multimedia"
        }
    }
}

private const val SPOTIFY = "com.spotify.tv.android"

private fun String?.nonBlank(): String? = this?.trim()?.takeIf(String::isNotEmpty)

private val PlaybackState.isPlaying: Boolean
    get() = state == PlaybackState.STATE_PLAYING || state == PlaybackState.STATE_FAST_FORWARDING ||
        state == PlaybackState.STATE_REWINDING

private fun PlaybackState.supports(action: Long): Boolean = actions and action != 0L

private fun PlaybackState.commands(): List<MediaCommand> = buildList {
    if (supports(PlaybackState.ACTION_SKIP_TO_PREVIOUS)) add(MediaCommand.PREVIOUS)
    if (isPlaying) {
        if (supports(PlaybackState.ACTION_PAUSE or PlaybackState.ACTION_PLAY_PAUSE)) add(MediaCommand.PAUSE)
    } else if (supports(PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PLAY_PAUSE)) {
        add(MediaCommand.PLAY)
    }
    if (supports(PlaybackState.ACTION_SKIP_TO_NEXT)) add(MediaCommand.NEXT)
}

private fun MediaController.togglePlayback() {
    dispatchMediaButtonEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE))
    dispatchMediaButtonEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE))
}
