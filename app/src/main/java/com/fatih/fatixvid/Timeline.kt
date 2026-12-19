package com.fatih.fatixvid

import androidx.compose.foundation.Image
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import kotlin.math.abs
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.unit.Dp
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.ceil

const val DP_PER_MS = 0.05f      // 50 dp per detik
const val PLAYHEAD_PAD = 24      // dp, posisi kepala putar dari tepi kiri area timeline
private val RULER_H = 20.dp
private val VIDEO_H = 52.dp
private val TRACK_H = 30.dp
private const val TILE_DP = 52f

val TIMELINE_HEIGHT = 196.dp

/** Tinggi timeline saat panel Effect terbuka (timeline tetap terlihat di atas pemilih efek). */
val EFFECT_TIMELINE_H = 120.dp

fun fmtTime(ms: Long): String {
    val t = (ms / 1000).coerceAtLeast(0)
    return "%02d:%02d".format(t / 60, t % 60)
}

@Composable
fun Timeline(
    st: EditorState,
    scroll: ScrollState,
    thumbs: Map<String, List<ImageBitmap>>,
    onAddVideo: () -> Unit,
    onAddAudio: () -> Unit,
    onAddText: () -> Unit,
    onAddImage: () -> Unit,
    onToggleMute: () -> Unit,
    height: Dp = TIMELINE_HEIGHT,
) {
    val density = LocalDensity.current
    var areaPx by remember { mutableIntStateOf(0) }
    val areaDp = with(density) { areaPx.toDp() }
    val p = st.project
    val totalDp = (p.totalMs * DP_PER_MS).dp
    val contentWidth = areaDp + totalDp
    val allMuted = p.clips.isNotEmpty() && p.clips.all { it.volume == 0f }
    val trackBg = Color(0xFF2A2A2E)
    val maxLayer = p.overlays.maxOfOrNull { it.layer } ?: -1
    // Selalu ada satu jalur kosong di akhir: taruh/seret overlay ke sana untuk membuat layer baru.
    val laneCount = minOf(maxLayer + 2, MAX_LAYERS)
    val vScroll = rememberScrollState()

    // Saat timeline diperpendek, gulung otomatis agar jalur overlay yang dipilih terlihat
    LaunchedEffect(st.selectedOverlayId, laneCount, height) {
        val sel = p.overlays.firstOrNull { it.id == st.selectedOverlayId } ?: return@LaunchedEffect
        val topDp = RULER_H.value + VIDEO_H.value + 5f + sel.layer * LANE_PITCH.value
        vScroll.animateScrollTo(with(density) { (topDp - 24f).coerceAtLeast(0f).dp.roundToPx() })
    }

    Box(
        Modifier
            .fillMaxWidth()
            .height(height)
            .background(Color(0xFF121214))
    ) {
        Row(
            Modifier
                .fillMaxSize()
                .verticalScroll(vScroll)
        ) {
            // Kolom kiri: pintasan per trek
            Column(
                Modifier
                    .width(78.dp)
                    .padding(start = 8.dp, end = 6.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Spacer(Modifier.height(RULER_H))
                Column(
                    Modifier
                        .fillMaxWidth()
                        .height(VIDEO_H)
                        .clip(RoundedCornerShape(8.dp))
                        .background(trackBg)
                        .clickable(onClick = onToggleMute),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(if (allMuted) "🔇" else "🔊", fontSize = 16.sp)
                    Text("Bisukan audio", fontSize = 9.sp, color = Color(0xFFD0D0D8), maxLines = 1)
                }
                repeat(laneCount) { SideIcon(if (it == 0) "▣" else "${it + 1}", trackBg) }
                SideIcon("♪", trackBg)
            }

            // Area timeline
            Box(
                Modifier
                    .weight(1f)
                    .onSizeChanged { areaPx = it.width }
            ) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .horizontalScroll(scroll)
                ) {
                    Column(
                        Modifier.width(contentWidth),
                        verticalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Ruler(p.totalMs)
                        // Trek video utama
                        Row(
                            Modifier
                                .padding(start = PLAYHEAD_PAD.dp)
                                .height(VIDEO_H),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            p.clips.forEach { c ->
                                key(c.id) {
                                    ClipBlock(
                                        c = c,
                                        selected = c.id == st.selectedClipId,
                                        thumbs = thumbs[c.uri.toString()],
                                        st = st,
                                    )
                                }
                            }
                        }
                        // Jalur overlay: banyak layer (teks, gambar, video)
                        OverlayArea(st, laneCount, totalDp, trackBg, onAddImage)
                        // Trek audio: potongan berurutan dari detik 0; ketuk untuk memilih, tarik tepi untuk memotong
                        Row(
                            Modifier
                                .padding(start = PLAYHEAD_PAD.dp)
                                .height(TRACK_H),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (p.audios.isEmpty()) {
                                Box(
                                    Modifier
                                        .width(maxOf(totalDp, 220.dp))
                                        .fillMaxHeight()
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(trackBg)
                                        .clickable(onClick = onAddAudio),
                                    contentAlignment = Alignment.CenterStart,
                                ) {
                                    Text("+  Tambahkan audio", fontSize = 12.sp, color = Color(0xFFB8B8C0), modifier = Modifier.padding(start = 10.dp))
                                }
                            } else {
                                var acc = 0L
                                p.audios.forEach { a ->
                                    val visible = minOf(a.durationMs, p.totalMs - acc)
                                    if (visible > 0L) {
                                        key(a.id) { AudioBlock(a, visible, st.selectedAudio?.id == a.id, st) }
                                    }
                                    acc += a.durationMs
                                }
                                if (acc < p.totalMs) {
                                    Box(
                                        Modifier
                                            .width(((p.totalMs - acc) * DP_PER_MS).dp.coerceIn(40.dp, 140.dp))
                                            .fillMaxHeight()
                                            .padding(start = 2.dp)
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(trackBg)
                                            .clickable(onClick = onAddAudio),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text("+ audio", fontSize = 11.sp, color = Color(0xFFB8B8C0), maxLines = 1)
                                    }
                                }
                            }
                        }
                    }
                }
                // Tombol tambah video: menempel di tepi kanan area timeline, tidak ikut durasi video / gulir horizontal
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = RULER_H + 5.dp, end = 6.dp)
                        .height(VIDEO_H),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color.White)
                            .clickable(onClick = onAddVideo),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("+", color = Color.Black, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
        // Kepala putar (tetap di tempat saat timeline digulir ke atas/bawah)
        Box(
            Modifier
                .padding(start = 78.dp + PLAYHEAD_PAD.dp)
                .width(2.dp)
                .fillMaxHeight()
                .background(Color.White)
        )
    }
}

