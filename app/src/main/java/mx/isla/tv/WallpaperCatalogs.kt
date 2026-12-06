package mx.isla.tv

import android.net.Uri
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import org.json.JSONArray
import org.json.JSONObject
import java.io.FileNotFoundException
import java.util.Locale

private fun gifCities(term: String): List<WallpaperItem> {
    val url = Uri.parse("https://gifcities.archive.org/api/v1/gifsearch").buildUpon()
        .appendQueryParameter("q", term).appendQueryParameter("limit", "18").build()
    val hits = JSONArray(fetch(url.toString(), 512_000).toString(Charsets.UTF_8))
    return (0 until hits.length()).mapNotNull { index ->
        val hit = hits.getJSONObject(index)
        if (!isTv4K(hit.optInt("width"), hit.optInt("height"))) return@mapNotNull null
        val path = hit.optString("gif")
        val stamp = path.substringBefore('/')
        if (!stamp.matches(Regex("[0-9]{14}"))) return@mapNotNull null
        val original = path.substringAfter('/')
        val title = Uri.parse(original).lastPathSegment ?: hit.optString("url_text")
        WallpaperItem(title, "https://web.archive.org/web/${stamp}im_/$original",
            hit.optString("page").ifBlank { "https://web.archive.org/web/$path" }, "GifCities")
    }
}

private fun wallhaven(term: String): List<WallpaperItem> {
    val url = Uri.parse("https://wallhaven.cc/api/v1/search").buildUpon()
        .appendQueryParameter("q", term).appendQueryParameter("resolutions", "3840x2160")
        .appendQueryParameter("purity", "100").appendQueryParameter("categories", "111").build()
    val hits = JSONObject(fetch(url.toString(), 1_000_000).toString(Charsets.UTF_8)).getJSONArray("data")
    return (0 until hits.length()).mapNotNull { i ->
        val hit = hits.getJSONObject(i)
        if (!isTv4K(hit.optInt("dimension_x"), hit.optInt("dimension_y"))
            || hit.optLong("file_size") !in 1..MAX_BYTES.toLong()
            || !hit.optString("path").startsWith("https://w.wallhaven.cc/")) return@mapNotNull null
        WallpaperItem("$term · ${hit.getString("id")}", hit.getString("path"), hit.getString("url"), "Wallhaven", false,
            thumbnail = hit.optJSONObject("thumbs")?.optString("small")?.takeIf { it.startsWith("https://th.wallhaven.cc/") })
    }
}

internal data class CatalogResults(val items: List<WallpaperItem>, val unavailable: List<String>)

internal suspend fun searchCatalogs(term: String, onlyAnimated: Boolean): CatalogResults = coroutineScope {
    val providers = listOf<Pair<String, (String) -> List<WallpaperItem>>>(
        "MotionBGS" to ::motionBackgrounds, "DesktopHut" to ::desktopHut,
        "Sonic Wiki Zone" to { searchWiki(it, true, onlyAnimated) },
        "GifCities" to ::gifCities, "Wikimedia Commons" to { searchWiki(it, false, onlyAnimated) },
    )
    val catalogs = if (onlyAnimated) providers else listOf("Wallhaven" to ::wallhaven) + providers
    val responses = catalogs.map { (name, search) ->
        async(Dispatchers.IO) {
            try { name to search(term) }
            catch (e: CancellationException) { throw e }
            catch (_: Exception) { name to null }
        }
    }.awaitAll()
    val lists = responses.mapNotNull { it.second }
    val merged = (0 until (lists.maxOfOrNull { it.size } ?: 0)).flatMap { i -> lists.mapNotNull { it.getOrNull(i) } }
    CatalogResults(merged.distinctBy { it.url }, responses.filter { it.second == null }.map { it.first })
}
