package com.fatih.fatixvid

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln

private val CURVE_PANEL_BG = Color(0xFF262626)
private val CURVE_GRAPH_BG = Color(0xFF1B1B1F)

/** Pola bawaan: pasangan (posisi 0..1 di dalam klip, kelipatan kecepatan). */
private class CurvePreset(val label: String, val pts: List<Pair<Float, Float>>)

private val CURVE_PRESETS = listOf(
    CurvePreset("Montase", listOf(0f to 0.5f, 0.5f to 3f, 1f to 0.5f)),
    CurvePreset("Pahlawan", listOf(0f to 1f, 0.25f to 0.25f, 0.6f to 0.25f, 0.8f to 3f, 1f to 1f)),
    CurvePreset("Peluru", listOf(0f to 1.5f, 0.35f to 4f, 0.5f to 0.2f, 0.65f to 4f, 1f to 1.5f)),
    CurvePreset("Lompat potong", listOf(0f to 0.5f, 0.25f to 4f, 0.5f to 0.5f, 0.75f to 4f, 1f to 0.5f)),
    CurvePreset("Kilat masuk", listOf(0f to 5f, 0.25f to 1f, 1f to 1f)),
    CurvePreset("Kilat keluar", listOf(0f to 1f, 0.75f to 1f, 1f to 5f)),
)

private val LN_MIN = ln(SPEED_CURVE_MIN)
private val LN_MAX = ln(SPEED_CURVE_MAX)

private fun speedToY(v: Float, h: Float): Float {
    val f = (ln(v.coerceIn(SPEED_CURVE_MIN, SPEED_CURVE_MAX)) - LN_MIN) / (LN_MAX - LN_MIN)
    return h * (1f - f)
}

private fun yToSpeed(y: Float, h: Float): Float {
    val f = (1f - y / h.coerceAtLeast(1f)).coerceIn(0f, 1f)
    val v = exp(LN_MIN + f * (LN_MAX - LN_MIN))
    return if (abs(ln(v)) < 0.07f) 1f else v // menempel ke 1x
}

/** Titik yang ditampilkan/diedit: selalu ada titik di awal dan akhir bagian klip yang dipakai. */
private fun editPoints(c: Clip): List<SpeedPoint> {
    val a = c.trimStartMs
    val b = c.trimEndMs
    if (c.speedCurve.isEmpty()) {
        val base = c.speed.coerceIn(SPEED_CURVE_MIN, SPEED_CURVE_MAX)
        return listOf(SpeedPoint(a, base), SpeedPoint(b, base))
    }
    val inner = c.speedCurve.filter { it.srcMs > a && it.srcMs < b }.sortedBy { it.srcMs }
    return listOf(SpeedPoint(a, c.speedAtSrc(0L))) + inner + SpeedPoint(b, c.speedAtSrc((b - a).coerceAtLeast(0L)))
}

private fun fmtX(v: Float): String = "%.2fx".format(v)

/**
 * Panel Kurva Kecepatan untuk klip video utama. Menggantikan timeline selama dibuka (tinggi sama dengan
 * panel Sesuaikan / Chroma Key).
 *
 *  - Sumbu mendatar = bagian klip yang dipakai (awal ke akhir), sumbu tegak = kecepatan (0.1x - 10x, skala log).
 *  - Ketuk grafik untuk menambah titik, seret titik untuk mengubah kecepatan / posisinya.
 *  - Garis di tengah = 1x (normal); naik = lebih cepat, turun = lebih lambat.
 */
