@file:OptIn(UnstableApi::class, ExperimentalMaterial3Api::class)

package com.fatih.fatixvid

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import android.net.Uri
import kotlinx.coroutines.flow.collectLatest
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.foundation.Image
import android.media.MediaMetadataRetriever
import android.view.LayoutInflater
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateRotation
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.positionChanged
import kotlinx.coroutines.coroutineScope
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

enum class ToolMenu { ROOT, EDIT, AUDIO, TEXT, OVERLAY, ADJUST, FILTER, RATIO, EFFECT, FXLAYER, CHROMA, CURVE }
enum class ToolPanel { SPEED, VOLUME, MUSICVOL, TEXTSTYLE, IMGSIZE, DURATION, TRANSFORM, CLIPPOS, RHYTHM }

// Tinggi slot panel dibuat tetap supaya pratinjau tidak mengecil/menutup saat panel dibuka-tutup.
private val PANEL_SLOT_H = 128.dp

data class TextDialog(val editId: Long?, val initial: String)

private val TEXT_COLORS = listOf(
    Color.White, Color.Black, Color(0xFFFFEB3B), Color(0xFFF44336),
    Color(0xFF4CAF50), Color(0xFF2DE2F5), Color(0xFFFF4081),
)

/** Efek yang berlaku pada video utama di waktu timeline [t]: efek klip, geser/zoom/putar klip, dan efek jalur overlay. */
private fun mainFxFrame(p: Project, idx: Int, t: Long): FxFrame {
    val c = p.clips.getOrNull(idx)
    val frames = ArrayList<FxFrame>()
    if (c != null) {
        val local = (t - p.offsetOf(idx)).coerceAtLeast(0L)
        if (c.fx != ClipFx.NONE) frames += c.fx.frame(local / 1000f)
        if (c.hasTransform()) frames += c.transformFrame(local)
    }
    p.overlays
        .filter { it.kind == OverlayKind.EFFECT && it.fx != ClipFx.NONE && t >= it.startMs && t < it.startMs + it.durationMs }
        .sortedBy { it.layer }
        .forEach { frames += it.fx.frame((t - it.startMs) / 1000f) }
    return combineFx(frames)
}

