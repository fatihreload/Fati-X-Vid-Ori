package com.fatih.fatixvid

/** Kategori di baris tab panel Filter. FEATURED menampilkan filter bertanda `featured`. */
enum class FilterCat(val label: String) {
    FEATURED("Unggulan"),
    CINEMA("Sinema"),
    PORTRAIT("Potret"),
    LANDSCAPE("Pemandangan"),
    VINTAGE("Vintage"),
    MONO("Hitam Putih"),
    CHRISTMAS("Natal 🎄"),
    NEWYEAR("Tahun Baru 🎆"),
}

/**
 * Resep warna satu filter. Semua langkah bersifat linear per saluran, sehingga bisa digabung
 * menjadi satu matriks 3x3 + offset yang dipakai sama persis oleh pratinjau (ColorMatrix) dan ekspor (tabel warna 3D).
 */
data class FilterSpec(
    val sat: Float = 1f,          // saturasi (1 = asli)
    val contrast: Float = 0f,     // -1..1
    val brightness: Float = 0f,   // tambahan 0..1
    val r: Float = 1f,            // penguatan saluran
    val g: Float = 1f,
    val b: Float = 1f,
    val shadowR: Float = 0f,      // warna di area gelap
    val shadowG: Float = 0f,
    val shadowB: Float = 0f,
    val highR: Float = 0f,        // warna di area terang
    val highG: Float = 0f,
    val highB: Float = 0f,
    val fade: Float = 0f,         // 0..1, hitam terangkat
)

const val BAR_BROWN = 0xFF8B5A2BL
const val BAR_NAVY = 0xFF1B2470L
const val BAR_SKY = 0xFF4FA8E0L
const val BAR_GREEN = 0xFF2F6B4AL
const val BAR_ORANGE = 0xFFC2702AL
const val BAR_MONO = 0xFF141414L
const val BAR_ROSE = 0xFF9C3F5EL
const val BAR_TEAL = 0xFF1C6E78L
const val BAR_PURPLE = 0xFF58398FL
const val BAR_RED = 0xFF9E2B2BL
const val BAR_GOLD = 0xFFA8801FL
const val BAR_SLATE = 0xFF3E4A5CL

/**
 * Daftar filter. `img` = indeks gambar contoh di thumbnail:
 * 0 pantai, 1 senja, 2 hutan, 3 potret, 4 kota, 5 mercusuar, 6 gunung.
 */
