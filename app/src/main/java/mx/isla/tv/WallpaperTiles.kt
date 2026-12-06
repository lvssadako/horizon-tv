package mx.isla.tv

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.AbsListView
import android.widget.BaseAdapter
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import androidx.core.view.doOnAttach
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.nio.ByteBuffer

internal class WallpaperTiles(
    private val context: Context,
    private val scope: CoroutineScope,
    private val items: List<WallpaperItem>,
    private val accent: Int,
) : BaseAdapter() {
    private val requests = Semaphore(4)
    private val thumbnails = android.util.LruCache<String, Bitmap>(48)
    private val density = context.resources.displayMetrics.density

    override fun getCount() = items.size
    override fun getItem(position: Int) = items[position]
    override fun getItemId(position: Int) = position.toLong()

    override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
        return (convertView as? Tile ?: Tile()).apply { bind(getItem(position)) }
    }

    private inner class Tile : FrameLayout(context) {
        private val artwork = ImageView(context).apply { scaleType = ImageView.ScaleType.CENTER_CROP }
        private val status = TextView(context).apply {
            textSize = 12f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
        }
        private val badge = TextView(context).apply {
            textSize = 11f
            setTextColor(Color.WHITE)
            setBackgroundColor(0xB8000000.toInt())
            setPadding(8, 3, 8, 3)
        }
        private var job: Job? = null
        private var item: WallpaperItem? = null

        init {
            layoutParams = AbsListView.LayoutParams(-1, -2)
            val inset = (3 * density).toInt()
            setPadding(inset, inset, inset, inset)
            setBackgroundColor(0xFF20343D.toInt())
            foreground = android.graphics.drawable.StateListDrawable().apply {
                addState(intArrayOf(android.R.attr.state_selected), GradientDrawable().apply {
                    setColor(Color.TRANSPARENT)
                    setStroke((3 * density).toInt(), accent)
                })
            }
            artwork.background = GradientDrawable().apply {
                setColor(Color.TRANSPARENT)
                cornerRadius = 8 * density
            }
            artwork.clipToOutline = true
            addView(artwork, LayoutParams(-1, -1))
            addView(status, LayoutParams(-1, -1))
            addView(badge, LayoutParams(-2, -2, Gravity.BOTTOM or Gravity.END))
        }

        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
            val width = MeasureSpec.getSize(widthMeasureSpec)
            val imageWidth = (width - paddingLeft - paddingRight).coerceAtLeast(0)
            val height = imageWidth * 9 / 16 + paddingTop + paddingBottom
            super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(height, MeasureSpec.EXACTLY))
        }

        fun bind(value: WallpaperItem) {
            job?.cancel()
            item = value
            artwork.setImageDrawable(null)
            badge.text = if (value.video) "VIDEO" else if (value.animated) "GIF" else ""
            badge.visibility = if (badge.text.isEmpty()) View.GONE else View.VISIBLE
            contentDescription = value.toString()
            status.text = "Cargando…"
            doOnAttach { if (item === value) load(value) }
        }

        override fun onDetachedFromWindow() {
            job?.cancel()
            super.onDetachedFromWindow()
        }

        private fun load(value: WallpaperItem) {
            job = scope.launch {
                try {
                    val url = value.thumbnail ?: value.url.takeUnless { value.video }
                    val bitmap = url?.let { address ->
                        thumbnails.get(address) ?: withContext(Dispatchers.IO) {
                            requests.withPermit {
                                val bytes = fetch(address, if (value.thumbnail != null) 4_000_000 else MAX_BYTES)
                                ImageDecoder.decodeBitmap(ImageDecoder.createSource(ByteBuffer.wrap(bytes))) { decoder, info, _ ->
                                    val ratio = maxOf(1f, info.size.width / 480f, info.size.height / 270f)
                                    decoder.setTargetSize((info.size.width / ratio).toInt().coerceAtLeast(1),
                                        (info.size.height / ratio).toInt().coerceAtLeast(1))
                                }.also { thumbnails.put(address, it) }
                            }
                        }
                    }
                    artwork.setImageBitmap(bitmap)
                    status.text = if (bitmap == null) "Pulsa OK para ver" else ""
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    status.text = "Pulsa OK para ver"
                }
            }
        }
    }
}
