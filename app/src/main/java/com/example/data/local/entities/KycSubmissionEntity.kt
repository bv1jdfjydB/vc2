package com.example.data.local.entities

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "kyc_submissions")
data class KycSubmissionEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val entityType: String,
    val registrationNumber: String,
    val taxId: String,
    val idDocumentUri: String,
    val status: String,
    val submittedAt: Long
)