enum class VidFilter(
    val label: String,
    val cat: FilterCat = FilterCat.FEATURED,
    val featured: Boolean = false,
    val bar: Long = BAR_BROWN,
    val img: Int = 0,
    val spec: FilterSpec = FilterSpec(),
) {
    NORMAL("Normal"),

    // ----- Peningkatan (Unggulan) -----
    TINGKATKAN("Tingkatkan", cat = FilterCat.FEATURED, featured = true, bar = BAR_BROWN, img = 3, spec = FilterSpec(sat = 1.18f, contrast = 0.10f, brightness = 0.01f)),
    K4("4K", cat = FilterCat.FEATURED, featured = true, bar = BAR_BROWN, img = 2, spec = FilterSpec(sat = 1.12f, contrast = 0.14f, r = 1.02f, b = 1.02f)),
    JELAS2("Jelas 2", cat = FilterCat.FEATURED, featured = true, bar = BAR_BROWN, img = 3, spec = FilterSpec(sat = 1.30f, contrast = 0.18f, b = 1.04f)),
    KUALITAS2("Kualitas II", cat = FilterCat.FEATURED, featured = true, bar = BAR_NAVY, img = 4, spec = FilterSpec(sat = 1.20f, contrast = 0.12f, r = 1.03f)),
    PERBAIKAN("Perbaikan Warna", cat = FilterCat.FEATURED, featured = true, bar = BAR_BROWN, img = 3, spec = FilterSpec(sat = 1.15f, contrast = 0.06f, r = 1.04f, b = 1.02f, shadowB = 0.02f)),
    JELAS("Jelas", cat = FilterCat.FEATURED, featured = true, bar = BAR_BROWN, img = 3, spec = FilterSpec(sat = 1.35f, contrast = 0.20f)),
    HD_CAM("HD Cam", cat = FilterCat.FEATURED, featured = true, bar = BAR_ORANGE, img = 3, spec = FilterSpec(sat = 1.18f, contrast = 0.14f, r = 1.02f)),
    K8("8K", cat = FilterCat.FEATURED, featured = true, bar = BAR_BROWN, img = 2, spec = FilterSpec(sat = 1.15f, contrast = 0.20f, g = 1.02f, brightness = -0.01f)),
    FOKUS_TAJAM("Fokus Tajam", cat = FilterCat.FEATURED, featured = true, bar = BAR_NAVY, img = 5, spec = FilterSpec(sat = 1.10f, contrast = 0.22f)),
    VIVID("Vivid", cat = FilterCat.FEATURED, featured = true, bar = BAR_BROWN, img = 0, spec = FilterSpec(sat = 1.45f, contrast = 0.10f)),
    VIVID_VERSE("Vivid Verse", cat = FilterCat.FEATURED, featured = true, bar = BAR_SKY, img = 0, spec = FilterSpec(sat = 1.50f, contrast = 0.12f)),
    BOLD("Bold Saturasi", cat = FilterCat.FEATURED, featured = true, bar = BAR_ORANGE, img = 3, spec = FilterSpec(sat = 1.70f, contrast = 0.12f)),
    KAYA_WARNA("Kaya Warna", cat = FilterCat.FEATURED, featured = true, bar = BAR_ROSE, img = 3, spec = FilterSpec(sat = 1.45f, contrast = 0.10f, r = 1.02f)),
    MENCERAHKAN("Mencerahkan", cat = FilterCat.FEATURED, featured = true, bar = BAR_SKY, img = 5, spec = FilterSpec(sat = 1.08f, contrast = -0.02f, brightness = 0.07f)),

    // ----- Pemandangan -----
    LANGIT("Langit Cerah", cat = FilterCat.LANDSCAPE, featured = true, bar = BAR_SKY, img = 0, spec = FilterSpec(sat = 1.25f, contrast = 0.08f, brightness = 0.03f, r = 0.96f, b = 1.12f)),
    MUSIM_PANAS("Musim Panas", cat = FilterCat.LANDSCAPE, featured = true, bar = BAR_ORANGE, img = 0, spec = FilterSpec(sat = 1.25f, brightness = 0.02f, r = 1.10f, g = 1.03f, b = 0.92f)),
    JERNIH("Jernih", cat = FilterCat.LANDSCAPE, featured = true, bar = BAR_SKY, img = 5, spec = FilterSpec(sat = 1.10f, contrast = 0.10f, r = 0.98f, b = 1.06f)),
    MALADEWA("Maladewa", cat = FilterCat.LANDSCAPE, featured = true, bar = BAR_TEAL, img = 5, spec = FilterSpec(sat = 1.35f, contrast = 0.10f, r = 0.92f, g = 1.05f, b = 1.12f)),
    HIJAU_ALAMI("Hijau Alami", cat = FilterCat.LANDSCAPE, featured = true, bar = BAR_GREEN, img = 2, spec = FilterSpec(sat = 1.20f, r = 0.97f, g = 1.10f, b = 0.94f)),
    DANAU_HIJAU("Danau Hijau", cat = FilterCat.LANDSCAPE, featured = true, bar = BAR_GREEN, img = 6, spec = FilterSpec(sat = 1.20f, contrast = 0.10f, r = 0.90f, g = 1.08f, b = 1.04f)),
    SENJA_EMAS("Senja Keemasan", cat = FilterCat.LANDSCAPE, featured = true, bar = BAR_ORANGE, img = 1, spec = FilterSpec(sat = 1.30f, contrast = 0.12f, r = 1.15f, g = 1.04f, b = 0.82f, shadowR = 0.04f, shadowB = 0.04f)),
    BIRU_LAUT("Biru Laut", cat = FilterCat.LANDSCAPE, bar = BAR_SKY, img = 5, spec = FilterSpec(sat = 1.30f, contrast = 0.10f, r = 0.90f, b = 1.18f)),
    KABUT_BIRU("Kabut Biru", cat = FilterCat.LANDSCAPE, featured = true, bar = BAR_SLATE, img = 6, spec = FilterSpec(sat = 0.90f, brightness = 0.03f, r = 0.94f, b = 1.10f, fade = 0.25f)),
    PAGI_KABUT("Pagi Berkabut", cat = FilterCat.LANDSCAPE, bar = BAR_SLATE, img = 2, spec = FilterSpec(sat = 0.85f, brightness = 0.04f, g = 1.02f, b = 1.05f, fade = 0.30f)),
    MUSIM_GUGUR("Musim Gugur", cat = FilterCat.LANDSCAPE, bar = BAR_ORANGE, img = 2, spec = FilterSpec(sat = 1.25f, contrast = 0.08f, r = 1.14f, b = 0.82f)),
    WARM("Hangat", cat = FilterCat.LANDSCAPE, featured = true, bar = BAR_ORANGE, img = 0, spec = FilterSpec(r = 1.15f, b = 0.88f)),
    COOL("Dingin", cat = FilterCat.LANDSCAPE, featured = true, bar = BAR_SKY, img = 6, spec = FilterSpec(r = 0.88f, b = 1.15f)),

    // ----- Sinema -----
    JINGGA_BIRU("Jingga Biru", cat = FilterCat.CINEMA, featured = true, bar = BAR_TEAL, img = 5, spec = FilterSpec(sat = 1.20f, contrast = 0.14f, shadowG = 0.02f, shadowB = 0.06f, highR = 0.07f, highG = 0.02f, highB = -0.05f)),
    SINEMATIK_BIRU("Sinematik Biru", cat = FilterCat.CINEMA, featured = true, bar = BAR_NAVY, img = 4, spec = FilterSpec(sat = 1.05f, contrast = 0.18f, brightness = -0.02f, r = 0.90f, b = 1.12f, shadowB = 0.04f)),
    HOLLYWOOD("Hollywood", cat = FilterCat.CINEMA, featured = true, bar = BAR_NAVY, img = 3, spec = FilterSpec(sat = 1.15f, contrast = 0.22f, shadowG = 0.02f, shadowB = 0.05f, highR = 0.06f, highG = 0.02f, highB = -0.03f)),
    DRAMA("Drama Kelam", cat = FilterCat.CINEMA, featured = true, bar = 0xFF2A2A2AL, img = 3, spec = FilterSpec(sat = 0.80f, contrast = 0.30f, brightness = -0.05f, r = 0.95f, g = 0.97f, shadowB = 0.03f)),
    FILM_DINGIN("Film Dingin", cat = FilterCat.CINEMA, featured = true, bar = BAR_NAVY, img = 3, spec = FilterSpec(sat = 0.90f, contrast = 0.12f, r = 0.92f, g = 0.98f, b = 1.10f, fade = 0.10f)),
    FILM("Film", cat = FilterCat.CINEMA, featured = true, bar = BAR_SLATE, img = 4, spec = FilterSpec(sat = 0.95f, contrast = 0.10f, r = 1.04f, b = 0.96f, fade = 0.15f)),
    MALAM_BIRU("Malam Biru", cat = FilterCat.CINEMA, bar = BAR_NAVY, img = 4, spec = FilterSpec(sat = 1.10f, contrast = 0.15f, brightness = -0.06f, r = 0.85f, b = 1.20f)),
    EPIK("Epik", cat = FilterCat.CINEMA, bar = BAR_PURPLE, img = 5, spec = FilterSpec(sat = 1.25f, contrast = 0.25f, g = 0.98f, shadowB = 0.03f)),
    HIJAU_KELAM("Hijau Kelam", cat = FilterCat.CINEMA, bar = BAR_GREEN, img = 4, spec = FilterSpec(sat = 0.90f, contrast = 0.18f, r = 0.85f, g = 1.10f, b = 0.90f)),

    // ----- Potret -----
    BERSINAR("Bersinar", cat = FilterCat.PORTRAIT, featured = true, bar = BAR_ROSE, img = 3, spec = FilterSpec(sat = 1.08f, contrast = -0.04f, brightness = 0.05f, r = 1.05f, fade = 0.08f)),
    KEBAHAGIAAN("Kebahagiaan", cat = FilterCat.PORTRAIT, featured = true, bar = BAR_ORANGE, img = 3, spec = FilterSpec(sat = 1.25f, brightness = 0.03f, r = 1.06f, g = 1.03f, b = 0.96f)),
    KULIT_HALUS("Kulit Halus", cat = FilterCat.PORTRAIT, bar = BAR_ROSE, img = 3, spec = FilterSpec(sat = 1.05f, contrast = -0.08f, brightness = 0.04f, r = 1.04f, b = 0.98f, fade = 0.10f)),
    BOKEH("Bokeh", cat = FilterCat.PORTRAIT, featured = true, bar = BAR_BROWN, img = 3, spec = FilterSpec(sat = 1.10f, contrast = -0.05f, brightness = 0.03f, r = 1.03f, fade = 0.12f)),
    MAWAR("Mawar", cat = FilterCat.PORTRAIT, bar = BAR_ROSE, img = 3, spec = FilterSpec(sat = 1.15f, brightness = 0.03f, r = 1.10f, g = 0.96f, b = 1.02f, highR = 0.03f, highB = 0.02f)),
    KRIM("Krim", cat = FilterCat.PORTRAIT, bar = BAR_GOLD, img = 3, spec = FilterSpec(sat = 0.95f, brightness = 0.03f, r = 1.06f, g = 1.03f, b = 0.94f, fade = 0.18f)),
    PERSIK("Persik", cat = FilterCat.PORTRAIT, bar = BAR_ORANGE, img = 3, spec = FilterSpec(sat = 1.10f, brightness = 0.04f, r = 1.08f, b = 0.95f, highR = 0.02f, fade = 0.10f)),

    // ----- Vintage -----
    RETRO("Retro 70an", cat = FilterCat.VINTAGE, featured = true, bar = BAR_ORANGE, img = 0, spec = FilterSpec(sat = 0.90f, contrast = -0.05f, r = 1.10f, b = 0.80f, fade = 0.30f)),
    KODAK("Kodak Emas", cat = FilterCat.VINTAGE, featured = true, bar = BAR_GOLD, img = 0, spec = FilterSpec(sat = 1.25f, contrast = 0.10f, r = 1.12f, g = 1.04f, b = 0.86f, fade = 0.08f)),
    POLAROID("Polaroid", cat = FilterCat.VINTAGE, bar = BAR_GOLD, img = 3, spec = FilterSpec(sat = 1.10f, contrast = 0.06f, r = 1.06f, g = 1.02f, b = 0.94f, shadowG = 0.02f, shadowB = 0.04f, highR = 0.02f, highG = 0.02f, fade = 0.22f)),
    KASET("Kaset Lama", cat = FilterCat.VINTAGE, bar = BAR_PURPLE, img = 4, spec = FilterSpec(sat = 0.80f, contrast = 0.08f, r = 1.05f, g = 0.98f, b = 1.04f, shadowR = 0.04f, shadowB = 0.05f, fade = 0.28f)),
    SORE_SENDU("Sore Sendu", cat = FilterCat.VINTAGE, bar = BAR_ROSE, img = 1, spec = FilterSpec(sat = 0.90f, brightness = 0.02f, r = 1.10f, g = 0.98f, b = 0.90f, shadowR = 0.03f, shadowB = 0.04f, fade = 0.20f)),
    SEPIA("Sepia", cat = FilterCat.VINTAGE, bar = BAR_GOLD, img = 2, spec = FilterSpec(sat = 0f, r = 1.2f, b = 0.75f)),
    FADED("Pudar", cat = FilterCat.VINTAGE, bar = BAR_SLATE, img = 6, spec = FilterSpec(sat = 0.6f, contrast = -0.1f)),

    // ----- Hitam putih -----
    BW("Hitam Putih", cat = FilterCat.MONO, featured = true, bar = BAR_MONO, img = 3, spec = FilterSpec(sat = 0f)),
    NOIR("Noir", cat = FilterCat.MONO, bar = BAR_MONO, img = 3, spec = FilterSpec(sat = 0f, contrast = 0.35f, brightness = -0.03f)),
    ABU_BIRU("Abu-abu Biru", cat = FilterCat.MONO, featured = true, bar = BAR_SLATE, img = 5, spec = FilterSpec(sat = 0f, contrast = 0.15f, r = 0.92f, b = 1.10f, fade = 0.10f)),
    HP_LEMBUT("Hitam Putih Lembut", cat = FilterCat.MONO, bar = BAR_MONO, img = 6, spec = FilterSpec(sat = 0f, contrast = -0.05f, brightness = 0.03f, fade = 0.20f)),
    PERAK("Perak", cat = FilterCat.MONO, bar = BAR_MONO, img = 4, spec = FilterSpec(sat = 0f, contrast = 0.20f, brightness = 0.05f, b = 1.03f)),

    // ----- Natal -----
    NATAL_HANGAT("Natal Hangat", cat = FilterCat.CHRISTMAS, bar = BAR_RED, img = 0, spec = FilterSpec(sat = 1.25f, contrast = 0.10f, r = 1.12f, g = 0.98f, b = 0.88f)),
    SALJU("Salju Natal", cat = FilterCat.CHRISTMAS, bar = BAR_SKY, img = 6, spec = FilterSpec(sat = 0.95f, contrast = 0.05f, brightness = 0.05f, r = 0.96f, b = 1.10f, fade = 0.10f)),
    POHON_NATAL("Pohon Natal", cat = FilterCat.CHRISTMAS, bar = BAR_GREEN, img = 2, spec = FilterSpec(sat = 1.35f, contrast = 0.10f, r = 1.06f, g = 1.08f, b = 0.90f)),
    LONCENG("Lonceng Emas", cat = FilterCat.CHRISTMAS, bar = BAR_GOLD, img = 4, spec = FilterSpec(sat = 1.20f, contrast = 0.12f, r = 1.14f, g = 1.06f, b = 0.80f)),

    // ----- Tahun baru -----
    KEMBANG_API("Kembang Api", cat = FilterCat.NEWYEAR, bar = BAR_PURPLE, img = 4, spec = FilterSpec(sat = 1.30f, contrast = 0.20f, r = 1.05f, b = 1.08f, shadowR = 0.03f, shadowB = 0.06f)),
    NEON("Pesta Neon", cat = FilterCat.NEWYEAR, bar = BAR_PURPLE, img = 4, spec = FilterSpec(sat = 1.60f, contrast = 0.18f, r = 1.08f, g = 0.92f, b = 1.10f)),
    EMAS_MALAM("Emas Malam", cat = FilterCat.NEWYEAR, bar = BAR_GOLD, img = 4, spec = FilterSpec(sat = 1.20f, contrast = 0.15f, brightness = -0.02f, r = 1.15f, g = 1.05f, b = 0.78f)),
    KONFETI("Konfeti", cat = FilterCat.NEWYEAR, bar = BAR_ROSE, img = 3, spec = FilterSpec(sat = 1.50f, contrast = 0.10f, brightness = 0.03f, r = 1.04f, b = 1.04f)),
}