@Composable
fun EditorScreen(session: EditorSession, onClose: (() -> Unit)? = null) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val st = remember { EditorState(session.settings).also { s -> session.project?.let { s.restore(it) } } }
    val snackbar = remember { SnackbarHostState() }
    val scroll = rememberScrollState()
    val pxPerMs = with(density) { DP_PER_MS.dp.toPx() }

    val player = remember { ExoPlayer.Builder(context).setLoadControl(smallLoadControl()).build() }
    var isPlaying by remember { mutableStateOf(false) }
    var curIndex by remember { mutableIntStateOf(0) }
    var menu by remember { mutableStateOf(ToolMenu.ROOT) }
    var panel by remember { mutableStateOf<ToolPanel?>(null) }
    var fxStartMode by remember { mutableStateOf(1) } // mode awal panel Effect: 0 video utama, 1 layer baru, 2 objek terpilih, 3 layer + ganti yang terpilih
    var fullscreen by remember { mutableStateOf(false) }
    var eyedrop by remember { mutableStateOf(false) } // mode pipet warna chroma key di pratinjau
    var textDialog by remember { mutableStateOf<TextDialog?>(null) }
    var showExport by remember { mutableStateOf(false) }
    var exportRes by remember { mutableIntStateOf(session.settings.resolution) }
    var projectName by remember { mutableStateOf(session.name) }
    var savedName by remember { mutableStateOf(session.name) }
    var savedProject by remember { mutableStateOf(session.project) }
    var showRename by remember { mutableStateOf(false) }
    var renameValue by remember { mutableStateOf("") }
    var confirmClose by remember { mutableStateOf(false) }
    var exporting by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    var exportJob by remember { mutableStateOf<Job?>(null) }
    var expectedScroll by remember { mutableIntStateOf(-1) }
    val thumbs = remember { mutableStateMapOf<String, List<ImageBitmap>>() }
    val images = remember { mutableStateMapOf<String, Bitmap>() }
    var rhythmStyle by remember { mutableStateOf(RhythmStyle.POP) }
    var rhythmBpm by remember { mutableFloatStateOf(RhythmStyle.POP.defaultBpm.toFloat()) }
    var rhythmBusy by remember { mutableStateOf(false) }

    val project = st.project
    val total = project.totalMs
    val hasContent = project.clips.isNotEmpty() || project.overlays.isNotEmpty() || project.audios.isNotEmpty()
    val dirty = if (savedProject == null) hasContent else (project != savedProject || projectName != savedName)

    // ---------- Fungsi bantu ----------
    fun seekTimeline(t: Long) {
        val p = st.project
        if (p.clips.isEmpty()) return
        val (idx, local) = p.locate(t)
        val c = p.clips[idx]
        val maxPos = (c.trimEndMs - c.trimStartMs - 1).coerceAtLeast(0L)
        player.seekTo(idx, c.outToSrc(local).coerceIn(0L, maxPos))
        curIndex = idx
    }

    fun applyClip(idx: Int) {
        val c = st.project.clips.getOrNull(idx) ?: return
        player.playbackParameters = PlaybackParameters(
            c.speedAtSrc(if (player.currentMediaItemIndex == idx) player.currentPosition.coerceAtLeast(0L) else 0L)
        )
        player.volume = c.volume.coerceIn(0f, 1f)
    }

    fun pausePlayback() {
        player.pause()
    }

    fun togglePlay() {
        if (st.project.clips.isEmpty()) return
        if (isPlaying) {
            pausePlayback()
            return
        }
        if (st.timeMs >= st.project.totalMs - 50) {
            st.timeMs = 0L
            seekTimeline(0L)
        }
        player.play()
    }

    fun newOverlay(kind: OverlayKind, text: String = "", uri: Uri? = null): Overlay {
        val tot = st.project.totalMs
        val start = st.timeMs.coerceAtMost((tot - 500L).coerceAtLeast(0L))
        val dur = minOf(3000L, (tot - start).coerceAtLeast(500L))
        return Overlay(
            id = st.newId(), kind = kind, text = text, imageUri = uri,
            startMs = start, durationMs = dur,
            size = if (kind == OverlayKind.TEXT) 72f else 0.4f,
            y = if (kind == OverlayKind.TEXT) 0.6f else 0f,
        )
    }

    fun notify(msg: String) {
        scope.launch { snackbar.showSnackbar(msg) }
    }

    /** Sasaran chroma key (1): overlay gambar / video yang sedang dipilih. */
    fun chromaOverlay(): Overlay? = st.project.overlays.firstOrNull {
        it.id == st.selectedOverlayId && (it.kind == OverlayKind.IMAGE || it.kind == OverlayKind.VIDEO)
    }

    /** Sasaran chroma key (2): bila tidak ada overlay gambar/video terpilih, klip video utama yang dipilih / sedang tampil. */
    fun chromaClip(): Clip? {
        if (chromaOverlay() != null) return null
        val p = st.project
        return p.clips.firstOrNull { it.id == st.selectedClipId } ?: p.clips.getOrNull(curIndex)
    }

    /** Waktu lokal (ms keluaran) kepala putar di dalam klip utama [c], terjepit ke rentang klip. */
    fun clipLocalMs(c: Clip): Long {
        val idx = st.project.clips.indexOfFirst { it.id == c.id }
        return (st.timeMs - st.project.offsetOf(idx)).coerceIn(0L, (c.durationMs - 1L).coerceAtLeast(0L))
    }

    /** Membuka panel Chroma Key untuk overlay terpilih atau video utama; kepala putar dipindah ke dalam objek agar terlihat di pratinjau. */
    fun openChroma() {
        val o = chromaOverlay()
        val c = chromaClip()
        if (o == null && c == null) {
            notify("Tambahkan video utama atau pilih overlay gambar/video dulu")
            return
        }
        if (o != null) {
            if (st.timeMs < o.startMs || st.timeMs >= o.startMs + o.durationMs) {
                st.timeMs = o.startMs
                seekTimeline(o.startMs)
            }
        } else if (c != null) {
            val start = st.project.offsetOf(st.project.clips.indexOfFirst { it.id == c.id })
            if (st.timeMs < start || st.timeMs >= start + c.durationMs) {
                st.timeMs = start
                seekTimeline(start)
            }
        }
        pausePlayback()
        panel = null
        eyedrop = false
        menu = ToolMenu.CHROMA
        if (!chromaLivePreviewSupported && (o == null || o.kind == OverlayKind.VIDEO)) {
            notify("Android di bawah 13: pratinjau chroma key video tampil saat dijeda. Ekspor tetap penuh.")
        }
    }

    /** Chroma key otomatis: cari layar hijau/biru dominan di bingkai objek terpilih pada posisi kepala putar. */
    fun autoChroma() {
        val o = chromaOverlay()
        val c = chromaClip()
        if (o == null && c == null) return
        scope.launch {
            val frame = if (o != null) {
                val t = st.timeMs.coerceIn(o.startMs, (o.startMs + o.durationMs - 1L).coerceAtLeast(o.startMs))
                MediaUtils.overlayFrame(context, o, images, t)
            } else {
                MediaUtils.clipFrame(context, c!!, clipLocalMs(c))
            }
            if (frame == null) {
                snackbar.showSnackbar(if (o != null) "Bingkai overlay tidak dapat dibaca" else "Bingkai video tidak dapat dibaca")
                return@launch
            }
            val det = withContext(Dispatchers.Default) { ChromaProcessor.detect(frame) }
            if (det == null) {
                snackbar.showSnackbar("Layar hijau/biru tidak ditemukan. Coba Hijau, Biru, atau Pipet.")
            } else {
                if (o != null) st.updateOverlay(o.id) { it.copy(chroma = det.key) }
                else st.updateClip(c!!.id) { it.copy(chroma = det.key) }
                snackbar.showSnackbar(if (det.isGreen) "Layar hijau terdeteksi" else "Layar biru terdeteksi")
            }
        }
    }

    /** Pipet untuk video utama: ketukan dibalik lewat efek/zoom, putar, dan cermin klip sampai ke koordinat bingkai video. */
    fun pickChromaColorMain(tap: Offset, frameW: Float, frameH: Float) {
        val c = chromaClip() ?: return
        val p = st.project
        val idx = p.clips.indexOfFirst { it.id == c.id }
        val start = p.offsetOf(idx)
        val t = st.timeMs
        if (t < start || t >= start + c.durationMs) {
            notify("Letakkan kepala putar di dalam video")
            return
        }
        val fx = mainFxFrame(p, idx, t)
        val local = t - start
        scope.launch {
            val frame = MediaUtils.clipFrame(context, c, local)
            if (frame == null) {
                snackbar.showSnackbar("Bingkai video tidak dapat dibaca")
                return@launch
            }
            // 1) balik geser, putar, dan skala efek (titik putar = tengah bingkai)
            val dx = tap.x - frameW / 2f - fx.tx * frameW
            val dy = tap.y - frameH / 2f - fx.ty * frameH
            val a1 = Math.toRadians(-fx.rot.toDouble())
            val x1 = ((dx * cos(a1) - dy * sin(a1)) / fx.scale).toFloat()
            val y1 = ((dx * sin(a1) + dy * cos(a1)) / fx.scale).toFloat()
            // 2) balik putar klip, lalu cermin
            val a2 = Math.toRadians(-c.rotation.toDouble())
            var x2 = (x1 * cos(a2) - y1 * sin(a2)).toFloat()
            val y2 = (x1 * sin(a2) + y1 * cos(a2)).toFloat()
            if (c.flipH) x2 = -x2
            // 3) ukuran gambar video di dalam tampilan pemutar (FIT atau ZOOM)
            val swap = c.rotation == 90 || c.rotation == 270
            val vw = if (swap) frameH else frameW
            val vh = if (swap) frameW else frameH
            val va = c.width.toFloat() / c.height.coerceAtLeast(1)
            val dw = if (p.ratio == Ratio.ORIGINAL) minOf(vw, vh * va) else maxOf(vw, vh * va)
            val dh = dw / va
            val u = x2 / dw + 0.5f
            val v = y2 / dh + 0.5f
            if (u < 0f || u > 1f || v < 0f || v > 1f) {
                snackbar.showSnackbar("Ketuk di dalam area video")
                return@launch
            }
            val color = withContext(Dispatchers.Default) { ChromaProcessor.sampleColor(frame, u, v) }
            if (color == null) {
                snackbar.showSnackbar("Titik itu transparan, coba titik lain")
            } else {
                st.updateClip(c.id) { it.copy(chroma = it.chroma.copy(enabled = true, color = color)) }
                eyedrop = false
            }
        }
    }

    /** Pipet: ambil warna dari bingkai asli objek terpilih (overlay atau video utama) di titik yang diketuk pada pratinjau. */
    fun pickChromaColor(tap: Offset, frameW: Float, frameH: Float) {
        val o0 = chromaOverlay()
        if (o0 == null) {
            pickChromaColorMain(tap, frameW, frameH)
            return
        }
        val t = st.timeMs
        if (t < o0.startMs || t >= o0.startMs + o0.durationMs) {
            notify("Letakkan kepala putar di dalam overlay")
            return
        }
        val o = o0.at(t)
        scope.launch {
            val frame = MediaUtils.overlayFrame(context, o0, images, t)
            if (frame == null) {
                snackbar.showSnackbar("Bingkai overlay tidak dapat dibaca")
                return@launch
            }
            val cx = frameW * (1f + o.x) / 2f
            val cy = frameH * (1f + o.y) / 2f
            val ow = frameW * o.size
            val oh = if (o.kind == OverlayKind.VIDEO) ow / o.aspect.coerceAtLeast(0.01f) else ow * frame.height / frame.width
            // putar balik titik ketukan ke koordinat overlay (tanpa rotasi)
            val ang = Math.toRadians(-o.rotation.toDouble())
            val dx = tap.x - cx
            val dy = tap.y - cy
            val rx = (dx * cos(ang) - dy * sin(ang)).toFloat()
            val ry = (dx * sin(ang) + dy * cos(ang)).toFloat()
            val u = rx / ow + 0.5f
            val v = ry / oh + 0.5f
            if (u < 0f || u > 1f || v < 0f || v > 1f) {
                snackbar.showSnackbar("Ketuk di dalam area overlay")
                return@launch
            }
            val color = withContext(Dispatchers.Default) { ChromaProcessor.sampleColor(frame, u, v) }
            if (color == null) {
                snackbar.showSnackbar("Titik itu transparan, coba titik lain")
            } else {
                st.updateOverlay(o0.id) { it.copy(chroma = it.chroma.copy(enabled = true, color = color)) }
                eyedrop = false
            }
        }
    }

    // ---------- Pemilih berkas ----------
    val videoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia()) { uris ->
        if (uris.isNotEmpty()) {
            scope.launch {
                uris.forEach { ProjectStore.keepAccess(context, it) }
                val loaded = uris.mapNotNull { u -> MediaUtils.loadClip(context, u, st.newId()) }
                if (loaded.isEmpty()) {
                    snackbar.showSnackbar("Video tidak dapat dibaca")
                } else {
                    st.edit { pr -> pr.copy(clips = pr.clips + loaded) }
                }
            }
        }
    }
    val audioPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            ProjectStore.keepAccess(context, uri)
            scope.launch {
                val d = MediaUtils.audioDuration(context, uri)
                if (d <= 0L) {
                    snackbar.showSnackbar("Audio tidak dapat dibaca")
                } else {
                    val name = MediaUtils.displayName(context, uri)
                    st.addAudio(AudioClip(st.newId(), uri, name, d))
                }
            }
        }
    }
    val overlayPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            ProjectStore.keepAccess(context, uri)
            scope.launch {
                val mime = context.contentResolver.getType(uri) ?: ""
                if (mime.startsWith("video")) {
                    val info = MediaUtils.loadClip(context, uri, 0L)
                    if (info == null) {
                        snackbar.showSnackbar("Video tidak dapat dibaca")
                    } else {
                        val base = newOverlay(OverlayKind.VIDEO, uri = uri)
                        st.addOverlay(
                            base.copy(
                                durationMs = minOf(info.sourceMs, (st.project.totalMs - base.startMs).coerceAtLeast(500L)),
                                sourceMs = info.sourceMs,
                                aspect = info.displayAspect,
                            )
                        )
                    }
                } else {
                    val bmp = MediaUtils.decodeImage(context, uri, 1024)
                    if (bmp == null) {
                        snackbar.showSnackbar("Gambar tidak dapat dibaca")
                    } else {
                        images[uri.toString()] = bmp
                        st.addOverlay(newOverlay(OverlayKind.IMAGE, uri = uri))
                    }
                }
            }
        }
    }

    fun pickVideo() = videoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
    fun pickAudio() = audioPicker.launch(arrayOf("audio/*"))
    fun pickOverlay() {
        if (st.project.clips.isEmpty()) {
            notify("Tambahkan video terlebih dahulu")
            return
        }
        overlayPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
    }
    fun addText() {
        if (st.project.clips.isEmpty()) {
            notify("Tambahkan video terlebih dahulu")
            return
        }
        textDialog = TextDialog(null, "")
    }

    /**
     * Irama otomatis: menyintesis irama sesuai gaya & tempo yang dipilih, lalu memasangnya di trek audio.
     * - Potongan irama otomatis terpilih: diganti variasi baru dengan durasi & volume yang sama ("Acak ulang").
     * - Selain itu: mengisi sisa trek audio (setelah audio yang sudah ada) sampai akhir video.
     */
    fun generateRhythm() {
        if (rhythmBusy) return
        val p = st.project
        if (p.clips.isEmpty()) {
            notify("Tambahkan video terlebih dahulu")
            return
        }
        val old = st.selectedAudio?.takeIf { it.generated }
        val wanted = old?.durationMs ?: (p.totalMs - p.audioTotalMs)
        if (wanted < RhythmStore.MIN_MS) {
            notify("Trek audio sudah menutupi seluruh video. Pangkas atau hapus audio dulu")
            return
        }
        val style = rhythmStyle
        val bpm = rhythmBpm.roundToInt()
        rhythmBusy = true
        pausePlayback()
        scope.launch {
            var message: String
            try {
                // seed acak: setiap tekan menghasilkan variasi baru (nada dasar, akor, melodi)
                val r = RhythmStore.create(context, style, bpm, wanted, System.nanoTime())
                val clip = AudioClip(st.newId(), r.uri, r.name, r.durationMs, volume = old?.volume ?: 1f, generated = true)
                if (old != null) st.replaceAudio(old.id, clip) else st.addAudio(clip)
                message = "${r.name} ditambahkan (${fmtTime(r.durationMs)})"
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                message = "Gagal menghasilkan irama: ${e.message ?: "kesalahan tidak diketahui"}"
            } finally {
                rhythmBusy = false // dibuka sebelum snackbar tampil: showSnackbar menunggu sampai pesan hilang
            }
            notify(message)
        }
    }

    fun startExport() {
        showExport = false
        exporting = true
        progress = 0f
        pausePlayback()
        val snapshot = st.project
        val imgs = images.toMap()
        exportJob = scope.launch {
            try {
                val result = Exporter.export(context, snapshot, imgs, exportRes) { progress = it }
                result.onSuccess { file ->
                    val saved = withContext(Dispatchers.IO) { Exporter.saveToGallery(context, file) }
                    file.delete()
                    exporting = false
                    snackbar.showSnackbar(
                        if (saved != null) "Tersimpan di Movies/Fati-X Vid" else "Gagal menyimpan ke galeri"
                    )
                }.onFailure { e ->
                    exporting = false
                    if (e !is CancellationException) {
                        snackbar.showSnackbar("Ekspor gagal: ${e.message ?: "kesalahan tidak diketahui"}")
                    }
                }
            } finally {
                exporting = false
            }
        }
    }

    fun saveProject(afterSave: (() -> Unit)? = null) {
        val snap = st.project
        val name = projectName.trim().ifEmpty { ProjectStore.defaultName() }
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching { ProjectStore.save(context, session.id, name, session.createdAt, snap) }.isSuccess
            }
            if (ok) {
                projectName = name
                savedName = name
                savedProject = snap
                snackbar.showSnackbar("Proyek disimpan")
                afterSave?.invoke()
            } else {
                snackbar.showSnackbar("Gagal menyimpan proyek")
            }
        }
    }

    // Irama dari sesi lama dibersihkan; irama milik proyek tersimpan sudah disalin ke folder proyek
    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) { RhythmStore.clear(context) }
    }

    // Pemberitahuan saat proyek tersimpan dibuka (mis. media yang tidak ditemukan)
    LaunchedEffect(Unit) {
        session.notice?.let { snackbar.showSnackbar(it) }
    }

    // Gambar overlay milik proyek yang dibuka kembali
    val imageKeys = project.overlays.filter { it.kind == OverlayKind.IMAGE }.mapNotNull { it.imageUri?.toString() }.distinct()
    LaunchedEffect(imageKeys) {
        for (k in imageKeys) {
            if (images[k] == null) {
                MediaUtils.decodeImage(context, Uri.parse(k), 1024)?.let { images[k] = it }
            }
        }
    }

    // ---------- Pemutar ----------
    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                curIndex = player.currentMediaItemIndex
                applyClip(curIndex)
            }

            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_ENDED) {
                    st.timeMs = st.project.totalMs
                }
            }
        }
        player.addListener(listener)
        onDispose {
            player.removeListener(listener)
            player.release()
        }
    }

    // Daftar putar mengikuti klip (dengan jeda singkat agar geser trim tidak membebani pemutar)
    val playlistKey = project.clips.map { Triple(it.id, it.trimStartMs, it.trimEndMs) }
    LaunchedEffect(playlistKey) {
        delay(120)
        val clips = st.project.clips
        if (clips.isEmpty()) {
            player.clearMediaItems()
            st.timeMs = 0L
            return@LaunchedEffect
        }
        val items = clips.map { c ->
            MediaItem.Builder()
                .setUri(c.uri)
                .setMediaId(c.id.toString())
                .setClippingConfiguration(
                    MediaItem.ClippingConfiguration.Builder()
                        .setStartPositionMs(c.trimStartMs)
                        .setEndPositionMs(c.trimEndMs)
                        .build()
                )
                .build()
        }
        val (idx, local) = st.project.locate(st.timeMs)
        val c = clips[idx]
        val maxPos = (c.trimEndMs - c.trimStartMs - 1).coerceAtLeast(0L)
        player.setMediaItems(items, idx, c.outToSrc(local).coerceIn(0L, maxPos))
        player.prepare()
        curIndex = idx
        applyClip(idx)
    }

    LaunchedEffect(curIndex, project.clips.getOrNull(curIndex)) {
        applyClip(curIndex)
    }

    // Thumbnail & gambar
    val sourceKey = project.clips.map { it.uri }.distinct()
    LaunchedEffect(sourceKey) {
        for (u in sourceKey) {
            val k = u.toString()
            if (thumbs[k] == null) {
                val ref = st.project.clips.firstOrNull { it.uri == u } ?: continue
                MediaUtils.loadThumbs(context, u, ref.sourceMs, ref.width, ref.height) { list -> thumbs[k] = list }
            }
        }
    }

    // Waktu berjalan saat memutar
    LaunchedEffect(isPlaying) {
        while (isPlaying) {
            val p = st.project
            val idx = player.currentMediaItemIndex
            val c = p.clips.getOrNull(idx)
            if (c != null) {
                curIndex = idx
                st.timeMs = (p.offsetOf(idx) + c.srcToOut(player.currentPosition.coerceAtLeast(0L)))
                    .coerceIn(0L, p.totalMs)
                if (c.hasCurve) {
                    // kecepatan berubah mengikuti kurva selama memutar
                    val want = c.speedAtSrc(player.currentPosition.coerceAtLeast(0L))
                    val have = player.playbackParameters.speed
                    if (abs(want / have - 1f) > 0.03f) player.playbackParameters = PlaybackParameters(want)
                }
                val target = (st.timeMs * pxPerMs).roundToInt()
                expectedScroll = target
                scroll.scrollTo(target)
            }
            delay(33)
        }
    }

    // Sinkronkan scroll saat waktu berubah dari luar (split, undo, dll.)
    LaunchedEffect(pxPerMs) {
        snapshotFlow { st.timeMs }.collect { t ->
            if (!isPlaying && !scroll.isScrollInProgress) {
                val target = (t * pxPerMs).roundToInt()
                if (target != scroll.value) {
                    expectedScroll = target
                    scroll.scrollTo(target)
                }
            }
        }
    }

    // Geser timeline oleh pengguna -> pindahkan posisi putar
    LaunchedEffect(pxPerMs) {
        snapshotFlow { scroll.value }.collect { v ->
            if (v == expectedScroll) return@collect
            if (st.project.clips.isEmpty()) return@collect
            if (isPlaying) pausePlayback()
            val t = (v / pxPerMs).toLong().coerceIn(0L, st.project.totalMs)
            st.timeMs = t
            seekTimeline(t)
        }
    }

    // Pilih overlay -> menu overlay/teks terbuka dengan panel posisi (tombol geser, ukuran, putar)
    LaunchedEffect(st.selectedOverlayId) {
        val o = st.project.overlays.firstOrNull { it.id == st.selectedOverlayId } ?: return@LaunchedEffect
        if (o.kind == OverlayKind.EFFECT) {
            // Efek di jalur overlay: menu khusus (panel Effect yang sedang terbuka tidak ditutup)
            if (menu != ToolMenu.EFFECT) {
                menu = ToolMenu.FXLAYER
                panel = null
            }
            return@LaunchedEffect
        }
        menu = if (o.kind == OverlayKind.TEXT) ToolMenu.TEXT else ToolMenu.OVERLAY
        panel = ToolPanel.TRANSFORM
    }

    // Pilih potongan audio di timeline -> menu Audio terbuka
    LaunchedEffect(st.selectedAudio?.id) {
        if (st.selectedAudio != null && menu != ToolMenu.AUDIO) {
            menu = ToolMenu.AUDIO
            panel = null
        }
    }

    // Tombol kembali: keluar layar penuh dulu, lalu kembali ke dashboard (dengan konfirmasi bila sudah ada klip)
    BackHandler(enabled = onClose != null && !exporting) {
        when {
            fullscreen -> fullscreen = false
            !dirty -> onClose?.invoke()
            else -> confirmClose = true
        }
    }

    val clipTarget = project.clips.firstOrNull { it.id == st.selectedClipId } ?: project.clips.getOrNull(curIndex)

    /** Pisahkan audio klip terpilih ke trek audio, lalu bisukan klipnya. */
    fun separateAudio() {
        val c = clipTarget
        if (c == null) {
            notify("Pilih klip video dulu")
            return
        }
        pausePlayback()
        if (c.speed != 1f || c.speedCurve.isNotEmpty()) {
            notify("Kembalikan kecepatan klip ke 1x dulu sebelum memisahkan audio")
            return
        }
        val start = st.project.offsetOf(st.project.clips.indexOfFirst { it.id == c.id })
        val audioEnd = st.project.audioTotalMs
        if (audioEnd > start + 50L) {
            notify("Trek audio sudah terisi di posisi klip ini. Hapus atau pangkas audio itu dulu")
            return
        }
        val gap = start - audioEnd
        if (gap > RhythmStore.MAX_MS) {
            notify("Jarak ke klip ini terlalu jauh dari akhir trek audio. Pisahkan audio klip sebelumnya dulu")
            return
        }
        scope.launch {
            if (!MediaUtils.hasAudio(context, c.uri)) {
                snackbar.showSnackbar("Klip ini tidak punya suara")
                return@launch
            }
            val list = mutableListOf<AudioClip>()
            if (gap >= 50L) {
                val r = RhythmStore.createSilence(context, gap)
                list += AudioClip(st.newId(), r.uri, r.name, r.durationMs)
            }
            val name = "Audio: " + MediaUtils.displayName(context, c.uri)
            list += AudioClip(
                st.newId(), c.uri, name, c.sourceMs,
                trimStartMs = c.trimStartMs, trimEndMs = c.trimEndMs,
                volume = if (c.volume > 0f) c.volume else 1f,
            )
            st.separateAudio(c.id, list)
            snackbar.showSnackbar("Audio dipisah. Klip video dibisukan")
        }
    }
    val selOv = project.overlays.firstOrNull { it.id == st.selectedOverlayId }

    // Pemutar audio per potongan (tidak menggambar apa pun)
    project.audios.forEachIndexed { i, a ->
        key(a.id) { AudioSegmentPlayer(a, project.audioOffsetOf(i), st, isPlaying) }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbar) },
    ) { pad ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(pad)
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            // ----- Bilah atas -----
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (onClose != null) {
                    GlyphButton("\u2190", enabled = !exporting) {
                        if (!dirty) onClose() else confirmClose = true
                    }
                }
                Column(
                    Modifier
                        .weight(1f)
                        .clickable(enabled = !exporting) {
                            renameValue = projectName
                            showRename = true
                        },
                ) {
                    Text(
                        projectName,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        when {
                            dirty -> "Belum disimpan  \u00B7  ketuk untuk ganti nama"
                            savedProject != null -> "Tersimpan"
                            else -> "Proyek baru"
                        },
                        fontSize = 10.sp,
                        maxLines = 1,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                TextButton(enabled = !exporting, onClick = { saveProject() }) {
                    Text("Simpan", fontWeight = if (dirty) FontWeight.Bold else FontWeight.Normal)
                }
                Button(
                    enabled = project.clips.isNotEmpty() && !exporting,
                    onClick = { showExport = true },
                ) { Text("Ekspor") }
            }

            // ----- Pratinjau -----
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                if (project.clips.isEmpty()) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("Proyek baru", fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "Pilih satu atau beberapa video untuk mulai mengedit.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(Modifier.height(18.dp))
                        Button(onClick = { pickVideo() }) { Text("+  Tambah video") }
                    }
                } else {
                    val original = project.ratio == Ratio.ORIGINAL
                    BoxWithConstraints(
                        Modifier
                            .aspectRatio(project.aspect)
                            .background(Color(project.bgColor))
                            .clipToBounds()
                            .pointerInput(st.selectedOverlayId, st.selectedClipId, eyedrop) {
                                if (eyedrop) {
                                    // Mode pipet: ketukan memilih warna, bukan menggeser overlay
                                    detectTapGestures { off -> pickChromaColor(off, size.width.toFloat(), size.height.toFloat()) }
                                    return@pointerInput
                                }
                                val oid = st.selectedOverlayId
                                val cid = st.selectedClipId
                                if (oid == null && cid == null) return@pointerInput
                                // Satu jari = geser; dua jari = cubit (ukuran) + putar sekaligus.
                                awaitEachGesture {
                                    awaitFirstDown(requireUnconsumed = false)
                                    do {
                                        val event = awaitPointerEvent()
                                        val canceled = event.changes.any { it.isConsumed }
                                        if (!canceled) {
                                            val zoom = event.calculateZoom()
                                            val rot = event.calculateRotation()
                                            val pan = event.calculatePan()
                                            if (zoom != 1f || rot != 0f || pan != Offset.Zero) {
                                                if (oid != null) {
                                                    st.transformOverlay(
                                                        oid,
                                                        panX = pan.x / size.width * 2f,
                                                        panY = pan.y / size.height * 2f,
                                                        zoom = zoom,
                                                        rotate = rot,
                                                    )
                                                } else if (cid != null) {
                                                    st.transformClip(
                                                        cid,
                                                        panX = pan.x / size.width,
                                                        panY = pan.y / size.height,
                                                        zoom = zoom,
                                                        rotate = rot,
                                                    )
                                                }
                                                event.changes.forEach { if (it.positionChanged()) it.consume() }
                                            }
                                        }
                                    } while (!canceled && event.changes.any { it.pressed })
                                    st.endLive()
                                }
                            }
                    ) {
                        val pvClip = project.clips.getOrNull(curIndex)
                        val pvRot = pvClip?.rotation ?: 0
                        val pvFlip = pvClip?.flipH ?: false
                        val pvSwap = pvRot == 90 || pvRot == 270
                        // Waktu lokal klip untuk effect animasi
                        fun fxNow(): FxFrame {
                            val t = st.timeMs
                            val frames = ArrayList<FxFrame>()
                            // 1) efek yang menempel langsung di klip utama
                            if (pvClip != null && pvClip.fx != ClipFx.NONE) {
                                val local = (t - project.offsetOf(curIndex)).coerceAtLeast(0L)
                                frames += pvClip.fx.frame(local / 1000f)
                            }
                            // 1b) geser/zoom/putar video utama (dan keyframe-nya)
                            if (pvClip != null && pvClip.hasTransform()) {
                                val local = (t - project.offsetOf(curIndex)).coerceAtLeast(0L)
                                frames += pvClip.transformFrame(local)
                            }
                            // 2) efek di jalur overlay yang aktif pada waktu ini
                            project.overlays
                                .filter { it.kind == OverlayKind.EFFECT && it.fx != ClipFx.NONE && t >= it.startMs && t < it.startMs + it.durationMs }
                                .sortedBy { it.layer }
                                .forEach { frames += it.fx.frame((t - it.startMs) / 1000f) }
                            return combineFx(frames)
                        }
                        val frameW = maxWidth
                        val frameH = maxHeight
                        Box(
                            Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    val f = fxNow()
                                    scaleX = f.scale
                                    scaleY = f.scale
                                    translationX = f.tx * size.width
                                    translationY = f.ty * size.height
                                    rotationZ = f.rot
                                }
                        ) {
                            // Android < 13: tidak ada shader langsung, jadi saat dijeda tampilkan bingkai yang sudah di-chroma-key
                            val mainNeedStill = pvClip != null && pvClip.chroma.enabled && !chromaLivePreviewSupported && !isPlaying
                            var mainStill by remember(pvClip?.id) { mutableStateOf<ImageBitmap?>(null) }
                            if (mainNeedStill && pvClip != null) {
                                val tNow = st.timeMs
                                LaunchedEffect(pvClip.chroma, pvClip.id, pvClip.trimStartMs, pvClip.speed, pvClip.speedCurve, tNow) {
                                    delay(60)
                                    val local = (tNow - project.offsetOf(curIndex)).coerceAtLeast(0L)
                                    val f = MediaUtils.clipFrame(context, pvClip, local, 540)
                                    mainStill = f?.let { withContext(Dispatchers.Default) { ChromaProcessor.apply(it, pvClip.chroma) }.asImageBitmap() }
                                }
                            }
                            val hideMain = mainNeedStill && mainStill != null
                            AndroidView(
                                modifier = Modifier
                                    .align(Alignment.Center)
                                    .requiredSize(
                                        if (pvSwap) frameH else frameW,
                                        if (pvSwap) frameW else frameH,
                                    )
                                    .graphicsLayer {
                                        rotationZ = pvRot.toFloat()
                                        scaleX = if (pvFlip) -1f else 1f
                                    }
                                    .alpha(if (hideMain) 0f else 1f),
                                factory = { ctx ->
                                    (LayoutInflater.from(ctx).inflate(R.layout.player_texture, null) as PlayerView).apply {
                                        this.player = player
                                        useController = false
                                    }
                                },
                                update = {
                                    it.resizeMode = if (original) AspectRatioFrameLayout.RESIZE_MODE_FIT
                                    else AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                                    applyPreviewFilter(it, pvClip, fxNow())
                                    applyChromaPreview(it, pvClip?.chroma ?: ChromaKey())
                                },
                            )
                            val mainStillFrame = mainStill
                            if (hideMain && mainStillFrame != null) {
                                Image(
                                    bitmap = mainStillFrame,
                                    contentDescription = null,
                                    contentScale = if (original) ContentScale.Fit else ContentScale.Crop,
                                    modifier = Modifier
                                        .align(Alignment.Center)
                                        .requiredSize(
                                            if (pvSwap) frameH else frameW,
                                            if (pvSwap) frameW else frameH,
                                        )
                                        .graphicsLayer {
                                            rotationZ = pvRot.toFloat()
                                            scaleX = if (pvFlip) -1f else 1f
                                        },
                                )
                            }
                        }
                        val vig = pvClip?.vignette ?: 0f
                        if (vig > 0f) {
                            Canvas(Modifier.fillMaxSize()) {
                                val w = size.width
                                val h = size.height
                                val al = (vig * 0.9f).coerceIn(0f, 1f)
                                withTransform({ scale(1f, h / w, pivot = Offset(w / 2f, h / 2f)) }) {
                                    drawRect(
                                        brush = Brush.radialGradient(
                                            0.45f to Color.Transparent,
                                            0.6f to Color.Black.copy(alpha = 0.18f * al),
                                            0.725f to Color.Black.copy(alpha = 0.5f * al),
                                            0.85f to Color.Black.copy(alpha = 0.82f * al),
                                            1f to Color.Black.copy(alpha = al),
                                            center = Offset(w / 2f, h / 2f),
                                            radius = w * 0.7071f,
                                        ),
                                        topLeft = Offset(0f, (h - w) / 2f),
                                        size = Size(w, w),
                                    )
                                }
                            }
                        }
                        project.overlays.filter { it.kind == OverlayKind.VIDEO }.sortedBy { it.layer }.forEach { ov ->
                            key(ov.id) { OverlayVideoView(ov, st, isPlaying, maxWidth, maxHeight) }
                        }
                        if (eyedrop) {
                            Box(
                                Modifier
                                    .align(Alignment.TopCenter)
                                    .padding(8.dp)
                                    .background(Color(0xAA000000), RoundedCornerShape(8.dp))
                                    .padding(horizontal = 10.dp, vertical = 4.dp)
                            ) { Text("💧 Ketuk warna latar untuk dipilih", fontSize = 12.sp) }
                        }
                        Canvas(Modifier.fillMaxSize()) {
                            val w = size.width.toInt()
                            val h = size.height.toInt()
                            val t = st.timeMs
                            val fxAllNow = overlayFxAll(project.overlays, t)
                            var selRect: android.graphics.RectF? = null
                            drawIntoCanvas { c ->
                                project.overlays.sortedBy { it.layer }.forEach { o ->
                                    if (o.kind != OverlayKind.EFFECT && t >= o.startMs && t < o.startMs + o.durationMs) {
                                        val r = drawOverlayItem(c.nativeCanvas, w, h, o.at(t), images, fxAll = fxAllNow, fxOwn = overlayFxOwn(o, t))
                                        if (r != null && o.id == st.selectedOverlayId) selRect = r
                                    }
                                }
                            }
                            selRect?.let { r ->
                                val rot = project.overlays.firstOrNull { it.id == st.selectedOverlayId }?.at(t)?.rotation ?: 0f
                                rotate(rot, pivot = Offset(r.centerX(), r.centerY())) {
                                    drawRect(
                                        color = Color.White,
                                        topLeft = Offset(r.left, r.top),
                                        size = Size(r.width(), r.height()),
                                        style = Stroke(width = 2f),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // ----- Kontrol pemutaran -----
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(46.dp)
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                    GlyphButton("⛶") { fullscreen = !fullscreen }
                    TimeText(st, total)
                }
                Spacer(Modifier.width(44.dp)) // penyeimbang agar tombol putar tetap di tengah
                GlyphButton(if (isPlaying) "❚❚" else "▶", enabled = project.clips.isNotEmpty(), size = 24.sp) { togglePlay() }
                val kfOn = st.keyframeAtPlayhead()
                GlyphButton(
                    if (kfOn) "◆" else "◇",
                    enabled = project.clips.isNotEmpty(),
                    tint = if (kfOn) MaterialTheme.colorScheme.primary else Color.White,
                ) {
                    pausePlayback()
                    st.toggleKeyframe()?.let { notify(it) }
                }
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                    GlyphButton("↶", enabled = st.canUndo) { pausePlayback(); st.undo() }
                    GlyphButton("↷", enabled = st.canRedo) { pausePlayback(); st.redo() }
                }
            }

            if (!fullscreen && menu == ToolMenu.ADJUST) {
                // Menu Sesuaikan: menggantikan timeline + toolbar (tinggi sama) agar pratinjau tidak berubah
                AdjustPanel(clip = clipTarget, st = st, onClose = { menu = ToolMenu.ROOT; panel = null })
            } else if (!fullscreen && menu == ToolMenu.CHROMA) {
                val cOv = chromaOverlay()
                val cClip = chromaClip()
                ChromaPanel(
                    targetName = when {
                        cOv != null -> if (cOv.kind == OverlayKind.VIDEO) "Overlay video" else "Overlay gambar"
                        cClip != null -> "Video utama"
                        else -> null
                    },
                    chroma = cOv?.chroma ?: cClip?.chroma ?: ChromaKey(),
                    showOldAndroidNote = !chromaLivePreviewSupported && (cOv?.kind == OverlayKind.VIDEO || cClip != null),
                    eyedropper = eyedrop,
                    onUpdate = { live, change ->
                        if (cOv != null) st.updateOverlay(cOv.id, live = live) { it.copy(chroma = change(it.chroma)) }
                        else if (cClip != null) st.updateClip(cClip.id, live = live) { it.copy(chroma = change(it.chroma)) }
                    },
                    onEndLive = { st.endLive() },
                    onAuto = { autoChroma() },
                    onToggleEyedropper = { eyedrop = !eyedrop },
                    onClose = { eyedrop = false; menu = ToolMenu.ROOT },
                )
            } else if (!fullscreen && menu == ToolMenu.CURVE) {
                CurvePanel(clip = clipTarget, st = st, onClose = { menu = ToolMenu.EDIT })
            } else if (!fullscreen && menu == ToolMenu.FILTER) {
                FilterPanel(
                    clip = clipTarget,
                    st = st,
                    onClose = { menu = ToolMenu.ROOT; panel = null },
                )
            } else if (!fullscreen) {
                Timeline(
                    st = st,
                    scroll = scroll,
                    thumbs = thumbs,
                    onAddVideo = { pickVideo() },
                    onAddAudio = { pickAudio() },
                    onAddText = { addText() },
                    onAddImage = { pickOverlay() },
                    onToggleMute = {
                        st.edit { pr ->
                            val mute = pr.clips.any { it.volume > 0f }
                            pr.copy(clips = pr.clips.map { it.copy(volume = if (mute) 0f else 1f) })
                        }
                    },
                    height = if (menu == ToolMenu.EFFECT) EFFECT_TIMELINE_H else TIMELINE_HEIGHT,
                )

                if (menu == ToolMenu.EFFECT) {
                    // Timeline tetap terlihat: batang efek bisa langsung digeser / dipangkas di atas
                    EffectPanel(
                        clip = clipTarget,
                        thumb = clipTarget?.let { thumbs[it.uri.toString()]?.firstOrNull() },
                        st = st,
                        startMode = fxStartMode,
                        onClose = {
                            // Kembali ke alat yang relevan: layer efek -> alat layer efek; teks/overlay -> menunya
                            val sel = st.project.overlays.firstOrNull { it.id == st.selectedOverlayId }
                            menu = when {
                                sel == null -> ToolMenu.ROOT
                                sel.kind == OverlayKind.EFFECT -> ToolMenu.FXLAYER
                                fxStartMode == 2 -> if (sel.kind == OverlayKind.TEXT) ToolMenu.TEXT else ToolMenu.OVERLAY
                                else -> ToolMenu.ROOT
                            }
                            panel = null
                        },
                    )
                } else {

                // ----- Panel & toolbar -----
                // Slot tetap: tinggi tidak berubah saat panel dibuka/ditutup, jadi pratinjau stabil.
                val slotOpen = panel != null || menu == ToolMenu.ADJUST || menu == ToolMenu.RATIO
                if (slotOpen) Box(
                    Modifier
                        .fillMaxWidth()
                        .height(PANEL_SLOT_H)
                        .background(Color(0xFF1B1B1E))
                ) {
                when (menu) {
                    ToolMenu.RATIO -> PanelBox("Rasio", onClose = { menu = ToolMenu.ROOT }) {
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Ratio.values().forEach { r ->
                                FilterChip(
                                    selected = project.ratio == r,
                                    onClick = { st.setRatio(r) },
                                    label = { Text(r.label) },
                                )
                            }
                        }
                        Hint("Rasio berlaku untuk seluruh proyek")
                    }

                    else -> {
                        val pn = panel
                        if (pn != null) {
                            val title = when (pn) {
                                ToolPanel.SPEED -> "Kecepatan"
                                ToolPanel.VOLUME -> "Volume klip"
                                ToolPanel.MUSICVOL -> "Volume audio"
                                ToolPanel.TEXTSTYLE -> "Gaya teks"
                                ToolPanel.IMGSIZE -> "Ukuran gambar"
                                ToolPanel.DURATION -> "Durasi"
                                ToolPanel.TRANSFORM -> "Posisi, ukuran & putar"
                                ToolPanel.CLIPPOS -> "Posisi video"
                                ToolPanel.RHYTHM -> "Irama otomatis"
                            }
                            PanelBox(title, onClose = { panel = null }) {
                                when (pn) {
                                    ToolPanel.SPEED -> {
                                        if (clipTarget == null) Hint("Pilih klip") else
                                            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                listOf(0.25f, 0.5f, 0.75f, 1f, 1.5f, 2f, 3f, 4f).forEach { s ->
                                                    FilterChip(
                                                        selected = !clipTarget.hasCurve && clipTarget.speed == s,
                                                        onClick = { st.updateClip(clipTarget.id) { it.copy(speed = s, speedCurve = emptyList()) } },
                                                        label = { Text(fmtSpeed(s)) },
                                                    )
                                                }
                                            }
                                    }
                                    ToolPanel.VOLUME -> {
                                        if (clipTarget == null) Hint("Pilih klip") else
                                            LabeledSlider("Volume", "${(clipTarget.volume * 100).roundToInt()}%", clipTarget.volume, 0f..2f,
                                                { v -> st.updateClip(clipTarget.id, live = true) { it.copy(volume = v) } }, { st.endLive() })
                                    }
                                    ToolPanel.RHYTHM -> {
                                        RhythmControls(
                                            style = rhythmStyle,
                                            bpm = rhythmBpm,
                                            busy = rhythmBusy,
                                            replacing = st.selectedAudio?.generated == true,
                                            onStyle = { s ->
                                                rhythmStyle = s
                                                rhythmBpm = s.defaultBpm.toFloat()
                                            },
                                            onBpm = { rhythmBpm = it },
                                            onGenerate = { generateRhythm() },
                                        )
                                    }
                                    ToolPanel.MUSICVOL -> {
                                        val a = st.selectedAudio
                                        if (a == null) Hint("Pilih potongan audio di lini masa") else
                                            LabeledSlider("Volume", "${(a.volume * 100).roundToInt()}%", a.volume, 0f..2f,
                                                { v -> st.updateAudio(a.id, live = true) { it.copy(volume = v) } }, { st.endLive() })
                                    }
                                    ToolPanel.TEXTSTYLE -> {
                                        if (selOv == null || selOv.kind != OverlayKind.TEXT) Hint("Pilih teks di lini masa") else {
                                            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                                TEXT_COLORS.forEach { col ->
                                                    Box(
                                                        Modifier
                                                            .size(30.dp)
                                                            .background(col, CircleShape)
                                                            .border(
                                                                if (selOv.color == col.toArgb()) 3.dp else 1.dp,
                                                                if (selOv.color == col.toArgb()) MaterialTheme.colorScheme.primary else Color.Gray,
                                                                CircleShape,
                                                            )
                                                            .clickable { st.updateOverlay(selOv.id) { it.copy(color = col.toArgb()) } }
                                                    )
                                                }
                                                Text("Tebal", fontSize = 13.sp)
                                                Switch(checked = selOv.bold, onCheckedChange = { b -> st.updateOverlay(selOv.id) { it.copy(bold = b) } })
                                            }
                                            LabeledSlider("Ukuran", "${selOv.at(st.timeMs).size.roundToInt()}", selOv.at(st.timeMs).size, 30f..200f,
                                                { v -> st.setOverlaySize(selOv.id, v) }, { st.endLive() })
                                        }
                                    }
                                    ToolPanel.IMGSIZE -> {
                                        if (selOv == null || selOv.kind == OverlayKind.TEXT) Hint("Pilih gambar atau video di lini masa") else
                                            LabeledSlider("Ukuran", "${(selOv.at(st.timeMs).size * 100).roundToInt()}%", selOv.at(st.timeMs).size, 0.05f..1f,
                                                { v -> st.setOverlaySize(selOv.id, v) }, { st.endLive() })
                                    }
                                    ToolPanel.CLIPPOS -> {
                                        if (clipTarget == null) Hint("Pilih klip") else ClipTransformPanel(st, clipTarget)
                                    }
                                    ToolPanel.TRANSFORM -> {
                                        if (selOv == null) Hint("Pilih teks atau overlay di lini masa") else TransformPanel(st, selOv)
                                    }
                                    ToolPanel.DURATION -> {
                                        if (selOv == null) Hint("Pilih teks, gambar, atau efek di lini masa") else {
                                            val maxD = maxOf(600f, (st.rightBound(selOv) - selOv.startMs).toFloat())
                                            LabeledSlider("Durasi", "%.1f dtk".format(selOv.durationMs / 1000f), selOv.durationMs.toFloat(), 500f..maxD,
                                                { v -> st.updateOverlay(selOv.id, live = true) { it.copy(durationMs = v.toLong()) } }, { st.endLive() })
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                }
                ToolbarRow {
                            when (menu) {
                                ToolMenu.ROOT -> {
                                    ToolItem("✂", "Edit") { menu = ToolMenu.EDIT }
                                    ToolItem(
                                        "🗑", "Hapus",
                                        enabled = st.selectedOverlayId != null || st.selectedClipId != null || st.audioActive,
                                    ) {
                                        val oid = st.selectedOverlayId
                                        val cid = st.selectedClipId
                                        if (oid != null) st.deleteOverlay(oid)
                                        else if (cid != null) st.deleteClip(cid)
                                        else st.selectedAudio?.let { st.deleteAudio(it.id) }
                                    }
                                    ToolItem("♪", "Audio") { menu = ToolMenu.AUDIO }
                                    ToolItem("T", "Teks") { menu = ToolMenu.TEXT }
                                    ToolItem("☼", "Sesuaikan") { menu = ToolMenu.ADJUST }
                                    ToolItem("▣", "Overlay") { menu = ToolMenu.OVERLAY }
                                    ToolItem("◐", "Filter") { menu = ToolMenu.FILTER }
                                    ToolItem("▨", "Chroma Key", project.clips.isNotEmpty()) { openChroma() }
                                    ToolItem("✦", "Effect") { fxStartMode = 1; panel = null; menu = ToolMenu.EFFECT }
                                    ToolItem("▭", "Rasio") { menu = ToolMenu.RATIO }
                                }
                                ToolMenu.EDIT -> {
                                    val has = clipTarget != null
                                    ToolItem("‹", "Kembali") { menu = ToolMenu.ROOT; panel = null }
                                    ToolItem("✂", "Bagi", has) {
                                        pausePlayback()
                                        if (!st.splitAtPlayhead()) notify("Posisi terlalu dekat dengan tepi klip")
                                    }
                                    ToolItem("✕", "Hapus", has) { clipTarget?.let { st.deleteClip(it.id) } }
                                    ToolItem("⏩", "Kecepatan", has, panel == ToolPanel.SPEED) { panel = ToolPanel.SPEED }
                                    ToolItem("∿", "Kurva", has) { pausePlayback(); panel = null; menu = ToolMenu.CURVE }
                                    ToolItem("🔊", "Volume", has, panel == ToolPanel.VOLUME) { panel = ToolPanel.VOLUME }
                                    ToolItem("♫", "Pisah audio", has) { separateAudio() }
                                    ToolItem("⟳", "Putar", has) { clipTarget?.let { c -> st.updateClip(c.id) { it.copy(rotation = (it.rotation + 90) % 360) } } }
                                    ToolItem("✥", "Posisi", has, panel == ToolPanel.CLIPPOS) { panel = ToolPanel.CLIPPOS }
                                    ToolItem("⇋", "Cermin", has) { clipTarget?.let { c -> st.updateClip(c.id) { it.copy(flipH = !it.flipH) } } }
                                    ToolItem("❐", "Duplikat", has) { clipTarget?.let { st.duplicateClip(it.id) } }
                                }
                                ToolMenu.AUDIO -> {
                                    val sa = st.selectedAudio
                                    ToolItem("‹", "Kembali") { menu = ToolMenu.ROOT; panel = null }
                                    ToolItem("♪", "Tambah audio") { pickAudio() }
                                    ToolItem("🥁", "Irama", project.clips.isNotEmpty(), panel == ToolPanel.RHYTHM) { panel = ToolPanel.RHYTHM }
                                    ToolItem("✂", "Bagi", project.audios.isNotEmpty()) {
                                        pausePlayback()
                                        if (!st.splitAudioAtPlayhead()) notify("Letakkan kepala putar di dalam audio, tidak terlalu dekat tepi")
                                    }
                                    ToolItem("✕", "Hapus", sa != null) { sa?.let { st.deleteAudio(it.id) } }
                                    ToolItem("🔊", "Volume audio", sa != null, panel == ToolPanel.MUSICVOL) { panel = ToolPanel.MUSICVOL }
                                    ToolItem("♫", "Pisah audio", clipTarget != null) { separateAudio() }
                                    ToolItem("🔇", "Bisukan video", project.clips.isNotEmpty()) {
                                        st.edit { pr ->
                                            val mute = pr.clips.any { it.volume > 0f }
                                            pr.copy(clips = pr.clips.map { it.copy(volume = if (mute) 0f else 1f) })
                                        }
                                    }
                                }
                                ToolMenu.TEXT -> {
                                    val isText = selOv?.kind == OverlayKind.TEXT
                                    ToolItem("‹", "Kembali") { menu = ToolMenu.ROOT; panel = null }
                                    ToolItem("T", "Tambah teks") { addText() }
                                    ToolItem("✕", "Hapus", isText) { selOv?.let { st.deleteOverlay(it.id) } }
                                    ToolItem("✂", "Bagi", isText) {
                                        if (!st.splitOverlayAtPlayhead()) notify("Letakkan kepala putar di dalam teks")
                                    }
                                    ToolItem("✥", "Posisi", isText, panel == ToolPanel.TRANSFORM) { panel = ToolPanel.TRANSFORM }
                                    ToolItem("✎", "Ubah", isText) { selOv?.let { textDialog = TextDialog(it.id, it.text) } }
                                    ToolItem("Aa", "Gaya", isText, panel == ToolPanel.TEXTSTYLE) { panel = ToolPanel.TEXTSTYLE }
                                    ToolItem("⏱", "Durasi", isText, panel == ToolPanel.DURATION) { panel = ToolPanel.DURATION }
                                    ToolItem("✦", "Efek", isText) { fxStartMode = 2; panel = null; menu = ToolMenu.EFFECT }
                                    ToolItem("❐", "Duplikat", isText) { selOv?.let { st.duplicateOverlay(it.id) } }
                                }
                                ToolMenu.OVERLAY -> {
                                    val isImg = selOv != null && selOv.kind != OverlayKind.TEXT
                                    ToolItem("‹", "Kembali") { menu = ToolMenu.ROOT; panel = null }
                                    ToolItem("▣", "Tambah overlay") { pickOverlay() }
                                    ToolItem("✕", "Hapus", isImg) { selOv?.let { st.deleteOverlay(it.id) } }
                                    ToolItem("✂", "Bagi", isImg) {
                                        if (!st.splitOverlayAtPlayhead()) notify("Letakkan kepala putar di dalam overlay")
                                    }
                                    ToolItem("✥", "Posisi", isImg, panel == ToolPanel.TRANSFORM) { panel = ToolPanel.TRANSFORM }
                                    ToolItem("⤡", "Ukuran", isImg, panel == ToolPanel.IMGSIZE) { panel = ToolPanel.IMGSIZE }
                                    ToolItem("⏱", "Durasi", isImg, panel == ToolPanel.DURATION) { panel = ToolPanel.DURATION }
                                    ToolItem("✦", "Efek", isImg) { fxStartMode = 2; panel = null; menu = ToolMenu.EFFECT }
                                    ToolItem("❐", "Duplikat", isImg) { selOv?.let { st.duplicateOverlay(it.id) } }
                                }
                                ToolMenu.FXLAYER -> {
                                    val isFx = selOv?.kind == OverlayKind.EFFECT
                                    ToolItem("‹", "Kembali") { menu = ToolMenu.ROOT; panel = null }
                                    ToolItem("✦", "Ganti efek", isFx) { fxStartMode = 3; panel = null; menu = ToolMenu.EFFECT }
                                    ToolItem("✕", "Hapus", isFx) {
                                        selOv?.let { st.deleteOverlay(it.id) }
                                        menu = ToolMenu.ROOT
                                        panel = null
                                    }
                                    ToolItem("✂", "Bagi", isFx) {
                                        if (!st.splitOverlayAtPlayhead()) notify("Letakkan kepala putar di dalam efek")
                                    }
                                    ToolItem("⏱", "Durasi", isFx, panel == ToolPanel.DURATION) { panel = ToolPanel.DURATION }
                                    ToolItem("❐", "Duplikat", isFx) { selOv?.let { st.duplicateOverlay(it.id) } }
                                }
                                else -> {
                                    ToolItem("‹", "Kembali") { menu = ToolMenu.ROOT; panel = null }
                                }
                            }
                        }
                }
            }
        }
    }

    // ---------- Dialog ----------
    textDialog?.let { d ->
        var value by remember(d) { mutableStateOf(d.initial) }
        AlertDialog(
            onDismissRequest = { textDialog = null },
            title = { Text(if (d.editId == null) "Tambah teks" else "Ubah teks") },
            text = {
                OutlinedTextField(
                    value = value,
                    onValueChange = { value = it },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val txt = value.trim()
                    if (txt.isNotEmpty()) {
                        val editId = d.editId
                        if (editId == null) {
                            st.addOverlay(newOverlay(OverlayKind.TEXT, txt))
                        } else {
                            st.updateOverlay(editId) { it.copy(text = txt) }
                        }
                    }
                    textDialog = null
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { textDialog = null }) { Text("Batal") } },
        )
    }

    if (showExport) {
        AlertDialog(
            onDismissRequest = { showExport = false },
            title = { Text("Ekspor video") },
            text = {
                Column {
                    Text("Resolusi (sisi terpendek)", fontSize = 13.sp)
                    Spacer(Modifier.height(8.dp))
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        RESOLUTION_OPTIONS.forEach { r ->
                            FilterChip(selected = exportRes == r, onClick = { exportRes = r }, label = { Text(resolutionLabel(r)) })
                        }
                    }
                    if (exportRes >= 1440) {
                        Spacer(Modifier.height(4.dp))
                        Text("2K/4K tidak didukung semua perangkat. Jika ekspor gagal, turunkan resolusi.", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Spacer(Modifier.height(12.dp))
                    Text("Frame rate (fps)", fontSize = 13.sp)
                    Spacer(Modifier.height(8.dp))
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FPS_OPTIONS.forEach { f ->
                            FilterChip(selected = project.fps == f, onClick = { st.setFps(f) }, label = { Text("$f") })
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Text("fps tidak bisa lebih tinggi dari video sumber.", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(10.dp))
                    Text("Durasi ${fmtTime(total)}  -  ${project.ratio.label}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            },
            confirmButton = { TextButton(onClick = { startExport() }) { Text("Mulai") } },
            dismissButton = { TextButton(onClick = { showExport = false }) { Text("Batal") } },
        )
    }

    if (confirmClose) {
        AlertDialog(
            onDismissRequest = { confirmClose = false },
            title = { Text("Simpan perubahan?") },
            text = { Text("Proyek \"${projectName}\" punya perubahan yang belum disimpan.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmClose = false
                    saveProject { onClose?.invoke() }
                }) { Text("Simpan & keluar") }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = { confirmClose = false }) { Text("Batal") }
                    TextButton(onClick = {
                        confirmClose = false
                        onClose?.invoke()
                    }) { Text("Buang", color = MaterialTheme.colorScheme.error) }
                }
            },
        )
    }

    if (showRename) {
        AlertDialog(
            onDismissRequest = { showRename = false },
            title = { Text("Nama proyek") },
            text = {
                OutlinedTextField(
                    value = renameValue,
                    onValueChange = { if (it.length <= 40) renameValue = it },
                    singleLine = true,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val n = renameValue.trim()
                    if (n.isNotEmpty()) projectName = n
                    showRename = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { showRename = false }) { Text("Batal") } },
        )
    }

    if (exporting) {
        AlertDialog(
            onDismissRequest = {},
            title = { Text("Mengekspor...") },
            text = {
                Column {
                    LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(8.dp))
                    Text("${(progress * 100).toInt()}%")
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    exportJob?.cancel()
                    exporting = false
                }) { Text("Batal") }
            },
        )
    }
}

// ---------------- Komponen kecil ----------------

@Composable
private fun TimeText(st: EditorState, total: Long) {
    Row {
        Text(fmtTime(st.timeMs), fontSize = 13.sp, fontWeight = FontWeight.Bold)
        Text(" / ${fmtTime(total)}", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun GlyphButton(glyph: String, enabled: Boolean = true, size: TextUnit = 22.sp, tint: Color = Color.White, onClick: () -> Unit) {
    Box(
        Modifier
            .size(44.dp)
            .clip(CircleShape)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(glyph, fontSize = size, color = if (enabled) tint else Color(0x55FFFFFF))
    }
}

@Composable
private fun ToolbarRow(content: @Composable RowScope.() -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .background(Color(0xFF161618))
            .horizontalScroll(rememberScrollState())
            .padding(vertical = 8.dp),
        content = content,
    )
}

@Composable
private fun ToolItem(
    glyph: String,
    label: String,
    enabled: Boolean = true,
    active: Boolean = false,
    onClick: () -> Unit,
) {
    val tint = when {
        !enabled -> Color(0x55FFFFFF)
        active -> MaterialTheme.colorScheme.primary
        else -> Color.White
    }
    Column(
        Modifier
            .width(76.dp)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Kotak ikon setinggi tetap supaya ikon dan label tiap tombol selalu sejajar
        Box(Modifier.height(32.dp), contentAlignment = Alignment.Center) {
            Text(glyph, fontSize = 22.sp, color = tint, lineHeight = 24.sp, textAlign = TextAlign.Center)
        }
        Text(label, fontSize = 12.sp, color = tint, maxLines = 1, lineHeight = 16.sp, textAlign = TextAlign.Center)
    }
}

@Composable
private fun PanelBox(title: String, onClose: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp)
    ) {
        Row(Modifier.height(34.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(title, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, modifier = Modifier.weight(1f))
            GlyphButton("✓", onClick = onClose)
        }
        content()
        Spacer(Modifier.height(4.dp))
    }
}

@Composable
private fun Hint(text: String) {
    Text(text, fontSize = 12.sp, color = Color(0xFF9A9AA4), modifier = Modifier.padding(vertical = 4.dp))
}

@Composable
private fun LabeledSlider(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit,
    onDone: () -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, fontSize = 13.sp, modifier = Modifier.width(78.dp))
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onChange,
            valueRange = range,
            onValueChangeFinished = onDone,
            modifier = Modifier.weight(1f),
        )
        Text(valueText, fontSize = 12.sp, textAlign = TextAlign.End, modifier = Modifier.width(56.dp))
    }
}

/**
 * Pratinjau overlay video memakai pemutar kecil tanpa suara. Pemutar hanya dibuat saat overlay
 * aktif di posisi kepala putar dan dilepas begitu selesai, dengan buffer kecil agar hemat memori.
 */
@Composable
private fun OverlayVideoView(o: Overlay, st: EditorState, isPlaying: Boolean, frameW: Dp, frameH: Dp) {
    val context = LocalContext.current
    var player by remember(o.id) { mutableStateOf<ExoPlayer?>(null) }
    DisposableEffect(o.id) {
        onDispose {
            player?.release()
            player = null
        }
    }
    val src = o.sourceMs.coerceAtLeast(1L)

    LaunchedEffect(o.id, o.startMs, o.durationMs, o.srcStartMs, isPlaying) {
        val uri = o.imageUri ?: return@LaunchedEffect
        snapshotFlow { st.timeMs }.collect { t ->
            val active = t >= o.startMs && t < o.startMs + o.durationMs
            var p = player
            if (!active) {
                if (p != null) {
                    p.release()
                    player = null
                }
                return@collect
            }
            if (p == null) {
                p = ExoPlayer.Builder(context).setLoadControl(smallLoadControl()).build().apply {
                    volume = 0f
                    repeatMode = Player.REPEAT_MODE_ALL
                    setMediaItem(MediaItem.fromUri(uri))
                    prepare()
                    playWhenReady = false
                }
                player = p
            }
            val pos = ((t - o.startMs).coerceAtLeast(0L) + o.srcStartMs) % src
            if (isPlaying) {
                if (!p.playWhenReady) {
                    p.seekTo(pos)
                    p.play()
                }
            } else {
                if (p.playWhenReady) p.pause()
                p.seekTo(pos)
            }
        }
    }

    // Android < 13: tidak ada shader langsung, jadi saat dijeda tampilkan bingkai yang sudah di-chroma-key
    val needStill = o.chroma.enabled && !chromaLivePreviewSupported && !isPlaying
    var still by remember(o.id) { mutableStateOf<ImageBitmap?>(null) }
    if (needStill) {
        val tNow = st.timeMs
        LaunchedEffect(o.chroma, o.startMs, o.srcStartMs, tNow) {
            delay(60)
            val f = MediaUtils.overlayFrame(context, o, emptyMap(), tNow, 360)
            still = f?.let { withContext(Dispatchers.Default) { ChromaProcessor.apply(it, o.chroma) }.asImageBitmap() }
        }
    }
    val hideVideo = needStill && still != null

    val p = player
    if (p != null) {
        val wDp = frameW * o.size
        val hDp = wDp / o.aspect.coerceAtLeast(0.01f)
        val placed = Modifier
            .offset(x = frameW * (1f + o.x) / 2f - wDp / 2f, y = frameH * (1f + o.y) / 2f - hDp / 2f)
            .requiredSize(wDp, hDp)
            .graphicsLayer {
                val f = overlayFxOwn(o, st.timeMs)
                val a = o.at(st.timeMs) // posisi/ukuran/putar menurut keyframe
                val sc = if (o.size > 0f) a.size / o.size else 1f
                rotationZ = a.rotation + f.rot
                scaleX = sc * f.scale
                scaleY = sc * f.scale
                translationX = (a.x - o.x) * frameW.toPx() / 2f + f.tx * frameW.toPx()
                translationY = (a.y - o.y) * frameH.toPx() / 2f + f.ty * frameH.toPx()
            }
        key(p) {
          Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val f = overlayFxAll(st.project.overlays, st.timeMs)
                    scaleX = f.scale
                    scaleY = f.scale
                    translationX = f.tx * size.width
                    translationY = f.ty * size.height
                    rotationZ = f.rot
                }
          ) {
            AndroidView(
                modifier = placed.alpha(if (hideVideo) 0f else 1f),
                factory = { ctx ->
                    (LayoutInflater.from(ctx).inflate(R.layout.player_texture, null) as PlayerView).apply {
                        this.player = p
                        useController = false
                        resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                    }
                },
                update = { pv ->
                    val t = st.timeMs
                    applyOverlayTint(pv, combineFx(listOf(overlayFxAll(st.project.overlays, t), overlayFxOwn(o, t))))
                    applyChromaPreview(pv, o.chroma)
                },
            )
            val stillFrame = still
            if (hideVideo && stillFrame != null) {
                Image(bitmap = stillFrame, contentDescription = null, contentScale = ContentScale.FillBounds, modifier = placed)
            }
          }
        }
    }
}


