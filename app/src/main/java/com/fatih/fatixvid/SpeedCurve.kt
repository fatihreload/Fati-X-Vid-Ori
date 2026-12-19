package com.fatih.fatixvid

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.roundToLong

const val SPEED_CURVE_MIN = 0.1f
const val SPEED_CURVE_MAX = 10f
private const val SPEED_STEPS = 240

/** Satu titik kurva kecepatan: posisi di berkas sumber (ms, mutlak) dan kelipatan kecepatan di titik itu. */
data class SpeedPoint(val srcMs: Long, val speed: Float)

/**
 * Potongan kecepatan tetap yang dipakai saat ekspor. [srcStartMs]..[srcEndMs] = bagian berkas sumber,
 * [outStartMs] = waktu mulai di keluaran (relatif terhadap awal klip), [speed] = kecepatan rata-rata potongan.
 */
data class SpeedSegment(val srcStartMs: Long, val srcEndMs: Long, val outStartMs: Long, val speed: Float)

/**
 * Tabel waktu untuk satu klip dengan kurva kecepatan. Rentang klip dibagi [SPEED_STEPS] langkah sama panjang
 * di sumber; tiap langkah memakai kecepatan di tengahnya (interpolasi logaritmik antar titik), sehingga
 * waktu keluaran = jumlah (panjang langkah / kecepatan). Dari tabel ini dihitung durasi dan pemetaan
 * waktu keluaran <-> waktu sumber.
 */
class SpeedTable(private val trimStart: Long, trimEnd: Long, points: List<SpeedPoint>) {
    private val pts = points.sortedBy { it.srcMs }
    val span: Double = (trimEnd - trimStart).coerceAtLeast(1L).toDouble()
    private val stepV = FloatArray(SPEED_STEPS)
    private val cum = DoubleArray(SPEED_STEPS + 1)

    init {
        for (i in 0 until SPEED_STEPS) {
            val mid = trimStart + (i + 0.5) / SPEED_STEPS * span
            stepV[i] = speedAtSrc(mid)
            cum[i + 1] = cum[i] + (span / SPEED_STEPS) / stepV[i]
        }
    }

    val totalOut: Double get() = cum[SPEED_STEPS]

    /** Kecepatan di posisi sumber mutlak [abs] (ms). */
    fun speedAtSrc(abs: Double): Float {
        if (pts.isEmpty()) return 1f
        if (abs <= pts.first().srcMs) return pts.first().speed.coerceIn(SPEED_CURVE_MIN, SPEED_CURVE_MAX)
        if (abs >= pts.last().srcMs) return pts.last().speed.coerceIn(SPEED_CURVE_MIN, SPEED_CURVE_MAX)
        var i = 0
        while (i < pts.size - 2 && abs >= pts[i + 1].srcMs) i++
        val a = pts[i]
        val b = pts[i + 1]
        val f = ((abs - a.srcMs) / (b.srcMs - a.srcMs).coerceAtLeast(1L)).coerceIn(0.0, 1.0)
        val la = ln(a.speed.coerceIn(SPEED_CURVE_MIN, SPEED_CURVE_MAX).toDouble())
        val lb = ln(b.speed.coerceIn(SPEED_CURVE_MIN, SPEED_CURVE_MAX).toDouble())
        return exp(la + f * (lb - la)).toFloat().coerceIn(SPEED_CURVE_MIN, SPEED_CURVE_MAX)
    }

    /** Waktu keluaran [out] (ms sejak awal klip) -> posisi sumber (ms sejak awal pangkas). */
    fun outToSrcOff(out: Double): Double {
        if (out <= 0.0) return out * stepV[0]
        if (out >= totalOut) return span + (out - totalOut) * stepV[SPEED_STEPS - 1]
        var lo = 0
        var hi = SPEED_STEPS
        while (hi - lo > 1) {
            val m = (lo + hi) / 2
            if (cum[m] <= out) lo = m else hi = m
        }
        val f = (out - cum[lo]) / (cum[lo + 1] - cum[lo])
        return (lo + f) / SPEED_STEPS * span
    }

    /** Posisi sumber (ms sejak awal pangkas) -> waktu keluaran (ms sejak awal klip). */
    fun srcOffToOut(off: Double): Double {
        if (off <= 0.0) return off / stepV[0]
        if (off >= span) return totalOut + (off - span) / stepV[SPEED_STEPS - 1]
        val pos = off / span * SPEED_STEPS
        val i = pos.toInt().coerceIn(0, SPEED_STEPS - 1)
        return cum[i] + (pos - i) * (cum[i + 1] - cum[i])
    }

    /** Potongan berkecepatan tetap untuk ekspor (maksimal sekitar [maxSegments] potongan). */
    fun segments(trimEnd: Long, maxSegments: Int = 28): List<SpeedSegment> {
        var tol = 0.15
        while (true) {
            val segs = buildSegments(trimEnd, tol)
            if (segs.size <= maxSegments || tol > 3.0) return segs
            tol *= 1.4
        }
    }

    private fun buildSegments(trimEnd: Long, tol: Double): List<SpeedSegment> {
        val minSteps = max(1, (SPEED_STEPS * 150.0 / span).toInt())
        val bounds = mutableListOf(0)
        var ref = stepV[0]
        for (i in 1 until SPEED_STEPS) {
            val v = stepV[i]
            if (i - bounds.last() >= minSteps && abs(ln((v / ref).toDouble())) > tol) {
                bounds += i
                ref = v
            }
        }
        bounds += SPEED_STEPS
        // potongan terakhir yang terlalu pendek digabung ke potongan sebelumnya
        if (bounds.size > 2 && SPEED_STEPS - bounds[bounds.size - 2] < minSteps) bounds.removeAt(bounds.size - 2)
        val out = ArrayList<SpeedSegment>()
        for (k in 0 until bounds.size - 1) {
            val b0 = bounds[k]
            val b1 = bounds[k + 1]
            val s0 = trimStart + (b0.toDouble() / SPEED_STEPS * span).roundToLong()
            val s1 = if (b1 == SPEED_STEPS) trimEnd else trimStart + (b1.toDouble() / SPEED_STEPS * span).roundToLong()
            val outLen = (cum[b1] - cum[b0]).coerceAtLeast(1.0)
            val sp = ((s1 - s0).coerceAtLeast(1L) / outLen).toFloat().coerceIn(SPEED_CURVE_MIN, SPEED_CURVE_MAX)
            out += SpeedSegment(s0, s1, cum[b0].roundToLong(), sp)
        }
        return out
    }
}