/** Matriks warna 3x3 (baris-utama) + offset 0..1. */
class FilterXform(val m: FloatArray, val t: FloatArray) {
    /** Format ColorMatrix Android / Compose (4x5, offset dalam skala 0..255). */
    fun colorMatrixArray(): FloatArray = floatArrayOf(
        m[0], m[1], m[2], 0f, t[0] * 255f,
        m[3], m[4], m[5], 0f, t[1] * 255f,
        m[6], m[7], m[8], 0f, t[2] * 255f,
        0f, 0f, 0f, 1f, 0f,
    )
}

private class XformBuilder {
    val m = floatArrayOf(1f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 1f)
    val t = floatArrayOf(0f, 0f, 0f)

    /** Terapkan langkah baru: out = A * out + ta. */
    fun mix(a: FloatArray, ta: FloatArray) {
        val nm = FloatArray(9)
        val nt = FloatArray(3)
        for (i in 0..2) {
            for (j in 0..2) {
                nm[i * 3 + j] = a[i * 3] * m[j] + a[i * 3 + 1] * m[3 + j] + a[i * 3 + 2] * m[6 + j]
            }
            nt[i] = a[i * 3] * t[0] + a[i * 3 + 1] * t[1] + a[i * 3 + 2] * t[2] + ta[i]
        }
        for (i in 0..8) m[i] = nm[i]
        for (i in 0..2) t[i] = nt[i]
    }

