@file:OptIn(UnstableApi::class)

package com.fatih.fatixvid

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.RectF
import android.media.MediaMetadataRetriever
import android.graphics.Typeface
import android.net.Uri
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.ChannelMixingAudioProcessor
import androidx.media3.common.audio.ChannelMixingMatrix
import androidx.media3.common.audio.SonicAudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BitmapOverlay
import androidx.media3.effect.Brightness
import androidx.media3.effect.Contrast
import androidx.media3.effect.FrameDropEffect
import androidx.media3.effect.HslAdjustment
import androidx.media3.effect.OverlayEffect
import androidx.media3.effect.Presentation
import androidx.media3.effect.RgbAdjustment
import androidx.media3.effect.RgbFilter
import androidx.media3.effect.ScaleAndRotateTransformation
import androidx.media3.effect.SingleColorLut
import androidx.media3.effect.SpeedChangeEffect
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import com.google.common.collect.ImmutableList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.coroutines.resume

/**
 * Menggambar satu overlay (teks / gambar) ke canvas berukuran w x h.
 * Dipakai bersama oleh pratinjau dan ekspor supaya hasilnya sama.
 * Mengembalikan kotak pembatas objek (untuk garis seleksi di pratinjau).
 */
fun drawOverlayItem(
    canvas: Canvas, w: Int, h: Int, o: Overlay, images: Map<String, Bitmap>,
    videoFrames: Map<Long, Bitmap> = emptyMap(),
    fxAll: FxFrame = FxFrame(),   // efek layer yang berlaku ke semua objek (titik putar = tengah bingkai)
    fxOwn: FxFrame = FxFrame(),   // efek milik objek ini (titik putar = tengah objek)
): RectF? {
    val cx = w * (1f + o.x) / 2f
    val cy = h * (1f + o.y) / 2f
    val saved = canvas.save()
    applyFxTransform(canvas, fxAll, w / 2f, h / 2f, w, h)
    applyFxTransform(canvas, fxOwn, cx, cy, w, h)
    val tint = combineFx(listOf(fxAll, fxOwn))
    if (hasFxColor(tint)) {
        val paint = Paint().apply { colorFilter = ColorMatrixColorFilter(fxColorMatrix(tint)) }
        canvas.saveLayer(-w.toFloat(), -h.toFloat(), 2f * w, 2f * h, paint)
    }
    if (o.rotation != 0f) canvas.rotate(o.rotation, cx, cy)
    val r = drawOverlayItemUnrotated(canvas, w, h, o, images, videoFrames)
    canvas.restoreToCount(saved)
    return r
}

/** Urutan sama dengan graphicsLayer Compose: skala & putar di sekitar titik putar, lalu geser. */
private fun applyFxTransform(canvas: Canvas, f: FxFrame, px: Float, py: Float, w: Int, h: Int) {
    if (f.scale == 1f && f.tx == 0f && f.ty == 0f && f.rot == 0f) return
    canvas.translate(f.tx * w, f.ty * h)
    if (f.rot != 0f) canvas.rotate(f.rot, px, py)
    if (f.scale != 1f) canvas.scale(f.scale, f.scale, px, py)
}

/** Kotak pembatas (tanpa rotasi) -> dipakai pratinjau, yang memutar garis seleksinya sendiri. */
private fun drawOverlayItemUnrotated(
    canvas: Canvas, w: Int, h: Int, o: Overlay, images: Map<String, Bitmap>,
    videoFrames: Map<Long, Bitmap>,
): RectF? {
    val cx = w * (1f + o.x) / 2f
    val cy = h * (1f + o.y) / 2f
    if (o.kind == OverlayKind.TEXT) {
        if (o.text.isBlank()) return null
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = o.color
            textSize = o.size * w / 1080f
            typeface = if (o.bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            setShadowLayer(w / 360f, 0f, w / 540f, 0xAA000000.toInt())
        }
        val maxW = (w * 0.9f).toInt().coerceAtLeast(1)
        val layout = StaticLayout.Builder.obtain(o.text, 0, o.text.length, paint, maxW)
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .build()
        var textW = 0f
        for (i in 0 until layout.lineCount) textW = maxOf(textW, layout.getLineWidth(i))
        canvas.save()
        canvas.translate(cx - maxW / 2f, cy - layout.height / 2f)
        layout.draw(canvas)
        canvas.restore()
        val pad = w / 90f
        return RectF(cx - textW / 2f - pad, cy - layout.height / 2f - pad, cx + textW / 2f + pad, cy + layout.height / 2f + pad)
    }
    if (o.kind == OverlayKind.VIDEO) {
        val vw = w * o.size
        val vh = vw / o.aspect.coerceAtLeast(0.01f)
        val vr = RectF(cx - vw / 2f, cy - vh / 2f, cx + vw / 2f, cy + vh / 2f)
        videoFrames[o.id]?.let { canvas.drawBitmap(it, null, vr, Paint(Paint.FILTER_BITMAP_FLAG)) }
        return vr
    }
    val bm0 = images[o.imageUri.toString()] ?: return null
    val bm = if (o.chroma.enabled) ChromaCache.keyed(o.imageUri.toString(), bm0, o.chroma) else bm0
    val dw = w * o.size
    val dh = dw * bm.height / bm.width
    val rect = RectF(cx - dw / 2f, cy - dh / 2f, cx + dw / 2f, cy + dh / 2f)
    canvas.drawBitmap(bm, null, rect, Paint(Paint.FILTER_BITMAP_FLAG))
    return rect
}

