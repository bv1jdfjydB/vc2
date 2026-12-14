package com.example.data.local.dao

import androidx.room.*
import com.example.data.local.entities.KycSubmissionEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface KycDao {
    @Query("SELECT * FROM kyc_submissions WHERE userId = :userId ORDER BY submittedAt DESC LIMIT 1")
    fun getLatestKyc(userId: String): Flow<KycSubmissionEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertKyc(submission: KycSubmissionEntity)
}