@Composable
fun CurvePanel(
    clip: Clip?,
    st: EditorState,
    onClose: () -> Unit,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .height(TIMELINE_HEIGHT + 66.dp)
            .background(CURVE_PANEL_BG)
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .height(44.dp)
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Kurva Kecepatan", fontWeight = FontWeight.SemiBold, fontSize = 15.sp, modifier = Modifier.weight(1f))
            if (clip != null) {
                Text(
                    "%.1f dtk".format(clip.durationMs / 1000f) + "  (asli %.1f)".format((clip.trimEndMs - clip.trimStartMs) / 1000f),
                    fontSize = 12.sp,
                    color = Color(0xFFB8B8C0),
                )
                Spacer(Modifier.width(8.dp))
            }
            Box(
                Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onClose),
                contentAlignment = Alignment.Center,
            ) { Text("✓", fontSize = 20.sp, color = Color.White) }
        }

        if (clip == null) {
            Text(
                "Pilih klip video utama di lini masa dulu.",
                fontSize = 12.sp,
                color = Color(0xFF9A9AA4),
                modifier = Modifier.padding(16.dp),
            )
            return@Column
        }

        val cur by rememberUpdatedState(clip)
        var sel by remember(clip.id) { mutableIntStateOf(-1) }
        val pts = editPoints(clip)

        fun applyCurve(live: Boolean, list: List<SpeedPoint>) {
            st.updateClip(clip.id, live = live) { it.copy(speedCurve = list) }
        }

        Row(
            Modifier
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FilterChip(
                selected = !clip.hasCurve && clip.speed == 1f,
                onClick = {
                    sel = -1
                    st.updateClip(clip.id) { it.copy(speed = 1f, speedCurve = emptyList()) }
                },
                label = { Text("Normal") },
            )
            CURVE_PRESETS.forEach { pr ->
                FilterChip(
                    selected = false,
                    onClick = {
                        val a = clip.trimStartMs
                        val span = (clip.trimEndMs - clip.trimStartMs).coerceAtLeast(1L)
                        sel = -1
                        applyCurve(false, pr.pts.map { (u, v) -> SpeedPoint(a + (u * span).toLong(), v) })
                    },
                    label = { Text(pr.label) },
                )
            }
        }

        Row(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(start = 12.dp, end = 16.dp, top = 6.dp, bottom = 2.dp)
        ) {
            Column(
                Modifier
                    .width(34.dp)
                    .fillMaxHeight(),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Text("10x", fontSize = 10.sp, color = Color(0xFF9A9AA4))
                Text("1x", fontSize = 10.sp, color = Color(0xFFB8B8C0))
                Text("0.1x", fontSize = 10.sp, color = Color(0xFF9A9AA4))
            }
            val accent = MaterialTheme.colorScheme.primary
            Canvas(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(androidx.compose.foundation.shape.RoundedCornerShape(8.dp))
                    .background(CURVE_GRAPH_BG)
                    .pointerInput(clip.id) {
                        fun nearest(list: List<SpeedPoint>, c: Clip, p: Offset): Int {
                            val w = size.width.toFloat()
                            val h = size.height.toFloat()
                            val span = (c.trimEndMs - c.trimStartMs).coerceAtLeast(1L).toFloat()
                            val thr = 28.dp.toPx()
                            var best = -1
                            var bestD = thr
                            list.forEachIndexed { i, sp ->
                                val x = (sp.srcMs - c.trimStartMs) / span * w
                                val y = speedToY(sp.speed, h)
                                val d = kotlin.math.hypot(x - p.x, y - p.y)
                                if (d <= bestD) {
                                    bestD = d
                                    best = i
                                }
                            }
                            return best
                        }
                        detectTapGestures { off ->
                            val c = cur
                            val list = editPoints(c)
                            val hit = nearest(list, c, off)
                            if (hit >= 0) {
                                sel = hit
                            } else {
                                val w = size.width.toFloat()
                                val h = size.height.toFloat()
                                val span = (c.trimEndMs - c.trimStartMs).coerceAtLeast(1L)
                                val ms = c.trimStartMs + (off.x / w * span).toLong()
                                if (ms > c.trimStartMs && ms < c.trimEndMs) {
                                    val np = (list + SpeedPoint(ms, yToSpeed(off.y, h))).sortedBy { it.srcMs }
                                    st.updateClip(c.id) { it.copy(speedCurve = np) }
                                    sel = np.indexOfFirst { it.srcMs == ms }
                                }
                            }
                        }
                    }
                    .pointerInput(clip.id) {
                        var drag = -1
                        fun nearest(list: List<SpeedPoint>, c: Clip, p: Offset): Int {
                            val w = size.width.toFloat()
                            val h = size.height.toFloat()
                            val span = (c.trimEndMs - c.trimStartMs).coerceAtLeast(1L).toFloat()
                            val thr = 32.dp.toPx()
                            var best = -1
                            var bestD = thr
                            list.forEachIndexed { i, sp ->
                                val x = (sp.srcMs - c.trimStartMs) / span * w
                                val y = speedToY(sp.speed, h)
                                val d = kotlin.math.hypot(x - p.x, y - p.y)
                                if (d <= bestD) {
                                    bestD = d
                                    best = i
                                }
                            }
                            return best
                        }
                        detectDragGestures(
                            onDragStart = { off ->
                                val c = cur
                                drag = nearest(editPoints(c), c, off)
                                if (drag >= 0) sel = drag
                            },
                            onDrag = { change, _ ->
                                if (drag >= 0) {
                                    change.consume()
                                    val c = cur
                                    val list = editPoints(c)
                                    if (drag < list.size) {
                                        val w = size.width.toFloat()
                                        val h = size.height.toFloat()
                                        val span = (c.trimEndMs - c.trimStartMs).coerceAtLeast(1L)
                                        val gap = (span * 0.02f).toLong().coerceAtLeast(30L)
                                        val old = list[drag]
                                        val ms = if (drag == 0 || drag == list.lastIndex) {
                                            old.srcMs
                                        } else {
                                            val raw = c.trimStartMs + (change.position.x / w * span).toLong()
                                            raw.coerceIn(list[drag - 1].srcMs + gap, list[drag + 1].srcMs - gap)
                                        }
                                        val np = list.toMutableList()
                                        np[drag] = SpeedPoint(ms, yToSpeed(change.position.y, h))
                                        st.updateClip(c.id, live = true) { it.copy(speedCurve = np) }
                                    }
                                }
                            },
                            onDragEnd = {
                                drag = -1
                                st.endLive()
                            },
                            onDragCancel = {
                                drag = -1
                                st.endLive()
                            },
                        )
                    }
            ) {
                val w = size.width
                val h = size.height
                // garis bantu: 0.25x, 0.5x, 2x, 4x redup; 1x lebih terang
                listOf(0.25f, 0.5f, 2f, 4f).forEach { v ->
                    val y = speedToY(v, h)
                    drawLine(Color(0x22FFFFFF), Offset(0f, y), Offset(w, y), strokeWidth = 1f)
                }
                val y1 = speedToY(1f, h)
                drawLine(Color(0x66FFFFFF), Offset(0f, y1), Offset(w, y1), strokeWidth = 1.5f)
                for (q in 1..3) {
                    val x = w * q / 4f
                    drawLine(Color(0x18FFFFFF), Offset(x, 0f), Offset(x, h), strokeWidth = 1f)
                }
                // kurva
                val span = (clip.trimEndMs - clip.trimStartMs).coerceAtLeast(1L)
                val path = Path()
                val n = 120
                for (k in 0..n) {
                    val off = (span * k.toDouble() / n).toLong()
                    val x = w * k / n
                    val y = speedToY(clip.speedAtSrc(off), h)
                    if (k == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                drawPath(path, accent, style = Stroke(width = 4f))
                // titik
                pts.forEachIndexed { i, sp ->
                    val x = (sp.srcMs - clip.trimStartMs).toFloat() / span * w
                    val y = speedToY(sp.speed, h)
                    val isSel = i == sel
                    drawCircle(Color.White, radius = if (isSel) 13f else 9f, center = Offset(x, y))
                    drawCircle(if (isSel) accent else Color(0xFF3A3A44), radius = if (isSel) 8f else 5.5f, center = Offset(x, y))
                }
            }
        }

        Row(
            Modifier
                .fillMaxWidth()
                .height(40.dp)
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val s = sel
            Text(
                if (s in pts.indices) "Titik ${s + 1}: ${fmtX(pts[s].speed)}"
                else "Ketuk grafik untuk menambah titik, seret titik untuk mengubah",
                fontSize = 12.sp,
                color = Color(0xFFB8B8C0),
                modifier = Modifier.weight(1f),
            )
            TextButton(
                enabled = s in 1 until pts.lastIndex,
                onClick = {
                    applyCurve(false, pts.filterIndexed { i, _ -> i != s })
                    sel = -1
                },
            ) { Text("Hapus titik") }
        }
    }
}
