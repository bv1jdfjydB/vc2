package com.example.data.local.entities

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Queues offline messages, voice recordings, images/videos, posts, reels, and stories
 * so WorkManager automatically retries and syncs them once network connectivity returns.
 */
@Entity(tableName = "pending_operations")
data class PendingOperationEntity(
    @PrimaryKey val id: String,
    val operationType: String, // "CHAT_TEXT", "CHAT_MEDIA", "CHAT_VOICE", "POST", "REEL", "STORY"
    val payloadJson: String,
    val createdAt: Long = System.currentTimeMillis(),
    val attempts: Int = 0,
    val lastError: String = ""
)
