package com.example.data.local.dao

import androidx.room.*
import com.example.data.local.entities.VoiceRoomEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface VoiceRoomDao {
    @Query("SELECT * FROM voice_rooms ORDER BY listenersCount DESC")
    fun getAllVoiceRooms(): Flow<List<VoiceRoomEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRoom(room: VoiceRoomEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRooms(rooms: List<VoiceRoomEntity>)

    @Query("SELECT * FROM voice_rooms WHERE id = :roomId LIMIT 1")
    suspend fun getRoomById(roomId: String): VoiceRoomEntity?

    @Query("UPDATE voice_rooms SET listenersCount = listenersCount + 1 WHERE id = :roomId")
    suspend fun joinRoom(roomId: String)

    @Query("UPDATE voice_rooms SET listenersCount = CASE WHEN listenersCount > 0 THEN listenersCount - 1 ELSE 0 END WHERE id = :roomId")
    suspend fun leaveRoom(roomId: String)
}
