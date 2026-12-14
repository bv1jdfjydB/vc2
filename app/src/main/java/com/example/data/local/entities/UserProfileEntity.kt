package com.example.data.local.entities

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "users",
    indices = [
        Index(value = ["handle"]),
        Index(value = ["email"])
    ]
)
data class UserProfileEntity(
    @PrimaryKey val id: String,
    val name: String = "",
    val handle: String = "",
    val accountType: String = "STANDARD", // "STANDARD", "BUSINESS", "INVESTOR"
    val verificationStatus: String = "UNVERIFIED", // "UNVERIFIED", "PENDING_KYC", "VERIFIED_BUSINESS", "VERIFIED_INVESTOR"
    val wilaya: String = "الجزائر (16)",
    val companyName: String = "",
    val bio: String = "",
    val portfolioValuation: String = "",
    val avatarUrl: String = "",
    val phone: String = "",
    val email: String = "",
    val firstName: String = "",
    val lastName: String = "",
    val isProfileCompleted: Boolean = false,
    val wholesaleStatus: String = "NONE", // "NONE", "PENDING_REVIEW", "ACTIVATED"
    val wholesaleRequestedAt: Long = 0L,
    val wholesaleActivationAt: Long = 0L,
    val wholesaleStoreName: String = "",
    val wholesaleLicenseNumber: String = "",
    val premiumTier: String = "FREE", // "FREE", "PRO", "BUSINESS_VIP"
    val lastSyncedAt: Long = System.currentTimeMillis()
)
