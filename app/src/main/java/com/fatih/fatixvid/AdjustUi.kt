package com.fatih.fatixvid

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private val PANEL_BG = Color(0xFF262626)
private val RING = Color(0xFF3A3A3A)

/**
 * Panel menu utama Sesuaikan (gaya CapCut): tab "Pintar" / "Sesuaikan", deretan tombol bulat beribu ikon,
 * satu slider untuk alat terpilih, dan tombol atur ulang. Menggantikan timeline selama dibuka,
 * sehingga tinggi pratinjau tidak berubah.
 */
@Composable
fun AdjustPanel(clip: Clip?, st: EditorState, onClose: () -> Unit) {
    var tab by remember { mutableStateOf(1) }
    var sel by remember { mutableStateOf(Adj.BRIGHTNESS) }

    Column(
        Modifier
            .fillMaxWidth()
            .height(TIMELINE_HEIGHT + 66.dp)
            .background(PANEL_BG)
    ) {
        // Tab + tombol selesai
        Row(
            Modifier
                .fillMaxWidth()
                .height(44.dp)
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            TabLabel("Pintar", tab == 0) { tab = 0 }
            TabLabel("Sesuaikan", tab == 1) { tab = 1 }
            Spacer(Modifier.weight(1f))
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
                "Tambahkan video terlebih dahulu",
                fontSize = 12.sp,
                color = Color(0xFF9A9AA4),
                modifier = Modifier.padding(16.dp),
            )
            return@Column
        }

        if (tab == 0) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SmartPreset.values().forEach { pr ->
                    FilterChip(
                        selected = false,
                        onClick = { st.updateClip(clip.id) { pr.apply(it) } },
                        label = { Text(pr.label) },
                    )
                }
            }
            Text(
                "Pilih preset, lalu sempurnakan di tab Sesuaikan.",
                fontSize = 12.sp,
                color = Color(0xFF9A9AA4),
                modifier = Modifier.padding(horizontal = 16.dp),
            )
        } else {
            // Deretan alat
            Row(
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Adj.values().forEach { a ->
                    AdjItem(a, selected = a == sel, modified = clip.adj(a) != 0f) { sel = a }
                }
            }
            Spacer(Modifier.height(6.dp))
            // Slider alat terpilih
            val stored = clip.adj(sel)
            val ui = (stored / sel.maxStored * 100f).coerceIn(if (sel.bipolar) -100f else 0f, 100f)
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(44.dp)
                    .padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Slider(
                    value = ui,
                    onValueChange = { v -> st.updateClip(clip.id, live = true) { it.withAdj(sel, v / 100f * sel.maxStored) } },
                    onValueChangeFinished = { st.endLive() },
                    valueRange = if (sel.bipolar) -100f..100f else 0f..100f,
                    colors = SliderDefaults.colors(
                        thumbColor = Color.White,
                        activeTrackColor = MaterialTheme.colorScheme.primary,
                        inactiveTrackColor = Color(0xFF444444),
                    ),
                    modifier = Modifier.weight(1f),
                )
                Text(
                    "${ui.roundToInt()}",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    textAlign = TextAlign.End,
                    modifier = Modifier.width(44.dp),
                )
            }
            // Atur ulang
            TextButton(
                onClick = { st.updateClip(clip.id) { it.resetAdjust() } },
                modifier = Modifier.padding(start = 8.dp),
            ) {
                Text("↺  Atur ulang", fontSize = 14.sp, color = Color(0xFFD0D0D0))
            }
        }
    }
}

@Composable
private fun TabLabel(text: String, active: Boolean, onClick: () -> Unit) {
    Text(
        text,
        fontSize = 17.sp,
        fontWeight = FontWeight.Bold,
        color = if (active) Color.White else Color(0xFF7C7C84),
        modifier = Modifier.clickable(onClick = onClick),
    )
}

@Composable
private fun AdjItem(a: Adj, selected: Boolean, modified: Boolean, onClick: () -> Unit) {
    val tint = if (selected) Color.White else Color(0xFFD0D0D0)
    Column(
        Modifier
            .width(80.dp)
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .size(56.dp)
                .border(
                    if (selected) 2.dp else 1.dp,
                    if (selected) MaterialTheme.colorScheme.primary else RING,
                    CircleShape,
                ),
            contentAlignment = Alignment.Center,
        ) {
            AdjIcon(a, tint)
            if (modified) {
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 8.dp, end = 8.dp)
                        .size(7.dp)
                        .background(MaterialTheme.colorScheme.primary, CircleShape)
                )
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            a.label,
            fontSize = 10.sp,
            color = tint,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            fontWeight = FontWeight.Bold,
        )
    }
}

// ---------------- Ikon (digambar dengan Canvas, garis tipis seperti contoh) ----------------

