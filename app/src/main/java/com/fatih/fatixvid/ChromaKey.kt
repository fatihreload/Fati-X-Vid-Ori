@file:OptIn(UnstableApi::class)

package com.fatih.fatixvid

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.opengl.GLES20
import android.os.Build
import android.view.View
import androidx.annotation.RequiresApi
import androidx.media3.common.VideoFrameProcessingException
import androidx.media3.common.util.GlProgram
import androidx.media3.common.util.GlUtil
import androidx.media3.common.util.Size
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BaseGlShaderProgram
import androidx.media3.effect.GlEffect
import androidx.media3.effect.GlShaderProgram
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/** Warna layar hijau / biru yang umum dipakai studio. */
val CHROMA_GREEN: Int = 0xFF00B140.toInt()
val CHROMA_BLUE: Int = 0xFF0047BB.toInt()

/**
 * Pengaturan chroma key satu objek: video utama (Clip.chroma) atau overlay gambar / video (Overlay.chroma).
 * similarity  : 0..1, seberapa jauh warna dari warna kunci masih dihapus.
 * smoothness  : 0..1, kelembutan tepi antara bagian yang dihapus dan yang dipertahankan.
 * spill       : 0..1, mengurangi pantulan hijau/biru di tepi subjek.
 */
data class ChromaKey(
    val enabled: Boolean = false,
    val color: Int = CHROMA_GREEN,
    val similarity: Float = 0.35f,
    val smoothness: Float = 0.15f,
    val spill: Float = 0.5f,
)

/** Hasil deteksi otomatis. */
data class ChromaDetection(val key: ChromaKey, val isGreen: Boolean, val coverage: Float)

// ---------------------------------------------------------------------------------------------
// Rumus: jarak warna di bidang Cb/Cr (BT.601), jadi terang-gelapnya hijau/biru tidak berpengaruh.
// Pemroses CPU (ekspor + pratinjau gambar) dan shader AGSL (pratinjau video, Android 13+) memakai
// rumus yang sama.
// ---------------------------------------------------------------------------------------------

private fun cbOf(r: Float, g: Float, b: Float) = -0.168736f * r - 0.331264f * g + 0.5f * b
private fun crOf(r: Float, g: Float, b: Float) = 0.5f * r - 0.418688f * g - 0.081312f * b

private class KeyParams(k: ChromaKey) {
    val kcb: Float
    val kcr: Float
    val e0: Float = k.similarity.coerceIn(0f, 1f) * 0.5f
    val e1: Float = e0 + max(k.smoothness.coerceIn(0f, 1f) * 0.4f, 0.004f)
    val spill: Float = k.spill.coerceIn(0f, 1f)

    /** 0 = merah, 1 = hijau, 2 = biru dominan pada warna kunci; -1 = warna kunci tidak jenuh (tanpa spill). */
    val dom: Int

    init {
        val r = Color.red(k.color) / 255f
        val g = Color.green(k.color) / 255f
        val b = Color.blue(k.color) / 255f
        kcb = cbOf(r, g, b)
        kcr = crOf(r, g, b)
        val mx = max(r, max(g, b))
        val avgOthers = (r + g + b - mx) / 2f
        dom = if (spill > 0f && mx - avgOthers > 0.12f) {
            if (mx == g) 1 else if (mx == b) 2 else 0
        } else -1
    }
}

object ChromaProcessor {

    /** Mengembalikan salinan bitmap dengan piksel latar dibuat transparan. */
    fun apply(src: Bitmap, k: ChromaKey): Bitmap {
        val bmp = if (src.config == Bitmap.Config.HARDWARE) src.copy(Bitmap.Config.ARGB_8888, false) else src
        val w = bmp.width
        val h = bmp.height
        val px = IntArray(w * h)
        bmp.getPixels(px, 0, w, 0, 0, w, h)
        val p = KeyParams(k)
        for (i in px.indices) px[i] = keyPixel(px[i], p)
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(px, 0, w, 0, 0, w, h)
        return out
    }