@Composable
private fun SideIcon(glyph: String, bg: Color) {
    Box(
        Modifier
            .fillMaxWidth()
            .height(TRACK_H)
            .clip(RoundedCornerShape(6.dp))
            .background(bg),
        contentAlignment = Alignment.Center,
    ) {
        Text(glyph, fontSize = 14.sp, color = Color(0xFFB8B8C0), fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun Ruler(totalMs: Long) {
    val totalSec = (totalMs / 1000).toInt()
    val step = when {
        totalSec <= 600 -> 2
        totalSec <= 3600 -> 10
        else -> 60
    }
    Box(
        Modifier
            .fillMaxWidth()
            .height(RULER_H)
    ) {
        var s = 0
        while (s <= totalSec + step) {
            val x = PLAYHEAD_PAD.dp + (s * 1000f * DP_PER_MS).dp
            Text(
                fmtTime(s * 1000L),
                fontSize = 10.sp,
                color = Color(0xFF9A9AA4),
                modifier = Modifier.offset(x = x - 12.dp, y = 2.dp),
            )
            Box(
                Modifier
                    .offset(x = x + (step * 500f * DP_PER_MS).dp - 1.5.dp, y = 8.dp)
                    .size(3.dp)
                    .background(Color(0xFF5A5A64), CircleShape)
            )
            s += step
        }
    }
}

@Composable
private fun ClipBlock(c: Clip, selected: Boolean, thumbs: List<ImageBitmap>?, st: EditorState) {
    val density = LocalDensity.current
    val pxPerMs = with(density) { DP_PER_MS.dp.toPx() }
    val widthDp = (c.durationMs * DP_PER_MS).dp
    val cur by rememberUpdatedState(c)

    Box(
        Modifier
            .width(widthDp)
            .height(VIDEO_H)
            .padding(horizontal = 0.5.dp)
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(6.dp))
                .background(Color(0xFF2A2A2E))
                .clipToBounds()
                .pointerInput(c.id) {
                    detectTapGestures {
                        st.selectedOverlayId = null
                        st.selectedClipId = if (st.selectedClipId == c.id) null else c.id
                    }
                }
        ) {
            if (!thumbs.isNullOrEmpty()) {
                Row(
                    Modifier
                        .fillMaxHeight()
                        .wrapContentWidth(Alignment.Start, unbounded = true)
                ) {
                    val tiles = ceil(widthDp.value / TILE_DP).toInt().coerceAtLeast(1)
                    for (i in 0 until tiles) {
                        val outMs = (i + 0.5f) * TILE_DP / DP_PER_MS
                        val srcMs = c.trimStartMs + c.outToSrc(outMs.toLong()).toFloat()
                        val idx = (srcMs / c.sourceMs.coerceAtLeast(1L) * thumbs.size).toInt()
                            .coerceIn(0, thumbs.lastIndex)
                        Image(
                            bitmap = thumbs[idx],
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.size(TILE_DP.dp, VIDEO_H),
                        )
                    }
                }
            }
            c.keyframes.forEach { k ->
                if (k.t in 0..c.durationMs) {
                    Text(
                        "◆", fontSize = 10.sp, color = Color(0xFFFFD54A),
                        modifier = Modifier.align(Alignment.BottomStart).offset(x = (k.t * DP_PER_MS).dp - 5.dp),
                    )
                }
            }
            if (c.speed != 1f || c.hasCurve || c.volume == 0f) {
                Text(
                    (if (c.hasCurve) "Kurva " else if (c.speed != 1f) "${fmtSpeed(c.speed)} " else "") + (if (c.volume == 0f) "🔇" else ""),
                    fontSize = 10.sp,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(3.dp)
                        .background(Color(0x99000000), RoundedCornerShape(4.dp))
                        .padding(horizontal = 4.dp),
                )
            }
        }
        if (selected) {
            Box(
                Modifier
                    .fillMaxSize()
                    .border(2.dp, Color.White, RoundedCornerShape(6.dp))
            )
            TrimHandle(
                align = Alignment.CenterStart,
                onDrag = { dx ->
                    val dMs = dx / pxPerMs * cur.speedAtSrc(0L)
                    st.updateClip(cur.id, live = true) {
                        val minSrc = (300 * it.speedAtSrc(0L)).toLong()
                        val nt = (it.trimStartMs + dMs).toLong().coerceIn(0L, it.trimEndMs - minSrc)
                        val dOut = it.srcToOut(nt - it.trimStartMs)
                        it.copy(trimStartMs = nt, keyframes = it.keyframes.map { k -> k.copy(t = k.t - dOut) })
                    }
                },
                onEnd = { st.endLive() },
            )
            TrimHandle(
                align = Alignment.CenterEnd,
                onDrag = { dx ->
                    val dMs = dx / pxPerMs * cur.speedAtSrc((cur.trimEndMs - cur.trimStartMs - 1L).coerceAtLeast(0L))
                    st.updateClip(cur.id, live = true) {
                        val minSrc = (300 * it.speedAtSrc(0L)).toLong()
                        it.copy(trimEndMs = (it.trimEndMs + dMs).toLong().coerceIn(it.trimStartMs + minSrc, it.sourceMs))
                    }
                },
                onEnd = { st.endLive() },
            )
        }
    }
}

/**
 * Satu potongan audio di timeline. [visibleMs] = bagian yang masih berada di dalam durasi video.
 * Saat dipilih muncul pegangan di kedua tepi untuk memotong awal / akhir audio.
 */
@Composable
private fun AudioBlock(a: AudioClip, visibleMs: Long, selected: Boolean, st: EditorState) {
    val density = LocalDensity.current
    val pxPerMs = with(density) { DP_PER_MS.dp.toPx() }
    val cur by rememberUpdatedState(a)
    Box(
        Modifier
            .width((visibleMs * DP_PER_MS).dp)
            .fillMaxHeight()
            .padding(horizontal = 0.5.dp)
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(6.dp))
                .background(Color(0xFF1E8E7E))
                .pointerInput(a.id) {
                    detectTapGestures {
                        st.selectAudio(if (st.selectedAudio?.id == a.id) null else a.id)
                    }
                },
            contentAlignment = Alignment.CenterStart,
        ) {
            Text(
                "♪ ${a.name}" + if (a.volume == 0f) " 🔇" else "",
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Clip,
                modifier = Modifier.padding(horizontal = 8.dp),
            )
        }
        if (selected) {
            Box(
                Modifier
                    .fillMaxSize()
                    .border(2.dp, Color.White, RoundedCornerShape(6.dp))
            )
            TrimHandle(
                align = Alignment.CenterStart,
                onDrag = { dx ->
                    val dMs = dx / pxPerMs
                    st.updateAudio(cur.id, live = true) {
                        val nt = (it.trimStartMs + dMs).toLong().coerceIn(0L, (it.trimEndMs - 300L).coerceAtLeast(0L))
                        it.copy(trimStartMs = nt)
                    }
                },
                onEnd = { st.endLive() },
            )
            TrimHandle(
                align = Alignment.CenterEnd,
                onDrag = { dx ->
                    val dMs = dx / pxPerMs
                    st.updateAudio(cur.id, live = true) {
                        val p = st.project
                        val idx = p.audios.indexOfFirst { x -> x.id == it.id }.coerceAtLeast(0)
                        // Bagian audio yang melewati akhir video tidak terlihat: mulai menyeret dari tepi yang terlihat
                        val room = (p.totalMs - p.audioOffsetOf(idx)).coerceAtLeast(300L)
                        val baseEnd = minOf(it.trimEndMs, it.trimStartMs + room)
                        val lo = it.trimStartMs + 300L
                        it.copy(trimEndMs = (baseEnd + dMs).toLong().coerceIn(lo, maxOf(lo, it.sourceMs)))
                    }
                },
                onEnd = { st.endLive() },
            )
        }
    }
}

