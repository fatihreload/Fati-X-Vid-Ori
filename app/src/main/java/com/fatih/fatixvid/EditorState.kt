package com.fatih.fatixvid

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlin.math.abs

/** Batas terkecil pembesaran video utama (1% = praktis hilang; tidak boleh 0 agar shader tidak membagi nol). */
const val MIN_CLIP_ZOOM = 0.01f

class EditorState(settings: ProjectSettings = ProjectSettings()) {
    var project by mutableStateOf(
        Project(
            ratio = settings.ratio,
            fps = settings.fps,
            resolution = settings.resolution,
            bgColor = settings.bgColor,
        )
    )
        private set
    private var selClip by mutableStateOf<Long?>(null)
    private var selOverlay by mutableStateOf<Long?>(null)
    var selectedAudioId by mutableStateOf<Long?>(null)

    // Memilih klip / overlay otomatis membatalkan pilihan audio (dan sebaliknya lewat selectAudio).
    var selectedClipId: Long?
        get() = selClip
        set(v) {
            selClip = v
            if (v != null) selectedAudioId = null
        }
    var selectedOverlayId: Long?
        get() = selOverlay
        set(v) {
            selOverlay = v
            if (v != null) selectedAudioId = null
        }

    /** Potongan audio yang sedang dipilih (hanya bila klip/overlay tidak dipilih). */
    val selectedAudio: AudioClip?
        get() = if (selClip != null || selOverlay != null) null
        else project.audios.firstOrNull { it.id == selectedAudioId }

    val audioActive: Boolean get() = selectedAudio != null

    fun selectAudio(id: Long?) {
        selClip = null
        selOverlay = null
        selectedAudioId = id
    }

    fun addAudio(a: AudioClip) {
        edit { it.copy(audios = it.audios + a) }
        selectAudio(a.id)
    }

    /** Memisahkan audio klip [clipId]: klip dibisukan dan [newAudios] masuk ke trek audio (satu entri undo). */
    fun separateAudio(clipId: Long, newAudios: List<AudioClip>) {
        if (newAudios.isEmpty()) return
        edit { p ->
            p.copy(
                clips = p.clips.map { if (it.id == clipId) it.copy(volume = 0f) else it },
                audios = p.audios + newAudios,
            )
        }
        selectAudio(newAudios.last().id)
    }

    /** Mengganti satu potongan audio dengan [a] di posisi yang sama (satu entri undo) dan memilihnya. */
    fun replaceAudio(oldId: Long, a: AudioClip) {
        edit { it.copy(audios = it.audios.map { x -> if (x.id == oldId) a else x }) }
        selectAudio(a.id)
    }

    fun deleteAudio(id: Long) {
        edit { it.copy(audios = it.audios.filter { a -> a.id != id }) }
        if (selectedAudioId == id) selectedAudioId = null
    }

    fun updateAudio(id: Long, live: Boolean = false, f: (AudioClip) -> AudioClip) {
        val g = { p: Project -> p.copy(audios = p.audios.map { if (it.id == id) f(it) else it }) }
        if (live) liveEdit(g) else edit(g)
    }

    /** Membagi potongan audio di posisi kepala putar. Mengembalikan false bila terlalu dekat dengan tepi / di luar audio. */
    fun splitAudioAtPlayhead(): Boolean {
        var acc = 0L
        for (a in project.audios) {
            if (timeMs < acc + a.durationMs) {
                val local = timeMs - acc
                if (local < 300L || a.durationMs - local < 300L) return false
                val cut = a.trimStartMs + local
                val first = a.copy(trimEndMs = cut)
                val second = a.copy(id = newId(), trimStartMs = cut)
                edit { p ->
                    p.copy(audios = p.audios.flatMap { x -> if (x.id == a.id) listOf(first, second) else listOf(x) })
                }
                selectAudio(first.id)
                return true
            }
            acc += a.durationMs
        }
        return false
    }

    var timeMs by mutableLongStateOf(0L)
    var canUndo by mutableStateOf(false)
        private set
    var canRedo by mutableStateOf(false)
        private set

    private val undoStack = ArrayList<Project>()
    private val redoStack = ArrayList<Project>()
    private var nextId = 1L
    private var liveOpen = false

