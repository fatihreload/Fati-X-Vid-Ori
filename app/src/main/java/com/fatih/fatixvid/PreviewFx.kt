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
fun applyPreviewFilter(pv: PlayerView, c: Clip?, f: FxFrame = FxFrame()) {
    val tv = pv.videoSurfaceView as? TextureView ?: return
    val m = if (c == null) null else previewColorMatrix(c, f)
    if (m == null) {
        tv.setLayerPaint(null)
    } else {
        tv.setLayerPaint(Paint().apply { colorFilter = ColorMatrixColorFilter(m) })
    }
}

private fun previewColorMatrix(c: Clip, f: FxFrame): ColorMatrix? {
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

    // out = g * x + (1 - g) * pivot  (pivot 0 = ungkit sorotan, pivot 1 = ungkit bayangan)
    fun gain(g: Float, pivot: Float) {
        val t = (1f - g) * pivot * 255f
        cat(
            ColorMatrix(
                floatArrayOf(
                    g, 0f, 0f, 0f, t,
                    0f, g, 0f, 0f, t,
                    0f, 0f, g, 0f, t,
                    0f, 0f, 0f, 1f, 0f,
                )
            )
        )
    }

    if (c.filter != VidFilter.NORMAL) {
        cat(ColorMatrix(c.filter.xform(c.filterStrength).colorMatrixArray()))
    }
    if (c.brightness != 0f) bright(c.brightness)
    if (c.contrast != 0f) contrast(c.contrast)
    if (c.saturation != 0f) sat((1f + c.saturation).coerceAtLeast(0f))
    // Perkiraan penyesuaian tambahan (hasil ekspor memakai tabel warna 3D yang lebih presisi)
    if (c.temperature != 0f) scale(1f + 0.2f * c.temperature, 1f, 1f - 0.2f * c.temperature)
    if (c.tint != 0f) scale(1f + 0.06f * c.tint, 1f - 0.15f * c.tint, 1f + 0.06f * c.tint)
    if (c.shadows != 0f) gain(1f - 0.30f * c.shadows, 1f)
    if (c.highlights != 0f) gain(1f + 0.25f * c.highlights, 0f)
    if (c.blacks != 0f) gain(1f - 0.15f * c.blacks, 1f)
    if (c.whites != 0f) gain(1f + 0.20f * c.whites, 0f)
    if (c.brilliance != 0f) gain(1f - 0.20f * c.brilliance, 1f)
    if (c.fade != 0f) {
        val g = 1f - 0.25f * c.fade
        val t = 0.12f * c.fade * 255f
        cat(
            ColorMatrix(
                floatArrayOf(
                    g, 0f, 0f, 0f, t,
                    0f, g, 0f, 0f, t,
                    0f, 0f, g, 0f, t,
                    0f, 0f, 0f, 1f, 0f,
                )
            )
        )
    }
    if (hasFxColor(f)) cat(fxColorMatrix(f))
    return if (any) m else null
}

fun hasFxColor(f: FxFrame): Boolean = f.sat != 1f || f.r != 1f || f.g != 1f || f.b != 1f || f.white != 0f

fun fxColorMatrix(f: FxFrame): ColorMatrix {
    val m = ColorMatrix().apply { setSaturation(f.sat) }
    val k = 1f - f.white
    val o = f.white * 255f
    m.postConcat(
        ColorMatrix(
            floatArrayOf(
                f.r * k, 0f, 0f, 0f, o,
                0f, f.g * k, 0f, 0f, o,
                0f, 0f, f.b * k, 0f, o,
                0f, 0f, 0f, 1f, 0f,
            )
        )
    )
    return m
}

/** Warna efek (saturasi, kilat, dsb.) untuk pemutar video overlay di pratinjau. */
fun applyOverlayTint(pv: PlayerView, tint: FxFrame) {
    val tv = pv.videoSurfaceView as? TextureView ?: return
    if (hasFxColor(tint)) {
        tv.setLayerPaint(Paint().apply { colorFilter = ColorMatrixColorFilter(fxColorMatrix(tint)) })
    } else {
        tv.setLayerPaint(null)
    }
}