@Composable
private fun BoxScope.TrimHandle(align: Alignment, onDrag: (Float) -> Unit, onEnd: () -> Unit) {
    val cb by rememberUpdatedState(onDrag)
    val end by rememberUpdatedState(onEnd)
    Box(
        Modifier
            .align(align)
            .width(16.dp)
            .fillMaxHeight()
            .background(Color.White, RoundedCornerShape(5.dp))
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragEnd = { end() },
                    onDragCancel = { end() },
                ) { change, dx ->
                    change.consume()
                    cb(dx)
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .width(2.dp)
                .height(18.dp)
                .background(Color(0xFF777777), RoundedCornerShape(1.dp))
        )
    }
}

private val LANE_PITCH = TRACK_H + 5.dp

/**
 * Semua jalur overlay dalam satu kotak: batang overlay diposisikan dengan offset (x = waktu, y = jalur),
 * sehingga saat diseret pindah jalur, batang tidak dibuat ulang dan gestur tidak terputus.
 */
@Composable
private fun OverlayArea(st: EditorState, laneCount: Int, totalDp: androidx.compose.ui.unit.Dp, trackBg: Color, onAdd: () -> Unit) {
    val items = st.project.overlays
    Box(
        Modifier
            .fillMaxWidth()
            .height(LANE_PITCH * laneCount - 5.dp)
    ) {
        for (lane in 0 until laneCount) {
            val empty = items.none { it.layer == lane }
            Box(
                Modifier
                    .offset(y = LANE_PITCH * lane)
                    .padding(start = PLAYHEAD_PAD.dp)
                    .width(maxOf(totalDp, 220.dp))
                    .height(TRACK_H)
                    .clip(RoundedCornerShape(6.dp))
                    .background(trackBg)
                    .then(if (empty) Modifier.clickable(onClick = onAdd) else Modifier),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (empty) {
                    Text(
                        if (lane == 0) "+  Tambahkan overlay" else "+  Layer ${lane + 1}",
                        fontSize = 12.sp, color = Color(0xFFB8B8C0), modifier = Modifier.padding(start = 10.dp),
                    )
                }
            }
        }
        items.forEach { o -> key(o.id) { OverlayBar(o, st) } }
    }
}