@Composable
private fun AdjIcon(a: Adj, tint: Color) {
    Canvas(Modifier.size(28.dp)) {
        val s = size.minDimension
        val sw = s * 0.075f
        val line = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round)
        fun p(x: Float, y: Float) = Offset(x * s, y * s)

        fun DrawScope.rays(r1: Float, r2: Float) {
            for (i in 0 until 8) {
                val ang = i * PI / 4
                val cx = cos(ang).toFloat()
                val cy = sin(ang).toFloat()
                drawLine(tint, p(0.5f + r1 * cx, 0.5f + r1 * cy), p(0.5f + r2 * cx, 0.5f + r2 * cy), strokeWidth = sw, cap = StrokeCap.Round)
            }
        }

        when (a) {
            Adj.BRIGHTNESS -> {
                drawCircle(tint, s * 0.2f, p(0.5f, 0.5f), style = line)
                rays(0.32f, 0.45f)
            }
            Adj.CONTRAST -> {
                drawCircle(tint, s * 0.36f, p(0.5f, 0.5f), style = line)
                drawArc(tint, -90f, 180f, true, p(0.14f, 0.14f), Size(s * 0.72f, s * 0.72f))
            }
            Adj.SATURATION -> {
                val path = Path().apply {
                    moveTo(s * 0.5f, s * 0.1f)
                    cubicTo(s * 0.35f, s * 0.35f, s * 0.2f, s * 0.5f, s * 0.2f, s * 0.65f)
                    cubicTo(s * 0.2f, s * 0.82f, s * 0.34f, s * 0.92f, s * 0.5f, s * 0.92f)
                    cubicTo(s * 0.66f, s * 0.92f, s * 0.8f, s * 0.82f, s * 0.8f, s * 0.65f)
                    cubicTo(s * 0.8f, s * 0.5f, s * 0.65f, s * 0.35f, s * 0.5f, s * 0.1f)
                    close()
                }
                drawPath(path, tint, style = line)
            }
            Adj.BRILLIANCE -> {
                drawCircle(tint, s * 0.2f, p(0.5f, 0.5f), style = line)
                drawArc(tint, 90f, 180f, true, p(0.3f, 0.3f), Size(s * 0.4f, s * 0.4f))
                rays(0.32f, 0.45f)
            }
            Adj.SHARPEN, Adj.CLARITY -> {
                val path = Path().apply {
                    moveTo(s * 0.5f, s * 0.18f)
                    lineTo(s * 0.86f, s * 0.8f)
                    lineTo(s * 0.14f, s * 0.8f)
                    close()
                }
                drawPath(path, tint, style = line)
                if (a == Adj.CLARITY) drawLine(tint, p(0.5f, 0.18f), p(0.5f, 0.8f), strokeWidth = sw)
            }
            Adj.HIGHLIGHTS -> {
                drawCircle(tint, s * 0.34f, p(0.5f, 0.5f), style = line)
                drawArc(tint, -85f, 80f, false, p(0.3f, 0.3f), Size(s * 0.4f, s * 0.4f), style = line)
            }
            Adj.SHADOWS -> {
                drawCircle(tint, s * 0.34f, p(0.5f, 0.5f), style = line)
                for (y in listOf(0.38f, 0.5f, 0.62f)) drawLine(tint, p(0.52f, y), p(0.74f, y), strokeWidth = sw, cap = StrokeCap.Round)
            }
            Adj.WHITES -> {
                drawRoundRect(tint, p(0.12f, 0.18f), Size(s * 0.76f, s * 0.64f), CornerRadius(s * 0.08f), style = line)
                drawLine(tint, p(0.3f, 0.7f), p(0.3f, 0.58f), strokeWidth = sw, cap = StrokeCap.Round)
                drawLine(tint, p(0.46f, 0.7f), p(0.46f, 0.46f), strokeWidth = sw, cap = StrokeCap.Round)
                drawLine(tint, p(0.62f, 0.7f), p(0.62f, 0.34f), strokeWidth = sw, cap = StrokeCap.Round)
            }
            Adj.BLACKS -> {
                drawRoundRect(tint, p(0.12f, 0.18f), Size(s * 0.76f, s * 0.64f), CornerRadius(s * 0.08f))
                for ((x, y) in listOf(0.3f to 0.45f, 0.46f to 0.33f, 0.62f to 0.25f)) {
                    drawLine(PANEL_BG, p(x, 0.3f), p(x, y + 0.3f), strokeWidth = sw, cap = StrokeCap.Round)
                }
            }
            Adj.TEMPERATURE -> {
                drawRoundRect(tint, p(0.4f, 0.1f), Size(s * 0.2f, s * 0.5f), CornerRadius(s * 0.1f), style = line)
                drawCircle(tint, s * 0.17f, p(0.5f, 0.72f), style = line)
                drawCircle(tint, s * 0.06f, p(0.5f, 0.72f))
            }
            Adj.TINT -> {
                drawCircle(tint, s * 0.23f, p(0.38f, 0.5f), style = line)
                drawCircle(tint, s * 0.23f, p(0.62f, 0.5f), style = line)
                drawLine(tint, p(0.3f, 0.5f), p(0.7f, 0.5f), strokeWidth = sw, cap = StrokeCap.Round)
            }
            Adj.FADE -> {
                drawCircle(tint, s * 0.34f, p(0.5f, 0.5f), style = line)
                for (y in listOf(0.4f, 0.5f, 0.6f)) drawLine(tint.copy(alpha = 0.6f), p(0.28f, y), p(0.72f, y), strokeWidth = sw * 1.4f, cap = StrokeCap.Round)
            }
            Adj.VIGNETTE -> {
                drawRoundRect(tint, p(0.14f, 0.14f), Size(s * 0.72f, s * 0.72f), CornerRadius(s * 0.1f))
                drawCircle(PANEL_BG, s * 0.22f, p(0.5f, 0.5f))
            }
        }
    }
}
