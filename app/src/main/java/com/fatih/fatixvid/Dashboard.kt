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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

private val DashCyan = Color(0xFF2DE2F5)
private val DashViolet = Color(0xFF9C7CFF)
private val DashPink = Color(0xFFFF6FAE)

/**
 * Dashboard utama: titik masuk sebelum mengedit.
 * - [onNewProject]: ke layar pengaturan proyek (rasio, fps, resolusi, warna latar)
 * - [onQuickVideo]: langsung ke editor video dengan pengaturan otomatis (rasio asli)
 * - [onPreset]: ke layar pengaturan dengan rasio yang sudah terpilih
 */
@Composable
fun DashboardScreen(
    onNewProject: () -> Unit,
    onQuickVideo: () -> Unit,
    onPreset: (Ratio) -> Unit,
    projects: List<ProjectStore.Meta> = emptyList(),
    onOpen: (ProjectStore.Meta) -> Unit = {},
    onRename: (ProjectStore.Meta, String) -> Unit = { _, _ -> },
    onDelete: (ProjectStore.Meta) -> Unit = {},
) {
    var renameTarget by remember { mutableStateOf<ProjectStore.Meta?>(null) }
    var renameValue by remember { mutableStateOf("") }
    var deleteTarget by remember { mutableStateOf<ProjectStore.Meta?>(null) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbar) },
    ) { pad ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(pad)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
        ) {
            // ----- Header -----
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Brush.linearGradient(listOf(DashCyan, Color(0xFF7C4DFF)))),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("\u25B6", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0E0E10))
                }
                Spacer(Modifier.width(12.dp))
                Column {
                    Text("Fati-X Vid", fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    Text(
                        "Studio edit video & foto",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Spacer(Modifier.height(26.dp))
            Text(
                "Mau berkarya apa\nhari ini?",
                fontSize = 28.sp,
                lineHeight = 34.sp,
                fontWeight = FontWeight.ExtraBold,
            )

            // ----- Kartu utama: Buat Proyek -----
            Spacer(Modifier.height(22.dp))
            val heroShape = RoundedCornerShape(28.dp)
            Box(
                Modifier
                    .fillMaxWidth()
                    .clip(heroShape)
                    .background(
                        Brush.linearGradient(listOf(Color(0xFF0FB5C8), Color(0xFF3B5BDB), Color(0xFF7C4DFF)))
                    )
                    .clickable(onClick = onNewProject),
            ) {
                Canvas(Modifier.matchParentSize()) {
                    drawCircle(
                        Color.White.copy(alpha = 0.10f),
                        radius = size.width * 0.38f,
                        center = Offset(size.width * 0.95f, size.height * 0.05f),
                    )
                    drawCircle(
                        Color.White.copy(alpha = 0.07f),
                        radius = size.width * 0.25f,
                        center = Offset(size.width * 0.72f, size.height * 1.0f),
                    )
                }
                Column(Modifier.padding(22.dp)) {
                    Text(
                        "PROYEK BARU",
                        fontSize = 11.sp,
                        letterSpacing = 1.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White.copy(alpha = 0.8f),
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Mulai dari kanvas kosong",
                        fontSize = 22.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Atur rasio, fps, resolusi, dan warna latar dulu, lalu mulai mengedit.",
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                        color = Color.White.copy(alpha = 0.88f),
                    )
                    Spacer(Modifier.height(18.dp))
                    Button(
                        onClick = onNewProject,
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color.White,
                            contentColor = Color(0xFF0E0E10),
                        ),
                    ) {
                        Text("+  Buat Proyek", fontWeight = FontWeight.Bold)
                    }
                }
            }

            // ----- Edit Video & Edit Foto -----
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                DashTile(
                    modifier = Modifier.weight(1f),
                    emoji = "\uD83C\uDFAC",
                    title = "Edit Video",
                    subtitle = "Mulai cepat, rasio asli",
                    accent = DashCyan,
                    badge = null,
                    onClick = onQuickVideo,
                )
                DashTile(
                    modifier = Modifier.weight(1f),
                    emoji = "\uD83D\uDDBC\uFE0F",
                    title = "Edit Foto",
                    subtitle = "Retouch, filter, teks",
                    accent = DashPink,
                    badge = "Segera hadir",
                    onClick = {
                        scope.launch {
                            snackbar.currentSnackbarData?.dismiss()
                            snackbar.showSnackbar("Edit Foto belum tersedia. Sedang dikembangkan.")
                        }
                    },
                )
            }

            // ----- Proyek saya -----
            Spacer(Modifier.height(28.dp))
            Text(
                if (projects.isEmpty()) "Proyek saya" else "Proyek saya (${projects.size})",
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(10.dp))
            if (projects.isEmpty()) {
                Text(
                    "Belum ada proyek tersimpan. Buat proyek baru lalu tekan Simpan di editor.",
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    projects.forEach { m ->
                        ProjectRow(
                            m,
                            onOpen = { onOpen(m) },
                            onRename = {
                                renameValue = m.name
                                renameTarget = m
                            },
                            onDelete = { deleteTarget = m },
                        )
                    }
                }
            }

            // ----- Format populer -----
            Spacer(Modifier.height(28.dp))
            Text("Mulai dengan format", fontSize = 16.sp, fontWeight = FontWeight.Bold)
            Text(
                "Rasio sudah terisi, sisanya bisa Anda atur",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(12.dp))
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                listOf(
                    Ratio.R9_16 to "TikTok & Reels",
                    Ratio.R16_9 to "YouTube",
                    Ratio.R1_1 to "Instagram",
                    Ratio.R4_5 to "Feed IG",
                ).forEach { (r, name) -> PresetCard(r, name) { onPreset(r) } }
            }

            Spacer(Modifier.height(28.dp))
            Text(
                "Versi 1.1.0",
                modifier = Modifier.fillMaxWidth(),
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
        }
    }

    renameTarget?.let { m ->
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text("Ganti nama proyek") },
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
                    if (n.isNotEmpty()) onRename(m, n)
                    renameTarget = null
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { renameTarget = null }) { Text("Batal") } },
        )
    }

    deleteTarget?.let { m ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("Hapus proyek?") },
            text = { Text("\"${m.name}\" akan dihapus dari aplikasi. Video asli di galeri tidak ikut terhapus.") },
            confirmButton = {
                TextButton(onClick = {
                    onDelete(m)
                    deleteTarget = null
                }) { Text("Hapus", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { deleteTarget = null }) { Text("Batal") } },
        )
    }
}