    fun newId(): Long = nextId++

    private fun refreshFlags() {
        canUndo = undoStack.isNotEmpty()
        canRedo = redoStack.isNotEmpty()
    }

    private fun pushUndo() {
        undoStack.add(project)
        if (undoStack.size > 60) undoStack.removeAt(0)
        redoStack.clear()
        refreshFlags()
    }

    private fun fixSelection() {
        if (selectedClipId != null && project.clips.none { it.id == selectedClipId }) selectedClipId = null
        if (selectedOverlayId != null && project.overlays.none { it.id == selectedOverlayId }) selectedOverlayId = null
        if (selectedAudioId != null && project.audios.none { it.id == selectedAudioId }) selectedAudioId = null
        timeMs = timeMs.coerceIn(0L, project.totalMs)
    }

    /** Perubahan sekali jadi (masuk riwayat undo). */
    fun edit(f: (Project) -> Project) {
        liveOpen = false
        pushUndo()
        project = f(project)
        fixSelection()
    }

    /** Perubahan berkelanjutan (slider / geser): hanya satu entri undo per gestur. */
    fun liveEdit(f: (Project) -> Project) {
        if (!liveOpen) {
            pushUndo()
            liveOpen = true
        }
        project = f(project)
        fixSelection()
    }

    fun endLive() {
        liveOpen = false
        val c = compactLayers(project)
        if (c !== project) project = c
    }

    /** Rapatkan nomor layer supaya tidak ada jalur kosong di tengah (mis. 0,2 -> 0,1). */
    private fun compactLayers(p: Project): Project {
        val used = p.overlays.map { it.layer }.distinct().sorted()
        if (used == used.indices.toList()) return p
        val map = used.withIndex().associate { it.value to it.index }
        return p.copy(overlays = p.overlays.map { it.copy(layer = map[it.layer] ?: 0) })
    }

    // ---- Layer overlay ----
    private fun overlapsInLayer(layer: Int, start: Long, end: Long, excludeId: Long?): Boolean =
        project.overlays.any {
            it.id != excludeId && it.layer == layer && it.startMs < end && start < it.startMs + it.durationMs
        }

    /** Layer terendah yang pada rentang waktu tersebut masih kosong. */
    fun freeLayer(start: Long, dur: Long, excludeId: Long?): Int {
        for (l in 0 until MAX_LAYERS) if (!overlapsInLayer(l, start, start + dur, excludeId)) return l
        return MAX_LAYERS - 1
    }

    /** Batas kiri (ms) yang boleh dicapai overlay di jalurnya tanpa menabrak tetangga. */
    fun leftBound(o: Overlay): Long =
        project.overlays
            .filter { it.id != o.id && it.layer == o.layer && it.startMs < o.startMs }
            .maxOfOrNull { it.startMs + it.durationMs }?.coerceAtMost(o.startMs) ?: 0L

    /** Batas kanan (ms) yang boleh dicapai overlay di jalurnya. */
    fun rightBound(o: Overlay): Long =
        project.overlays
            .filter { it.id != o.id && it.layer == o.layer && it.startMs >= o.startMs }
            .minOfOrNull { it.startMs }?.coerceAtLeast(o.startMs + o.durationMs) ?: maxOf(project.totalMs, o.startMs + o.durationMs)

    fun moveOverlay(id: Long, dxMs: Float) {
        updateOverlay(id, live = true) { o ->
            val lo = leftBound(o)
            val hi = (rightBound(o).coerceAtMost(maxOf(project.totalMs, o.startMs + o.durationMs)) - o.durationMs).coerceAtLeast(lo)
            o.copy(startMs = (o.startMs + dxMs).toLong().coerceIn(lo, hi))
        }
    }

    /** Pindah satu jalur ke atas (-1) / bawah (+1). Gagal jika jalur tujuan terisi pada waktu itu. */
    fun shiftLayer(id: Long, dir: Int): Boolean {
        val o = project.overlays.firstOrNull { it.id == id } ?: return false
        val nl = o.layer + dir
        if (nl < 0 || nl >= MAX_LAYERS) return false
        if (overlapsInLayer(nl, o.startMs, o.startMs + o.durationMs, id)) return false
        updateOverlay(id, live = true) { it.copy(layer = nl) }
        return true
    }

