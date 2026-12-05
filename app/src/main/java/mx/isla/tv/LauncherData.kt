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

internal enum class Palette(val label: String, val background: Color, val accent: Color) {
    LAGO("Lago", Color(0xFF0C2028), Color(0xFF80F0C5)),
    NOCHE("Noche", Color(0xFF131A34), Color(0xFFA6BDFF)),
    BRASA("Brasa", Color(0xFF2C191D), Color(0xFFFFBD9C)),
    IRIS("Iris", Color(0xFF251B33), Color(0xFFE5B4FA)),
}

internal data class Settings(
    val favorites: List<String> = emptyList(),
    val palette: Palette = Palette.LAGO,
    val largeCards: Boolean = false,
    val timerEndMs: Long = 0,
    val transparentIsland: Boolean = false,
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
        require(bounds.outWidth > 0 && bounds.outHeight > 0)
        val options = BitmapFactory.Options()
        while (bounds.outWidth / options.inSampleSize.coerceAtLeast(1) > 1920 ||
            bounds.outHeight / options.inSampleSize.coerceAtLeast(1) > 1080
        ) {
            options.inSampleSize = options.inSampleSize.coerceAtLeast(1) * 2
        }
        val image = requireNotNull(
            resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) },
        )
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