/**
 * Pemutar pratinjau satu potongan audio. Pemutar dibuat sedikit sebelum potongan dimulai (agar potongan
 * berikutnya langsung berbunyi saat tiba) dan dilepas begitu potongan selesai.
 */
@Composable
private fun AudioSegmentPlayer(a: AudioClip, startMs: Long, st: EditorState, isPlaying: Boolean) {
    val context = LocalContext.current
    var player by remember(a.id) { mutableStateOf<ExoPlayer?>(null) }
    DisposableEffect(a.id) {
        onDispose {
            player?.release()
            player = null
        }
    }
    LaunchedEffect(a.id, a.uri, startMs, a.trimStartMs, a.trimEndMs, a.volume, isPlaying) {
        val endMs = startMs + a.durationMs
        snapshotFlow { st.timeMs }.collect { t ->
            var p = player
            if (t < startMs - 1500L || t >= endMs) {
                if (p != null) {
                    p.release()
                    player = null
                }
                return@collect
            }
            if (p == null) {
                p = ExoPlayer.Builder(context).setLoadControl(smallLoadControl()).build().apply {
                    // Audio yang dipisah dari video memakai berkas video: hanya putar suaranya
                    trackSelectionParameters = trackSelectionParameters.buildUpon()
                        .setTrackTypeDisabled(androidx.media3.common.C.TRACK_TYPE_VIDEO, true)
                        .build()
                    setMediaItem(MediaItem.fromUri(a.uri))
                    prepare()
                    playWhenReady = false
                }
                player = p
            }
            p.volume = a.volume.coerceIn(0f, 1f)
            if (t < startMs) {
                // Belum waktunya: tunggu di awal potongan
                if (p.playWhenReady) p.pause()
                if (p.currentPosition != a.trimStartMs) p.seekTo(a.trimStartMs)
                return@collect
            }
            val pos = a.trimStartMs + (t - startMs)
            if (isPlaying) {
                if (!p.playWhenReady) {
                    p.seekTo(pos)
                    p.play()
                }
            } else {
                if (p.playWhenReady) p.pause()
                p.seekTo(pos)
            }
        }
    }
}

