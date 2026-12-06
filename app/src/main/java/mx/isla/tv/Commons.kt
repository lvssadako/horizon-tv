package mx.isla.tv

import android.content.Context
import android.graphics.ImageDecoder
import android.graphics.drawable.AnimatedImageDrawable
import android.net.Uri
import android.util.AtomicFile
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import org.json.JSONObject

internal data class WallpaperItem(val title: String, val url: String, val page: String, val source: String, val animated: Boolean = true, val video: Boolean = false, val thumbnail: String? = null) {
    override fun toString() = "$title · ${if (video) "Video" else if (animated) "GIF" else "Imagen"} · $source"
}

internal fun searchWiki(term: String, sonic: Boolean, onlyAnimated: Boolean): List<WallpaperItem> {
    val host = if (sonic) "sonic.fandom.com" else "commons.wikimedia.org"
    val api = Uri.parse(if (sonic) "https://$host/api.php" else "https://$host/w/api.php").buildUpon()
    for ((key, value) in mapOf("action" to "query", "format" to "json", "formatversion" to "2",
        "generator" to "search", "gsrnamespace" to "6", "gsrlimit" to "30",
        "gsrsearch" to (if (sonic) "$term gif" else "$term filew:3840 fileh:2160 ${if (onlyAnimated) "filemime:image/gif" else "filetype:bitmap"}"), "prop" to "imageinfo", "iiprop" to "url|size|mime", "iiurlwidth" to "320")) {
        api.appendQueryParameter(key, value)
    }
    val json = JSONObject(fetch(api.toString(), 1_000_000).toString(Charsets.UTF_8))
    check(!json.has("error"))
    val pages = json.optJSONObject("query")?.optJSONArray("pages") ?: return emptyList()
    return (0 until pages.length()).map { pages.getJSONObject(it) }.sortedBy { it.optInt("index") }
        .mapNotNull { page ->
            val info = page.optJSONArray("imageinfo")?.optJSONObject(0) ?: return@mapNotNull null
            val url = info.getString("url")
            val mime = info.optString("mime")
            if (!isTv4K(info.optInt("width"), info.optInt("height"))) return@mapNotNull null
            if (mime !in setOf("image/jpeg", "image/png", "image/gif") || ((onlyAnimated || sonic) && mime != "image/gif") || info.optLong("size") !in 1..MAX_BYTES.toLong()
                || !url.startsWith(if (sonic) "https://static.wikia.nocookie.net/sonic/" else "https://upload.wikimedia.org/")) return@mapNotNull null
            if (sonic && info.optDouble("duration", 0.0) <= 0) return@mapNotNull null
            WallpaperItem(page.getString("title").removePrefix("File:"), url, info.getString("descriptionurl"),
                if (sonic) "Sonic Wiki Zone" else "Wikimedia Commons", mime == "image/gif",
                thumbnail = info.optString("thumburl").takeIf { it.startsWith("https://") })
        }
}

internal fun isTv4K(width: Int, height: Int) = width == 3840 && height == 2160

internal const val MAX_BYTES = 32 * 1024 * 1024

internal fun fetch(url: String, limit: Int): ByteArray {
    val connection = URL(url).openConnection() as HttpURLConnection
    try {
        connection.connectTimeout = 7000
        connection.readTimeout = 10000
        connection.setRequestProperty("User-Agent", "IslaTV/1.0 (personal Android TV wallpaper picker)")
        return connection.inputStream.use { input ->
            val out = java.io.ByteArrayOutputStream()
            val buffer = ByteArray(16384)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                require(out.size() + count <= limit)
                out.write(buffer, 0, count)
            }
            out.toByteArray()
        }
    } finally { connection.disconnect() }
}

internal fun downloadWallpaper(item: WallpaperItem) = fetch(item.url, MAX_BYTES)

internal fun decodeWallpaper(bytes: ByteArray, require4K: Boolean = true, requireAnimation: Boolean = false,
    preview: Boolean = false): android.graphics.drawable.Drawable {
    val source = ImageDecoder.createSource(java.nio.ByteBuffer.wrap(bytes))
    return ImageDecoder.decodeDrawable(source) { decoder, info, _ ->
        if (require4K) require(isTv4K(info.size.width, info.size.height))
        require(!requireAnimation || info.isAnimated)
        if (preview || !isTv4K(info.size.width, info.size.height)) {
            val scale = maxOf(1.0, info.size.width / 1280.0, info.size.height / 720.0)
            decoder.setTargetSize((info.size.width / scale).toInt().coerceAtLeast(1),
                (info.size.height / scale).toInt().coerceAtLeast(1))
        }
    }.also { if (it is AnimatedImageDrawable) it.repeatCount = AnimatedImageDrawable.REPEAT_INFINITE }
}

internal fun Context.onlineWallpaper() = AtomicFile(File(filesDir, "online-wallpaper.gif"))