    private fun keyPixel(c: Int, p: KeyParams): Int {
        val a0 = c ushr 24
        if (a0 == 0) return 0
        var r = ((c shr 16) and 0xFF) / 255f
        var g = ((c shr 8) and 0xFF) / 255f
        var b = (c and 0xFF) / 255f
        val dcb = cbOf(r, g, b) - p.kcb
        val dcr = crOf(r, g, b) - p.kcr
        val d = sqrt(dcb * dcb + dcr * dcr)
        val t = ((d - p.e0) / (p.e1 - p.e0)).coerceIn(0f, 1f)
        val a = t * t * (3f - 2f * t)
        if (a <= 0f) return 0
        when (p.dom) {
            0 -> {
                val lim = (g + b) * 0.5f
                if (r > lim) r += (lim - r) * p.spill
            }
            1 -> {
                val lim = (r + b) * 0.5f
                if (g > lim) g += (lim - g) * p.spill
            }
            2 -> {
                val lim = (r + g) * 0.5f
                if (b > lim) b += (lim - b) * p.spill
            }
        }
        val oa = (a * a0 + 0.5f).toInt().coerceIn(0, 255)
        val outR = (r * 255f + 0.5f).toInt().coerceIn(0, 255)
        val outG = (g * 255f + 0.5f).toInt().coerceIn(0, 255)
        val outB = (b * 255f + 0.5f).toInt().coerceIn(0, 255)
        return (oa shl 24) or (outR shl 16) or (outG shl 8) or outB
    }

    /**
     * Deteksi otomatis: mencari area hijau atau biru yang dominan di bingkai, lalu memakai
     * rata-rata warnanya sebagai warna kunci. Mengembalikan null bila tidak ada layar hijau/biru.
     */
    fun detect(src: Bitmap): ChromaDetection? {
        val bmp = if (src.config == Bitmap.Config.HARDWARE) src.copy(Bitmap.Config.ARGB_8888, false) else src
        val w = bmp.width
        val h = bmp.height
        if (w <= 0 || h <= 0) return null
        val step = max(1, max(w, h) / 96)
        val hsv = FloatArray(3)
        val greens = ArrayList<Int>()
        val blues = ArrayList<Int>()
        var total = 0
        var y = 0
        while (y < h) {
            var x = 0
            while (x < w) {
                val c = bmp.getPixel(x, y)
                if ((c ushr 24) >= 200) {
                    total++
                    Color.colorToHSV(c, hsv)
                    if (hsv[1] > 0.35f && hsv[2] > 0.18f) {
                        if (hsv[0] in 80f..170f) greens.add(c)
                        else if (hsv[0] in 190f..260f) blues.add(c)
                    }
                }
                x += step
            }
            y += step
        }
        if (total < 20) return null
        val isGreen = greens.size >= blues.size
        val cluster = if (isGreen) greens else blues
        if (cluster.size < 12 || cluster.size.toFloat() / total < 0.10f) return null

        var sr = 0L
        var sg = 0L
        var sb = 0L
        for (c in cluster) {
            sr += Color.red(c)
            sg += Color.green(c)
            sb += Color.blue(c)
        }
        val n = cluster.size
        val mr = sr.toFloat() / n / 255f
        val mg = sg.toFloat() / n / 255f
        val mb = sb.toFloat() / n / 255f
        val mcb = cbOf(mr, mg, mb)
        val mcr = crOf(mr, mg, mb)
        // Sebaran warna layar (bayangan, lipatan kain) -> menentukan kemiripan otomatis
        val dists = FloatArray(n)
        for ((i, c) in cluster.withIndex()) {
            val r = Color.red(c) / 255f
            val g = Color.green(c) / 255f
            val b = Color.blue(c) / 255f
            val dcb = cbOf(r, g, b) - mcb
            val dcr = crOf(r, g, b) - mcr
            dists[i] = sqrt(dcb * dcb + dcr * dcr)
        }
        dists.sort()
        val d95 = dists[min(n - 1, (n * 0.95f).toInt())]
        val similarity = ((d95 * 1.25f + 0.03f) / 0.5f).coerceIn(0.15f, 0.75f)
        val color = Color.rgb(
            (mr * 255f + 0.5f).toInt().coerceIn(0, 255),
            (mg * 255f + 0.5f).toInt().coerceIn(0, 255),
            (mb * 255f + 0.5f).toInt().coerceIn(0, 255),
        )
        return ChromaDetection(
            ChromaKey(enabled = true, color = color, similarity = similarity, smoothness = 0.15f, spill = 0.5f),
            isGreen,
            cluster.size.toFloat() / total,
        )
    }

