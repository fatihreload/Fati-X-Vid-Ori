@file:OptIn(ExperimentalLayoutApi::class)

package com.fatih.fatixvid

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Warna latar siap pakai. */
private val BG_PRESETS = listOf(
    0xFF000000.toInt(), 0xFFFFFFFF.toInt(), 0xFF1C1C1F.toInt(), 0xFFE53935.toInt(),
    0xFFFB8C00.toInt(), 0xFFFDD835.toInt(), 0xFF43A047.toInt(), 0xFF2DE2F5.toInt(),
    0xFF1E88E5.toInt(), 0xFF8E24AA.toInt(), 0xFFEC407A.toInt(), 0xFFF5E6CC.toInt(),
)

private fun fpsHint(f: Int) = when (f) {
    24 -> "Sinema"
    25 -> "PAL"
    30 -> "Standar"
    50 -> "Halus"
    60 -> "Mulus"
    else -> ""
}

private fun resHint(r: Int) = when (r) {
    480 -> "SD"
    720 -> "HD"
    1080 -> "Full HD"
    1440 -> "QHD"
    2160 -> "UHD"
    else -> ""
}

/** Teks hitam/putih yang terbaca di atas warna [argb]. */
private fun contrastOn(argb: Int): Color {
    val r = (argb shr 16) and 0xFF
    val g = (argb shr 8) and 0xFF
    val b = argb and 0xFF
    return if (0.299f * r + 0.587f * g + 0.114f * b > 150f) Color(0xFF111111) else Color.White
}

/** Ikon kecil berbentuk bingkai sesuai rasio (putus-putus untuk "Asli"). */
@Composable
fun RatioGlyph(ratio: Ratio, color: Color, boxSize: Dp = 44.dp) {
    val a = ratio.value ?: 1f
    Canvas(Modifier.size(boxSize)) {
        val maxSide = size.minDimension * 0.92f
        val w = if (a >= 1f) maxSide else maxSide * a
        val h = if (a >= 1f) maxSide / a else maxSide
        val topLeft = Offset((size.width - w) / 2f, (size.height - h) / 2f)
        val corner = CornerRadius(6.dp.toPx())
        drawRoundRect(color.copy(alpha = 0.18f), topLeft, Size(w, h), corner)
        drawRoundRect(
            color, topLeft, Size(w, h), corner,
            style = Stroke(
                width = 2.dp.toPx(),
                pathEffect = if (ratio.value == null) PathEffect.dashPathEffect(floatArrayOf(10f, 8f)) else null,
            ),
        )
    }
}

