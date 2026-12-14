package com.example.data.model

import com.example.data.local.entities.UserProfileEntity

/**
 * ProfileMode represents the current operational mode of the hybrid profile.
 * - SOCIAL: Personal networking, casual feed, stories, DMs
 * - BUSINESS: Startup founder view, pitch decks, investor signals, company metrics
 * - INVESTOR: Angel/VC perspective, deal flow, portfolio valuations
 */
enum class ProfileMode {
    SOCIAL,
    BUSINESS,
    INVESTOR;

    val isBusinessOrInvestor: Boolean
        get() = this == BUSINESS || this == INVESTOR

    val label: String
        get() = when (this) {
            SOCIAL -> "Social Mode"
            BUSINESS -> "Business Mode"
            INVESTOR -> "Investor Mode"
        }
}

/**
 * Verification status for KYC and business credentials in Algeria (CNRC / NIF / Trade Register)
 */
enum class VerificationBadgeStatus {
    UNVERIFIED,
    PENDING_KYC,
    VERIFIED_BUSINESS,
    VERIFIED_INVESTOR;

    val isVerified: Boolean
        get() = this == VERIFIED_BUSINESS || this == VERIFIED_INVESTOR

    companion object {
        fun fromString(value: String?): VerificationBadgeStatus {
            return when (value?.uppercase()) {
                "VERIFIED_BUSINESS" -> VERIFIED_BUSINESS
                "VERIFIED_INVESTOR" -> VERIFIED_INVESTOR
                "PENDING_KYC", "PENDING_VERIFICATION" -> PENDING_KYC
                else -> UNVERIFIED
            }
        }
    }
}

/**
 * Social identity parameters
 */
data class SocialProfileData(
    val name: String = "",
    val handle: String = "",
    val bio: String = "",
    val avatarUrl: String = "",
    val wilaya: String = "Algiers (16)",
    val postsCount: Int = 9,
    val followersCount: Int = 1240,
    val followingCount: Int = 412
)

/**
 * Business & Startup identity parameters
 */
data class BusinessProfileData(
    val companyName: String = "",
    val headline: String = "",
    val sector: String = "FinTech & Payments",
    val portfolioValuation: String = "12.5M DZD",
    val commercialRegistrationNumber: String = "",
    val taxId: String = "",
    val pitchDecksCount: Int = 3,
    val investmentSignalsCount: Int = 18,
    val startupStage: String = "Seed Stage (DZ)",
    val websiteUrl: String = "https://startup.dz",
    val isKycVerified: Boolean = true
)

/**
 * Comprehensive Hybrid User Profile Model
 * Bridges social networking and business/investor personas in Algeria.
 */
data class UserProfile(
    val id: String = "user_me",
    val activeMode: ProfileMode = ProfileMode.SOCIAL,
    val accountType: String = "STANDARD", // "STANDARD", "BUSINESS", "INVESTOR"
    val verificationStatus: VerificationBadgeStatus = VerificationBadgeStatus.UNVERIFIED,
    val socialProfile: SocialProfileData = SocialProfileData(),
    val businessProfile: BusinessProfileData = BusinessProfileData()
) {
    val isBusinessMode: Boolean
        get() = activeMode.isBusinessOrInvestor || accountType == "BUSINESS" || accountType == "INVESTOR"

    val isInvestorMode: Boolean
        get() = activeMode == ProfileMode.INVESTOR || accountType == "INVESTOR"

    val displayName: String
        get() = if (isBusinessMode && businessProfile.companyName.isNotBlank()) {
            "${socialProfile.name} • ${businessProfile.companyName}"
        } else {
            socialProfile.name.ifBlank { "Karim Benali" }
        }

    val displayHandle: String
        get() = socialProfile.handle.ifBlank { "@karim_dz" }

    val displayBio: String
        get() = if (isBusinessMode && businessProfile.headline.isNotBlank()) {
            businessProfile.headline
        } else {
            socialProfile.bio.ifBlank { "Building tech startups in Algeria 🇩🇿 | Algerian Tech Ecosystem" }
        }

    val avatarUrl: String
        get() = socialProfile.avatarUrl.ifBlank {
            "https://images.unsplash.com/photo-1534528741775-53994a69daeb?auto=format&fit=crop&w=400&q=80"
        }

    /**
     * Converts to Room UserProfileEntity for local persistence
     */
    fun toEntity(): UserProfileEntity {
        return UserProfileEntity(
            id = id,
            name = socialProfile.name,
            handle = socialProfile.handle,
            accountType = when (activeMode) {
                ProfileMode.SOCIAL -> "STANDARD"
                ProfileMode.BUSINESS -> "BUSINESS"
                ProfileMode.INVESTOR -> "INVESTOR"
            },
            verificationStatus = verificationStatus.name,
            wilaya = socialProfile.wilaya,
            companyName = businessProfile.companyName,
            bio = if (isBusinessMode) businessProfile.headline.ifBlank { socialProfile.bio } else socialProfile.bio,
            portfolioValuation = businessProfile.portfolioValuation,
            avatarUrl = avatarUrl
        )
    }

    companion object {
        /**
         * Maps a Room UserProfileEntity into a rich UserProfile domain model
         */
        fun fromEntity(
            entity: UserProfileEntity?,
            preferredMode: ProfileMode? = null
        ): UserProfile {
            if (entity == null) return UserProfile()

            val mode = preferredMode ?: when (entity.accountType.uppercase()) {
                "BUSINESS" -> ProfileMode.BUSINESS
                "INVESTOR" -> ProfileMode.INVESTOR
                else -> ProfileMode.SOCIAL
            }

            val verification = VerificationBadgeStatus.fromString(entity.verificationStatus)

            return UserProfile(
                id = entity.id,
                activeMode = mode,
                accountType = entity.accountType,
                verificationStatus = verification,
                socialProfile = SocialProfileData(
                    name = entity.name,
                    handle = entity.handle,
                    bio = entity.bio,
                    avatarUrl = entity.avatarUrl,
                    wilaya = entity.wilaya
                ),
                businessProfile = BusinessProfileData(
                    companyName = entity.companyName,
                    headline = entity.bio,
                    portfolioValuation = entity.portfolioValuation,
                    isKycVerified = verification.isVerified
                )
            )
        }
    }
}

/**
 * Friend / Connection Suggestion model for Algerian networking
 */
data class FriendSuggestion(
    val id: String,
    val name: String,
    val handle: String,
    val headline: String,
    val wilaya: String,
    val mutualFriendsCount: Int,
    val avatarUrl: String = "",
    val isFriendRequested: Boolean = false,
    val isFollowing: Boolean = false
)
