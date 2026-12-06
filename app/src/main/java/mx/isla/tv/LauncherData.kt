package mx.isla.tv

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.AtomicFile
import androidx.compose.ui.graphics.Color
import androidx.core.graphics.drawable.toBitmap
import java.io.File
import java.text.Collator
import java.util.Locale
import org.json.JSONArray

internal data class TvApp(val component: ComponentName, val label: String, val icon: Bitmap) {
    val id: String get() = component.flattenToString()

    fun launchIntent() = Intent(Intent.ACTION_MAIN)
        .addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER)
        .setComponent(component)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
}

internal fun tvApps(context: Context): List<TvApp> {
    val manager = context.packageManager
    val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER)
    val collator = Collator.getInstance(Locale.forLanguageTag("es"))
    return manager.queryIntentActivities(intent, 0)
        .filter { it.activityInfo.exported && it.activityInfo.packageName != context.packageName }
        .map { result ->
            val activity = result.activityInfo
            TvApp(
                component = ComponentName(activity.packageName, activity.name),
                label = result.loadLabel(manager).toString(),
                icon = result.loadIcon(manager).toBitmap(96, 96),
            )
        }
        .distinctBy(TvApp::id)
        .sortedWith { app, other -> collator.compare(app.label, other.label) }
}

internal enum class Palette(
    val label: String,
    val background: Color,
    val panel: Color,
    val accent: Color,
    val secondary: Color,
) {
    AUTOMATICO("Automático", Color(0xFF181B20), Color(0xFF333941), Color(0xFFE8EDF2), Color(0xFFC1CDDA)),
    LAGO("Lago", Color(0xFF0C2028), Color(0xFF173D46), Color(0xFF80F0C5), Color(0xFFA8DFF0)),
    NOCHE("Noche", Color(0xFF131A34), Color(0xFF232F53), Color(0xFFA6BDFF), Color(0xFFCBD1F4)),
    BRASA("Brasa", Color(0xFF2C191D), Color(0xFF512A30), Color(0xFFFFBD9C), Color(0xFFF4C9BD)),
    IRIS("Iris", Color(0xFF251B33), Color(0xFF3F2A52), Color(0xFFE5B4FA), Color(0xFFD4C5FC)),
    COBALTO("Cobalto", Color(0xFF101E40), Color(0xFF1D3C73), Color(0xFF79CFFF), Color(0xFFB4D8FB)),
    BOSQUE("Bosque", Color(0xFF14241A), Color(0xFF284735), Color(0xFFC4E986), Color(0xFFC9E4B6)),
    ARENA("Arena", Color(0xFF2D2218), Color(0xFF523924), Color(0xFFFFDB89), Color(0xFFFFE3B7)),
    CEREZA("Cereza", Color(0xFF321526), Color(0xFF572038), Color(0xFFFFA8CC), Color(0xFFFFCCDA)),
    GLACIAR("Glaciar", Color(0xFF10292D), Color(0xFF22454F), Color(0xFF9EF4FB), Color(0xFFCBEDF4)),
    CIRUELA("Ciruela", Color(0xFF291938), Color(0xFF49264D), Color(0xFFFFB2EF), Color(0xFFE5C6EB)),
    COBRE("Cobre", Color(0xFF2D1B15), Color(0xFF572E23), Color(0xFFFFAC7B), Color(0xFFFFCFB1)),
    GRAFITO("Grafito", Color(0xFF181B20), Color(0xFF333941), Color(0xFFE8EDF2), Color(0xFFC1CDDA)),
}

internal data class Settings(
    val favorites: List<String> = emptyList(),
    val palette: Palette = Palette.LAGO,
    val largeCards: Boolean = false,
    val timerEndMs: Long = 0,
    val transparentIsland: Boolean = false,
    val animateContours: Boolean = false,
    val accentHue: Int? = null,
)

internal class LauncherData(private val context: Context) {
    private val preferences = context.getSharedPreferences("isla", Context.MODE_PRIVATE)
    private val wallpaper = AtomicFile(File(context.filesDir, "wallpaper.jpg"))

    var redirectHome: Boolean
        get() = preferences.getBoolean("redirectHome", false)
        set(enabled) {
            preferences.edit().putBoolean("redirectHome", enabled).apply()
        }

    fun read(): Settings {
        val storedFavorites = JSONArray(preferences.getString("favorites", "[]") ?: "[]")
        return Settings(
            favorites = List(storedFavorites.length()) { storedFavorites.getString(it) },
            palette = Palette.entries.firstOrNull {
                it.name == preferences.getString("palette", null)
            } ?: Palette.LAGO,
            largeCards = preferences.getBoolean("largeCards", false),
            timerEndMs = preferences.getLong("timerEndMs", 0),
            transparentIsland = preferences.getBoolean("transparentIsland", false),
            animateContours = preferences.getBoolean("animateContours", false),
            accentHue = preferences.getInt("accentHue", -1).takeIf { it in 0..359 },
        )
    }

    fun save(settings: Settings) {
        preferences.edit()
            .putString("favorites", JSONArray(settings.favorites).toString())
            .putString("palette", settings.palette.name)
            .putBoolean("largeCards", settings.largeCards)
            .putLong("timerEndMs", settings.timerEndMs)
            .putBoolean("transparentIsland", settings.transparentIsland)
            .putBoolean("animateContours", settings.animateContours)
            .putInt("accentHue", settings.accentHue ?: -1)
            .apply()
    }

    fun readWallpaper(): Bitmap? = runCatching {
        wallpaper.openRead().use { BitmapFactory.decodeStream(it) }
    }.getOrNull()

    fun saveWallpaper(uri: Uri): Bitmap {
        val resolver = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        require(isTv4K(bounds.outWidth, bounds.outHeight))
        val image = requireNotNull(resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) })
        val stream = wallpaper.startWrite()
        try {
            check(image.compress(Bitmap.CompressFormat.JPEG, 88, stream))
            wallpaper.finishWrite(stream)
        } catch (error: Exception) {
            wallpaper.failWrite(stream)
            throw error
        }
        return image
    }

    fun clearWallpaper() = wallpaper.delete()
}
