package com.fatih.fatixvid

import android.net.Uri

enum class Ratio(val label: String, val value: Float?) {
    ORIGINAL("Asli", null),
    R9_16("9:16", 9f / 16f),
    R16_9("16:9", 16f / 9f),
    R1_1("1:1", 1f),
    R4_5("4:5", 0.8f),
    R3_4("3:4", 0.75f),
}

data class Clip(
    val id: Long,
    val uri: Uri,
    val sourceMs: Long,
    val width: Int,
    val height: Int,
    val trimStartMs: Long = 0L,
    val trimEndMs: Long = sourceMs,
    val speed: Float = 1f,
    val rotation: Int = 0,
    val flipH: Boolean = false,
    val volume: Float = 1f,
    val filter: VidFilter = VidFilter.NORMAL,
    val filterStrength: Float = 1f, // intensitas filter 0..1
    val brightness: Float = 0f,
    val contrast: Float = 0f,
    val saturation: Float = 0f,
    // Penyesuaian tambahan (menu Sesuaikan). Semua 0 = tanpa perubahan.
    val brilliance: Float = 0f,   // -1..1
    val sharpen: Float = 0f,      // 0..1
    val clarity: Float = 0f,      // -1..1
    val highlights: Float = 0f,   // -1..1
    val shadows: Float = 0f,      // -1..1
    val whites: Float = 0f,       // -1..1
    val blacks: Float = 0f,       // -1..1
    val temperature: Float = 0f,  // -1..1 (dingin..hangat)
    val tint: Float = 0f,         // -1..1 (hijau..magenta)
    val fade: Float = 0f,         // 0..1
    val vignette: Float = 0f,     // 0..1
    val fx: ClipFx = ClipFx.NONE, // effect animasi (menu Effect)
    // Transformasi video utama (geser/zoom/putar bebas) + keyframe
    val tx: Float = 0f,
    val ty: Float = 0f,
    val zoom: Float = 1f,
    val tilt: Float = 0f,
    val keyframes: List<Keyframe> = emptyList(),
    val chroma: ChromaKey = ChromaKey(), // chroma key (layar hijau/biru) untuk video utama
    val speedCurve: List<SpeedPoint> = emptyList(), // kurva kecepatan; kosong = kecepatan tetap [speed]
) {
    private val speedTable: SpeedTable? by lazy {
        if (speedCurve.isEmpty()) null else SpeedTable(trimStartMs, trimEndMs, speedCurve)
    }

    val hasCurve: Boolean get() = speedCurve.isNotEmpty()

    val durationMs: Long
        get() = speedTable?.let { it.totalOut.toLong().coerceAtLeast(1L) }
            ?: ((trimEndMs - trimStartMs) / speed).toLong().coerceAtLeast(1L)

    /** Waktu keluaran [outMs] (sejak awal klip) -> posisi di dalam bagian sumber yang dipakai (ms sejak trimStartMs). */
    fun outToSrc(outMs: Long): Long =
        speedTable?.outToSrcOff(outMs.toDouble())?.toLong() ?: (outMs * speed).toLong()

    /** Kebalikan [outToSrc]: posisi sumber (ms sejak trimStartMs) -> waktu keluaran sejak awal klip. */
    fun srcToOut(srcOffMs: Long): Long =
        speedTable?.srcOffToOut(srcOffMs.toDouble())?.toLong() ?: (srcOffMs / speed).toLong()

    /** Kecepatan di posisi sumber [srcOffMs] (ms sejak trimStartMs). */
    fun speedAtSrc(srcOffMs: Long): Float =
        speedTable?.speedAtSrc(trimStartMs + srcOffMs.toDouble()) ?: speed

    /** Potongan berkecepatan tetap untuk ekspor; tanpa kurva = satu potongan dengan [speed]. */
    fun speedSegments(): List<SpeedSegment> =
        speedTable?.segments(trimEndMs) ?: listOf(SpeedSegment(trimStartMs, trimEndMs, 0L, speed))

    val displayAspect: Float
        get() = if (rotation % 180 == 0) width.toFloat() / height else height.toFloat() / width
}

const val MAX_LAYERS = 8

enum class OverlayKind { TEXT, IMAGE, VIDEO, EFFECT }

/**
 * size: untuk TEXT = ukuran huruf pada lebar acuan 1080 px; untuk IMAGE = fraksi lebar frame.
 * x, y: pusat objek, -1..1 (y positif = ke bawah).
 * rotation: putaran objek dalam derajat (searah jarum jam), -180..180.
 */
