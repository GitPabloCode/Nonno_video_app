package com.example.nonno_music_app

import android.net.Uri

data class Song(
    val id: Long,
    val title: String,
    val artist: String?,
    val contentUri: Uri
)