    fun undo() {
        liveOpen = false
        if (undoStack.isEmpty()) return
        redoStack.add(project)
        project = undoStack.removeAt(undoStack.lastIndex)
        refreshFlags()
        fixSelection()
    }

    fun redo() {
        liveOpen = false
        if (redoStack.isEmpty()) return
        undoStack.add(project)
        project = redoStack.removeAt(redoStack.lastIndex)
        refreshFlags()
        fixSelection()
    }

    // ---- Klip ----
    fun updateClip(id: Long, live: Boolean = false, f: (Clip) -> Clip) {
        val g = { p: Project -> p.copy(clips = p.clips.map { if (it.id == id) f(it) else it }) }
        if (live) liveEdit(g) else edit(g)
    }

    fun splitAtPlayhead(): Boolean {
        val p = project
        if (p.clips.isEmpty()) return false
        val (idx, local) = p.locate(timeMs)
        val c = p.clips[idx]
        val cutOff = c.outToSrc(local)
        val cut = c.trimStartMs + cutOff
        val minSrc = (300 * c.speedAtSrc(cutOff)).toLong()
        if (cut - c.trimStartMs < minSrc || c.trimEndMs - cut < minSrc) return false
        val a = c.copy(trimEndMs = cut)
        val b = c.copy(id = newId(), trimStartMs = cut, keyframes = c.keyframes.map { it.copy(t = it.t - a.durationMs) })
        edit {
            it.copy(clips = it.clips.toMutableList().apply {
                removeAt(idx)
                add(idx, b)
                add(idx, a)
            })
        }
        selectedClipId = a.id
        selectedOverlayId = null
        return true
    }

    fun duplicateClip(id: Long) {
        val idx = project.clips.indexOfFirst { it.id == id }
        if (idx < 0) return
        val copy = project.clips[idx].copy(id = newId())
        edit { it.copy(clips = it.clips.toMutableList().apply { add(idx + 1, copy) }) }
        selectedClipId = copy.id
    }

    fun deleteClip(id: Long) {
        edit { it.copy(clips = it.clips.filter { c -> c.id != id }) }
    }

    // ---- Overlay (teks & gambar) ----
    fun addOverlay(o0: Overlay) {
        val o = o0.copy(layer = freeLayer(o0.startMs, o0.durationMs, null))
        edit { it.copy(overlays = it.overlays + o) }
        selectedClipId = null
        selectedOverlayId = o.id
    }

    fun updateOverlay(id: Long, live: Boolean = false, f: (Overlay) -> Overlay) {
        val g = { p: Project -> p.copy(overlays = p.overlays.map { if (it.id == id) f(it) else it }) }
        if (live) liveEdit(g) else edit(g)
    }

    /**
     * Transformasi berkelanjutan untuk overlay: geser (pecahan setengah bingkai), skala (pengali), putar (derajat).
     * Dipakai gestur cubit di pratinjau dan tombol geser; satu gestur = satu entri undo.
     */
    fun transformOverlay(id: Long, panX: Float = 0f, panY: Float = 0f, zoom: Float = 1f, rotate: Float = 0f) {
        updateOverlay(id, live = true) { o0 ->
            val o = o0.at(timeMs) // nilai saat ini (beranimasi bila ada keyframe)
            val minS = if (o.kind == OverlayKind.TEXT) 20f else 0.05f
            val maxS = if (o.kind == OverlayKind.TEXT) 400f else 3f
            val rot = (((o.rotation + rotate + 180f) % 360f) + 360f) % 360f - 180f
            val ns = (o.size * zoom).coerceIn(minS, maxS)
            // Titik tengah boleh melewati tepi bingkai sejauh setengah ukuran objek,
            // sehingga objek bisa digeser sampai benar-benar ke ujung (hanya tepinya yang tersisa / keluar bingkai).
            val limX = panLimitX(o, ns)
            val limY = panLimitY(o, ns)
            val nv = KfValue(
                (o.x + panX).coerceIn(-limX, limX),
                (o.y + panY).coerceIn(-limY, limY),
                ns,
                rot,
            )
            keyedOverlay(o0, nv)
        }
    }

