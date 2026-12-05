package mx.isla.tv

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.key.*
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.tv.material3.*
import kotlin.math.roundToInt

@Composable
internal fun Appearance(
    settings: Settings, onSettings: (Settings) -> Unit,
    previewHue: Int?, onPreview: (Int?) -> Unit, initialFocus: FocusRequester,
    hasWallpaper: Boolean, chooseWallpaper: () -> Unit, clearWallpaper: () -> Unit,
    openMediaSettings: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(5.dp),
        horizontalArrangement = Arrangement.spacedBy(28.dp),
    ) {
        Column(Modifier.weight(1.25f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Paleta", style = MaterialTheme.typography.titleLarge, color = colors.onSurface)
            for (pair in Palette.entries.chunked(2)) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    for (palette in pair) {
                        val active = palette == settings.palette
                        PaletteTile(palette, active,
                            Modifier.weight(1f).then(if (active) Modifier.focusRequester(initialFocus) else Modifier),
                        ) {
                            onPreview(null)
                            onSettings(settings.copy(palette = palette, accentHue = null))
                        }
                    }
                }
            }
            HueEditor(settings, previewHue, onPreview) { onSettings(settings.copy(accentHue = it)) }
        }
        Column(
            Modifier.weight(1f).background(colors.surface.copy(alpha = 0.9f), RoundedCornerShape(20.dp))
                .padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text("Inicio e isla", style = MaterialTheme.typography.titleLarge, color = colors.onSurface)
            Control(if (settings.largeCards) "Usar tarjetas medianas" else "Usar tarjetas grandes") {
                onSettings(settings.copy(largeCards = !settings.largeCards))
            }
            Control(if (settings.transparentIsland) "Usar isla opaca" else "Usar isla transparente") {
                onSettings(settings.copy(transparentIsland = !settings.transparentIsland))
            }
            Control("Elegir fondo", onClick = chooseWallpaper)
            if (hasWallpaper) Control("Quitar fondo", onClick = clearWallpaper)
            Control("Acceso multimedia", onClick = openMediaSettings)
        }
    }
}

@Composable
private fun PaletteTile(palette: Palette, active: Boolean, modifier: Modifier, apply: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    val surface = lerp(palette.background, palette.accent, 0.16f)
    Button(onClick = apply, modifier = modifier.height(64.dp).semantics { selected = active },
        shape = ButtonDefaults.shape(shape = shape),
        border = ButtonDefaults.border(
            border = Border(BorderStroke(1.dp, palette.accent.copy(alpha = if (active) 0.66f else 0.23f)), shape = shape),
            focusedBorder = Border(BorderStroke(3.dp, Color.White), shape = shape),
        ),
        colors = ButtonDefaults.colors(containerColor = surface, focusedContainerColor = surface,
            contentColor = Color.White, focusedContentColor = Color.White),
        scale = ButtonDefaults.scale(focusedScale = 1.025f), contentPadding = PaddingValues(0.dp),
    ) {
        Box(Modifier.fillMaxSize().clip(shape), contentAlignment = Alignment.CenterStart) {
            Canvas(Modifier.fillMaxSize()) {
                for (i in 1..7) {
                    val r = size.height * i * 0.23f
                    drawOval(palette.accent.copy(alpha = 0.26f),
                        topLeft = Offset(size.width * 0.94f - r, -r * 0.62f),
                        size = Size(r * 2, r * 1.65f), style = Stroke(1.dp.toPx()))
                }
            }
            Text(palette.label, Modifier.padding(start = 14.dp), style = MaterialTheme.typography.titleMedium)
            if (active) Text("✓", Modifier.align(Alignment.BottomEnd).padding(end = 9.dp, bottom = 2.dp),
                color = palette.accent)
        }
    }
}

@Composable
private fun HueEditor(settings: Settings, preview: Int?, onPreview: (Int?) -> Unit, save: (Int) -> Unit) {
    val colors = MaterialTheme.colorScheme
    var editing by remember { mutableStateOf(false) }
    val clearPreview by rememberUpdatedState(onPreview)
    DisposableEffect(Unit) { onDispose { clearPreview(null) } }
    fun finish(apply: Boolean) {
        if (apply && preview != null) save(preview)
        editing = false
        onPreview(null)
    }
    BackHandler(editing) { finish(false) }
    val baseHue = remember(settings.palette) {
        val hsv = FloatArray(3)
        android.graphics.Color.colorToHSV(settings.palette.accent.toArgb(), hsv)
        hsv[0].roundToInt() % 360
    }
    val value = preview ?: settings.accentHue ?: baseHue
    val gradient = remember { Brush.horizontalGradient((0..6).map { hueColor(it * 60 % 360) }) }
    val shape = RoundedCornerShape(12.dp)
    Button(
        onClick = { if (editing) finish(true) else editing = true },
        modifier = Modifier.fillMaxWidth().onFocusChanged { if (!it.hasFocus && editing) finish(false) }
            .onPreviewKeyEvent { event ->
                if (!editing || (event.key != Key.DirectionLeft && event.key != Key.DirectionRight)) {
                    return@onPreviewKeyEvent false
                }
                if (event.type == KeyEventType.KeyDown) {
                    val step = if (event.key == Key.DirectionLeft) -5 else 5
                    onPreview((value + step + 360) % 360)
                }
                true
            },
        shape = ButtonDefaults.shape(shape = shape),
        colors = ButtonDefaults.colors(containerColor = colors.surface, focusedContainerColor = colors.surface,
            contentColor = colors.onSurface, focusedContentColor = colors.onSurface),
        border = ButtonDefaults.border(focusedBorder = Border(BorderStroke(2.dp, colors.primary), shape = shape)),
        scale = ButtonDefaults.scale(focusedScale = 1f),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Color de acento", style = MaterialTheme.typography.titleMedium)
                Text(if (editing || settings.accentHue != null) "${value}°" else "Del tema", color = colors.primary)
            }
            Canvas(Modifier.fillMaxWidth().height(12.dp)) {
                val radius = size.height / 2
                val x = radius + (size.width - radius * 2) * value / 359f
                drawLine(gradient, Offset(radius, radius), Offset(size.width - radius, radius),
                    strokeWidth = 4.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round)
                drawCircle(Color.Black, radius, Offset(x, radius))
                drawCircle(Color.White, radius * 0.70f, Offset(x, radius))
            }
            Text(if (editing) "← → Cambiar    OK Guardar    Atrás Cancelar" else "OK para ajustar",
                style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
        }
    }
}
