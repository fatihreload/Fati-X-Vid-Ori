@file:OptIn(UnstableApi::class)

package com.fatih.fatixvid

import android.content.Context
import android.opengl.GLES20
import androidx.media3.common.VideoFrameProcessingException
import androidx.media3.common.util.GlProgram
import androidx.media3.common.util.GlUtil
import androidx.media3.common.util.Size
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BaseGlShaderProgram
import androidx.media3.effect.GlEffect
import androidx.media3.effect.GlShaderProgram
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.sin

/**
 * Keadaan gambar pada satu saat. tx/ty = geseran (fraksi lebar/tinggi, y ke bawah),
 * rot = derajat searah jarum jam, white = campuran ke putih (0..1).
 */
data class FxFrame(
    val scale: Float = 1f,
    val tx: Float = 0f,
    val ty: Float = 0f,
    val rot: Float = 0f,
    val sat: Float = 1f,
    val r: Float = 1f,
    val g: Float = 1f,
    val b: Float = 1f,
    val white: Float = 0f,
)

/** Gabungkan beberapa efek yang aktif bersamaan menjadi satu keadaan gambar. */
fun combineFx(list: List<FxFrame>): FxFrame {
    if (list.isEmpty()) return FxFrame()
    if (list.size == 1) return list[0]
    var o = FxFrame()
    for (f in list) {
        o = FxFrame(
            scale = o.scale * f.scale,
            tx = o.tx + f.tx,
            ty = o.ty + f.ty,
            rot = o.rot + f.rot,
            sat = o.sat * f.sat,
            r = o.r * f.r,
            g = o.g * f.g,
            b = o.b * f.b,
            white = maxOf(o.white, f.white),
        )
    }
    return o
}

/** Efek layer (jalur overlay) yang berlaku ke semua teks/overlay pada waktu tMs (titik putar = tengah bingkai). */
fun overlayFxAll(all: List<Overlay>, tMs: Long): FxFrame =
    combineFx(
        all.filter { it.kind == OverlayKind.EFFECT && it.fxAll && it.fx != ClipFx.NONE && tMs >= it.startMs && tMs < it.startMs + it.durationMs }
            .sortedBy { it.layer }
            .map { it.fx.frame((tMs - it.startMs) / 1000f) }
    )

/** Efek yang menempel pada satu teks/overlay (titik putar = tengah objek). */
fun overlayFxOwn(o: Overlay, tMs: Long): FxFrame =
    if (o.kind == OverlayKind.EFFECT || o.fx == ClipFx.NONE) FxFrame()
    else o.fx.frame((tMs - o.startMs).coerceAtLeast(0L) / 1000f)

enum class FxGroup(val label: String) { GOYANG("Goyang"), ZOOM("Zoom"), KILAT("Kilat"), WARNA("Warna") }

enum class ClipFx(val label: String, val group: FxGroup?) {
    NONE("Tidak Ada", null),
    SHAKE_CAM("Kamera Goyang", FxGroup.GOYANG),
    SHAKE_SOFT("Sedikit Goyang", FxGroup.GOYANG),
    SHAKE_HARD("Guncang", FxGroup.GOYANG),
    SWING("Ayunan", FxGroup.GOYANG),
    PENDULUM("Pendulum", FxGroup.GOYANG),
    BOUNCE("Lompat", FxGroup.GOYANG),
    ZOOM_SLOW("Zoom Perlahan", FxGroup.ZOOM),
    ZOOM_OUT("Mundur", FxGroup.ZOOM),
    ZOOM_PULSE("Denyut", FxGroup.ZOOM),
    ZOOM_PUNCH("Hentakan", FxGroup.ZOOM),
    ZOOM_SPIN("Zoom Putar", FxGroup.ZOOM),
    FLASH_WHITE("Kilatan Putih", FxGroup.KILAT),
    FLASH_BLACK("Kilatan Hitam", FxGroup.KILAT),
    BLINK("Berkedip", FxGroup.KILAT),
    FLASH_COLOR("Kilatan Warna", FxGroup.KILAT),
    FADE_IN("Muncul Putih", FxGroup.KILAT),
    DISCO("Disko", FxGroup.WARNA),
    MONO_PULSE("Hitam Putih Denyut", FxGroup.WARNA),
    NEON("Neon Pink", FxGroup.WARNA),
    SUNSET("Senja", FxGroup.WARNA);

