package mx.isla.tv

import android.content.Context
import android.media.MediaPlayer
import android.graphics.SurfaceTexture
import android.view.TextureView
import android.view.Surface
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.text.Html
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.currentCoroutineContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

private fun plain(value: String) = Html.fromHtml(value, Html.FROM_HTML_MODE_LEGACY).toString()

internal fun motionBackgrounds(term: String): List<WallpaperItem> {
    val base = "https://motionbgs.com"
    val html = fetch("$base/search?q=${Uri.encode(term)}", 2_000_000).toString(Charsets.UTF_8)
    val cards = Regex("""<a title="[^"]*" href=(/[a-z0-9-]+)>\s*<figure>(.*?)</a>""", RegexOption.DOT_MATCHES_ALL)
    return cards.findAll(html).mapNotNull { card ->
        val body = card.groupValues[2]
        if (!body.contains(Regex("""class=frm>\s*4K\s*<"""))) return@mapNotNull null
        val media = Regex("""/media/(\d+)/""").find(body) ?: return@mapNotNull null
        val title = Regex("""class=ttl>([^<]+)<""").find(body) ?: return@mapNotNull null
        WallpaperItem(plain(title.groupValues[1]), "$base/dl/4k/${media.groupValues[1]}/",
            base + card.groupValues[1], "MotionBGS", video = true,
            thumbnail = Regex("""src=(/i/c/364x205/[^ >]+\.jpg)""").find(body)?.groupValues?.get(1)?.let { base + it })
    }.take(16).toList()
}

internal fun desktopHut(term: String): List<WallpaperItem> {
    val base = "https://www.desktophut.com"
    val html = fetch("$base/search/${Uri.encode(term)}", 3_000_000).toString(Charsets.UTF_8)
    val cards = Regex("""<a href="(/[a-zA-Z0-9_-]+)" class="wallpaper-card"[^>]*>(.*?)</a>""", RegexOption.DOT_MATCHES_ALL)
    return cards.findAll(html).mapNotNull { card ->
        val body = card.groupValues[2]
        if (!body.contains("""class="badge-res">3840x2160<""")) return@mapNotNull null
        val title = Regex("""class="card-title">([^<]+)<""").find(body) ?: return@mapNotNull null
        val page = base + card.groupValues[1]
        WallpaperItem(plain(title.groupValues[1]), page, page, "DesktopHut", video = true,
            thumbnail = Regex("""<img\s+src="(https://www\.desktophut\.com/images/[^"]+)"""").find(body)?.groupValues?.get(1))
    }.take(16).toList()
}

internal fun Context.activeVideo() = File(filesDir, "active-video.mp4")

internal suspend fun downloadVideo(context: Context, item: WallpaperItem): File {
    val url = if (item.source == "DesktopHut") {
        val page = fetch(item.page, 2_000_000).toString(Charsets.UTF_8)
        val link = Regex("""<a\s+href="(https://media\.desktophut\.com/files/[^"]+\.mp4)"\s+download=""").find(page)
        requireNotNull(link).groupValues[1]
    } else item.url
    val file = File.createTempFile("video-", ".mp4", context.cacheDir)
    try {
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 12_000
            connection.readTimeout = 20_000
            val limit = 160L * 1024 * 1024
            require(connection.contentLengthLong <= limit)
            connection.inputStream.use { input ->
                file.outputStream().use { out ->
                    val buffer = ByteArray(65536)
                    var length = 0L
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val count = input.read(buffer)
                        if (count < 0) break
                        length += count
                        require(length <= limit)
                        out.write(buffer, 0, count)
                    }
                }
            }
        } finally { connection.disconnect() }
        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(file.absolutePath)
            val track = (0 until extractor.trackCount).map(extractor::getTrackFormat)
                .first { it.getString(MediaFormat.KEY_MIME)?.startsWith("video/") == true }
            require(isTv4K(track.getInteger(MediaFormat.KEY_WIDTH), track.getInteger(MediaFormat.KEY_HEIGHT)))
            require(!track.containsKey(MediaFormat.KEY_ROTATION) || track.getInteger(MediaFormat.KEY_ROTATION) % 180 == 0)
        } finally { extractor.release() }
        return file
    } catch (e: Throwable) { file.delete(); throw e }
}

internal class WallpaperPlayer(context: Context) : TextureView(context), TextureView.SurfaceTextureListener {
    var onWallpaperTone: ((androidx.compose.ui.graphics.Color) -> Unit)? = null
    private var player: MediaPlayer? = null
    private var source: File? = null
    private var ready: () -> Unit = {}
    private var failed: () -> Unit = {}

    init { surfaceTextureListener = this }

    fun playWallpaper(file: File, ready: () -> Unit = {}, failed: () -> Unit = {}) {
        stopPlayback()
        source = file
        this.ready = ready
        this.failed = failed
        surfaceTexture?.let(::prepare)
    }

    private fun prepare(texture: SurfaceTexture) {
        val file = source ?: return
        releasePlayer()
        val mp = MediaPlayer()
        player = mp
        try {
            mp.setVolume(0f, 0f)
            mp.isLooping = true
            val surface = Surface(texture)
            try { mp.setSurface(surface) } finally { surface.release() }
            mp.setDataSource(file.absolutePath)
            mp.setOnPreparedListener { if (player === it) it.start() }
            mp.setOnInfoListener { _, what, _ ->
                if (player === mp && what == MediaPlayer.MEDIA_INFO_VIDEO_RENDERING_START) ready()
                false
            }
            mp.setOnErrorListener { _, _, _ ->
                if (player === mp) { releasePlayer(); failed() }
                true
            }
            mp.prepareAsync()
        } catch (_: Exception) { releasePlayer(); failed() }
    }

    private fun releasePlayer() {
        val previous = player
        player = null
        previous?.release()
    }

    fun stopPlayback() { source = null; releasePlayer() }

    override fun onSurfaceTextureAvailable(texture: SurfaceTexture, width: Int, height: Int) = prepare(texture)
    override fun onSurfaceTextureDestroyed(texture: SurfaceTexture): Boolean { releasePlayer(); return true }
    override fun onSurfaceTextureSizeChanged(texture: SurfaceTexture, width: Int, height: Int) {}
    override fun onSurfaceTextureUpdated(texture: SurfaceTexture) {
        val callback = onWallpaperTone ?: return
        onWallpaperTone = null
        val frame = getBitmap(48, 27) ?: return
        try { backgroundTone(frame)?.let(callback) } finally { frame.recycle() }
    }
}