data class Overlay(
    val id: Long,
    val kind: OverlayKind,
    val text: String = "",
    val imageUri: Uri? = null,
    val startMs: Long,
    val durationMs: Long,
    val color: Int = 0xFFFFFFFF.toInt(),
    val size: Float,
    val x: Float = 0f,
    val y: Float = 0f,
    val bold: Boolean = true,
    val sourceMs: Long = 0L,      // durasi sumber (untuk overlay video)
    val srcStartMs: Long = 0L,    // titik awal pemutaran di dalam video sumber (untuk overlay video)
    val aspect: Float = 1f,       // rasio lebar/tinggi (untuk overlay video)
    val rotation: Float = 0f,
    val fx: ClipFx = ClipFx.NONE, // EFFECT: efek layer; TEXT/IMAGE/VIDEO: efek yang menempel pada objek itu
    val fxAll: Boolean = false,   // hanya kind = EFFECT: efek layer juga berlaku ke semua teks & overlay
    val keyframes: List<Keyframe> = emptyList(), // animasi posisi/ukuran/putar
    val layer: Int = 0,           // jalur (lane) overlay di timeline; makin besar = makin di atas saat dirender
    val chroma: ChromaKey = ChromaKey(), // chroma key (layar hijau/biru) untuk overlay gambar/video (video utama: Clip.chroma)
)

/**
 * Satu potongan di trek audio. Potongan-potongan diputar berurutan dari detik 0 (seperti trek video utama):
 * trimStartMs..trimEndMs adalah bagian yang dipakai dari berkas sumber (sourceMs).
 */
data class AudioClip(
    val id: Long,
    val uri: Uri,
    val name: String,
    val sourceMs: Long,
    val trimStartMs: Long = 0L,
    val trimEndMs: Long = sourceMs,
    val volume: Float = 1f,
    val generated: Boolean = false, // true = irama yang dihasilkan otomatis (RhythmStore); bisa diganti lewat "Acak ulang"
) {
    val durationMs: Long get() = (trimEndMs - trimStartMs).coerceAtLeast(1L)
}

/** Pilihan frame rate proyek. */
val FPS_OPTIONS = listOf(24, 25, 30, 50, 60)

/** Pilihan resolusi proyek (sisi terpendek, dalam piksel). */
val RESOLUTION_OPTIONS = listOf(480, 720, 1080, 1440, 2160)

fun resolutionLabel(shortSide: Int): String = when (shortSide) {
    1440 -> "2K"
    2160 -> "4K"
    else -> "${shortSide}p"
}

val DEFAULT_BG_COLOR: Int = 0xFF000000.toInt()

/** Pengaturan awal proyek yang dipilih di layar "Proyek Baru" sebelum masuk ke editor. */
data class ProjectSettings(
    val ratio: Ratio = Ratio.ORIGINAL,
    val fps: Int = 30,
    val resolution: Int = 1080,
    val bgColor: Int = DEFAULT_BG_COLOR,
)

/** Ukuran keluaran (lebar, tinggi) untuk rasio dan sisi terpendek tertentu; null bila rasio mengikuti video. */
fun outputSize(ratio: Ratio, shortSide: Int): Pair<Int, Int>? {
    val a = ratio.value ?: return null
    var w: Int
    var h: Int
    if (a >= 1f) {
        h = shortSide
        w = Math.round(shortSide * a)
    } else {
        w = shortSide
        h = Math.round(shortSide / a)
    }
    w = (w / 2) * 2
    h = (h / 2) * 2
    return w to h
}

data class Project(
    val clips: List<Clip> = emptyList(),
    val overlays: List<Overlay> = emptyList(),
    val audios: List<AudioClip> = emptyList(),
    val ratio: Ratio = Ratio.ORIGINAL,
    val fps: Int = 30,
    val resolution: Int = 1080,
    val bgColor: Int = DEFAULT_BG_COLOR,
) {
    val totalMs: Long get() = clips.sumOf { it.durationMs }
    val audioTotalMs: Long get() = audios.sumOf { it.durationMs }
    val aspect: Float get() = ratio.value ?: clips.firstOrNull()?.displayAspect ?: (16f / 9f)
}

fun Project.offsetOf(index: Int): Long = clips.take(index).sumOf { it.durationMs }

/** Waktu mulai potongan audio ke-[index] di timeline (ms). */
fun Project.audioOffsetOf(index: Int): Long = audios.take(index).sumOf { it.durationMs }

/** Mengembalikan (indeks klip, waktu lokal di klip dalam ms keluaran) untuk waktu timeline. */
fun Project.locate(timeMs: Long): Pair<Int, Long> {
    var acc = 0L
    for ((i, c) in clips.withIndex()) {
        if (timeMs < acc + c.durationMs || i == clips.lastIndex) {
            return i to (timeMs - acc).coerceIn(0L, c.durationMs)
        }
        acc += c.durationMs
    }
    return 0 to 0L
}
