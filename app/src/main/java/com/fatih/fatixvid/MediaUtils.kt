package com.fatih.fatixvid

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

object MediaUtils {

    suspend fun loadClip(context: Context, uri: Uri, id: Long): Clip? = withContext(Dispatchers.IO) {
        val r = MediaMetadataRetriever()
        try {
            r.setDataSource(context, uri)
            val dur = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
                ?: return@withContext null
            var w = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
            var h = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
            val rot = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
            if (rot == 90 || rot == 270) {
                val t = w
                w = h
                h = t
            }
            if (dur <= 0 || w <= 0 || h <= 0) null else Clip(id, uri, dur, w, h)
        } catch (e: Exception) {
            null
        } finally {
            r.release()
        }
    }

    /**
     * Memuat thumbnail secara bertahap (kasar dulu, lalu makin rapat) dan melaporkan setiap tahap
     * lewat onUpdate, sehingga timeline cepat terisi.
     */
    suspend fun loadThumbs(
        context: Context,
        uri: Uri,
        durationMs: Long,
        width: Int,
        height: Int,
        onUpdate: (List<ImageBitmap>) -> Unit,
    ) = withContext(Dispatchers.IO) {
        val r = MediaMetadataRetriever()
        try {
            r.setDataSource(context, uri)
            val total = (durationMs / 1000).toInt().coerceIn(1, 120)
            val stages = listOf(minOf(8, total), minOf(30, total), total).distinct()
            val tw = 160
            val th = (tw * height.toFloat() / width.coerceAtLeast(1)).toInt().coerceIn(32, 480)
            for (count in stages) {
                val out = mutableListOf<ImageBitmap>()
                val step = durationMs / count
                for (i in 0 until count) {
                    ensureActive()
                    val timeUs = (i * step + step / 2) * 1000L
                    var bmp: Bitmap? = try {
                        r.getScaledFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, tw, th)
                    } catch (e: Exception) {
                        null
                    }
                    if (bmp == null) {
                        bmp = r.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    }
                    if (bmp != null) {
                        out += squareThumb(bmp).asImageBitmap()
                    } else if (out.isNotEmpty()) {
                        out += out.last()
                    }
                }
                if (out.isNotEmpty()) withContext(Dispatchers.Main) { onUpdate(out) }
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            // abaikan: thumbnail hanya hiasan
        } finally {
            r.release()
        }
    }

    private fun squareThumb(b: Bitmap): Bitmap {
        val s = minOf(b.width, b.height)
        val cropped = Bitmap.createBitmap(b, (b.width - s) / 2, (b.height - s) / 2, s, s)
        return Bitmap.createScaledBitmap(cropped, 128, 128, true)
    }

    fun displayName(context: Context, uri: Uri): String {
        try {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { c ->
                    if (c.moveToFirst()) return c.getString(0) ?: "Audio"
                }
        } catch (e: Exception) {
            // ignore
        }
        return uri.lastPathSegment ?: "Audio"
    }

    /** Apakah berkas video [uri] punya trek suara. */
    suspend fun hasAudio(context: Context, uri: Uri): Boolean = withContext(Dispatchers.IO) {
        val r = MediaMetadataRetriever()
        try {
            r.setDataSource(context, uri)
            r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO) == "yes"
        } catch (e: Exception) {
            false
        } finally {
            r.release()
        }
    }

    suspend fun audioDuration(context: Context, uri: Uri): Long = withContext(Dispatchers.IO) {
        val r = MediaMetadataRetriever()
        try {
            r.setDataSource(context, uri)
            r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
        } catch (e: Exception) {
            0L
        } finally {
            r.release()
        }
    }

    /**
     * Bingkai asli (belum di-chroma-key) dari overlay gambar / video pada waktu timeline [tMs].
     * Dipakai pipet warna, deteksi otomatis, dan pratinjau chroma key pada Android < 13.
     */
    suspend fun overlayFrame(
        context: Context,
        o: Overlay,
        images: Map<String, Bitmap>,
        tMs: Long,
        maxW: Int = 480,
    ): Bitmap? = withContext(Dispatchers.IO) {
        when (o.kind) {
            OverlayKind.IMAGE -> images[o.imageUri.toString()]
            OverlayKind.VIDEO -> {
                val uri = o.imageUri ?: return@withContext null
                val r = MediaMetadataRetriever()
                try {
                    r.setDataSource(context, uri)
                    val src = o.sourceMs.coerceAtLeast(1L)
                    val t = ((tMs - o.startMs).coerceAtLeast(0L) + o.srcStartMs) % src
                    val th = (maxW / o.aspect.coerceAtLeast(0.01f)).toInt().coerceAtLeast(16)
                    r.getScaledFrameAtTime(t * 1000L, MediaMetadataRetriever.OPTION_CLOSEST, maxW, th)
                        ?: r.getFrameAtTime(t * 1000L, MediaMetadataRetriever.OPTION_CLOSEST)
                } catch (e: Exception) {
                    null
                } finally {
                    r.release()
                }
            }
            else -> null
        }
    }

    /**
     * Bingkai asli (belum di-chroma-key) dari klip video utama pada waktu lokal [localMs] (ms keluaran, sejak awal klip).
     * Dipakai pipet warna, deteksi otomatis, dan pratinjau chroma key video utama pada Android < 13.
     */
    suspend fun clipFrame(context: Context, c: Clip, localMs: Long, maxW: Int = 480): Bitmap? = withContext(Dispatchers.IO) {
        val r = MediaMetadataRetriever()
        try {
            r.setDataSource(context, c.uri)
            val src = (c.trimStartMs + c.outToSrc(localMs))
                .coerceIn(c.trimStartMs, (c.trimEndMs - 1L).coerceAtLeast(c.trimStartMs))
            val th = (maxW * c.height.toFloat() / c.width.coerceAtLeast(1)).toInt().coerceAtLeast(16)
            r.getScaledFrameAtTime(src * 1000L, MediaMetadataRetriever.OPTION_CLOSEST, maxW, th)
                ?: r.getFrameAtTime(src * 1000L, MediaMetadataRetriever.OPTION_CLOSEST)
        } catch (e: Exception) {
            null
        } finally {
            r.release()
        }
    }

    suspend fun decodeImage(context: Context, uri: Uri, maxDim: Int): Bitmap? = withContext(Dispatchers.IO) {
        try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            var sample = 1
            while (bounds.outWidth / sample > maxDim || bounds.outHeight / sample > maxDim) sample *= 2
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
        } catch (e: Exception) {
            null
        }
    }
}