@Composable
private fun ProjectRow(m: ProjectStore.Meta, onOpen: () -> Unit, onRename: () -> Unit, onDelete: () -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    var menu by remember { mutableStateOf(false) }
    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, Color.White.copy(alpha = 0.08f), shape)
            .clickable(onClick = onOpen)
            .padding(start = 14.dp, top = 12.dp, bottom = 12.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RatioGlyph(m.ratio, DashViolet, 44.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(m.name, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                "${m.ratio.label} \u00B7 ${resolutionLabel(m.resolution)} \u00B7 ${m.fps} fps \u00B7 ${fmtTime(m.durationMs)}",
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
            Text(
                ProjectStore.formatDate(m.updatedAt),
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
            )
        }
        Box {
            Box(
                Modifier.size(44.dp).clip(CircleShape).clickable { menu = true },
                contentAlignment = Alignment.Center,
            ) { Text("\u22EE", fontSize = 20.sp, fontWeight = FontWeight.Bold) }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(text = { Text("Ganti nama") }, onClick = { menu = false; onRename() })
                DropdownMenuItem(
                    text = { Text("Hapus", color = MaterialTheme.colorScheme.error) },
                    onClick = { menu = false; onDelete() },
                )
            }
        }
    }
}

@Composable
private fun DashTile(
    modifier: Modifier,
    emoji: String,
    title: String,
    subtitle: String,
    accent: Color,
    badge: String?,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(22.dp)
    Column(
        modifier
            .height(150.dp)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, accent.copy(alpha = 0.28f), shape)
            .clickable(onClick = onClick)
            .padding(16.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
            Box(
                Modifier.size(46.dp).clip(RoundedCornerShape(14.dp)).background(accent.copy(alpha = 0.18f)),
                contentAlignment = Alignment.Center,
            ) { Text(emoji, fontSize = 22.sp) }
            Spacer(Modifier.weight(1f))
            if (badge != null) {
                Box(
                    Modifier
                        .clip(CircleShape)
                        .background(accent.copy(alpha = 0.2f))
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                ) { Text(badge, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = accent) }
            }
        }
        Column {
            Text(title, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            Text(subtitle, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun PresetCard(ratio: Ratio, name: String, onClick: () -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    Column(
        Modifier
            .width(112.dp)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, Color.White.copy(alpha = 0.08f), shape)
            .clickable(onClick = onClick)
            .padding(vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        RatioGlyph(ratio, DashViolet, 52.dp)
        Spacer(Modifier.height(8.dp))
        Text(name, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        Text(ratio.label, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