    /** Warna rata-rata area kecil (sekitar 5x5 piksel) di titik (u, v) = pecahan 0..1 dari bitmap. */
    fun sampleColor(src: Bitmap, u: Float, v: Float): Int? {
        val bmp = if (src.config == Bitmap.Config.HARDWARE) src.copy(Bitmap.Config.ARGB_8888, false) else src
        val cx = (u * bmp.width).toInt().coerceIn(0, bmp.width - 1)
        val cy = (v * bmp.height).toInt().coerceIn(0, bmp.height - 1)
        var r = 0
        var g = 0
        var b = 0
        var n = 0
        for (dy in -2..2) for (dx in -2..2) {
            val x = (cx + dx).coerceIn(0, bmp.width - 1)
            val y = (cy + dy).coerceIn(0, bmp.height - 1)
            val c = bmp.getPixel(x, y)
            if ((c ushr 24) < 128) continue
            r += Color.red(c)
            g += Color.green(c)
            b += Color.blue(c)
            n++
        }
        if (n == 0) return null
        return Color.rgb(r / n, g / n, b / n)
    }
}

/** Menyimpan beberapa hasil chroma key gambar terakhir agar pratinjau tidak menghitung ulang tiap frame. */
object ChromaCache {
    private val map = object : LinkedHashMap<String, Bitmap>(8, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Bitmap>?): Boolean = size > 6
    }

    @Synchronized
    fun keyed(id: String, src: Bitmap, k: ChromaKey): Bitmap {
        val key = "$id|${src.width}x${src.height}|${k.color}|${k.similarity}|${k.smoothness}|${k.spill}"
        val hit = map[key]
        if (hit != null) return hit
        val out = ChromaProcessor.apply(src, k)
        map[key] = out
        return out
    }
}

// ---------------------------------------------------------------------------------------------
// Pratinjau video langsung (Android 13+): shader AGSL lewat RenderEffect pada PlayerView.
// ---------------------------------------------------------------------------------------------

/** True bila perangkat bisa menampilkan chroma key video secara langsung di pratinjau. */
val chromaLivePreviewSupported: Boolean get() = Build.VERSION.SDK_INT >= 33

private const val CHROMA_AGSL = """
uniform shader content;
uniform float2 uKeyCbCr;
uniform float uEdge0;
uniform float uEdge1;
uniform float uSpill;
uniform float3 uDom;
half4 main(float2 coord) {
    half4 c = content.eval(coord);
    if (c.a <= 0.0) return half4(0.0);
    float3 rgb = float3(c.rgb) / max(float(c.a), 0.001);
    float cb = -0.168736 * rgb.r - 0.331264 * rgb.g + 0.5 * rgb.b;
    float cr = 0.5 * rgb.r - 0.418688 * rgb.g - 0.081312 * rgb.b;
    float d = distance(float2(cb, cr), uKeyCbCr);
    float a = smoothstep(uEdge0, uEdge1, d);
    float dom = dot(rgb, uDom);
    float oth = (rgb.r + rgb.g + rgb.b - dom) * 0.5;
    float nd = mix(dom, min(dom, oth), uSpill);
    rgb = rgb * (1.0 - uDom) + uDom * nd;
    a = a * float(c.a);
    return half4(half3(rgb * a), half(a));
}
"""

@RequiresApi(33)
private fun buildChromaEffect(k: ChromaKey): RenderEffect {
    val p = KeyParams(k)
    val sh = RuntimeShader(CHROMA_AGSL)
    sh.setFloatUniform("uKeyCbCr", p.kcb, p.kcr)
    sh.setFloatUniform("uEdge0", p.e0)
    sh.setFloatUniform("uEdge1", p.e1)
    sh.setFloatUniform("uSpill", if (p.dom >= 0) p.spill else 0f)
    sh.setFloatUniform(
        "uDom",
        if (p.dom == 0) 1f else 0f,
        if (p.dom == 1) 1f else 0f,
        if (p.dom == 2) 1f else 0f,
    )
    return RenderEffect.createRuntimeShaderEffect(sh, "content")
}

