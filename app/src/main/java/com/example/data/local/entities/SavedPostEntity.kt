package com.example.data.local.entities

import androidx.room.Entity

@Entity(
    tableName = "saved_posts",
    primaryKeys = ["userId", "postId"]
)
data class SavedPostEntity(
    val userId: String,
    val postId: String,
    val savedAt: Long = System.currentTimeMillis()
)
