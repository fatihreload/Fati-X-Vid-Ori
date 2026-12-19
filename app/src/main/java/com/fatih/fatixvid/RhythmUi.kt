package com.fatih.fatixvid

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

/**
 * Isi panel "Irama otomatis" (dipasang di dalam PanelBox pada menu Audio):
 * pilih gaya, atur tempo, lalu tekan tombol untuk menghasilkan irama yang mengisi sisa trek audio sampai akhir video.
 * Bila potongan irama otomatis sedang dipilih di timeline, tombol berubah menjadi "Acak ulang" dan menggantinya
 * dengan variasi baru (nada dasar, urutan akor, dan melodi diundi ulang).
 */
@Composable
fun RhythmControls(
    style: RhythmStyle,
    bpm: Float,
    busy: Boolean,
    replacing: Boolean,
    onStyle: (RhythmStyle) -> Unit,
    onBpm: (Float) -> Unit,
    onGenerate: () -> Unit,
) {
    Row(
        Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RhythmStyle.values().forEach { s ->
            RhythmChip(s.label, selected = s == style) { if (!busy) onStyle(s) }
        }
    }
    Row(Modifier.padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("Tempo", fontSize = 12.sp, modifier = Modifier.width(46.dp))
        Slider(
            value = bpm.coerceIn(style.minBpm.toFloat(), style.maxBpm.toFloat()),
            onValueChange = onBpm,
            valueRange = style.minBpm.toFloat()..style.maxBpm.toFloat(),
            enabled = !busy,
            modifier = Modifier.weight(1f),
        )
        Text("${bpm.roundToInt()}", fontSize = 12.sp, textAlign = TextAlign.End, modifier = Modifier.width(30.dp))
        Spacer(Modifier.width(8.dp))
        Button(
            onClick = onGenerate,
            enabled = !busy,
            contentPadding = PaddingValues(horizontal = 12.dp),
        ) {
            Text(
                when {
                    busy -> "Menghasilkan…"
                    replacing -> "🔄 Acak ulang"
                    else -> "✨ Hasilkan"
                },
                fontSize = 13.sp,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun RhythmChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val primary = MaterialTheme.colorScheme.primary
    Box(
        Modifier
            .height(32.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(if (selected) primary else Color(0xFF2E2E33))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            fontSize = 13.sp,
            maxLines = 1,
            color = if (selected) MaterialTheme.colorScheme.onPrimary else Color.White,
        )
    }
}