@Composable
private fun OverlayBar(o: Overlay, st: EditorState) {
    val density = LocalDensity.current
    val pxPerMs = with(density) { DP_PER_MS.dp.toPx() }
    val lanePx = with(density) { LANE_PITCH.toPx() }
    val selected = st.selectedOverlayId == o.id
    val color = when (o.kind) {
        OverlayKind.TEXT -> Color(0xFFB8860B)
        OverlayKind.EFFECT -> Color(0xFF1E8E86)
        else -> Color(0xFF7E57C2)
    }
    Box(
        Modifier
            .offset(x = PLAYHEAD_PAD.dp + (o.startMs * DP_PER_MS).dp, y = LANE_PITCH * o.layer)
            .width((o.durationMs * DP_PER_MS).dp)
            .height(TRACK_H)
            .clip(RoundedCornerShape(6.dp))
            .background(color)
            .then(if (selected) Modifier.border(2.dp, Color.White, RoundedCornerShape(6.dp)) else Modifier)
            .pointerInput(o.id) {
                detectTapGestures {
                    st.selectedClipId = null
                    st.selectedOverlayId = if (st.selectedOverlayId == o.id) null else o.id
                }
            }
            .pointerInput(o.id) {
                var accY = 0f
                // Seret kiri-kanan = geser waktu; seret atas-bawah = pindah layer.
                detectDragGestures(
                    onDragStart = {
                        st.selectedClipId = null
                        st.selectedOverlayId = o.id
                        accY = 0f
                    },
                    onDragEnd = { st.endLive() },
                    onDragCancel = { st.endLive() },
                ) { change, drag ->
                    change.consume()
                    st.moveOverlay(o.id, drag.x / pxPerMs)
                    accY += drag.y
                    if (abs(accY) > lanePx * 0.6f) {
                        st.shiftLayer(o.id, if (accY > 0f) 1 else -1)
                        accY = 0f
                    }
                }
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        if (selected) {
            val isVideo = o.kind == OverlayKind.VIDEO
            TrimHandle(
                align = Alignment.CenterStart,
                onDrag = { dx ->
                    val want = (dx / pxPerMs).toLong()
                    st.updateOverlay(o.id, live = true) { cur ->
                        val room = cur.startMs - st.leftBound(cur)
                        val minBack = if (isVideo) minOf(room, cur.srcStartMs) else room
                        val d = want.coerceIn(-minBack, (cur.durationMs - 300L).coerceAtLeast(0L))
                        cur.copy(
                            startMs = cur.startMs + d,
                            durationMs = cur.durationMs - d,
                            srcStartMs = if (isVideo) cur.srcStartMs + d else cur.srcStartMs,
                            keyframes = cur.keyframes.map { k -> k.copy(t = k.t - d) },
                        )
                    }
                },
                onEnd = { st.endLive() },
            )
            TrimHandle(
                align = Alignment.CenterEnd,
                onDrag = { dx ->
                    val want = (dx / pxPerMs).toLong()
                    st.updateOverlay(o.id, live = true) { cur ->
                        val room = st.rightBound(cur).coerceAtMost(maxOf(st.project.totalMs, cur.startMs + cur.durationMs)) - cur.startMs
                        val maxDur = if (cur.kind == OverlayKind.VIDEO) minOf(cur.sourceMs - cur.srcStartMs, room) else room
                        cur.copy(durationMs = (cur.durationMs + want).coerceIn(300L, maxOf(300L, maxDur)))
                    }
                },
                onEnd = { st.endLive() },
            )
        }
        o.keyframes.forEach { k ->
            if (k.t in 0..o.durationMs) {
                Text(
                    "◆", fontSize = 10.sp, color = Color(0xFFFFD54A),
                    modifier = Modifier.align(Alignment.BottomStart).offset(x = (k.t * DP_PER_MS).dp - 5.dp),
                )
            }
        }
        Text(
            when (o.kind) {
                OverlayKind.TEXT -> "T  ${o.text}"
                OverlayKind.IMAGE -> "▣  Gambar"
                OverlayKind.VIDEO -> "▶  Video"
                OverlayKind.EFFECT -> "✦  ${o.fx.label}" + if (o.fxAll) "  (semua)" else ""
            } + (if (o.kind != OverlayKind.EFFECT && o.fx != ClipFx.NONE) "  ✦" else ""),
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Clip,
            modifier = Modifier.padding(horizontal = 8.dp),
        )
    }
}

fun fmtSpeed(s: Float): String = if (s % 1f == 0f) "${s.toInt()}x" else "${s}x"
