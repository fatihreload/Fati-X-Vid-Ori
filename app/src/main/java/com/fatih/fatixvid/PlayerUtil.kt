@file:OptIn(UnstableApi::class)

package com.fatih.fatixvid

import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.LoadControl

/**
 * Buffer kecil untuk semua pemutar pratinjau. Bawaan ExoPlayer menyangga puluhan detik data video
 * (bisa ratusan MB untuk video resolusi tinggi), yang membuat aplikasi ditutup paksa karena kehabisan memori.
 */
fun smallLoadControl(): LoadControl =
    DefaultLoadControl.Builder()
        .setBufferDurationsMs(1000, 2500, 500, 1000)
        .setTargetBufferBytes(6 * 1024 * 1024)
        .setPrioritizeTimeOverSizeThresholds(false)
        .build()