/** Tombol yang mengulang aksi selama ditahan (geser halus, ukuran, putar). */
@Composable
private fun RepeatButton(glyph: String, onStep: () -> Unit, onEnd: () -> Unit) {
    val step by rememberUpdatedState(onStep)
    val end by rememberUpdatedState(onEnd)
    Box(
        Modifier
            .size(38.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xFF2E2E33))
            .pointerInput(Unit) {
                detectTapGestures(onPress = {
                    coroutineScope {
                        val job = launch {
                            step()
                            delay(350)
                            while (true) {
                                step()
                                delay(60)
                            }
                        }
                        tryAwaitRelease()
                        job.cancel()
                    }
                    end()
                })
            },
        contentAlignment = Alignment.Center,
    ) {
        Text(glyph, fontSize = 18.sp, color = Color.White)
    }
}

/**
 * Panel transformasi overlay: tombol geser (kiri/kanan/atas/bawah), perbesar/perkecil, putar.
 * Gestur yang sama juga bisa dilakukan langsung di pratinjau (geser 1 jari, cubit/putar 2 jari).
 */
@Composable
private fun TransformPanel(st: EditorState, o: Overlay) {
    val move = 0.02f
    val zoomStep = 1.04f
    val rotStep = 3f
    val done = { st.endLive() }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Geser", fontSize = 12.sp, modifier = Modifier.width(42.dp))
            RepeatButton("◀", { st.transformOverlay(o.id, panX = -move) }, done)
            RepeatButton("▶", { st.transformOverlay(o.id, panX = move) }, done)
            RepeatButton("▲", { st.transformOverlay(o.id, panY = -move) }, done)
            RepeatButton("▼", { st.transformOverlay(o.id, panY = move) }, done)
            Spacer(Modifier.weight(1f))
            RepeatButton("−", { st.transformOverlay(o.id, zoom = 1f / zoomStep) }, done)
            RepeatButton("+", { st.transformOverlay(o.id, zoom = zoomStep) }, done)
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Putar", fontSize = 12.sp, modifier = Modifier.width(42.dp))
            RepeatButton("⟲", { st.transformOverlay(o.id, rotate = -rotStep) }, done)
            RepeatButton("⟳", { st.transformOverlay(o.id, rotate = rotStep) }, done)
            Text("${o.at(st.timeMs).rotation.roundToInt()}°", fontSize = 12.sp, modifier = Modifier.width(44.dp), textAlign = TextAlign.Center)
            Spacer(Modifier.weight(1f))
            TextButton(onClick = { st.resetOverlayTransform(o.id) }) {
                Text("Atur ulang", fontSize = 12.sp)
            }
        }
    }
}

