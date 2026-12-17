package com.fatih.fatixvid

import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.view.TextureView
import androidx.media3.ui.PlayerView

/**
 * Pratinjau filter/penyesuaian memakai ColorMatrix pada TextureView (tanpa pipeline efek GL pemutar),
 * sehingga ukuran pratinjau tetap benar saat tata letak berubah. Hasil ekspor memakai efek Media3.
 */
fun applyPreviewFilter(pv: PlayerView, c: Clip?) {
    val tv = pv.videoSurfaceView as? TextureView ?: return
    val m = if (c == null) null else previewColorMatrix(c)
    if (m == null) {
        tv.setLayerPaint(null)
    } else {
        tv.setLayerPaint(Paint().apply { colorFilter = ColorMatrixColorFilter(m) })
    }
}

private fun previewColorMatrix(c: Clip): ColorMatrix? {
    val m = ColorMatrix()
    var any = false
    fun cat(o: ColorMatrix) {
        m.postConcat(o)
        any = true
    }
    fun sat(s: Float) = cat(ColorMatrix().apply { setSaturation(s) })
    fun scale(r: Float, g: Float, b: Float) = cat(
        ColorMatrix(
            floatArrayOf(
                r, 0f, 0f, 0f, 0f,
                0f, g, 0f, 0f, 0f,
                0f, 0f, b, 0f, 0f,
                0f, 0f, 0f, 1f, 0f,
            )
        )
    )
    fun contrast(v: Float) {
        val s = 1f + v
        val t = 255f * 0.5f * (1f - s)
        cat(
            ColorMatrix(
                floatArrayOf(
                    s, 0f, 0f, 0f, t,
                    0f, s, 0f, 0f, t,
                    0f, 0f, s, 0f, t,
                    0f, 0f, 0f, 1f, 0f,
                )
            )
        )
    }
    fun bright(v: Float) {
        val t = v * 255f
        cat(
            ColorMatrix(
                floatArrayOf(
                    1f, 0f, 0f, 0f, t,
                    0f, 1f, 0f, 0f, t,
                    0f, 0f, 1f, 0f, t,
                    0f, 0f, 0f, 1f, 0f,
                )
            )
        )
    }

    when (c.filter) {
        VidFilter.NORMAL -> Unit
        VidFilter.BW -> sat(0f)
        VidFilter.WARM -> scale(1.15f, 1f, 0.88f)
        VidFilter.COOL -> scale(0.88f, 1f, 1.15f)
        VidFilter.FADED -> {
            sat(0.6f)
            contrast(-0.1f)
        }
        VidFilter.VIVID -> {
            sat(1.45f)
            contrast(0.1f)
        }
        VidFilter.SEPIA -> {
            sat(0f)
            scale(1.2f, 1f, 0.75f)
        }
    }
    if (c.brightness != 0f) bright(c.brightness)
    if (c.contrast != 0f) contrast(c.contrast)
    if (c.saturation != 0f) sat((1f + c.saturation).coerceAtLeast(0f))
    return if (any) m else null
}
