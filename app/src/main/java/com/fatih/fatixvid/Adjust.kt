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
import kotlin.math.sqrt

/** Daftar alat di menu Efek > Sesuaikan (urutan tampil). */
enum class Adj(val label: String) {
    BRIGHTNESS("Kecerahan"),
    CONTRAST("Kontras"),
    SATURATION("Saturasi"),
    BRILLIANCE("Kecemerlangan"),
    SHARPEN("Pertajam"),
    CLARITY("Kejernihan"),
    HIGHLIGHTS("Sorotan"),
    SHADOWS("Bayangan"),
    WHITES("Putih"),
    BLACKS("Hitam"),
    TEMPERATURE("Suhu"),
    TINT("Rona"),
    FADE("Pudar"),
    VIGNETTE("Vinyet"),
}

/** Alat satu arah (0..100) atau dua arah (-100..100). */
val Adj.bipolar: Boolean get() = this != Adj.SHARPEN && this != Adj.FADE && this != Adj.VIGNETTE

/** Nilai tersimpan untuk slider 100. */
val Adj.maxStored: Float get() = if (this == Adj.BRIGHTNESS || this == Adj.CONTRAST) 0.6f else 1f

fun Clip.adj(a: Adj): Float = when (a) {
    Adj.BRIGHTNESS -> brightness
    Adj.CONTRAST -> contrast
    Adj.SATURATION -> saturation
    Adj.BRILLIANCE -> brilliance
    Adj.SHARPEN -> sharpen
    Adj.CLARITY -> clarity
    Adj.HIGHLIGHTS -> highlights
    Adj.SHADOWS -> shadows
    Adj.WHITES -> whites
    Adj.BLACKS -> blacks
    Adj.TEMPERATURE -> temperature
    Adj.TINT -> tint
    Adj.FADE -> fade
    Adj.VIGNETTE -> vignette
}

fun Clip.withAdj(a: Adj, v: Float): Clip = when (a) {
    Adj.BRIGHTNESS -> copy(brightness = v)
    Adj.CONTRAST -> copy(contrast = v)
    Adj.SATURATION -> copy(saturation = v)
    Adj.BRILLIANCE -> copy(brilliance = v)
    Adj.SHARPEN -> copy(sharpen = v)
    Adj.CLARITY -> copy(clarity = v)
    Adj.HIGHLIGHTS -> copy(highlights = v)
    Adj.SHADOWS -> copy(shadows = v)
    Adj.WHITES -> copy(whites = v)
    Adj.BLACKS -> copy(blacks = v)
    Adj.TEMPERATURE -> copy(temperature = v)
    Adj.TINT -> copy(tint = v)
    Adj.FADE -> copy(fade = v)
    Adj.VIGNETTE -> copy(vignette = v)
}

fun Clip.resetAdjust(): Clip = copy(
    brightness = 0f, contrast = 0f, saturation = 0f, brilliance = 0f, sharpen = 0f, clarity = 0f,
    highlights = 0f, shadows = 0f, whites = 0f, blacks = 0f, temperature = 0f, tint = 0f,
    fade = 0f, vignette = 0f,
)

/** Perlu tabel warna 3D (penyesuaian per piksel). */
fun Clip.needsLut(): Boolean =
    brilliance != 0f || highlights != 0f || shadows != 0f || whites != 0f || blacks != 0f ||
        temperature != 0f || tint != 0f || fade != 0f

/** Perlu shader spasial (tetangga piksel / posisi): pertajam, kejernihan, vinyet. */
fun Clip.needsSpatial(): Boolean = sharpen != 0f || clarity != 0f || vignette != 0f

/** Preset di tab "Pintar". */
enum class SmartPreset(val label: String, val apply: (Clip) -> Clip) {
    AUTO("Otomatis", { it.resetAdjust().copy(contrast = 0.06f, saturation = 0.12f, brilliance = 0.25f, sharpen = 0.25f) }),
    BRIGHT("Cerah", { it.resetAdjust().copy(brightness = 0.08f, brilliance = 0.3f, highlights = -0.15f, saturation = 0.1f) }),
    CINEMA("Sinematik", { it.resetAdjust().copy(contrast = 0.15f, saturation = -0.1f, temperature = -0.1f, fade = 0.2f, vignette = 0.3f) }),
    SOFT("Lembut", { it.resetAdjust().copy(clarity = -0.3f, fade = 0.15f, brightness = 0.04f) }),
    DRAMA("Dramatis", { it.resetAdjust().copy(contrast = 0.25f, clarity = 0.4f, shadows = -0.2f, vignette = 0.35f) }),
}

private fun to255(v: Float): Int = (v.coerceIn(0f, 1f) * 255f + 0.5f).toInt()

/**
 * Tabel warna 3D N x N x N (indeks [R][G][B]) untuk penyesuaian per piksel.
 * Rumus yang sama diperkirakan dengan ColorMatrix di pratinjau (PreviewFx.kt).
 */
fun buildLutCube(c: Clip, n: Int = 33): Array<Array<IntArray>> {
    val cube = Array(n) { Array(n) { IntArray(n) } }
    val k = 1f / (n - 1)
    for (ri in 0 until n) for (gi in 0 until n) for (bi in 0 until n) {
        var r = ri * k
        var g = gi * k
        var b = bi * k
        if (c.temperature != 0f) {
            r *= 1f + 0.2f * c.temperature
            b *= 1f - 0.2f * c.temperature
        }
        if (c.tint != 0f) {
            g *= 1f - 0.15f * c.tint
            r *= 1f + 0.06f * c.tint
            b *= 1f + 0.06f * c.tint
        }
        val l = (0.2126f * r + 0.7152f * g + 0.0722f * b).coerceIn(0f, 1f)
        val inv = 1f - l
        val d = 0.30f * c.shadows * inv * inv +
            0.25f * c.highlights * l * l +
            0.15f * c.blacks * inv * inv * inv * inv +
            0.20f * c.whites * l * l * l * l +
            0.20f * c.brilliance * inv * sqrt(inv)
        r += d
        g += d
        b += d
        if (c.fade != 0f) {
            val m = 1f - 0.25f * c.fade
            val o = 0.12f * c.fade
            r = r * m + o
            g = g * m + o
            b = b * m + o
        }
        cube[ri][gi][bi] = (0xFF shl 24) or (to255(r) shl 16) or (to255(g) shl 8) or to255(b)
    }
    return cube
}