/** Memasang / melepas chroma key pada tampilan pemutar overlay video. View.tag dipakai sebagai penanda pengaturan terakhir. */
fun applyChromaPreview(v: View, k: ChromaKey) {
    if (Build.VERSION.SDK_INT < 33) return
    if (!k.enabled) {
        if (v.tag != null) {
            v.setRenderEffect(null)
            v.tag = null
        }
        return
    }
    if (v.tag == k) return
    v.setRenderEffect(buildChromaEffect(k))
    v.tag = k
}


// ---------------------------------------------------------------------------------------------
// Ekspor video utama: efek GL pada klip. Rumus sama dengan ChromaProcessor / shader AGSL.
// Hasil dikeluarkan sebagai RGB yang sudah dikalikan alfa dengan alfa 1, sehingga bagian yang
// dihapus menjadi hitam (video H.264 tidak punya kanal transparan) dan efek sesudahnya aman.
// ---------------------------------------------------------------------------------------------

private const val CK_VERTEX = """#version 100
attribute vec4 aFramePosition;
varying vec2 vUv;
void main() {
  gl_Position = aFramePosition;
  vUv = aFramePosition.xy * 0.5 + 0.5;
}
"""

private const val CK_FRAGMENT = """#version 100
precision highp float;
uniform sampler2D uTexSampler;
uniform vec2 uKeyCbCr;
uniform float uEdge0;
uniform float uEdge1;
uniform float uSpill;
uniform vec3 uDom;
varying vec2 vUv;
void main() {
  vec3 rgb = texture2D(uTexSampler, vUv).rgb;
  float cb = -0.168736 * rgb.r - 0.331264 * rgb.g + 0.5 * rgb.b;
  float cr = 0.5 * rgb.r - 0.418688 * rgb.g - 0.081312 * rgb.b;
  float d = distance(vec2(cb, cr), uKeyCbCr);
  float a = smoothstep(uEdge0, uEdge1, d);
  float dom = dot(rgb, uDom);
  float oth = (rgb.r + rgb.g + rgb.b - dom) * 0.5;
  float nd = mix(dom, min(dom, oth), uSpill);
  rgb = rgb * (1.0 - uDom) + uDom * nd;
  gl_FragColor = vec4(rgb * a, 1.0);
}
"""

/** Chroma key untuk video utama saat ekspor. Dipasang paling awal pada efek klip. */
class ChromaKeyEffect(private val key: ChromaKey) : GlEffect {
    override fun toGlShaderProgram(context: Context, useHdr: Boolean): GlShaderProgram =
        ChromaKeyProgram(useHdr, key)
}

private class ChromaKeyProgram(useHdr: Boolean, key: ChromaKey) : BaseGlShaderProgram(useHdr, 1) {
    private val p = KeyParams(key)
    private val program: GlProgram = try {
        GlProgram(CK_VERTEX, CK_FRAGMENT)
    } catch (e: Exception) {
        throw VideoFrameProcessingException(e)
    }

    init {
        program.setBufferAttribute(
            "aFramePosition",
            GlUtil.getNormalizedCoordinateBounds(),
            GlUtil.HOMOGENEOUS_COORDINATE_VECTOR_SIZE,
        )
    }

    override fun configure(inputWidth: Int, inputHeight: Int): Size = Size(inputWidth, inputHeight)

    override fun drawFrame(inputTexId: Int, presentationTimeUs: Long) {
        try {
            program.use()
            program.setSamplerTexIdUniform("uTexSampler", inputTexId, 0)
            program.setFloatsUniform("uKeyCbCr", floatArrayOf(p.kcb, p.kcr))
            program.setFloatUniform("uEdge0", p.e0)
            program.setFloatUniform("uEdge1", p.e1)
            program.setFloatUniform("uSpill", if (p.dom >= 0) p.spill else 0f)
            program.setFloatsUniform(
                "uDom",
                floatArrayOf(
                    if (p.dom == 0) 1f else 0f,
                    if (p.dom == 1) 1f else 0f,
                    if (p.dom == 2) 1f else 0f,
                ),
            )
            program.bindAttributesAndUniforms()
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        } catch (e: Exception) {
            throw VideoFrameProcessingException(e)
        }
    }

    override fun release() {
        super.release()
        try {
            program.delete()
        } catch (e: Exception) {
            throw VideoFrameProcessingException(e)
        }
    }
}
