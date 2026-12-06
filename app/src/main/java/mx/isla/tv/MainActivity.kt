package mx.isla.tv

import android.accessibilityservice.AccessibilityServiceInfo
import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Bitmap
import android.os.Bundle
import android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS
import android.provider.Settings.ACTION_HOME_SETTINGS
import android.provider.Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS
import android.view.accessibility.AccessibilityManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.tv.material3.Button
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.Border
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    private var online by mutableStateOf<android.graphics.drawable.Drawable?>(null)
    private var wallpaperTone by mutableStateOf<Color?>(null)
    private var videoVersion by mutableLongStateOf(0L)
    private var onlineLoad: Job? = null

    private fun loadOnline() {
        onlineLoad?.cancel()
        videoVersion = if (activeVideo().isFile) android.os.SystemClock.elapsedRealtimeNanos() else 0L
        if (videoVersion != 0L) {
            online = null
            wallpaperTone = null
            return
        }
        onlineLoad = lifecycleScope.launch {
            val (image, tone) = withContext(Dispatchers.IO) {
                    runCatching {
                        val bytes = onlineWallpaper().readFully()
                        val drawable = decodeWallpaper(bytes, require4K = false)
                        val options = android.graphics.BitmapFactory.Options().apply { inSampleSize = 16 }
                        val frame = android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
                        val tone = frame?.let {
                            try { backgroundTone(it) } finally { it.recycle() }
                        }
                        drawable to tone
                    }.getOrDefault(null to null)
            }
            wallpaperTone = tone
            online = image
        }
    }

    private fun clearOnline() {
        onlineLoad?.cancel()
        activeVideo().delete()
        videoVersion = 0L
        wallpaperTone = null
        onlineWallpaper().delete()
        online = null
    }
    private lateinit var data: LauncherData
    private var apps by mutableStateOf<List<TvApp>?>(null)
    private var settings by mutableStateOf(Settings())
    private var backgroundImage by mutableStateOf<Bitmap?>(null)
    private var redirectHome by mutableStateOf(false)
    private var redirectServiceEnabled by mutableStateOf(false)
    private var homeRequests by mutableIntStateOf(0)
    private var appLoad: Job? = null
    private lateinit var mediaMonitor: MediaMonitor
    private var mediaStatus by mutableStateOf(MediaStatus())
    private var mediaSampling: Job? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        data = LauncherData(applicationContext)
        mediaMonitor = MediaMonitor(applicationContext) { mediaStatus = it }
        settings = data.read()
        loadOnline()
        redirectHome = data.redirectHome
        if (intent.action == ACTION_SHOW_ISLA_HOME) homeRequests++
        lifecycleScope.launch {
            backgroundImage = withContext(Dispatchers.IO) { data.readWallpaper() }
        }
        setContent {
            val scope = rememberCoroutineScope()
            var savingWallpaper by remember { mutableStateOf(false) }
            val library = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
                if (it.resultCode == RESULT_OK) loadOnline()
            }
            val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
                if (uri != null) {
                    savingWallpaper = true
                    scope.launch {
                        try {
                            backgroundImage = withContext(Dispatchers.IO) { data.saveWallpaper(uri) }
                            clearOnline()
                        } catch (_: IllegalArgumentException) {
                            notify("Elige una imagen horizontal de 3840 × 2160")
                        } catch (_: java.io.IOException) {
                            notify("No se pudo guardar el fondo")
                        } catch (_: SecurityException) {
                            notify("No se pudo abrir esa imagen")
                        } finally {
                            savingWallpaper = false
                        }
                    }
                }
            }
            var previewHue by remember { mutableStateOf<Int?>(null) }
            val localTone = remember(backgroundImage) { backgroundImage?.let(::backgroundTone) }
            val activeTone = wallpaperTone ?: localTone.takeIf { online == null && videoVersion == 0L }
            IslaTheme(settings.palette, previewHue ?: settings.accentHue, activeTone) {
                val colors = MaterialTheme.colorScheme
                Launcher(
                    apps = apps,
                    settings = settings,
                    previewHue = previewHue,
                    onPreviewHue = { previewHue = it },
                    wallpaper = backgroundImage,
                    online = online, videoVersion = videoVersion,
                    onVideoTone = { wallpaperTone = it },
                    openLibrary = { library.launch(Intent(this, WallpaperLibrary::class.java)
                        .putExtra("surface", colors.surface.toArgb())
                        .putExtra("control", colors.surfaceVariant.toArgb())
                        .putExtra("accent", colors.primary.toArgb())) },
                    onSettings = {
                        settings = it
                        data.save(it)
                    },
                    openApp = { app ->
                        try {
                            startActivity(app.launchIntent())
                        } catch (_: ActivityNotFoundException) {
                            notify("La aplicación ya no está disponible")
                            refreshApps()
                        } catch (_: SecurityException) {
                            notify("La TV no permite abrir esta aplicación")
                        }
                    },
                    chooseWallpaper = {
                        if (!savingWallpaper) {
                            try {
                                picker.launch("image/*")
                            } catch (_: ActivityNotFoundException) {
                                notify("Esta TV no tiene un selector de archivos")
                            }
                        }
                    },
                    clearWallpaper = {
                        if (!savingWallpaper) {
                            data.clearWallpaper()
                            clearOnline()
                            backgroundImage = null
                        }
                    },
                    redirectActive = redirectHome && redirectServiceEnabled,
                    homeRequests = homeRequests,
                    enableRedirect = {
                        setHomeRedirect(true)
                        if (!redirectServiceEnabled) {
                            openSystemScreen(Intent(ACTION_ACCESSIBILITY_SETTINGS))
                        }
                    },
                    openAccessibility = { openSystemScreen(Intent(ACTION_ACCESSIBILITY_SETTINGS)) },
                    openHomeSettings = { openSystemScreen(Intent(ACTION_HOME_SETTINGS)) },
                    returnToGoogleTv = {
                        setHomeRedirect(false)
                        openSystemScreen(
                            Intent(Intent.ACTION_MAIN)
                                .addCategory(Intent.CATEGORY_HOME)
                                .setPackage(GOOGLE_TV_PACKAGE)
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                        )
                    },
                    mediaStatus = mediaStatus,
                    onMediaCommand = mediaMonitor::send,
                    openMediaSettings = {
                        openSystemScreen(Intent(ACTION_NOTIFICATION_LISTENER_SETTINGS))
                    },
                )
            }
        }
    }

    override fun onStart() {
        super.onStart()
        mediaSampling = lifecycleScope.launch {
            while (true) {
                mediaMonitor.sample()
                delay(1_200)
            }
        }
    }

    override fun onStop() {
        mediaSampling?.cancel()
        mediaMonitor.stop()
        super.onStop()
    }

    override fun onResume() {
        super.onResume()
        redirectServiceEnabled = getSystemService(AccessibilityManager::class.java)
            .getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
            .any {
                it.resolveInfo.serviceInfo.packageName == packageName &&
                    it.resolveInfo.serviceInfo.name == HomeRedirectService::class.java.name
            }
        refreshApps()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.action == ACTION_SHOW_ISLA_HOME) homeRequests++
    }

    private fun setHomeRedirect(enabled: Boolean) {
        data.redirectHome = enabled
        redirectHome = enabled
    }

    private fun openSystemScreen(intent: Intent) {
        try {
            startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            notify("Esta pantalla no está disponible en la TV")
        } catch (_: SecurityException) {
            notify("La TV no permite abrir esta pantalla")
        }
    }

    private fun refreshApps() {
        appLoad?.cancel()
        appLoad = lifecycleScope.launch {
            val installed = withContext(Dispatchers.IO) { tvApps(applicationContext) }
            if (apps?.map(TvApp::id) != installed.map(TvApp::id) ||
                apps?.map(TvApp::label) != installed.map(TvApp::label)
            ) {
                apps = installed
            }
        }
    }

    private fun notify(message: String) = Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
}