    /** t = waktu sejak awal klip, dalam detik. */
    fun frame(t: Float): FxFrame {
        fun wave(hz: Float, phase: Float = 0f) = sin(2f * PI.toFloat() * hz * t + phase)
        fun beat(period: Float) = t - floor(t / period) * period
        fun hit(period: Float, decay: Float) = exp(-beat(period) * decay)
        return when (this) {
            NONE -> FxFrame()
            SHAKE_CAM -> FxFrame(1.12f, 0.025f * wave(2.3f), 0.02f * wave(3.1f, 1f), 1.2f * wave(1.7f))
            SHAKE_SOFT -> FxFrame(1.05f, 0.01f * wave(5f), 0.008f * wave(6.5f, 2f))
            SHAKE_HARD -> FxFrame(1.18f, 0.045f * wave(9f), 0.035f * wave(11f, 1f), 2.5f * wave(7f))
            SWING -> FxFrame(1.18f, tx = 0.06f * wave(0.6f))
            PENDULUM -> FxFrame(1.25f, rot = 7f * wave(0.7f))
            BOUNCE -> FxFrame(1.15f, ty = 0.06f - 0.12f * kotlin.math.abs(wave(1f)))
            ZOOM_SLOW -> FxFrame(1f + (t * 0.06f).coerceAtMost(0.5f))
            ZOOM_OUT -> FxFrame(1f + (0.5f - t * 0.15f).coerceAtLeast(0f))
            ZOOM_PULSE -> FxFrame(1.1f + 0.08f * wave(1.2f))
            ZOOM_PUNCH -> FxFrame(1f + 0.25f * hit(1f, 7f))
            ZOOM_SPIN -> hit(1.5f, 5f).let { FxFrame(1f + 0.5f * it, rot = 12f * it) }
            FLASH_WHITE -> FxFrame(white = 0.85f * hit(1f, 8f))
            FLASH_BLACK -> (1f - 0.9f * hit(0.8f, 8f)).let { FxFrame(r = it, g = it, b = it) }
            BLINK -> (if (beat(0.5f) < 0.25f) 1f else 0.3f).let { FxFrame(r = it, g = it, b = it) }
            FLASH_COLOR -> (if (beat(0.8f) < 0.4f) 0f else 1f).let { FxFrame(sat = it, white = 0.6f * hit(0.4f, 12f)) }
            FADE_IN -> FxFrame(white = (1f - t / 0.8f).coerceIn(0f, 1f))
            DISCO -> FxFrame(
                r = 1f + 0.35f * wave(1f),
                g = 1f + 0.35f * wave(1f, 2.1f),
                b = 1f + 0.35f * wave(1f, 4.2f),
            )
            MONO_PULSE -> FxFrame(1f + 0.08f * hit(1f, 5f), sat = 1f - hit(1f, 3f))
            NEON -> FxFrame(sat = 1.3f, r = 1.25f, g = 0.8f, b = 1.2f, white = 0.08f + 0.08f * wave(1.5f))
            SUNSET -> FxFrame(1.04f, sat = 1.15f, r = 1.22f, g = 0.98f, b = 0.72f)
        }
    }
}

// ---------------- Efek ekspor (rumus sama dengan pratinjau) ----------------

private const val FX_VERTEX = """#version 100
attribute vec4 aFramePosition;
varying vec2 vUv;
void main() {
  gl_Position = aFramePosition;
  vUv = aFramePosition.xy * 0.5 + 0.5;
}
"""

private const val FX_FRAGMENT = """#version 100
precision highp float;
uniform sampler2D uTexSampler;
uniform vec2 uSize;
uniform vec2 uShift;
uniform float uScale;
uniform float uAngle;
uniform float uSat;
uniform vec3 uGain;
uniform float uWhite;
uniform vec3 uBg;
varying vec2 vUv;
void main() {
  vec2 p = (vUv - 0.5) * uSize - vec2(uShift.x, -uShift.y) * uSize;
  float c = cos(uAngle);
  float s = sin(uAngle);
  p = vec2(c * p.x - s * p.y, s * p.x + c * p.y) / uScale;
  vec2 uv = p / uSize + 0.5;
  bool inside = uv.x >= 0.0 && uv.x <= 1.0 && uv.y >= 0.0 && uv.y <= 1.0;
  vec3 col = vec3(0.0);
  if (inside) col = texture2D(uTexSampler, uv).rgb;
  float l = dot(col, vec3(0.213, 0.715, 0.072));
  col = mix(vec3(l), col, uSat) * uGain;
  vec3 outCol = inside ? clamp(col, 0.0, 1.0) : uBg;
  gl_FragColor = vec4(mix(outCol, vec3(1.0), uWhite), 1.0);
}
"""

