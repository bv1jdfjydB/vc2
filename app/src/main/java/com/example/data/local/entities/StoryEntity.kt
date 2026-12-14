package com.example.data.local.entities

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "stories")
data class StoryEntity(
    @PrimaryKey val id: String,
    val authorId: String,
    val authorName: String,
    val authorAvatar: String,
    val mediaUrl: String,
    val caption: String,
    val isBusiness: Boolean,
    val createdAt: Long,
    val expiresAt: Long,
    val filterId: String = "NONE",
    val musicTitle: String = "",
    val musicArtist: String = "",
    val musicUri: String = "",
    val musicStartMs: Long = 0L,
    val showMusicSticker: Boolean = true,
    val showMusicLyrics: Boolean = false,
    val musicLyrics: String = "",
    val musicPosX: Float = 0.5f,
    val musicPosY: Float = 0.78f,
    val fontStyleId: String = "CLASSIC"
)
