package com.example.data.local.entities

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "voice_rooms")
data class VoiceRoomEntity(
    @PrimaryKey val id: String,
    val title: String,
    val topic: String,
    val hostId: String,
    val hostName: String,
    val hostAvatar: String,
    val hostBadge: String, // "INVESTOR", "BUSINESS"
    val speakersCount: Int,
    val listenersCount: Int,
    val isLive: Boolean,
    val region: String,
    val pitchGoal: String
)