/** Efek langsung pada klip (waktu dihitung sejak awal klip). */
class ClipFxEffect(
    private val fx: ClipFx,
    private val clip: Clip? = null,
    private val offsetMs: Long = 0L,
    private val bgColor: Int = DEFAULT_BG_COLOR,
) : GlEffect {
    override fun toGlShaderProgram(context: Context, useHdr: Boolean): GlShaderProgram {
        var firstUs = Long.MIN_VALUE
        return FxProgram(useHdr, colorToRgb(bgColor)) { us ->
            if (firstUs == Long.MIN_VALUE) firstUs = us
            // offsetMs: waktu mulai potongan ini di dalam klip (ekspor kurva kecepatan memecah klip jadi beberapa potongan)
            val local = us - firstUs + offsetMs * 1000L
            val base = fx.frame(local / 1_000_000f)
            // transformasi klip (geser/zoom/putar + keyframe) digabung dengan efek animasi
            if (clip != null && clip.hasTransform()) combineFx(listOf(base, clip.transformFrame(local / 1000L))) else base
        }
    }
}

/**
 * Efek di jalur overlay: dipasang pada komposisi (di bawah teks/gambar overlay),
 * aktif hanya pada rentang waktu masing-masing overlay bertipe EFFECT.
 */
class TimelineFxEffect(items: List<Overlay>) : GlEffect {
    private val list = items.filter { it.kind == OverlayKind.EFFECT && it.fx != ClipFx.NONE && it.durationMs > 0 }.sortedBy { it.layer }

    override fun toGlShaderProgram(context: Context, useHdr: Boolean): GlShaderProgram =
        FxProgram(useHdr) { us ->
            val tMs = us / 1000L
            combineFx(
                list.filter { tMs >= it.startMs && tMs < it.startMs + it.durationMs }
                    .map { it.fx.frame((us - it.startMs * 1000L) / 1_000_000f) }
            )
        }
}

private fun colorToRgb(c: Int): FloatArray =
    floatArrayOf(((c shr 16) and 0xFF) / 255f, ((c shr 8) and 0xFF) / 255f, (c and 0xFF) / 255f)

private class FxProgram(
    useHdr: Boolean,
    private val bg: FloatArray = floatArrayOf(0f, 0f, 0f),
    private val frameAt: (Long) -> FxFrame,
) : BaseGlShaderProgram(useHdr, 1) {
    private val program: GlProgram = try {
        GlProgram(FX_VERTEX, FX_FRAGMENT)
    } catch (e: Exception) {
        throw VideoFrameProcessingException(e)
    }
    private var w = 1f
    private var h = 1f

    init {
        program.setBufferAttribute(
            "aFramePosition",
            GlUtil.getNormalizedCoordinateBounds(),
            GlUtil.HOMOGENEOUS_COORDINATE_VECTOR_SIZE,
        )
    }

    override fun configure(inputWidth: Int, inputHeight: Int): Size {
        w = inputWidth.coerceAtLeast(1).toFloat()
        h = inputHeight.coerceAtLeast(1).toFloat()
        return Size(inputWidth, inputHeight)
    }

    override fun drawFrame(inputTexId: Int, presentationTimeUs: Long) {
        val f = frameAt(presentationTimeUs)
        try {
            program.use()
            program.setSamplerTexIdUniform("uTexSampler", inputTexId, 0)
            program.setFloatsUniform("uSize", floatArrayOf(w, h))
            program.setFloatsUniform("uShift", floatArrayOf(f.tx, f.ty))
            program.setFloatUniform("uScale", f.scale)
            program.setFloatUniform("uAngle", Math.toRadians(f.rot.toDouble()).toFloat())
            program.setFloatUniform("uSat", f.sat)
            program.setFloatsUniform("uGain", floatArrayOf(f.r, f.g, f.b))
            program.setFloatUniform("uWhite", f.white)
            program.setFloatsUniform("uBg", bg)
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