/** Overlay satu frame penuh (w x h) yang menampilkan semua teks/gambar/video aktif pada waktu tertentu. */
private class TimelineOverlay(
    private val context: Context,
    private val items: List<Overlay>,
    private val fxLayers: List<Overlay>,
    private val images: Map<String, Bitmap>,
    private val w: Int,
    private val h: Int,
) : BitmapOverlay() {
    private val blank: Bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    private val retrievers = HashMap<Long, MediaMetadataRetriever>()
    private var cacheKey: List<Long> = emptyList()
    private var cacheBitmap: Bitmap = blank

    private fun videoTime(o: Overlay, t: Long): Long {
        val src = o.sourceMs.coerceAtLeast(1L)
        return ((((t - o.startMs).coerceAtLeast(0L) / 50L) * 50L) + o.srcStartMs) % src
    }

    private fun frameFor(o: Overlay, t: Long): Bitmap? {
        return try {
            val r = retrievers.getOrPut(o.id) {
                MediaMetadataRetriever().also { it.setDataSource(context, o.imageUri!!) }
            }
            val tw = (w * o.size).toInt().coerceAtLeast(16)
            val th = (tw / o.aspect.coerceAtLeast(0.01f)).toInt().coerceAtLeast(16)
            r.getScaledFrameAtTime(videoTime(o, t) * 1000L, MediaMetadataRetriever.OPTION_CLOSEST, tw, th)
        } catch (e: Exception) {
            null
        }
    }

    override fun getBitmap(presentationTimeUs: Long): Bitmap {
        val t = presentationTimeUs / 1000L
        val active = items.filter { t >= it.startMs && t < it.startMs + it.durationMs }.sortedBy { it.layer }
        if (active.isEmpty()) return blank
        val fxAllFrame = overlayFxAll(fxLayers, t)
        val fxOwnFrames = active.map { overlayFxOwn(it, t) }
        val idle = FxFrame()
        val animated = fxAllFrame != idle || fxOwnFrames.any { it != idle } || active.any { it.keyframes.isNotEmpty() }
        val key = ArrayList<Long>()
        for (o in active) {
            key.add(o.id)
            if (o.kind == OverlayKind.VIDEO) key.add(videoTime(o, t))
        }
        if (animated) {
            key.add(-1L)
            key.add(t)
        }
        if (key == cacheKey) return cacheBitmap
        val frames = HashMap<Long, Bitmap>()
        for (o in active) {
            if (o.kind == OverlayKind.VIDEO) {
                frameFor(o.at(t), t)?.let { f ->
                    frames[o.id] = if (o.chroma.enabled) ChromaProcessor.apply(f, o.chroma) else f
                }
            }
        }
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        active.forEachIndexed { i, o -> drawOverlayItem(canvas, w, h, o.at(t), images, frames, fxAllFrame, fxOwnFrames[i]) }
        cacheKey = key
        cacheBitmap = bmp
        return bmp
    }

    fun releaseAll() {
        retrievers.values.forEach {
            try {
                it.release()
            } catch (e: Exception) {
                // abaikan
            }
        }
        retrievers.clear()
    }
}

object Exporter {

