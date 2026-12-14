package com.example.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.data.local.entities.UserProfileEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface UserDao {
    @Query("SELECT * FROM users WHERE id = :userId LIMIT 1")
    fun getUserById(userId: String): Flow<UserProfileEntity?>

    @Query("SELECT * FROM users WHERE id = :userId LIMIT 1")
    suspend fun getUserByIdOnce(userId: String): UserProfileEntity?

    @Query("SELECT * FROM users ORDER BY lastSyncedAt DESC")
    fun getAllUsers(): Flow<List<UserProfileEntity>>

    @Query("SELECT * FROM users ORDER BY lastSyncedAt DESC")
    suspend fun getAllUsersOnce(): List<UserProfileEntity>

    @Query("SELECT * FROM users WHERE LOWER(email) = LOWER(:email) LIMIT 1")
    suspend fun getUserByEmailOnce(email: String): UserProfileEntity?

    @Query("SELECT * FROM users WHERE LOWER(handle) = LOWER(:handle) OR LOWER(handle) = LOWER('@' || :handle) LIMIT 1")
    suspend fun getUserByHandleOnce(handle: String): UserProfileEntity?

    @Query("SELECT * FROM users WHERE REPLACE(REPLACE(phone, ' ', ''), '-', '') = REPLACE(REPLACE(:phone, ' ', ''), '-', '') LIMIT 1")
    suspend fun getUserByPhoneOnce(phone: String): UserProfileEntity?

    @Query("""
        SELECT * FROM users 
        WHERE name LIKE '%' || :query || '%' 
        OR handle LIKE '%' || :query || '%' 
        OR wilaya LIKE '%' || :query || '%' 
        ORDER BY name ASC
    """)
    fun searchCachedUsers(query: String): Flow<List<UserProfileEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertUser(user: UserProfileEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertUsers(users: List<UserProfileEntity>)

    @Update
    suspend fun updateUser(user: UserProfileEntity)

    @Query("DELETE FROM users WHERE id = :userId")
    suspend fun deleteUserById(userId: String)

    @Query("UPDATE users SET accountType = :type, lastSyncedAt = :updatedAt WHERE id = :userId")
    suspend fun updateAccountType(
        userId: String,
        type: String,
        updatedAt: Long = System.currentTimeMillis()
    )

    @Query("UPDATE users SET verificationStatus = :status, lastSyncedAt = :updatedAt WHERE id = :userId")
    suspend fun updateVerificationStatus(
        userId: String,
        status: String,
        updatedAt: Long = System.currentTimeMillis()
    )

    @Query("UPDATE users SET avatarUrl = :avatarUrl, lastSyncedAt = :updatedAt WHERE id = :userId")
    suspend fun updateAvatarUrl(
        userId: String,
        avatarUrl: String,
        updatedAt: Long = System.currentTimeMillis()
    )

    @Query("SELECT * FROM users WHERE phone != '' AND id != :excludeUserId")
    fun getUsersWithPhone(excludeUserId: String): Flow<List<UserProfileEntity>>

    @Query("UPDATE users SET isProfileCompleted = :completed, lastSyncedAt = :updatedAt WHERE id = :userId")
    suspend fun updateProfileCompleted(
        userId: String,
        completed: Boolean,
        updatedAt: Long = System.currentTimeMillis()
    )

    @Query("""
        UPDATE users 
        SET name = :name, handle = :handle, bio = :bio, wilaya = :wilaya, isProfileCompleted = 1, lastSyncedAt = :updatedAt 
        WHERE id = :userId
    """)
    suspend fun completeUserProfile(
        userId: String,
        name: String,
        handle: String,
        bio: String,
        wilaya: String,
        updatedAt: Long = System.currentTimeMillis()
    )

    @Query("UPDATE users SET lastSyncedAt = :timestamp WHERE id = :userId")
    suspend fun updateLastSyncedAt(userId: String, timestamp: Long = System.currentTimeMillis())
}
