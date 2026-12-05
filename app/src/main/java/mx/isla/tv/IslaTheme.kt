package mx.isla.tv

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.unit.toIntSize
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.darkColorScheme

internal fun hueColor(degrees: Int) = Color.hsl(degrees.toFloat(), 0.83f, 0.79f)

@Composable
internal fun IslaTheme(palette: Palette, hue: Int?, content: @Composable () -> Unit) {
    val scheme = remember(palette, hue) {
        val accent = hue?.let(::hueColor) ?: palette.accent
        val base = palette.background
        darkColorScheme(
            primary = accent,
            onPrimary = Color(0xFF10141A),
            background = base,
            surface = lerp(base, Color.Black, 0.32f),
            surfaceVariant = lerp(base, accent, 0.13f),
            onSurface = Color(0xFFF6F7F5),
            onSurfaceVariant = lerp(Color(0xFFCED4D4), accent, 0.18f),
            border = lerp(base, accent, 0.40f),
        )
    }
    MaterialTheme(colorScheme = scheme, content = content)
}

@Composable
internal fun IslaLandscape(modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val relief = ImageBitmap.imageResource(R.drawable.relieve)
    val tint = animateColorAsState(colors.primary, tween(180), label = "Relieve")
    val shadow = lerp(colors.background, Color.Black, 0.50f)
    Canvas(modifier.fillMaxSize()) {
        // One opaque texture holds both the gradient and the contours. Map its
        // grayscale values between shadow and accent in a single draw on the TV.
        val light = tint.value
        val matrix = ColorMatrix().apply {
            setToScale(light.red - shadow.red, light.green - shadow.green, light.blue - shadow.blue, 1f)
            this[0, 4] = shadow.red * 255
            this[1, 4] = shadow.green * 255
            this[2, 4] = shadow.blue * 255
        }
        drawImage(relief, dstSize = size.toIntSize(), colorFilter = ColorFilter.colorMatrix(matrix))
    }
}

@Composable
internal fun IslaMark(modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    Canvas(modifier) {
        val h = size.height * 0.50f
        drawRoundRect(colors.primary, Offset(0f, h / 2), Size(size.width, h), CornerRadius(h / 2))
        drawCircle(colors.surface, h * 0.23f, Offset(size.width - h * 0.56f, size.height / 2))
    }
}
