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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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
    openLibrary: () -> Unit,
    openMediaSettings: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(5.dp),
        horizontalArrangement = Arrangement.spacedBy(28.dp),
    ) {
        Column(Modifier.weight(1.25f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Temas de color", style = MaterialTheme.typography.titleLarge, color = colors.onSurface)
            for (pair in Palette.entries.chunked(3)) {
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
                    repeat(3 - pair.size) { Spacer(Modifier.weight(1f)) }
                }
            }
            if (settings.palette != Palette.AUTOMATICO) {
                HueEditor(settings, previewHue, onPreview) { onSettings(settings.copy(accentHue = it)) }
            }
        }
        Column(
            Modifier.weight(1f).background(Color(0x70101419), RoundedCornerShape(20.dp))
                .glassSheen(RoundedCornerShape(20.dp))
                .padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text("Inicio e isla", style = MaterialTheme.typography.titleLarge, color = colors.onSurface)
            if (!hasWallpaper) {
                Control(if (settings.animateContours) "Detener curvas" else "Animar curvas") {
                    onSettings(settings.copy(animateContours = !settings.animateContours))
                }
            }
            Control(if (settings.largeCards) "Usar tarjetas medianas" else "Usar tarjetas grandes") {
                onSettings(settings.copy(largeCards = !settings.largeCards))
            }
            Control(if (settings.transparentIsland) "Usar isla opaca" else "Usar isla transparente") {
                onSettings(settings.copy(transparentIsland = !settings.transparentIsland))
            }
            Control("Elegir fondo", onClick = chooseWallpaper)
            Control("Biblioteca de fondos", onClick = openLibrary)
            if (hasWallpaper) Control("Quitar fondo", onClick = clearWallpaper)
            Control("Acceso multimedia", onClick = openMediaSettings)
        }
    }
}

@Composable
private fun PaletteTile(palette: Palette, active: Boolean, modifier: Modifier, apply: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    val automaticActive = active && palette == Palette.AUTOMATICO
    val colors = MaterialTheme.colorScheme
    val surface = if (automaticActive) colors.surfaceVariant else palette.panel
    val accent = if (automaticActive) colors.primary else palette.accent
    val secondary = if (automaticActive) colors.onSurfaceVariant else palette.secondary
    Button(onClick = apply, modifier = modifier.height(56.dp).semantics { selected = active },
        shape = ButtonDefaults.shape(shape = shape),
        border = ButtonDefaults.border(
            border = Border(BorderStroke(1.dp, accent.copy(alpha = if (active) 0.66f else 0.23f)), shape = shape),
            focusedBorder = Border(BorderStroke(3.dp, Color.White), shape = shape),
        ),
        colors = ButtonDefaults.colors(containerColor = surface, focusedContainerColor = surface,
            contentColor = Color.White, focusedContentColor = Color.White),
        scale = ButtonDefaults.scale(focusedScale = 1.025f), contentPadding = PaddingValues(0.dp),
    ) {
        Box(Modifier.fillMaxSize().clip(shape), contentAlignment = Alignment.CenterStart) {
            Column(Modifier.padding(start = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(palette.label, style = MaterialTheme.typography.titleMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    for (color in listOf(palette.background, accent, secondary)) {
                        Box(Modifier.size(width = 16.dp, height = 5.dp).background(color, RoundedCornerShape(4.dp)))
                    }
                }
            }
            if (active) Text("✓", Modifier.align(Alignment.BottomEnd).padding(end = 9.dp, bottom = 2.dp),
                color = accent)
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
        modifier = Modifier.fillMaxWidth().glassSheen(shape).onFocusChanged { if (!it.hasFocus && editing) finish(false) }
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
        colors = controlColors(),
        border = ButtonDefaults.border(focusedBorder = Border(BorderStroke(2.dp, colors.primary), shape = shape)),
        scale = ButtonDefaults.scale(focusedScale = 1f),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Acento opcional", style = MaterialTheme.typography.titleMedium)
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