@Composable
fun ProjectSetupScreen(
    initialRatio: Ratio,
    onBack: () -> Unit,
    onStart: (String, ProjectSettings) -> Unit,
) {
    var name by remember { mutableStateOf(ProjectStore.defaultName()) }
    var ratio by remember { mutableStateOf(initialRatio) }
    var fps by remember { mutableIntStateOf(30) }
    var res by remember { mutableIntStateOf(1080) }
    var bg by remember { mutableIntStateOf(DEFAULT_BG_COLOR) }

    BackHandler(onBack = onBack)

    Scaffold(containerColor = MaterialTheme.colorScheme.background) { pad ->
        Column(Modifier.fillMaxSize().padding(pad)) {
            // ----- Bilah atas -----
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier.size(44.dp).clip(CircleShape).clickable(onClick = onBack),
                    contentAlignment = Alignment.Center,
                ) { Text("\u2190", fontSize = 22.sp, color = Color.White) }
                Spacer(Modifier.width(4.dp))
                Column {
                    Text("Proyek Baru", fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    Text(
                        "Atur dulu kanvasnya",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // ----- Isi (bisa digulir) -----
            Column(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 8.dp),
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { if (it.length <= 40) name = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Nama proyek") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                )
                Spacer(Modifier.height(16.dp))

                SetupPreview(ratio, bg, fps, res)

                SetupSection("Rasio", "Bentuk bingkai video") {
                    Row(
                        Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Ratio.values().forEach { r ->
                            RatioCard(r, selected = ratio == r) { ratio = r }
                        }
                    }
                }

                SetupSection("Frame rate", "Kehalusan gerakan video") {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FPS_OPTIONS.forEach { f ->
                            SetupPill("$f", fpsHint(f), fps == f) { fps = f }
                        }
                    }
                    SetupNote("fps tidak bisa lebih tinggi dari video sumber. Misalnya video 30 fps tetap 30 fps meski 60 dipilih.")
                }

                SetupSection("Resolusi", "Ketajaman hasil ekspor (sisi terpendek)") {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        RESOLUTION_OPTIONS.forEach { r ->
                            SetupPill(resolutionLabel(r), resHint(r), res == r) { res = r }
                        }
                    }
                    val size = outputSize(ratio, res)
                    SetupNote(
                        if (size != null) "Ukuran hasil: ${size.first} \u00D7 ${size.second} px"
                        else "Ukuran mengikuti video pertama, sisi terpendek $res px"
                    )
                    if (res >= 1440) {
                        SetupNote("2K/4K tidak didukung semua perangkat. Jika ekspor gagal, turunkan resolusi.", warn = true)
                    }
                }

                SetupSection("Warna latar", "Terlihat saat video diperkecil atau digeser") {
                    BackgroundPicker(bg) { bg = it }
                }

                Spacer(Modifier.height(12.dp))
            }

            // ----- Tombol mulai -----
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.background)
                    .padding(horizontal = 20.dp, vertical = 12.dp),
            ) {
                Button(
                    onClick = { onStart(name.trim().ifEmpty { ProjectStore.defaultName() }, ProjectSettings(ratio, fps, res, bg)) },
                    modifier = Modifier.fillMaxWidth().height(54.dp),
                    shape = RoundedCornerShape(16.dp),
                ) {
                    Text("Mulai Mengedit", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

// ---------------- Komponen ----------------

@Composable
private fun SetupPreview(ratio: Ratio, bg: Int, fps: Int, res: Int) {
    val a = ratio.value ?: (16f / 9f)
    val on = contrastOn(bg)
    Box(
        Modifier
            .fillMaxWidth()
            .height(230.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(Color(0xFF161618)),
    ) {
        BoxWithConstraints(Modifier.fillMaxSize().padding(18.dp)) {
            val boxW = if (maxHeight * a <= maxWidth) maxHeight * a else maxWidth
            val boxH = boxW / a
            Box(
                Modifier
                    .align(Alignment.Center)
                    .size(boxW, boxH)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(bg))
                    .border(1.dp, Color.White.copy(alpha = 0.2f), RoundedCornerShape(8.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(ratio.label, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = on)
                    Text(
                        if (ratio == Ratio.ORIGINAL) "ikut video pertama" else "${resolutionLabel(res)} \u00B7 $fps fps",
                        fontSize = 11.sp,
                        color = on.copy(alpha = 0.7f),
                    )
                }
            }
        }
    }
    Spacer(Modifier.height(10.dp))
    Text(
        "${ratio.label}  \u00B7  ${resolutionLabel(res)}  \u00B7  $fps fps",
        modifier = Modifier.fillMaxWidth(),
        textAlign = TextAlign.Center,
        fontSize = 13.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun SetupSection(title: String, subtitle: String, content: @Composable () -> Unit) {
    Spacer(Modifier.height(22.dp))
    Text(title, fontSize = 16.sp, fontWeight = FontWeight.Bold)
    Text(subtitle, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Spacer(Modifier.height(10.dp))
    content()
}

@Composable
private fun SetupNote(text: String, warn: Boolean = false) {
    Spacer(Modifier.height(8.dp))
    Text(
        text,
        fontSize = 11.sp,
        lineHeight = 15.sp,
        color = if (warn) Color(0xFFFFB74D) else MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

private fun ratioSubtitle(r: Ratio) = when (r) {
    Ratio.ORIGINAL -> "Ikut video"
    Ratio.R9_16 -> "Reels, TikTok"
    Ratio.R16_9 -> "YouTube"
    Ratio.R1_1 -> "Persegi"
    Ratio.R4_5 -> "Feed IG"
    Ratio.R3_4 -> "Potret"
}

@Composable
private fun RatioCard(r: Ratio, selected: Boolean, onClick: () -> Unit) {
    val accent = MaterialTheme.colorScheme.primary
    val shape = RoundedCornerShape(16.dp)
    Column(
        Modifier
            .width(86.dp)
            .clip(shape)
            .background(if (selected) accent.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surface)
            .border(if (selected) 2.dp else 1.dp, if (selected) accent else Color.White.copy(alpha = 0.08f), shape)
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        RatioGlyph(r, if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant, 48.dp)
        Spacer(Modifier.height(6.dp))
        Text(r.label, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        Text(ratioSubtitle(r), fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun RowScope.SetupPill(label: String, hint: String, selected: Boolean, onClick: () -> Unit) {
    val accent = MaterialTheme.colorScheme.primary
    val shape = RoundedCornerShape(14.dp)
    Column(
        Modifier
            .weight(1f)
            .clip(shape)
            .background(if (selected) accent.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surface)
            .border(if (selected) 2.dp else 1.dp, if (selected) accent else Color.White.copy(alpha = 0.08f), shape)
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(label, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = if (selected) accent else MaterialTheme.colorScheme.onSurface)
        Text(hint, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
    }
}

@Composable
private fun BackgroundPicker(bg: Int, onChange: (Int) -> Unit) {
    val isCustom = BG_PRESETS.none { it == bg }
    var showCustom by remember { mutableStateOf(false) }

    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        BG_PRESETS.forEach { c ->
            Swatch(Brush.linearGradient(listOf(Color(c), Color(c))), c, selected = bg == c) {
                onChange(c)
                showCustom = false
            }
        }
        // Warna kustom
        Swatch(
            Brush.sweepGradient(
                listOf(Color.Red, Color.Yellow, Color.Green, Color.Cyan, Color.Blue, Color.Magenta, Color.Red)
            ),
            bg,
            selected = isCustom,
            glyph = if (isCustom) null else "+",
            glyphColor = Color.White,
        ) { showCustom = !showCustom }
    }

    if (showCustom || isCustom) {
        Spacer(Modifier.height(12.dp))
        val r = (bg shr 16) and 0xFF
        val g = (bg shr 8) and 0xFF
        val b = bg and 0xFF
        fun make(rr: Int, gg: Int, bb: Int) = (0xFF shl 24) or (rr shl 16) or (gg shl 8) or bb
        RgbSlider("R", r, Color(0xFFEF5350)) { onChange(make(it, g, b)) }
        RgbSlider("G", g, Color(0xFF66BB6A)) { onChange(make(r, it, b)) }
        RgbSlider("B", b, Color(0xFF42A5F5)) { onChange(make(r, g, it)) }
        Text(
            "#%02X%02X%02X".format(r, g, b),
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun Swatch(
    fill: Brush,
    colorForCheck: Int,
    selected: Boolean,
    glyph: String? = null,
    glyphColor: Color = Color.Unspecified,
    onClick: () -> Unit,
) {
    Box(
        Modifier
            .size(46.dp)
            .border(2.dp, if (selected) MaterialTheme.colorScheme.primary else Color.Transparent, CircleShape)
            .padding(4.dp)
            .clip(CircleShape)
            .background(fill)
            .border(1.dp, Color.White.copy(alpha = 0.2f), CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        when {
            glyph != null -> Text(glyph, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = glyphColor)
            selected -> Text("\u2713", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = contrastOn(colorForCheck))
        }
    }
}

@Composable
private fun RgbSlider(label: String, value: Int, tint: Color, onChange: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = tint, modifier = Modifier.width(18.dp))
        Slider(
            value = value.toFloat(),
            onValueChange = { onChange(it.toInt().coerceIn(0, 255)) },
            valueRange = 0f..255f,
            modifier = Modifier.weight(1f),
            colors = SliderDefaults.colors(thumbColor = tint, activeTrackColor = tint),
        )
        Text("$value", fontSize = 12.sp, modifier = Modifier.width(30.dp), textAlign = TextAlign.End)
    }
}
