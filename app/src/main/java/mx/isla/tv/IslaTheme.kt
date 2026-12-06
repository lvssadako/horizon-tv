package mx.isla.tv

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.unit.toIntSize
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.darkColorScheme

internal fun hueColor(degrees: Int) = Color.hsl(degrees.toFloat(), 0.83f, 0.79f)

internal val LocalGlassTint = compositionLocalOf<Color?> { null }

@Composable
internal fun IslaTheme(palette: Palette, hue: Int?, wallpaperTone: Color?, content: @Composable () -> Unit) {
    val scheme = remember(palette, hue, wallpaperTone) {
        val automatic = palette == Palette.AUTOMATICO
        val autoColor = wallpaperTone.takeIf { automatic }
        val accent = if (automatic) {
            autoColor?.let { lerp(it, Color.White, 0.43f) } ?: palette.accent
        } else hue?.let(::hueColor) ?: palette.accent
        val base = palette.background
        val controls = autoColor?.let { lerp(it, Color(0xFF101419), 0.74f) }
            ?: wallpaperTone?.let { lerp(palette.panel, it, 0.38f) } ?: palette.panel
        darkColorScheme(
            primary = accent,
            onPrimary = Color(0xFF10141A),
            background = base,
            surface = lerp(controls, Color.Black, 0.32f),
            surfaceVariant = controls,
            onSurface = Color(0xFFF6F7F5),
            onSurfaceVariant = if (automatic) lerp(accent, Color.White, 0.24f) else palette.secondary,
            border = lerp(base, accent, 0.40f),
        )
    }
    val glassTint = scheme.surfaceVariant.takeIf { palette == Palette.AUTOMATICO }
    CompositionLocalProvider(LocalGlassTint provides glassTint) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}

@Composable
internal fun IslaLandscape(moving: Boolean, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val relief = ImageBitmap.imageResource(R.drawable.relieve)
    val tint = animateColorAsState(colors.primary, tween(180), label = "Relieve")
    val shadow = lerp(colors.background, Color.Black, 0.50f)
    val drift = if (moving) {
        rememberInfiniteTransition(label = "Curvas").animateFloat(
            initialValue = -1f, targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(12_000), RepeatMode.Reverse),
            label = "Desplazamiento",
        )
    } else null
    val motion = if (drift == null) Modifier else Modifier.graphicsLayer {
        scaleX = 1.06f
        scaleY = 1.06f
        translationX = size.width * 0.027f * drift.value
        translationY = size.height * -0.018f * drift.value
    }
    Canvas(modifier.fillMaxSize().then(motion)) {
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
