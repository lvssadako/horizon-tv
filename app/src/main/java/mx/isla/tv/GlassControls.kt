package mx.isla.tv

import android.graphics.Bitmap
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import kotlin.math.min

internal fun backgroundTone(bitmap: Bitmap): Color? {
    // Use a tiny software copy so this also works with hardware-decoded images.
    val sample = Bitmap.createBitmap(12, 8, Bitmap.Config.ARGB_8888)
    val software = if (bitmap.config == Bitmap.Config.HARDWARE) {
        val small = Bitmap.createScaledBitmap(bitmap, 24, 16, true)
        try { small.copy(Bitmap.Config.ARGB_8888, false) }
        finally { if (small !== bitmap) small.recycle() }
    } else bitmap
    return try {
        android.graphics.Canvas(sample).drawBitmap(
            software, null, android.graphics.Rect(0, 0, 12, 8),
            android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG),
        )
        val pixels = IntArray(96)
        sample.getPixels(pixels, 0, 12, 0, 0, 12, 8)
        // Prefer a recurring chromatic color over black, white or one isolated pixel.
        val weights = FloatArray(12)
        val hsv = FloatArray(3)
        for (pixel in pixels) {
            android.graphics.Color.colorToHSV(pixel, hsv)
            if (hsv[1] >= 0.22f && hsv[2] >= 0.20f) {
                weights[((hsv[0] + 15f) / 30f).toInt() % 12] += hsv[1] * hsv[2]
            }
        }
        val best = weights.indices.maxBy { weights[it] }
        if (weights[best] >= 1.35f) Color.hsv(best * 30f, 0.66f, 0.87f)
        else Color(0xFFABB6C4)
    } finally {
        if (software !== bitmap) software.recycle()
        sample.recycle()
    }
}

internal fun Modifier.glassSheen(shape: RoundedCornerShape) = drawWithCache {
    val radius = min(shape.topStart.toPx(size, this), size.height / 2f)
    val sheen = Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.15f), Color.Transparent),
        endY = size.height * 0.63f)
    onDrawWithContent {
        drawContent()
        drawRoundRect(sheen, cornerRadius = CornerRadius(radius))
    }
}