    /** Batas geser titik tengah overlay (satuan setengah bingkai): tepi bingkai + setengah ukuran objek. */
    private fun panLimitX(o: Overlay, size: Float): Float =
        (1f + if (o.kind == OverlayKind.TEXT) 0.9f else size).coerceAtMost(3f)

    private fun panLimitY(o: Overlay, size: Float): Float {
        val half = if (o.kind == OverlayKind.TEXT) 0.3f
        else maxOf(size, size * project.aspect / o.aspect.coerceAtLeast(0.01f))
        return (1f + half).coerceAtMost(3f)
    }

    /** Tanpa keyframe: ubah nilai dasar. Dengan keyframe: buat/perbarui keyframe di posisi kepala putar. */
    private fun keyedOverlay(o0: Overlay, nv: KfValue): Overlay =
        if (o0.keyframes.isEmpty()) o0.copy(x = nv.x, y = nv.y, size = nv.s, rotation = nv.r)
        else o0.copy(keyframes = upsertKf(o0.keyframes, (timeMs - o0.startMs).coerceIn(0L, o0.durationMs), nv))

    fun setOverlaySize(id: Long, v: Float) {
        updateOverlay(id, live = true) { o0 ->
            val o = o0.at(timeMs)
            keyedOverlay(o0, KfValue(o.x, o.y, v, o.rotation))
        }
    }

    fun resetOverlayTransform(id: Long) {
        updateOverlay(id) { o0 ->
            val o = o0.at(timeMs)
            keyedOverlay(o0, KfValue(0f, 0f, o.size, 0f))
        }
    }

    // ---- Transformasi video utama ----
    fun transformClip(id: Long, panX: Float = 0f, panY: Float = 0f, zoom: Float = 1f, rotate: Float = 0f) {
        val idx = project.clips.indexOfFirst { it.id == id }
        if (idx < 0) return
        val offset = project.offsetOf(idx)
        updateClip(id, live = true) { c ->
            val local = (timeMs - offset).coerceIn(0L, c.durationMs)
            val v = c.transformAt(local)
            val nv = KfValue(
                (v.x + panX).coerceIn(-1f, 1f),
                (v.y + panY).coerceIn(-1f, 1f),
                (v.s * zoom).coerceIn(MIN_CLIP_ZOOM, 5f),
                (((v.r + rotate + 180f) % 360f) + 360f) % 360f - 180f,
            )
            if (c.keyframes.isEmpty()) c.copy(tx = nv.x, ty = nv.y, zoom = nv.s, tilt = nv.r)
            else c.copy(keyframes = upsertKf(c.keyframes, local, nv))
        }
    }

    fun resetClipTransform(id: Long) {
        val idx = project.clips.indexOfFirst { it.id == id }
        if (idx < 0) return
        val offset = project.offsetOf(idx)
        updateClip(id) { c ->
            val local = (timeMs - offset).coerceIn(0L, c.durationMs)
            if (c.keyframes.isEmpty()) c.copy(tx = 0f, ty = 0f, zoom = 1f, tilt = 0f)
            else c.copy(keyframes = upsertKf(c.keyframes, local, KfValue(0f, 0f, 1f, 0f)))
        }
    }

    // ---- Keyframe ----
    /** Indeks klip yang menjadi target keyframe: klip terpilih, atau klip di bawah kepala putar. */
    private fun keyClipIndex(): Int {
        val sel = project.clips.indexOfFirst { it.id == selectedClipId }
        return if (sel >= 0) sel else project.locate(timeMs).first
    }

    /** True bila kepala putar berada tepat di sebuah keyframe milik objek target (untuk status tombol). */
    fun keyframeAtPlayhead(): Boolean {
        val oid = selectedOverlayId
        if (oid != null) {
            val o = project.overlays.firstOrNull { it.id == oid } ?: return false
            if (o.kind == OverlayKind.EFFECT) return false
            val l = timeMs - o.startMs
            return o.keyframes.any { abs(it.t - l) <= KF_TOL_MS }
        }
        if (project.clips.isEmpty()) return false
        val idx = keyClipIndex()
        val l = timeMs - project.offsetOf(idx)
        return project.clips[idx].keyframes.any { abs(it.t - l) <= KF_TOL_MS }
    }

