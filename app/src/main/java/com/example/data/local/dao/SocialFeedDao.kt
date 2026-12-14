package com.example.data.local.dao

import androidx.room.*
import com.example.data.local.entities.SocialPostEntity
import com.example.data.local.entities.StoryEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface SocialFeedDao {
    @Query("SELECT * FROM social_posts ORDER BY timestamp DESC")
    fun getAllPosts(): Flow<List<SocialPostEntity>>

    @Query("SELECT * FROM social_posts WHERE isBusinessPost = 1 ORDER BY timestamp DESC")
    fun getBusinessPosts(): Flow<List<SocialPostEntity>>

    @Query("SELECT * FROM social_posts WHERE isReel = 1 ORDER BY timestamp DESC")
    fun getReels(): Flow<List<SocialPostEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPost(post: SocialPostEntity)

    @Query("SELECT * FROM social_posts WHERE id = :postId LIMIT 1")
    suspend fun getPostById(postId: String): SocialPostEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPosts(posts: List<SocialPostEntity>)

    @Query("DELETE FROM social_posts WHERE id = :postId")
    suspend fun deletePostById(postId: String)

    @Query("DELETE FROM social_posts")
    suspend fun deleteAllPosts()

    @Query("UPDATE social_posts SET isLiked = :isLiked, likesCount = CASE WHEN :isLiked THEN likesCount + 1 ELSE likesCount - 1 END WHERE id = :postId")
    suspend fun toggleLike(postId: String, isLiked: Boolean)

    @Query("UPDATE social_posts SET commentsCount = commentsCount + 1 WHERE id = :postId")
    suspend fun incrementCommentsCount(postId: String)

    @Query("SELECT * FROM stories WHERE expiresAt > :currentTime AND (:currentTime - createdAt) < 86400000 ORDER BY createdAt DESC")
    fun getActiveStories(currentTime: Long): Flow<List<StoryEntity>>

    @Query("SELECT * FROM stories WHERE id = :storyId LIMIT 1")
    suspend fun getStoryById(storyId: String): StoryEntity?

    @Query("SELECT * FROM stories")
    suspend fun getAllStoriesOnce(): List<StoryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertStory(story: StoryEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertStories(stories: List<StoryEntity>)

    @Query("DELETE FROM stories WHERE id = :storyId")
    suspend fun deleteStoryById(storyId: String)

    @Query("DELETE FROM stories WHERE id IN (:storyIds)")
    suspend fun deleteStoriesByIds(storyIds: List<String>)

    @Query("DELETE FROM stories WHERE expiresAt <= :currentTime OR (:currentTime - createdAt) >= 86400000")
    suspend fun purgeExpiredStories(currentTime: Long): Int
}
