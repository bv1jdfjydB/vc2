package com.example.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.data.local.entities.SavedPostEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface SavedPostDao {
    @Query("SELECT postId FROM saved_posts WHERE userId = :userId ORDER BY savedAt DESC")
    fun observeSavedPostIds(userId: String): Flow<List<String>>

    @Query("SELECT postId FROM saved_posts WHERE userId = :userId ORDER BY savedAt DESC")
    suspend fun getSavedPostIdsOnce(userId: String): List<String>

    @Query("SELECT EXISTS(SELECT 1 FROM saved_posts WHERE userId = :userId AND postId = :postId)")
    suspend fun isPostSaved(userId: String, postId: String): Boolean

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun savePost(savedPost: SavedPostEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(savedPosts: List<SavedPostEntity>)

    @Query("DELETE FROM saved_posts WHERE userId = :userId AND postId = :postId")
    suspend fun removeSavedPost(userId: String, postId: String)

    @Query("DELETE FROM saved_posts WHERE userId = :userId")
    suspend fun clearUserSavedPosts(userId: String)
}