// ---------------- Efek spasial untuk ekspor: pertajam, kejernihan, vinyet ----------------

private const val VERTEX_SHADER = """#version 100
attribute vec4 aFramePosition;
varying vec2 vTexSamplingCoord;
void main() {
  gl_Position = aFramePosition;
  vTexSamplingCoord = vec2(aFramePosition.x * 0.5 + 0.5, aFramePosition.y * 0.5 + 0.5);
}
"""

private const val FRAGMENT_SHADER = """#version 100
precision highp float;
uniform sampler2D uTexSampler;
uniform vec2 uTexel;
uniform float uSharpen;
uniform float uClarity;
uniform float uVignette;
varying vec2 vTexSamplingCoord;
void main() {
  vec2 uv = vTexSamplingCoord;
  vec3 c = texture2D(uTexSampler, uv).rgb;
  vec3 o = c;
  if (uSharpen > 0.0) {
    vec3 b = (texture2D(uTexSampler, uv + vec2(uTexel.x, 0.0)).rgb
            + texture2D(uTexSampler, uv - vec2(uTexel.x, 0.0)).rgb
            + texture2D(uTexSampler, uv + vec2(0.0, uTexel.y)).rgb
            + texture2D(uTexSampler, uv - vec2(0.0, uTexel.y)).rgb) * 0.25;
    o += (c - b) * (uSharpen * 2.0);
  }
  if (uClarity != 0.0) {
    vec2 s = uTexel * 6.0;
    vec3 b = (texture2D(uTexSampler, uv + vec2(s.x, 0.0)).rgb
            + texture2D(uTexSampler, uv - vec2(s.x, 0.0)).rgb
            + texture2D(uTexSampler, uv + vec2(0.0, s.y)).rgb
            + texture2D(uTexSampler, uv - vec2(0.0, s.y)).rgb
            + texture2D(uTexSampler, uv + s).rgb
            + texture2D(uTexSampler, uv - s).rgb
            + texture2D(uTexSampler, uv + vec2(s.x, -s.y)).rgb
            + texture2D(uTexSampler, uv + vec2(-s.x, s.y)).rgb) * 0.125;
    float l = dot(c, vec3(0.2126, 0.7152, 0.0722));
    float m = 1.0 - pow(abs(2.0 * l - 1.0), 2.0);
    o += (c - b) * (uClarity * 1.5 * m);
  }
  if (uVignette > 0.0) {
    vec2 p = (uv - 0.5) * 2.0;
    float d = length(p) / 1.41421;
    float w = smoothstep(0.45, 1.0, d);
    o *= 1.0 - uVignette * 0.9 * w;
  }
  gl_FragColor = vec4(clamp(o, 0.0, 1.0), 1.0);
}
"""

class SpatialAdjustEffect(
    private val sharpen: Float,
    private val clarity: Float,
    private val vignette: Float,
) : GlEffect {
    override fun toGlShaderProgram(context: Context, useHdr: Boolean): GlShaderProgram =
        SpatialAdjustProgram(sharpen, clarity, vignette, useHdr)

    override fun isNoOp(inputWidth: Int, inputHeight: Int): Boolean =
        sharpen == 0f && clarity == 0f && vignette == 0f
}

private class SpatialAdjustProgram(
    private val sharpen: Float,
    private val clarity: Float,
    private val vignette: Float,
    useHdr: Boolean,
) : BaseGlShaderProgram(useHdr, 1) {

    private val glProgram: GlProgram = try {
        GlProgram(VERTEX_SHADER, FRAGMENT_SHADER)
    } catch (e: Exception) {
        throw VideoFrameProcessingException(e)
    }
    private var texelX = 0f
    private var texelY = 0f

    init {
        glProgram.setBufferAttribute(
            "aFramePosition",
            GlUtil.getNormalizedCoordinateBounds(),
            GlUtil.HOMOGENEOUS_COORDINATE_VECTOR_SIZE,
        )
    }

    override fun configure(inputWidth: Int, inputHeight: Int): Size {
        texelX = 1f / inputWidth.coerceAtLeast(1)
        texelY = 1f / inputHeight.coerceAtLeast(1)
        return Size(inputWidth, inputHeight)
    }

    override fun drawFrame(inputTexId: Int, presentationTimeUs: Long) {
        try {
            glProgram.use()
            glProgram.setSamplerTexIdUniform("uTexSampler", inputTexId, 0)
            glProgram.setFloatsUniform("uTexel", floatArrayOf(texelX, texelY))
            glProgram.setFloatUniform("uSharpen", sharpen)
            glProgram.setFloatUniform("uClarity", clarity)
            glProgram.setFloatUniform("uVignette", vignette)
            glProgram.bindAttributesAndUniforms()
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        } catch (e: Exception) {
            throw VideoFrameProcessingException(e)
        }
    }

    override fun release() {
        super.release()
        try {
            glProgram.delete()
        } catch (e: Exception) {
            throw VideoFrameProcessingException(e)
        }
    }
}