    /** Efek visual satu klip (chroma key, rotasi, cermin, filter, penyesuaian). Kecepatan ditambahkan hanya saat ekspor. */
    fun clipVisualEffects(c: Clip, outOffsetMs: Long = 0L, bgColor: Int = DEFAULT_BG_COLOR): List<Effect> {
        val l = mutableListOf<Effect>()
        // Chroma key lebih dulu, pada warna asli video
        if (c.chroma.enabled) l += ChromaKeyEffect(c.chroma)
        if (c.rotation != 0 || c.flipH) {
            // setRotationDegrees berputar berlawanan arah jarum jam, jadi dibalik.
            l += ScaleAndRotateTransformation.Builder()
                .setRotationDegrees(-c.rotation.toFloat())
                .setScale(if (c.flipH) -1f else 1f, 1f)
                .build()
        }
        if (c.filter != VidFilter.NORMAL) {
            l += SingleColorLut.createFromCube(buildFilterCube(c.filter, c.filterStrength))
        }
        if (c.brightness != 0f) l += Brightness(c.brightness)
        if (c.contrast != 0f) l += Contrast(c.contrast)
        if (c.saturation != 0f) l += HslAdjustment.Builder().adjustSaturation(c.saturation * 100f).build()
        // Sesuaikan: sorotan/bayangan/putih/hitam/suhu/rona/pudar/kecemerlangan lewat tabel warna 3D
        if (c.needsLut()) l += SingleColorLut.createFromCube(buildLutCube(c))
        // Pertajam / kejernihan / vinyet lewat shader khusus
        if (c.needsSpatial()) l += SpatialAdjustEffect(c.sharpen, c.clarity, c.vignette)
        if (c.fx != ClipFx.NONE || c.hasTransform()) l += ClipFxEffect(c.fx, c, outOffsetMs, bgColor)
        return l
    }

    private fun volumeProcessor(v: Float): AudioProcessor = ChannelMixingAudioProcessor().apply {
        for (ch in 1..2) {
            putChannelMixingMatrix(ChannelMixingMatrix.create(ch, ch).scaleBy(v))
        }
    }

