package com.fatih.fatixvid

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

class EditorState {
    var project by mutableStateOf(Project())
        private set
    var selectedClipId by mutableStateOf<Long?>(null)
    var selectedOverlayId by mutableStateOf<Long?>(null)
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
        val cut = c.trimStartMs + (local * c.speed).toLong()
        val minSrc = (300 * c.speed).toLong()
        if (cut - c.trimStartMs < minSrc || c.trimEndMs - cut < minSrc) return false
        val a = c.copy(trimEndMs = cut)
        val b = c.copy(id = newId(), trimStartMs = cut)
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
        updateOverlay(id, live = true) { o ->
            val minS = if (o.kind == OverlayKind.TEXT) 20f else 0.05f
            val maxS = if (o.kind == OverlayKind.TEXT) 400f else 3f
            val rot = (((o.rotation + rotate + 180f) % 360f) + 360f) % 360f - 180f
            o.copy(
                x = (o.x + panX).coerceIn(-1f, 1f),
                y = (o.y + panY).coerceIn(-1f, 1f),
                size = (o.size * zoom).coerceIn(minS, maxS),
                rotation = rot,
            )
        }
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

    // ---- Musik & rasio ----
    fun updateMusic(live: Boolean = false, f: (MusicTrack) -> MusicTrack) {
        val g = { p: Project -> p.copy(music = p.music?.let(f)) }
        if (live) liveEdit(g) else edit(g)
    }

    fun setRatio(r: Ratio) {
        edit { it.copy(ratio = r) }
    }
}
