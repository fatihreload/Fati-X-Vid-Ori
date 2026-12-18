package com.fatih.fatixvid

import android.content.Context
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

private val PANEL = Color(0xFF1B1B1E)
private val CHIP = Color(0xFF2C2C31)
private val MUTED = Color(0xFF8A8A92)

/**
 * Panel Filter (gaya CapCut): tab Filter/Sesuaikan, pencarian, favorit, kategori,
 * grid thumbnail 4 kolom (gambar contoh + label berwarna) dan slider intensitas.
 * Menggantikan timeline + toolbar selama dibuka, sehingga pratinjau tidak berubah ukuran.
 */
@Composable
fun FilterPanel(clip: Clip?, st: EditorState, onOpenAdjust: () -> Unit, onClose: () -> Unit) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("fatixvid_prefs", Context.MODE_PRIVATE) }
    var favs by remember { mutableStateOf<Set<String>>(prefs.getStringSet("fav_filters", emptySet())?.toSet() ?: emptySet()) }
    var cat by remember { mutableStateOf(FilterCat.FEATURED) }
    var showFav by remember { mutableStateOf(false) }
    var searching by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    LaunchedEffect(searching) {
        if (searching) runCatching { focus.requestFocus() }
    }

    val samples = listOf(
        ImageBitmap.imageResource(R.drawable.flt_pantai),
        ImageBitmap.imageResource(R.drawable.flt_senja),
        ImageBitmap.imageResource(R.drawable.flt_hutan),
        ImageBitmap.imageResource(R.drawable.flt_potret),
        ImageBitmap.imageResource(R.drawable.flt_kota),
        ImageBitmap.imageResource(R.drawable.flt_mercusuar),
        ImageBitmap.imageResource(R.drawable.flt_gunung),
    )

    fun toggleFav(f: VidFilter) {
        val n = if (f.name in favs) favs - f.name else favs + f.name
        favs = n
        prefs.edit().putStringSet("fav_filters", HashSet(n)).apply()
    }

    val all = VidFilter.values().filter { it != VidFilter.NORMAL }
    val q = query.trim()
    val isSearch = searching && q.isNotEmpty()
    val shown: List<VidFilter> = when {
        isSearch -> all.filter { it.label.contains(q, ignoreCase = true) }
        showFav -> all.filter { it.name in favs }
        cat == FilterCat.FEATURED -> all.filter { it.featured }
        else -> all.filter { it.cat == cat }
    }
    val items = if (isSearch) shown else listOf(VidFilter.NORMAL) + shown

    Column(
        Modifier
            .fillMaxWidth()
            .height(TIMELINE_HEIGHT + 66.dp)
            .background(PANEL)
    ) {
        // Tab atas + tombol selesai
        Row(
            Modifier
                .fillMaxWidth()
                .height(44.dp)
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            FTab("Filter", true) { }
            FTab("Sesuaikan", false, onOpenAdjust)
            Box(Modifier.weight(1f))
            Box(
                Modifier.size(36.dp).clip(CircleShape).clickable(onClick = onClose),
                contentAlignment = Alignment.Center,
            ) { Text("✓", fontSize = 20.sp, color = Color.White) }
        }

        if (clip == null) {
            Text("Tambahkan video terlebih dahulu", fontSize = 12.sp, color = Color(0xFF9A9AA4), modifier = Modifier.padding(16.dp))
            return@Column
        }

        // Baris pencarian / favorit / kategori
        Row(
            Modifier
                .fillMaxWidth()
                .height(44.dp)
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(if (searching) Color(0xFF45454C) else CHIP)
                    .clickable {
                        searching = !searching
                        if (!searching) query = ""
                    },
                contentAlignment = Alignment.Center,
            ) { Text("🔍", fontSize = 14.sp) }

            if (searching) {
                Box(
                    Modifier
                        .weight(1f)
                        .padding(horizontal = 8.dp)
                        .height(32.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(CHIP)
                        .padding(horizontal = 12.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (query.isEmpty()) Text("Cari filter", color = Color(0xFF7A7A84), fontSize = 14.sp)
                    BasicTextField(
                        value = query,
                        onValueChange = { query = it },
                        singleLine = true,
                        textStyle = TextStyle(color = Color.White, fontSize = 14.sp),
                        cursorBrush = SolidColor(Color.White),
                        modifier = Modifier.fillMaxWidth().focusRequester(focus),
                    )
                }
            } else {
                Box(
                    Modifier
                        .padding(start = 8.dp)
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(if (showFav) Color(0xFF45454C) else Color.Transparent)
                        .clickable { showFav = !showFav },
                    contentAlignment = Alignment.Center,
                ) { Text("🔖", fontSize = 14.sp) }
                Row(Modifier.weight(1f).horizontalScroll(rememberScrollState())) {
                    FilterCat.values().forEach { c ->
                        val sel = !showFav && cat == c
                        Text(
                            c.label,
                            modifier = Modifier
                                .clickable { cat = c; showFav = false }
                                .padding(horizontal = 11.dp, vertical = 10.dp),
                            color = if (sel) Color.White else MUTED,
                            fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal,
                            fontSize = 15.sp,
                            maxLines = 1,
                        )
                    }
                }
            }
        }

        // Intensitas (hanya saat ada filter terpilih)
        if (clip.filter != VidFilter.NORMAL) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(40.dp)
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Intensitas", fontSize = 12.sp, color = Color(0xFF9A9AA4), modifier = Modifier.width(64.dp))
                Slider(
                    value = clip.filterStrength * 100f,
                    onValueChange = { v -> st.updateClip(clip.id, live = true) { it.copy(filterStrength = v / 100f) } },
                    onValueChangeFinished = { st.endLive() },
                    valueRange = 0f..100f,
                    colors = SliderDefaults.colors(
                        thumbColor = Color.White,
                        activeTrackColor = MaterialTheme.colorScheme.primary,
                        inactiveTrackColor = Color(0xFF444444),
                    ),
                    modifier = Modifier.weight(1f),
                )
                Text(
                    "${(clip.filterStrength * 100f).roundToInt()}",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    textAlign = TextAlign.End,
                    modifier = Modifier.width(36.dp),
                )
            }
        }

        if (items.isEmpty()) {
            Text(
                if (showFav && !isSearch) "Belum ada favorit. Ketuk ☆ pada filter untuk menyimpannya." else "Filter tidak ditemukan",
                fontSize = 13.sp,
                color = Color(0xFF9A9AA4),
                modifier = Modifier.padding(16.dp),
            )
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(4),
                modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 8.dp),
            ) {
                items(items, key = { it.name }) { f ->
                    FilterTile(
                        f = f,
                        sample = samples[f.img.coerceIn(0, samples.lastIndex)],
                        selected = clip.filter == f,
                        fav = f.name in favs,
                        onClick = {
                            st.updateClip(clip.id) {
                                if (it.filter == f) it else it.copy(filter = f, filterStrength = 1f)
                            }
                        },
                        onFav = { toggleFav(f) },
                    )
                }
            }
        }
    }
}