    fun perChannel(sr: Float, sg: Float, sb: Float, dr: Float, dg: Float, db: Float) =
        mix(floatArrayOf(sr, 0f, 0f, 0f, sg, 0f, 0f, 0f, sb), floatArrayOf(dr, dg, db))
}

/** Matriks gabungan filter pada intensitas [strength] (0..1). */
fun VidFilter.xform(strength: Float = 1f): FilterXform {
    val s = spec
    val x = XformBuilder()
    if (s.sat != 1f) {
        val lr = 0.213f
        val lg = 0.715f
        val lb = 0.072f
        val k = 1f - s.sat
        x.mix(
            floatArrayOf(
                k * lr + s.sat, k * lg, k * lb,
                k * lr, k * lg + s.sat, k * lb,
                k * lr, k * lg, k * lb + s.sat,
            ),
            floatArrayOf(0f, 0f, 0f),
        )
    }
    if (s.contrast != 0f) {
        val k = (1f + s.contrast).coerceAtLeast(0.1f)
        val o = 0.5f * (1f - k)
        x.perChannel(k, k, k, o, o, o)
    }
    if (s.brightness != 0f) x.perChannel(1f, 1f, 1f, s.brightness, s.brightness, s.brightness)
    if (s.r != 1f || s.g != 1f || s.b != 1f) x.perChannel(s.r, s.g, s.b, 0f, 0f, 0f)
    if (s.shadowR != 0f || s.shadowG != 0f || s.shadowB != 0f || s.highR != 0f || s.highG != 0f || s.highB != 0f) {
        // x' = x + sh * (1 - x) + hi * x
        x.perChannel(
            1f - s.shadowR + s.highR, 1f - s.shadowG + s.highG, 1f - s.shadowB + s.highB,
            s.shadowR, s.shadowG, s.shadowB,
        )
    }
    if (s.fade != 0f) {
        val g = 1f - 0.25f * s.fade
        val o = 0.12f * s.fade
        x.perChannel(g, g, g, o, o, o)
    }
    val st = strength.coerceIn(0f, 1f)
    val m = FloatArray(9) { i ->
        val id = if (i % 4 == 0) 1f else 0f
        id * (1f - st) + x.m[i] * st
    }
    val t = FloatArray(3) { x.t[it] * st }
    return FilterXform(m, t)
}

private fun cube255(v: Float): Int = (v.coerceIn(0f, 1f) * 255f + 0.5f).toInt()

/** Tabel warna 3D [R][G][B] untuk ekspor; rumusnya identik dengan pratinjau. */
fun buildFilterCube(f: VidFilter, strength: Float, n: Int = 33): Array<Array<IntArray>> {
    val x = f.xform(strength)
    val cube = Array(n) { Array(n) { IntArray(n) } }
    val k = 1f / (n - 1)
    for (ri in 0 until n) for (gi in 0 until n) for (bi in 0 until n) {
        val r = ri * k
        val g = gi * k
        val b = bi * k
        val outR = x.m[0] * r + x.m[1] * g + x.m[2] * b + x.t[0]
        val outG = x.m[3] * r + x.m[4] * g + x.m[5] * b + x.t[1]
        val outB = x.m[6] * r + x.m[7] * g + x.m[8] * b + x.t[2]
        cube[ri][gi][bi] = (0xFF shl 24) or (cube255(outR) shl 16) or (cube255(outG) shl 8) or cube255(outB)
    }
    return cube
}
