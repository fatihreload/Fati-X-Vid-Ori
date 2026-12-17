package com.fatih.fatixvid

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Panel Effect: tab kategori + grid thumbnail bergerak, 4 kolom. */
@Composable
fun EffectPanel(clip: Clip?, thumb: ImageBitmap?, st: EditorState, onClose: () -> Unit) {
    var group by remember { mutableStateOf<FxGroup?>(null) } // null = Semua
    var time by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        val start = withFrameMillis { it }
        while (true) withFrameMillis { time = ((it - start) % 6000L) / 1000f }
    }
    val list = ClipFx.values().filter { group == null || it == ClipFx.NONE || it.group == group }

    Column(
        Modifier
            .fillMaxWidth()
            .height(TIMELINE_HEIGHT + 66.dp)
            .background(Color(0xFF1B1B1E))
    ) {
        Row(Modifier.height(44.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f).horizontalScroll(rememberScrollState())) {
                (listOf<FxGroup?>(null) + FxGroup.values()).forEach { g ->
                    Text(
                        g?.label ?: "Semua",
                        modifier = Modifier.clickable { group = g }.padding(horizontal = 12.dp, vertical = 10.dp),
                        color = if (group == g) MaterialTheme.colorScheme.primary else Color(0xFFAAAAAA),
                        fontWeight = if (group == g) FontWeight.Bold else FontWeight.Normal,
                        fontSize = 14.sp,
                    )
                }
            }
            Text("✓", Modifier.clickable(onClick = onClose).padding(horizontal = 16.dp, vertical = 8.dp), fontSize = 22.sp, color = Color.White)
        }
        if (clip == null) {
            Text("Tambahkan video terlebih dahulu", Modifier.padding(14.dp), fontSize = 13.sp, color = Color(0xFFAAAAAA))
            return@Column
        }
        LazyVerticalGrid(
            columns = GridCells.Fixed(4),
            modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(list) { fx ->
                val selected = clip.fx == fx
                Column(
                    Modifier.clickable { st.updateClip(clip.id) { it.copy(fx = fx) } },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    val shape = RoundedCornerShape(8.dp)
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .aspectRatio(1f)
                            .clip(shape)
                            .background(Color(0xFF2C2C31))
                            .border(2.dp, if (selected) MaterialTheme.colorScheme.primary else Color.Transparent, shape),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (fx == ClipFx.NONE) {
                            Text("⊘", fontSize = 28.sp, color = Color.White)
                        } else if (thumb != null) {
                            val f = fx.frame(time)
                            Image(
                                bitmap = thumb,
                                contentDescription = fx.label,
                                contentScale = ContentScale.Crop,
                                colorFilter = if (hasFxColor(f)) ColorFilter.colorMatrix(ColorMatrix(fxColorMatrix(f).array)) else null,
                                modifier = Modifier.fillMaxSize().graphicsLayer {
                                    scaleX = f.scale
                                    scaleY = f.scale
                                    translationX = f.tx * size.width
                                    translationY = f.ty * size.height
                                    rotationZ = f.rot
                                },
                            )
                        }
                    }
                    Text(
                        fx.label,
                        fontSize = 11.sp,
                        color = if (selected) MaterialTheme.colorScheme.primary else Color(0xFFCCCCCC),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}