/** Posisi / zoom / putar video utama (ikut keyframe bila ada). */
@Composable
private fun ClipTransformPanel(st: EditorState, c: Clip) {
    val move = 0.02f
    val zoomStep = 1.04f
    val rotStep = 3f
    val done = { st.endLive() }
    val idx = st.project.clips.indexOfFirst { it.id == c.id }.coerceAtLeast(0)
    val v = c.transformAt(st.timeMs - st.project.offsetOf(idx))
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Geser", fontSize = 12.sp, modifier = Modifier.width(42.dp))
            RepeatButton("◀", { st.transformClip(c.id, panX = -move) }, done)
            RepeatButton("▶", { st.transformClip(c.id, panX = move) }, done)
            RepeatButton("▲", { st.transformClip(c.id, panY = -move) }, done)
            RepeatButton("▼", { st.transformClip(c.id, panY = move) }, done)
            Spacer(Modifier.weight(1f))
            RepeatButton("−", { st.transformClip(c.id, zoom = 1f / zoomStep) }, done)
            RepeatButton("+", { st.transformClip(c.id, zoom = zoomStep) }, done)
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Putar", fontSize = 12.sp, modifier = Modifier.width(42.dp))
            RepeatButton("⟲", { st.transformClip(c.id, rotate = -rotStep) }, done)
            RepeatButton("⟳", { st.transformClip(c.id, rotate = rotStep) }, done)
            Text("${v.r.roundToInt()}°  ${(v.s * 100).roundToInt()}%", fontSize = 12.sp, modifier = Modifier.width(88.dp), textAlign = TextAlign.Center)
            Spacer(Modifier.weight(1f))
            TextButton(onClick = { st.resetClipTransform(c.id) }) {
                Text("Atur ulang", fontSize = 12.sp)
            }
        }
    }
}
