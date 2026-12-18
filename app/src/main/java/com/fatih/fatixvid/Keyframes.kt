package com.fatih.fatixvid

import kotlin.math.abs

/**
 * Satu keyframe. t = ms sejak awal objek (klip: waktu keluaran setelah kecepatan).
 * Overlay : x, y = posisi tengah (-1..1), s = ukuran (sama dengan Overlay.size), r = putaran (derajat).
 * Klip    : x, y = geseran (fraksi lebar/tinggi), s = pembesaran (1 = asli), r = putaran tambahan (derajat).
 */
data class Keyframe(val t: Long, val x: Float, val y: Float, val s: Float, val r: Float)

data class KfValue(val x: Float, val y: Float, val s: Float, val r: Float)

/** Dua keyframe dianggap sama posisi bila jaraknya kurang dari ini (kira-kira satu frame). */
const val KF_TOL_MS = 45L

fun Keyframe.value(): KfValue = KfValue(x, y, s, r)

/** Nilai pada waktu t (interpolasi linear). Tanpa keyframe -> nilai dasar. */
fun interpKf(kfs: List<Keyframe>, t: Long, base: KfValue): KfValue {
    if (kfs.isEmpty()) return base
    if (t <= kfs.first().t) return kfs.first().value()
    if (t >= kfs.last().t) return kfs.last().value()
    for (i in 0 until kfs.size - 1) {
        val a = kfs[i]
        val b = kfs[i + 1]
        if (t >= a.t && t <= b.t) {
            val u = (t - a.t).toFloat() / (b.t - a.t).coerceAtLeast(1L).toFloat()
            return KfValue(
                a.x + (b.x - a.x) * u,
                a.y + (b.y - a.y) * u,
                a.s + (b.s - a.s) * u,
                a.r + (b.r - a.r) * u,
            )
        }
    }
    return kfs.last().value()
}

/** Tambah / ganti keyframe di waktu t (yang berdekatan ditimpa), hasil terurut. */
fun upsertKf(list: List<Keyframe>, t: Long, v: KfValue): List<Keyframe> =
    (list.filter { abs(it.t - t) > KF_TOL_MS } + Keyframe(t, v.x, v.y, v.s, v.r)).sortedBy { it.t }

/** Overlay dengan posisi/ukuran/putaran sesuai keyframe pada waktu timeline tMs. */
fun Overlay.at(tMs: Long): Overlay {
    if (keyframes.isEmpty()) return this
    val v = interpKf(keyframes, (tMs - startMs).coerceIn(0L, durationMs), KfValue(x, y, size, rotation))
    return copy(x = v.x, y = v.y, size = v.s, rotation = v.r)
}

fun Clip.transformAt(localMs: Long): KfValue =
    interpKf(keyframes, localMs.coerceAtLeast(0L), KfValue(tx, ty, zoom, tilt))

fun Clip.hasTransform(): Boolean =
    keyframes.isNotEmpty() || tx != 0f || ty != 0f || zoom != 1f || tilt != 0f

/** Transformasi klip sebagai FxFrame (dipakai pratinjau dan ekspor bersama efek). */
fun Clip.transformFrame(localMs: Long): FxFrame {
    val v = transformAt(localMs)
    return FxFrame(scale = v.s, tx = v.x, ty = v.y, rot = v.r)
}
