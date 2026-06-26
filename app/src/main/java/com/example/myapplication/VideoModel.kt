package com.example.myapplication

import android.net.Uri

data class VideoItem(
    val id: Long,
    val title: String,
    val videoUrl: Uri,
    val duration: Int = 0
)
