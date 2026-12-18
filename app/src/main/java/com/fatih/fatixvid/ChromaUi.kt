package com.fatih.fatixvid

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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

private val CHROMA_PANEL_BG = Color(0xFF262626)

/**
 * Panel Chroma Key untuk overlay gambar / video. Menggantikan timeline selama dibuka (tinggi sama dengan
 * panel Sesuaikan) supaya pratinjau tidak berubah ukuran.
 *
 * Cara memilih warna latar:
 *  - Otomatis : mendeteksi layar hijau / biru dominan dari bingkai overlay di posisi kepala putar.
 *  - Hijau / Biru : warna layar standar studio.
 *  - Pipet : ketuk warna latar langsung di pratinjau.
 */
@Composable
fun ChromaPanel(
    overlay: Overlay?,
    st: EditorState,
    eyedropper: Boolean,
    onAuto: () -> Unit,
    onToggleEyedropper: () -> Unit,
    onClose: () -> Unit,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .height(TIMELINE_HEIGHT + 66.dp)
            .background(CHROMA_PANEL_BG)
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .height(44.dp)
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Chroma Key", fontWeight = FontWeight.SemiBold, fontSize = 15.sp, modifier = Modifier.weight(1f))
            if (overlay != null && (overlay.kind == OverlayKind.IMAGE || overlay.kind == OverlayKind.VIDEO)) {
                Text("Aktif", fontSize = 13.sp, color = Color(0xFFB8B8C0))
                Spacer(Modifier.width(8.dp))
                Switch(
                    checked = overlay.chroma.enabled,
                    onCheckedChange = { on -> st.updateOverlay(overlay.id) { it.copy(chroma = it.chroma.copy(enabled = on)) } },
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

        if (overlay == null || (overlay.kind != OverlayKind.IMAGE && overlay.kind != OverlayKind.VIDEO)) {
            Text(
                "Pilih overlay gambar atau video di lini masa. Letakkan video layar hijau/biru sebagai overlay " +
                    "(Overlay › Tambah overlay) di atas video latar.",
                fontSize = 12.sp,
                color = Color(0xFF9A9AA4),
                modifier = Modifier.padding(16.dp),
            )
            return@Column
        }

        val k = overlay.chroma
        fun setKey(f: (ChromaKey) -> ChromaKey) {
            st.updateOverlay(overlay.id) { it.copy(chroma = f(it.chroma)) }
        }
        fun live(f: (ChromaKey) -> ChromaKey) {
            st.updateOverlay(overlay.id, live = true) { it.copy(chroma = f(it.chroma)) }
        }

        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
        ) {
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FilterChip(selected = false, onClick = onAuto, label = { Text("✨ Otomatis") })
                FilterChip(
                    selected = k.enabled && k.color == CHROMA_GREEN,
                    onClick = { setKey { it.copy(enabled = true, color = CHROMA_GREEN) } },
                    label = { Text("🟩 Hijau") },
                )
                FilterChip(
                    selected = k.enabled && k.color == CHROMA_BLUE,
                    onClick = { setKey { it.copy(enabled = true, color = CHROMA_BLUE) } },
                    label = { Text("🟦 Biru") },
                )
                FilterChip(selected = eyedropper, onClick = onToggleEyedropper, label = { Text("💧 Pipet") })
            }

            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(22.dp)
                        .background(Color(k.color), CircleShape)
                        .border(1.dp, Color.Gray, CircleShape)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    if (eyedropper) "Ketuk warna latar di pratinjau…"
                    else "Warna kunci  #%06X".format(k.color and 0xFFFFFF),
                    fontSize = 12.sp,
                    color = if (eyedropper) MaterialTheme.colorScheme.primary else Color(0xFFB8B8C0),
                )
            }

            ChromaSlider("Kemiripan", k.similarity, { v -> live { it.copy(enabled = true, similarity = v) } }, { st.endLive() })
            ChromaSlider("Tepi halus", k.smoothness, { v -> live { it.copy(enabled = true, smoothness = v) } }, { st.endLive() })
            ChromaSlider("Kurangi pantulan", k.spill, { v -> live { it.copy(enabled = true, spill = v) } }, { st.endLive() })

            if (overlay.kind == OverlayKind.VIDEO && !chromaLivePreviewSupported) {
                Text(
                    "Android di bawah 13: pratinjau video tampil dengan chroma key saat dijeda. Hasil ekspor selalu menerapkan chroma key penuh.",
                    fontSize = 11.sp,
                    color = Color(0xFF9A9AA4),
                    modifier = Modifier.padding(vertical = 6.dp),
                )
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

/** Slider 0..1. onChange dipanggil selama digeser, onDone saat dilepas (menutup satu entri undo). */
@Composable
private fun ChromaSlider(label: String, value: Float, onChange: (Float) -> Unit, onDone: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, fontSize = 12.sp, modifier = Modifier.width(112.dp))
        Slider(
            value = value.coerceIn(0f, 1f),
            onValueChange = onChange,
            onValueChangeFinished = onDone,
            modifier = Modifier.weight(1f),
        )
        Text("${(value * 100).roundToInt()}", fontSize = 12.sp, textAlign = TextAlign.End, modifier = Modifier.width(34.dp))
    }
}
