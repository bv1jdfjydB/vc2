package com.example.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.data.local.entities.EphemeralMessageEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface MessageDao {
    @Query("""
        SELECT * FROM ephemeral_messages 
        WHERE ((senderId = :userId AND receiverId = :peerId) OR (senderId = :peerId AND receiverId = :userId)) 
        AND isSelfDestructed = 0 
        ORDER BY createdAt ASC
    """)
    fun getConversation(userId: String, peerId: String): Flow<List<EphemeralMessageEntity>>

    @Query("""
        SELECT * FROM ephemeral_messages 
        WHERE (senderId = :userId OR receiverId = :userId) 
        AND isSelfDestructed = 0 
        ORDER BY createdAt DESC
    """)
    fun getUserMessageHistory(userId: String): Flow<List<EphemeralMessageEntity>>

    @Query("SELECT * FROM ephemeral_messages WHERE isSelfDestructed = 0 ORDER BY createdAt DESC")
    fun getAllActiveMessages(): Flow<List<EphemeralMessageEntity>>

    @Query("""
        SELECT COUNT(*) FROM ephemeral_messages 
        WHERE receiverId = :userId AND isRead = 0 AND isSelfDestructed = 0
    """)
    fun getUnreadMessageCount(userId: String): Flow<Int>

    @Query("""
        SELECT * FROM ephemeral_messages 
        WHERE (senderId = :userId OR receiverId = :userId) 
        AND isSelfDestructed = 0 
        AND (senderName LIKE '%' || :query || '%' OR content LIKE '%' || :query || '%') 
        ORDER BY createdAt DESC
    """)
    fun searchCachedMessages(userId: String, query: String): Flow<List<EphemeralMessageEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMessage(message: EphemeralMessageEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMessages(messages: List<EphemeralMessageEntity>)

    @Update
    suspend fun updateMessage(message: EphemeralMessageEntity)

    @Query("UPDATE ephemeral_messages SET isSelfDestructed = 1 WHERE id = :messageId")
    suspend fun markSelfDestructed(messageId: String)

    @Query("UPDATE ephemeral_messages SET isRead = 1, readAt = :readTimestamp WHERE id = :messageId")
    suspend fun markAsRead(messageId: String, readTimestamp: Long = System.currentTimeMillis())

    @Query("SELECT * FROM ephemeral_messages WHERE id = :messageId LIMIT 1")
    suspend fun getMessageById(messageId: String): EphemeralMessageEntity?

    @Query("UPDATE ephemeral_messages SET isSaved = :isSaved WHERE id = :messageId")
    suspend fun updateSavedStatus(messageId: String, isSaved: Boolean)

    @Query("UPDATE ephemeral_messages SET reactionsJson = :reactionsJson WHERE id = :messageId")
    suspend fun updateReactionsJson(messageId: String, reactionsJson: String)

    @Query("DELETE FROM ephemeral_messages WHERE id = :messageId")
    suspend fun deleteMessageById(messageId: String)

    @Query("DELETE FROM ephemeral_messages")
    suspend fun clearAllMessages()

    @Query("DELETE FROM ephemeral_messages WHERE senderId != :userId AND receiverId != :userId")
    suspend fun deleteMessagesNotBelongingToUser(userId: String): Int

    @Query("""
        DELETE FROM ephemeral_messages 
        WHERE isSaved = 0 AND (
            expiresAt <= :currentTime 
            OR (:currentTime - createdAt) >= 86400000
            OR isSelfDestructed = 1 
            OR (isBurnOnRead = 1 AND isRead = 1 AND readAt IS NOT NULL AND (:currentTime - readAt) >= (burnCountdownSeconds * 1000))
        )
    """)
    suspend fun purgeExpiredMessages(currentTime: Long): Int

    @Query("DELETE FROM ephemeral_messages WHERE isSaved = 0 AND createdAt <= :cutoffTimestamp")
    suspend fun deleteMessagesOlderThan(cutoffTimestamp: Long): Int

    @Query("""
        SELECT COUNT(*) FROM ephemeral_messages 
        WHERE isSaved = 0 AND (
            expiresAt <= :currentTime 
            OR (:currentTime - createdAt) >= 86400000
            OR isSelfDestructed = 1
            OR (isBurnOnRead = 1 AND isRead = 1 AND readAt IS NOT NULL AND (:currentTime - readAt) >= (burnCountdownSeconds * 1000))
        )
    """)
    suspend fun countExpiredMessages(currentTime: Long): Int
}