@Composable
private fun FTab(text: String, selected: Boolean, onClick: () -> Unit) {
    Column(
        Modifier.fillMaxHeight().clickable(onClick = onClick),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text,
            fontSize = 16.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            color = if (selected) Color.White else MUTED,
        )
        Box(
            Modifier
                .padding(top = 3.dp)
                .width(26.dp)
                .height(2.dp)
                .background(if (selected) MaterialTheme.colorScheme.primary else Color.Transparent)
        )
    }
}

@Composable
private fun FilterTile(
    f: VidFilter,
    sample: ImageBitmap,
    selected: Boolean,
    fav: Boolean,
    onClick: () -> Unit,
    onFav: () -> Unit,
) {
    val shape = RoundedCornerShape(10.dp)
    val cf = remember(f) { ColorFilter.colorMatrix(ColorMatrix(f.xform(1f).colorMatrixArray())) }
    Box(
        Modifier
            .fillMaxWidth()
            .aspectRatio(0.78f)
            .clip(shape)
            .background(CHIP)
            .border(2.dp, if (selected) Color.White else Color.Transparent, shape)
            .clickable(onClick = onClick),
    ) {
        if (f == VidFilter.NORMAL) {
            Text("⊘", fontSize = 26.sp, color = Color(0xFFCCCCCC), modifier = Modifier.align(Alignment.Center))
        } else {
            Image(
                bitmap = sample,
                contentDescription = f.label,
                contentScale = ContentScale.Crop,
                colorFilter = cf,
                modifier = Modifier.fillMaxSize(),
            )
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(24.dp)
                    .background(Color(f.bar)),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    f.label,
                    fontSize = 10.sp,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 3.dp),
                )
            }
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .padding(3.dp)
                    .size(20.dp)
                    .clip(CircleShape)
                    .background(Color(0x66000000))
                    .clickable(onClick = onFav),
                contentAlignment = Alignment.Center,
            ) {
                Text(if (fav) "★" else "☆", fontSize = 12.sp, color = if (fav) Color(0xFFFFD54A) else Color.White)
            }
        }
    }
}
