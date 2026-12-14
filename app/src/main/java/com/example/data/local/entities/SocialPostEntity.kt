package com.example.data.local.entities

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "social_posts")
data class SocialPostEntity(
    @PrimaryKey val id: String,
    val authorId: String,
    val authorName: String,
    val authorHandle: String,
    val authorType: String,
    val authorVerification: String,
    val content: String,
    val imageUrl: String = "",
    val videoUrl: String = "",
    val thumbnailUrl: String = "",
    val isReel: Boolean = false,
    val isBusinessPost: Boolean = false,
    val investmentTarget: String = "",
    val wilaya: String = "الجزائر (16)",
    val likesCount: Int = 0,
    val commentsCount: Int = 0,
    val sharesCount: Int = 0,
    val isLiked: Boolean = false,
    val timestamp: Long = System.currentTimeMillis(),
    
    // Enhanced Fields for Algerian Craftsmen, Projects, Reels & Voice Posts
    val postType: String = "GENERAL", // "PROJECT", "SERVICE_OFFER", "SERVICE_REQUEST", "ACHIEVEMENT", "VOICE_POST", "REEL", "GENERAL"
    val isVoicePost: Boolean = false,
    val voiceDurationSeconds: Int = 0,
    val priceOrBudget: String = "",
    val professionTag: String = "",
    val isWorkerAvailable: Boolean = true,
    val rating: Float = 5.0f,
    val reviewsCount: Int = 12,
    val audioUrl: String = ""
)