    suspend fun export(
        context: Context,
        p: Project,
        images: Map<String, Bitmap>,
        shortSide: Int,
        onProgress: (Float) -> Unit,
    ): Result<File> = withContext(Dispatchers.Main) {
        suspendCancellableCoroutine { cont ->
            val outFile = File(context.cacheDir, "export_${System.currentTimeMillis()}.mp4")
            val total = p.totalMs
            val allMuted = p.clips.all { it.volume == 0f }

            // Klip dengan kurva kecepatan dipecah menjadi potongan berkecepatan tetap (tanpa kurva = satu potongan)
            val items = p.clips.flatMap { c ->
                c.speedSegments().map { seg ->
                    val mediaItem = MediaItem.Builder()
                        .setUri(c.uri)
                        .setClippingConfiguration(
                            MediaItem.ClippingConfiguration.Builder()
                                .setStartPositionMs(seg.srcStartMs)
                                .setEndPositionMs(seg.srcEndMs)
                                .build()
                        )
                        .build()
                    val videoEffects = mutableListOf<Effect>()
                    val audio = mutableListOf<AudioProcessor>()
                    if (kotlin.math.abs(seg.speed - 1f) > 0.001f) {
                        videoEffects += SpeedChangeEffect(seg.speed)
                        audio += SonicAudioProcessor().apply {
                            setSpeed(seg.speed)
                            setPitch(1f)
                        }
                    }
                    if (!allMuted && c.volume != 1f) audio += volumeProcessor(c.volume)
                    videoEffects += clipVisualEffects(c, seg.outStartMs, p.bgColor)
                    // Frame rate proyek: membuang frame berlebih bila video sumber lebih cepat dari target
                    if (p.fps in 1..120) videoEffects += FrameDropEffect.createDefaultFrameDropEffect(p.fps.toFloat())
                    EditedMediaItem.Builder(mediaItem)
                        .setRemoveAudio(allMuted)
                        .setEffects(Effects(audio, videoEffects))
                        .build()
                }
            }

            val sequences = mutableListOf(EditedMediaItemSequence(items))
            // Trek audio: potongan-potongan diputar berurutan dari detik 0, dipangkas agar tidak melebihi durasi video
            if (p.audios.isNotEmpty() && total > 0L) {
                var remaining = total
                val audioItems = mutableListOf<EditedMediaItem>()
                for (a in p.audios) {
                    if (remaining < 100L) break
                    val dur = minOf(a.durationMs, remaining)
                    val audioMedia = MediaItem.Builder()
                        .setUri(a.uri)
                        .setClippingConfiguration(
                            MediaItem.ClippingConfiguration.Builder()
                                .setStartPositionMs(a.trimStartMs)
                                .setEndPositionMs(a.trimStartMs + dur)
                                .build()
                        )
                        .build()
                    audioItems += EditedMediaItem.Builder(audioMedia)
                        .setRemoveVideo(true) // audio yang dipisah dari video memakai berkas video, ambil suaranya saja
                        .setEffects(Effects(if (a.volume != 1f) listOf(volumeProcessor(a.volume)) else emptyList(), emptyList()))
                        .build()
                    remaining -= dur
                }
                if (audioItems.isNotEmpty()) sequences += EditedMediaItemSequence(audioItems)
            }

            // Ukuran keluaran
            val aspect = p.aspect
            var w: Int
            var h: Int
            if (aspect >= 1f) {
                h = shortSide
                w = Math.round(shortSide * aspect)
            } else {
                w = shortSide
                h = Math.round(shortSide / aspect)
            }
            w = (w / 2) * 2
            h = (h / 2) * 2

            var tOverlay: TimelineOverlay? = null
            val compEffects = mutableListOf<Effect>()
            compEffects += Presentation.createForWidthAndHeight(
                w, h,
                if (p.ratio == Ratio.ORIGINAL) Presentation.LAYOUT_SCALE_TO_FIT else Presentation.LAYOUT_SCALE_TO_FIT_WITH_CROP,
            )
            // Efek di jalur overlay: dipasang sebelum overlay teks/gambar
            val fxItems = p.overlays.filter { it.kind == OverlayKind.EFFECT && it.durationMs > 0 && it.fx != ClipFx.NONE }
            if (fxItems.isNotEmpty()) compEffects += TimelineFxEffect(fxItems)
            val ovItems = p.overlays.filter { it.durationMs > 0 && it.kind != OverlayKind.EFFECT }
            if (ovItems.isNotEmpty()) {
                val created = TimelineOverlay(context, ovItems, p.overlays.filter { it.kind == OverlayKind.EFFECT }, images, w, h)
                tOverlay = created
                compEffects += OverlayEffect(ImmutableList.of(created))
            }

            val composition = Composition.Builder(sequences)
                .setEffects(Effects(emptyList(), compEffects))
                .build()

            val handler = Handler(Looper.getMainLooper())
            val holder = ProgressHolder()
            var finished = false

            val transformer = Transformer.Builder(context)
                .setVideoMimeType(MimeTypes.VIDEO_H264)
                .setAudioMimeType(MimeTypes.AUDIO_AAC)
                .addListener(object : Transformer.Listener {
                    override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                        finished = true
                        tOverlay?.releaseAll()
                        if (cont.isActive) cont.resume(Result.success(outFile))
                    }

                    override fun onError(
                        composition: Composition,
                        exportResult: ExportResult,
                        exportException: ExportException,
                    ) {
                        finished = true
                        tOverlay?.releaseAll()
                        outFile.delete()
                        if (cont.isActive) cont.resume(Result.failure(exportException))
                    }
                })
                .build()

            val poll = object : Runnable {
                override fun run() {
                    if (finished || !cont.isActive) return
                    val state = transformer.getProgress(holder)
                    if (state != Transformer.PROGRESS_STATE_NOT_STARTED) {
                        onProgress((holder.progress / 100f).coerceIn(0f, 1f))
                    }
                    handler.postDelayed(this, 300)
                }
            }

            cont.invokeOnCancellation {
                handler.removeCallbacks(poll)
                handler.post {
                    transformer.cancel()
                    tOverlay?.releaseAll()
                }
                outFile.delete()
            }

            transformer.start(composition, outFile.absolutePath)
            handler.post(poll)
        }
    }

    /** Menyalin hasil ke galeri: Movies/Fati-X Vid. */
    fun saveToGallery(context: Context, file: File): Uri? {
        val name = "FatiXVid_" + SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date()) + ".mp4"
        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, name)
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            put(MediaStore.Video.Media.RELATIVE_PATH, Environment.DIRECTORY_MOVIES + "/Fati-X Vid")
            put(MediaStore.Video.Media.IS_PENDING, 1)
        }
        val resolver = context.contentResolver
        val target = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values) ?: return null
        return try {
            resolver.openOutputStream(target)?.use { out ->
                file.inputStream().use { it.copyTo(out) }
            }
            values.clear()
            values.put(MediaStore.Video.Media.IS_PENDING, 0)
            resolver.update(target, values, null, null)
            target
        } catch (e: Exception) {
            resolver.delete(target, null, null)
            null
        }
    }
}
