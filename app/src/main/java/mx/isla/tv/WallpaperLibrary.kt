package mx.isla.tv

import android.graphics.Color
import android.graphics.drawable.AnimatedImageDrawable
import android.os.Bundle
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.*
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.*

class WallpaperLibrary : ComponentActivity() {
    private val panelColor by lazy { intent.getIntExtra("surface", 0xFF0C2028.toInt()) }
    private val controlColor by lazy { intent.getIntExtra("control", 0xFF20343D.toInt()) }
    private val accent by lazy { intent.getIntExtra("accent", 0xFF78EDCC.toInt()) }
    private lateinit var query: EditText
    private lateinit var onlyAnimated: CheckBox
    private lateinit var results: GridView
    private lateinit var message: TextView
    private lateinit var image: ImageView
    private lateinit var applyButton: Button
    private var job: Job? = null
    private lateinit var video: WallpaperPlayer
    private var clip: java.io.File? = null
    private var selected: ByteArray? = null
    private var animation: AnimatedImageDrawable? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val dp = resources.displayMetrics.density
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val margin = (24 * dp).toInt()
            setPadding(margin, margin, margin, margin)
            setBackgroundColor(panelColor)
        }
        setContentView(root)
        root.addView(TextView(this).apply { text = "Fondos 4K · 3840 × 2160"; textSize = 24f })
        val bar = LinearLayout(this)
        root.addView(bar)
        query = EditText(this).apply {
            hint = "Busca un tema, personaje o juego"
            setSingleLine()
            imeOptions = EditorInfo.IME_ACTION_SEARCH
            setOnEditorActionListener { _, action, _ ->
                if (action == EditorInfo.IME_ACTION_SEARCH) { search(); true } else false
            }
        }
        bar.addView(query, LinearLayout.LayoutParams(0, -2, 1f))
        bar.addView(Button(this).apply { styleLibraryButton(solid = false); text = "Buscar"; setOnClickListener { search() } })
        onlyAnimated = CheckBox(this).apply { buttonTintList = android.content.res.ColorStateList.valueOf(accent); text = "Solo animados"; setOnCheckedChangeListener { _, _ -> search() } }
        root.addView(onlyAnimated)
        message = TextView(this)
        root.addView(message)
        val content = LinearLayout(this)
        root.addView(content, LinearLayout.LayoutParams(-1, 0, 1f))
        results = GridView(this).apply {
            numColumns = 2
            horizontalSpacing = (8 * dp).toInt()
            verticalSpacing = (8 * dp).toInt()
            stretchMode = GridView.STRETCH_COLUMN_WIDTH
            setSelector(android.R.color.transparent)
            val gutter = (6 * dp).toInt()
            setPadding(gutter, gutter, gutter, gutter)
        }
        content.addView(results, LinearLayout.LayoutParams(0, -1, 1.12f))
        val preview = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        content.addView(preview, LinearLayout.LayoutParams(0, -1, 1f).apply {
            marginStart = (14 * dp).toInt()
        })
        image = ImageView(this)
        preview.addView(image, LinearLayout.LayoutParams(-1, 0, 1f))
        video = WallpaperPlayer(this).apply { visibility = View.GONE }
        preview.addView(video, LinearLayout.LayoutParams(-1, 0, 1f))
        applyButton = Button(this).apply {
            styleLibraryButton(solid = true)
            text = "Aplicar fondo"
            visibility = View.GONE
            setOnClickListener {
                clip?.let { file ->
                    try {
                        android.system.Os.rename(file.absolutePath, activeVideo().absolutePath)
                        clip = null
                        setResult(RESULT_OK)
                        finish()
                    } catch (_: Exception) { message.text = "No se pudo guardar el video." }
                    return@setOnClickListener
                }
                val bytes = selected ?: return@setOnClickListener
                val target = onlineWallpaper()
                try {
                    val stream = target.startWrite()
                    try { stream.write(bytes); target.finishWrite(stream) }
                    catch (e: Exception) { target.failWrite(stream); throw e }
                    activeVideo().delete()
                    setResult(RESULT_OK)
                    finish()
                } catch (_: Exception) { message.text = "No se pudo guardar el fondo." }
            }
        }
        preview.addView(applyButton)
        results.setOnItemClickListener { _, _, index, _ -> preview(results.getItemAtPosition(index) as WallpaperItem) }
        query.requestFocus()
    }

    private fun Button.styleLibraryButton(solid: Boolean) {
        val dp = resources.displayMetrics.density
        fun background(focused: Boolean) = android.graphics.drawable.GradientDrawable(
            android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
            if (solid) intArrayOf(controlColor, controlColor)
            else intArrayOf(androidx.core.graphics.ColorUtils.blendARGB(controlColor, Color.WHITE, 0.13f),
                androidx.core.graphics.ColorUtils.setAlphaComponent(controlColor, 170)),
        ).apply {
            cornerRadius = 20 * dp
            setStroke((if (focused) 2 * dp else dp).toInt(), if (focused) accent else 0x58FFFFFF)
        }
        background = android.graphics.drawable.StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_focused), background(true))
            addState(intArrayOf(), background(false))
        }
        setTextColor(Color.WHITE)
        setPadding((16 * dp).toInt(), 0, (16 * dp).toInt(), 0)
    }

    private fun resetPreview() {
        job?.cancel()
        animation?.stop()
        animation = null
        video.stopPlayback()
        video.visibility = View.GONE
        clip?.delete()
        clip = null
        image.visibility = View.VISIBLE
        selected = null
        image.setImageDrawable(null)
        applyButton.visibility = View.GONE
    }

    private fun search() {
        val term = query.text.toString().trim().take(160)
        if (term.isEmpty()) return
        getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(query.windowToken, 0)
        resetPreview()
        results.adapter = null
        message.text = "Buscando…"
        job = lifecycleScope.launch {
            try {
                val (items, unavailable) = searchCatalogs(term, onlyAnimated.isChecked)
                results.adapter = WallpaperTiles(this@WallpaperLibrary, lifecycleScope, items, accent)
                message.text = listOfNotNull(
                    if (items.isEmpty()) "Sin fondos 4K para esta búsqueda." else "Selecciona un fondo para previsualizarlo.",
                    if (unavailable.isEmpty()) null else "Sin respuesta de ${unavailable.joinToString()}.",
                ).joinToString(" ")
                if (items.isNotEmpty()) results.requestFocus()
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { message.text = "No se pudieron consultar los catálogos. Vuelve a intentar." }
        }
    }

    private fun preview(item: WallpaperItem) {
        resetPreview()
        message.text = "Cargando vista previa…"
        job = lifecycleScope.launch {
            try {
                if (item.video) {
                    message.text = "Descargando y comprobando el video 4K…"
                    var staged: java.io.File? = null
                    try {
                        withContext(Dispatchers.IO) { staged = downloadVideo(this@WallpaperLibrary, item) }
                        clip = staged
                        staged = null
                    } finally { staged?.delete() }
                    image.visibility = View.GONE
                    video.visibility = View.VISIBLE
                    if (lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)) playClip()
                    return@launch
                }
                val (bytes, drawable) = withContext(Dispatchers.IO) {
                    val data = downloadWallpaper(item)
                    data to decodeWallpaper(data, requireAnimation = item.animated, preview = true)
                }
                selected = bytes
                animation = drawable as? AnimatedImageDrawable
                image.setImageDrawable(drawable)
                if (lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)) animation?.start()
                message.text = item.page
                applyButton.visibility = View.VISIBLE
                applyButton.requestFocus()
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { message.text = "Archivo incompatible o descarga fallida. Prueba otro fondo 4K." }
        }
    }

    private fun playClip() {
        val file = clip ?: return
        video.playWallpaper(file, ready = {
            message.text = "Video 3840 × 2160 · Sin sonido"
            applyButton.visibility = View.VISIBLE
            applyButton.requestFocus()
        }, failed = {
            message.text = "La TV no pudo reproducir este video."
            applyButton.visibility = View.GONE
        })
    }
    override fun onDestroy() { video.stopPlayback(); clip?.delete(); super.onDestroy() }
    override fun onStart() { super.onStart(); animation?.start(); playClip() }
    override fun onStop() { animation?.stop(); video.stopPlayback(); super.onStop() }
}