    /**
     * Tombol keyframe: tambah keyframe (menyimpan posisi/ukuran/putar saat ini) atau hapus bila sudah ada di posisi ini.
     * Mengembalikan pesan kesalahan, atau null bila berhasil.
     */
    fun toggleKeyframe(): String? {
        val oid = selectedOverlayId
        if (oid != null) {
            val o = project.overlays.firstOrNull { it.id == oid } ?: return "Pilih teks, overlay, atau klip"
            if (o.kind == OverlayKind.EFFECT) return "Keyframe tidak tersedia untuk efek"
            if (timeMs < o.startMs || timeMs > o.startMs + o.durationMs) return "Letakkan kepala putar di dalam objek"
            val l = timeMs - o.startMs
            val existing = o.keyframes.firstOrNull { abs(it.t - l) <= KF_TOL_MS }
            if (existing != null) {
                updateOverlay(o.id) { it.copy(keyframes = it.keyframes - existing) }
            } else {
                val v = o.at(timeMs)
                updateOverlay(o.id) { it.copy(keyframes = upsertKf(it.keyframes, l, KfValue(v.x, v.y, v.size, v.rotation))) }
            }
            return null
        }
        if (project.clips.isEmpty()) return "Tambahkan video terlebih dahulu"
        val idx = keyClipIndex()
        val c = project.clips[idx]
        val l = timeMs - project.offsetOf(idx)
        if (l < 0L || l > c.durationMs) return "Letakkan kepala putar di dalam klip"
        val existing = c.keyframes.firstOrNull { abs(it.t - l) <= KF_TOL_MS }
        if (existing != null) {
            updateClip(c.id) { it.copy(keyframes = it.keyframes - existing) }
        } else {
            val v = c.transformAt(l)
            updateClip(c.id) { it.copy(keyframes = upsertKf(it.keyframes, l, v)) }
        }
        return null
    }

    fun deleteOverlay(id: Long) {
        edit { compactLayers(it.copy(overlays = it.overlays.filter { o -> o.id != id })) }
    }

    fun splitOverlayAtPlayhead(): Boolean {
        val o = project.overlays.firstOrNull { it.id == selectedOverlayId } ?: return false
        val t = timeMs
        if (t < o.startMs + 300L || t > o.startMs + o.durationMs - 300L) return false
        val a = o.copy(durationMs = t - o.startMs)
        val b = o.copy(
            id = newId(),
            startMs = t,
            durationMs = o.startMs + o.durationMs - t,
            srcStartMs = o.srcStartMs + (t - o.startMs),
            keyframes = o.keyframes.map { it.copy(t = it.t - (t - o.startMs)) },
        )
        edit { p -> p.copy(overlays = p.overlays.flatMap { x -> if (x.id == o.id) listOf(a, b) else listOf(x) }) }
        selectedOverlayId = b.id
        return true
    }

    fun duplicateOverlay(id: Long) {
        val o = project.overlays.firstOrNull { it.id == id } ?: return
        val maxStart = (project.totalMs - o.durationMs).coerceAtLeast(0L)
        val copy = o.copy(id = newId(), startMs = (o.startMs + 400L).coerceAtMost(maxStart), y = (o.y - 0.15f).coerceIn(-1f, 1f))
        addOverlay(copy)
    }

    // ---- Rasio ----
    fun setRatio(r: Ratio) {
        edit { it.copy(ratio = r) }
    }

    fun setFps(v: Int) {
        edit { it.copy(fps = v) }
    }

    fun setBackground(color: Int) {
        edit { it.copy(bgColor = color) }
    }

    /** Memuat proyek tersimpan: riwayat undo dikosongkan dan penomor id dilanjutkan dari id terbesar. */
    fun restore(p: Project) {
        project = p
        undoStack.clear()
        redoStack.clear()
        refreshFlags()
        selClip = null
        selOverlay = null
        selectedAudioId = null
        timeMs = 0L
        liveOpen = false
        var m = 0L
        p.clips.forEach { m = maxOf(m, it.id) }
        p.overlays.forEach { m = maxOf(m, it.id) }
        p.audios.forEach { m = maxOf(m, it.id) }
        nextId = m + 1
    }
}