private enum class Page { HOME, FAVORITES, APPEARANCE, HOME_BUTTON }
private enum class Island { COMPACT, EXPANDED, HIDDEN }

@Composable
private fun Launcher(
    apps: List<TvApp>?,
    settings: Settings,
    previewHue: Int?,
    onPreviewHue: (Int?) -> Unit,
    wallpaper: Bitmap?,
    online: android.graphics.drawable.Drawable?, videoVersion: Long,
    onVideoTone: (Color) -> Unit,
    openLibrary: () -> Unit,
    onSettings: (Settings) -> Unit,
    openApp: (TvApp) -> Unit,
    chooseWallpaper: () -> Unit,
    clearWallpaper: () -> Unit,
    redirectActive: Boolean,
    homeRequests: Int,
    enableRedirect: () -> Unit,
    openAccessibility: () -> Unit,
    openHomeSettings: () -> Unit,
    returnToGoogleTv: () -> Unit,
    mediaStatus: MediaStatus,
    onMediaCommand: (android.media.session.MediaSession.Token, MediaCommand) -> Unit,
    openMediaSettings: () -> Unit,
) {
    var page by rememberSaveable { mutableStateOf(Page.HOME) }
    var island by rememberSaveable { mutableStateOf(Island.COMPACT) }
    var selectedId by rememberSaveable { mutableStateOf<String?>(null) }
    var returnFocus by rememberSaveable { mutableStateOf(Page.HOME) }
    LaunchedEffect(homeRequests) {
        if (homeRequests > 0) {
            returnFocus = Page.HOME
            page = Page.HOME
            if (island == Island.EXPANDED) island = Island.COMPACT
        }
    }
    var active by remember { mutableStateOf(false) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LifecycleStartEffect(Unit) {
        now = System.currentTimeMillis()
        active = true
        onStopOrDispose { active = false }
    }
    LaunchedEffect(active, settings.timerEndMs) {
        now = System.currentTimeMillis()
        while (active && settings.timerEndMs > now) {
            delay((settings.timerEndMs - now).coerceAtMost(1000))
            now = System.currentTimeMillis()
        }
    }

    BackHandler(page != Page.HOME || island == Island.EXPANDED) {
        when {
            page != Page.HOME -> page = Page.HOME
            island == Island.EXPANDED -> island = Island.COMPACT
        }
    }
    val colors = MaterialTheme.colorScheme
    val accent = colors.primary
    val text = colors.onSurface
    val muted = colors.onSurfaceVariant
    val byId = remember(apps) { apps.orEmpty().associateBy(TvApp::id) }
    val favorites = settings.favorites.mapNotNull(byId::get)
    val otherApps = apps.orEmpty().filter { it.id !in settings.favorites }
    val primaryFocus = remember(page) { FocusRequester() }
    val timerFocus = remember(page) { FocusRequester() }
    val appearanceFocus = remember { FocusRequester() }
    val homeButtonFocus = remember { FocusRequester() }
    val arrival = remember { Animatable(1f) }
    val remaining = ((settings.timerEndMs - now + 999) / 1000).coerceAtLeast(0)
    val timerLabel = when {
        settings.timerEndMs == 0L -> "Temporizador"
        remaining == 0L -> "Tiempo cumplido"
        else -> String.format(Locale.ROOT, "%02d:%02d", remaining / 60, remaining % 60)
    }
    val playing = mediaStatus.session
    val mediaTitle = playing?.title ?: playing?.source
        ?: "Audio en reproducción".takeIf { mediaStatus.audioActive }

    Box(Modifier.fillMaxSize()) {
        if (videoVersion != 0L) {
            if (active) androidx.compose.runtime.key(videoVersion) {
                androidx.compose.ui.viewinterop.AndroidView(
                    factory = { context -> WallpaperPlayer(context).apply {
                        onWallpaperTone = onVideoTone
                        playWallpaper(context.activeVideo())
                    } },
                    modifier = Modifier.fillMaxSize(), onRelease = { it.stopPlayback() }, update = {},
                )
            }
        } else if (online != null) {
            androidx.compose.ui.viewinterop.AndroidView(
                factory = { android.widget.ImageView(it).apply { scaleType = android.widget.ImageView.ScaleType.CENTER_CROP } },
                modifier = Modifier.fillMaxSize(),
                update = { if (it.drawable !== online) it.setImageDrawable(online) },
            )
            androidx.compose.runtime.DisposableEffect(online, active) {
                val animation = online as? android.graphics.drawable.Animatable
                if (active) animation?.start() else animation?.stop()
                onDispose { animation?.stop() }
            }
        } else if (wallpaper == null) {
            IslaLandscape(moving = active && settings.animateContours)
        } else {
            Image(wallpaper.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        }
        // Keep the initial focus target composed even when the app catalog is still loading.
        Column(
            Modifier.fillMaxSize().graphicsLayer {
                translationY = (1f - arrival.value) * 9.dp.toPx()
            }.padding(horizontal = 42.dp, vertical = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                IslaMark(Modifier.padding(end = 10.dp).size(29.dp))
                Text(
                    when (page) {
                        Page.HOME -> "Isla"
                        Page.FAVORITES -> "Editar favoritos"
                        Page.APPEARANCE -> "Apariencia"
                        Page.HOME_BUTTON -> "Botón Inicio"
                    },
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.displaySmall,
                    color = text,
                )
                if (page == Page.HOME) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Control("Editar favoritos", Modifier.focusRequester(primaryFocus)) {
                            returnFocus = Page.FAVORITES
                            page = Page.FAVORITES
                        }
                        Control("Apariencia", Modifier.focusRequester(appearanceFocus)) {
                            returnFocus = Page.APPEARANCE
                            page = Page.APPEARANCE
                        }
                        Control("Botón Inicio", Modifier.focusRequester(homeButtonFocus)) {
                            returnFocus = Page.HOME_BUTTON
                            page = Page.HOME_BUTTON
                        }
                    }
                } else {
                    Control("Volver", if (page == Page.APPEARANCE) Modifier else Modifier.focusRequester(primaryFocus)) {
                        page = Page.HOME
                    }
                }
            }

            when (page) {
                Page.HOME -> LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(18.dp),
                    contentPadding = PaddingValues(bottom = 12.dp),
                ) {
                    item("island") {
                        Column(
                            Modifier
                                .animateContentSize(tween(220))
                                .background(
                                    if (settings.transparentIsland) Color.Transparent else colors.surface.copy(alpha = 0.92f),
                                    RoundedCornerShape(22.dp),
                                )
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                IslandButton(
                                    label = if (island == Island.HIDDEN) "Mostrar isla" else mediaTitle ?: timerLabel,
                                    media = playing.takeUnless { island == Island.HIDDEN || island == Island.EXPANDED },
                                    audioActive = island != Island.HIDDEN && mediaStatus.audioActive,
                                    transparent = settings.transparentIsland,
                                    modifier = Modifier.focusRequester(timerFocus),
                                ) {
                                    island = when (island) {
                                        Island.HIDDEN -> Island.COMPACT
                                        Island.COMPACT -> Island.EXPANDED
                                        Island.EXPANDED -> Island.COMPACT
                                    }
                                }
                                if (island != Island.HIDDEN) {
                                    Control("Ocultar isla", transparent = settings.transparentIsland) {
                                        island = Island.HIDDEN
                                        timerFocus.requestFocus()
                                    }
                                }
                                if (mediaTitle != null && settings.timerEndMs != 0L && island != Island.HIDDEN) {
                                    Text(timerLabel, Modifier.align(Alignment.CenterVertically), color = accent)
                                }
                            }
                            AnimatedVisibility(island == Island.EXPANDED) {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    if (playing != null) {
                                        MediaDetails(playing, accent, settings.transparentIsland) {
                                            onMediaCommand(playing.token, it)
                                        }
                                    } else if (!mediaStatus.accessGranted) {
                                        Control(
                                            "Activar acceso multimedia",
                                            transparent = settings.transparentIsland,
                                            onClick = openMediaSettings,
                                        )
                                    }
                                    if (mediaTitle != null) Text("Temporizador", color = muted)
                                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        for (minutes in listOf(1, 5, 15, 30)) {
                                            Control("$minutes min", transparent = settings.transparentIsland) {
                                                val started = System.currentTimeMillis()
                                                now = started
                                                onSettings(settings.copy(timerEndMs = started + minutes * 60_000L))
                                                island = Island.COMPACT
                                                timerFocus.requestFocus()
                                            }
                                        }
                                        if (settings.timerEndMs != 0L) {
                                            Control(
                                                if (remaining > 0) "Cancelar" else "Listo",
                                                transparent = settings.transparentIsland,
                                            ) {
                                                onSettings(settings.copy(timerEndMs = 0))
                                                timerFocus.requestFocus()
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    if (island == Island.HIDDEN && settings.timerEndMs != 0L && remaining == 0L) {
                        item("notice") { Text("Tiempo cumplido", color = accent) }
                    }
                    item("favorites") {
                        AppShelf("Favoritos", favorites, settings.largeCards, openApp) {
                            Text("Añade accesos desde Editar favoritos.", color = muted)
                        }
                    }
                    item("catalog") {
                        AppShelf("Aplicaciones", otherApps, settings.largeCards, openApp) {
                            Text(
                                when {
                                    apps == null -> "Buscando aplicaciones…"
                                    apps.isEmpty() -> "No hay aplicaciones de TV disponibles."
                                    else -> "Todas tus aplicaciones están en Favoritos."
                                },
                                color = muted,
                            )
                        }
                    }
                }
                Page.FAVORITES -> {
                    val selected = byId[selectedId]
                    val position = settings.favorites.indexOf(selectedId)
                    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        AppShelf("Selecciona una aplicación", apps.orEmpty(), false, {
                            selectedId = it.id
                        }) {
                            Text("No hay aplicaciones disponibles.", color = muted)
                        }
                        if (selected != null) {
                            val favoriteAction = remember { FocusRequester() }
                            Text(selected.label, style = MaterialTheme.typography.titleLarge, color = accent)
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Control(
                                    if (position < 0) "Añadir a favoritos" else "Quitar de favoritos",
                                    Modifier.focusRequester(favoriteAction),
                                ) {
                                    val ids = if (position < 0) settings.favorites + selected.id
                                    else settings.favorites - selected.id
                                    onSettings(settings.copy(favorites = ids))
                                }
                                Control("Mover antes", enabled = position > 0) {
                                    onSettings(settings.copy(favorites = settings.favorites.move(position, -1)))
                                }
                                Control("Mover después", enabled = position in 0 until settings.favorites.lastIndex) {
                                    onSettings(settings.copy(favorites = settings.favorites.move(position, 1)))
                                }
                            }
                            LaunchedEffect(selectedId) { favoriteAction.requestFocus() }
                        }
                        Text(
                            favorites.joinToString("  ·  ") { it.label }.ifEmpty { "Aún no tienes favoritos." },
                            color = muted,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Page.APPEARANCE -> Appearance(
                    settings, onSettings, previewHue, onPreviewHue, primaryFocus, wallpaper != null || online != null || videoVersion != 0L,
                    chooseWallpaper, clearWallpaper, openLibrary, openMediaSettings,
                )
                Page.HOME_BUTTON -> Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
                    Text(
                        if (redirectActive) "Inicio abre Isla después de que aparece Google TV."
                        else "Para abrir Isla con Inicio, activa Isla · Botón Inicio en Accesibilidad.",
                        color = text,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        if (!redirectActive) Control("Activar redirección", onClick = enableRedirect)
                        Control("Volver a Google TV", onClick = returnToGoogleTv)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Control("Accesibilidad", onClick = openAccessibility)
                        Control("App predeterminada", onClick = openHomeSettings)
                    }
                }
            }
        }
    }
    LaunchedEffect(page) {
        val target = if (page != Page.HOME) primaryFocus else when (returnFocus) {
            Page.APPEARANCE -> appearanceFocus
            Page.HOME_BUTTON -> homeButtonFocus
            Page.FAVORITES -> primaryFocus
            Page.HOME -> timerFocus
        }
        target.requestFocus()
        arrival.snapTo(0f)
        arrival.animateTo(1f, tween(200))
    }
}

private fun List<String>.move(index: Int, delta: Int): List<String> = toMutableList().apply {
    add(index + delta, removeAt(index))
}

@Composable
private fun IslandButton(
    label: String,
    media: NowPlaying?,
    audioActive: Boolean,
    transparent: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(18.dp)
    Button(
        onClick = onClick,
        modifier = modifier,
        colors = controlColors(transparent),
        shape = ButtonDefaults.shape(shape = shape),
        border = controlBorder(transparent, shape),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
        scale = ButtonDefaults.scale(focusedScale = 1.03f),
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (media != null) {
                MediaArtwork(media.artwork, 54, transparent)
            } else if (audioActive) {
                Text("♪")
            }
            Column(Modifier.widthIn(max = 320.dp)) {
                if (media != null) {
                    Text("${media.source} · ${if (media.playing) "En reproducción" else "En pausa"}",
                        style = MaterialTheme.typography.labelMedium)
                }
                Text(label, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (media?.artist != null) {
                    Text(
                        media.artist,
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun MediaDetails(
    media: NowPlaying,
    accent: Color,
    transparent: Boolean,
    onCommand: (MediaCommand) -> Unit,
) {
    Column(
        Modifier.widthIn(max = 580.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            Modifier.padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MediaArtwork(media.artwork, 56, transparent)
            Column {
                Text(
                    "${media.source} · ${if (media.playing) "En reproducción" else "En pausa"}",
                    style = MaterialTheme.typography.labelLarge,
                    color = accent,
                )
                Text(
                    media.title ?: "Sin título disponible",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                media.artist?.let {
                    Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        if (media.commands.isNotEmpty()) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                for (command in media.commands) {
                    Control(command.label, transparent = transparent) { onCommand(command) }
                }
            }
        }
    }
}

@Composable
private fun MediaArtwork(artwork: Bitmap?, edge: Int, transparent: Boolean) {
    Box(
        Modifier.size(edge.dp).clip(RoundedCornerShape(8.dp))
            .background(if (transparent) Color.Transparent else MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
    ) {
        if (artwork != null) {
            Image(artwork.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        } else {
            Text("♪")
        }
    }
}

@Composable
private fun AppShelf(
    title: String,
    apps: List<TvApp>,
    large: Boolean,
    onClick: (TvApp) -> Unit,
    empty: @Composable () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(15.dp).height(3.dp).background(MaterialTheme.colorScheme.primary, RoundedCornerShape(3.dp)))
            Text(title, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
        }
        if (apps.isEmpty()) {
            empty()
        } else {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(horizontal = 5.dp, vertical = 5.dp),
            ) {
                items(apps, key = TvApp::id) { app ->
                    val shape = RoundedCornerShape(15.dp)
                    val colors = MaterialTheme.colorScheme
                    val focusOutline = Border(BorderStroke(1.dp, colors.primary), shape = shape)
                    Button(
                        onClick = { onClick(app) },
                        modifier = Modifier.width(if (large) 172.dp else 134.dp)
                            .heightIn(min = if (large) 126.dp else 96.dp),
                        shape = ButtonDefaults.shape(shape = shape),
                        colors = ButtonDefaults.colors(
                            containerColor = Color.Transparent,
                            focusedContainerColor = Color.Transparent,
                            pressedContainerColor = Color.Transparent,
                            contentColor = colors.onSurface,
                            focusedContentColor = colors.onSurface,
                            pressedContentColor = colors.onSurface,
                        ),
                        border = ButtonDefaults.border(focusedBorder = focusOutline, pressedBorder = focusOutline),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 9.dp),
                        scale = ButtonDefaults.scale(focusedScale = 1f),
                    ) {
                        Column(
                            Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.Start,
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Image(app.icon.asImageBitmap(), null, Modifier.size(if (large) 52.dp else 38.dp)
                                .clip(RoundedCornerShape(7.dp)))
                            Text(app.label, minLines = 2, maxLines = 2, overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.titleSmall.copy(
                                    shadow = androidx.compose.ui.graphics.Shadow(
                                        color = Color.Black,
                                        offset = androidx.compose.ui.geometry.Offset(0f, 1f),
                                        blurRadius = 5f,
                                    ),
                                ))
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun Control(
    label: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    transparent: Boolean = false,
    onClick: () -> Unit,
) {
    Button(
        onClick = onClick,
        modifier = modifier.focusProperties { canFocus = enabled }
            .then(if (transparent) Modifier else Modifier.glassSheen(RoundedCornerShape(50))),
        enabled = enabled,
        colors = controlColors(transparent),
        border = controlBorder(transparent),
        scale = ButtonDefaults.scale(focusedScale = 1.03f),
    ) {
        Text(label)
    }
}

@Composable
internal fun controlColors(transparent: Boolean = false) = ButtonDefaults.colors(
    containerColor = if (transparent) Color.Transparent else LocalGlassTint.current?.copy(alpha = 0.60f) ?: Color(0x70101419),
    contentColor = MaterialTheme.colorScheme.onSurface,
    focusedContainerColor = if (transparent) Color.Transparent else LocalGlassTint.current?.copy(alpha = 0.78f) ?: Color(0xAB101419),
    focusedContentColor = MaterialTheme.colorScheme.onSurface,
)

@Composable
private fun controlBorder(transparent: Boolean, shape: RoundedCornerShape = RoundedCornerShape(50)) =
    ButtonDefaults.border(
        border = Border(BorderStroke(1.dp, if (transparent) Color.White.copy(alpha = 0.40f)
            else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.28f)), shape = shape),
        focusedBorder = Border(BorderStroke(2.dp, MaterialTheme.colorScheme.primary), shape = shape),
    )
