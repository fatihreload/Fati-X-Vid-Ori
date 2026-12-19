package com.fatih.fatixvid

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Menyimpan irama hasil [RhythmSynth] sebagai berkas WAV di cache aplikasi, sehingga bisa dipakai persis seperti
 * audio dari berkas: pratinjau (ExoPlayer), potong/bagi di timeline, volume, dan ekspor (Transformer).
 */
object RhythmStore {
    /** Batas satu kali hasil. Bila video lebih panjang, tekan "Hasilkan" lagi: sisa trek audio akan diisi lanjutannya. */
    const val MAX_MS = 5 * 60_000L

    /** Durasi minimum yang masuk akal untuk sebuah irama. */
    const val MIN_MS = 1_000L

    class Result(val uri: Uri, val name: String, val durationMs: Long)

    private fun dir(context: Context): File = File(context.cacheDir, "rhythm").apply { mkdirs() }

    /**
     * Menghapus irama lama. Dipanggil sekali saat editor dibuka: proyek tidak disimpan antar sesi,
     * jadi berkas dari sesi sebelumnya tidak dipakai lagi (selama sesi berjalan berkas dipertahankan agar undo/redo tetap berfungsi).
     */
    fun clear(context: Context) {
        dir(context).listFiles()?.forEach { it.delete() }
    }

    /** Membuat jeda hening (WAV) sepanjang [durationMs], dipakai agar audio yang dipisah tetap sejajar dengan klipnya. */
    suspend fun createSilence(context: Context, durationMs: Long): Result =
        withContext(Dispatchers.IO) {
            val ms = durationMs.coerceIn(50L, MAX_MS)
            val frames = ms * RhythmSynth.SAMPLE_RATE / 1000L
            val file = File(dir(context), "hening_${System.nanoTime()}.wav")
            try {
                file.outputStream().buffered(64 * 1024).use { out ->
                    out.write(RhythmSynth.wavHeader(frames))
                    val chunk = ByteArray(64 * 1024)
                    var left = frames * 4L
                    while (left > 0) {
                        val n = minOf(left, chunk.size.toLong()).toInt()
                        out.write(chunk, 0, n)
                        left -= n
                    }
                }
            } catch (e: Throwable) {
                file.delete()
                throw e
            }
            Result(Uri.fromFile(file), "Jeda hening", frames * 1000L / RhythmSynth.SAMPLE_RATE)
        }

    /** Menghasilkan irama [style] bertempo [bpm] selama [durationMs] (dibatasi [MIN_MS]..[MAX_MS]). Bisa dibatalkan. */
    suspend fun create(context: Context, style: RhythmStyle, bpm: Int, durationMs: Long, seed: Long): Result =
        withContext(Dispatchers.Default) {
            val ms = durationMs.coerceIn(MIN_MS, MAX_MS)
            val frames = ms * RhythmSynth.SAMPLE_RATE / 1000L
            val file = File(dir(context), "irama_${style.name.lowercase()}_${bpm}_${java.lang.Long.toHexString(seed)}.wav")
            try {
                file.outputStream().buffered(64 * 1024).use { out ->
                    RhythmSynth(style, bpm, seed).render(frames, out) { ensureActive() }
                }
            } catch (e: Throwable) {
                file.delete() // jangan tinggalkan berkas setengah jadi (termasuk saat dibatalkan)
                throw e
            }
            Result(Uri.fromFile(file), "Irama ${style.label} $bpm BPM", frames * 1000L / RhythmSynth.SAMPLE_RATE)
        }
}
