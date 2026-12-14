package com.example.data.model

import java.util.UUID

/**
 * Worker & Craftsman model for "خدامين قريبين مني" (Nearby Artisans & Professionals)
 */
data class NearbyCraftsman(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val profession: String, // كهربائي، بلومبي، نجار، دهان، صيانة مكيفات، مطور، مصمم...
    val professionCategory: String, // "BTP_CRAFTS", "TECH_DEV", "DESIGN", "MAINTENANCE", "TRANSPORT"
    val wilaya: String, // "الجزائر (16)", "وهران (31)", "سطيف (19)"...
    val municipality: String, // "باب الزوار", "حيدرة", "بئر مراد رايس"...
    val distanceKm: Double, // 0.8, 1.5, 3.2
    val rating: Float, // 4.9
    val reviewsCount: Int, // 38
    val approxPrice: String, // "1,500 دج - 3,000 دج"
    val isAvailableNow: Boolean = true, // متوفر الآن 🟢
    val avatarUrl: String,
    val phone: String = "+213 555 12 34 56",
    val experienceYears: Int = 5,
    val bio: String = "",
    val hasVoicePitch: Boolean = true,
    val voicePitchDurationSec: Int = 18,
    val isVerified: Boolean = true,
    val portfolioImages: List<String> = emptyList(),
    val completedJobsCount: Int = 84
)

/**
 * Project Model for "قسم المشاريع"
 */
data class ProjectListing(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val clientName: String,
    val clientCompany: String = "",
    val clientAvatar: String = "",
    val isVerifiedClient: Boolean = true,
    val requiredProfession: String, // "مطور تطبيقات Android", "مهندس ديكور", "كهربائي مباني"...
    val description: String,
    val budgetRangeDzd: String, // "120,000 دج - 250,000 دج"
    val deadlineDays: Int = 14,
    val wilaya: String = "الجزائر (16)",
    val proposalsCount: Int = 7,
    val timestamp: Long = System.currentTimeMillis(),
    val tags: List<String> = emptyList(),
    val isUrgent: Boolean = false,
    val hasVoiceBrief: Boolean = false,
    val voiceBriefDurationSec: Int = 25
)

/**
 * Job Offer Model for "قسم فرص العمل"
 */
enum class JobType(val titleAr: String, val titleEn: String) {
    FULL_TIME("وظيفة دائمة", "Full-Time"),
    TEMPORARY("عمل مؤقت / موسمي", "Temporary"),
    FREELANCE("عمل حر / بالقطعة", "Freelance")
}

data class JobListing(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val companyName: String,
    val companyAvatar: String = "",
    val isVerifiedCompany: Boolean = true,
    val jobType: JobType = JobType.FULL_TIME,
    val wilaya: String = "الجزائر (16)",
    val salaryDzd: String = "75,000 - 110,000 دج",
    val experienceRequired: String = "سنتين خبرة",
    val description: String,
    val requirements: List<String> = emptyList(),
    val applicantsCount: Int = 12,
    val timestamp: Long = System.currentTimeMillis(),
    val isSaved: Boolean = false
)

/**
 * Review Model for "نظام التقييمات ⭐"
 */
data class WorkerReview(
    val id: String = UUID.randomUUID().toString(),
    val reviewerName: String,
    val reviewerAvatar: String = "",
    val rating: Float = 5.0f,
    val comment: String,
    val projectTitle: String,
    val timestamp: Long = System.currentTimeMillis() - 86400000L * 2
)

/**
 * Portfolio Project Item for "معرض الأعمال"
 */
data class PortfolioItem(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val category: String,
    val description: String,
    val imageUrl: String,
    val completionDate: String = "2026",
    val clientSatisfactionRating: Float = 5.0f,
    val estimatedBudget: String = ""
)

/**
 * Notification Item for "مركز الإشعارات"
 */
enum class NotificationType {
    NEW_JOB,
    NEW_MESSAGE,
    PROPOSAL_ACCEPTED,
    NEW_REVIEW,
    POST_LIKE,
    VOICE_COMMENT,
    MENTION,
    PROFILE_VISIT,
    GROUP_ADDED,
    FRIEND_REQUEST,
    VIDEO_CALL,
    STORE_ORDER;

    companion object {
        fun fromRemoteType(raw: String): NotificationType = when (raw.trim().uppercase()) {
            "POST_LIKE" -> POST_LIKE
            "POST_COMMENT", "COMMENT_REPLY", "VOICE_COMMENT" -> VOICE_COMMENT
            "MENTION" -> MENTION
            "PROFILE_VISIT" -> PROFILE_VISIT
            "GROUP_ADDED" -> GROUP_ADDED
            "FRIEND_REQUEST" -> FRIEND_REQUEST
            "VIDEO_CALL" -> VIDEO_CALL
            "STORE_ORDER" -> STORE_ORDER
            "NEW_MESSAGE" -> NEW_MESSAGE
            else -> NEW_MESSAGE
        }
    }
}

data class AppNotification(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val message: String,
    val type: NotificationType,
    val timeAgo: String = "الآن",
    val isRead: Boolean = false,
    val senderAvatar: String = "",
    val relatedUserId: String = "",
    val relatedPostId: String = "",
    val relatedGroupId: String = "",
    val timestamp: Long = System.currentTimeMillis()
)

data class ActivityNotification(
    val notificationId: String = "",
    val targetUserId: String = "",
    val actorId: String = "",
    val actorName: String = "",
    val actorHandle: String = "",
    val actorAvatar: String = "",
    val type: String = "POST_LIKE",
    val message: String = "",
    val relatedPostId: String = "",
    val relatedCommentId: String = "",
    val relatedGroupId: String = "",
    val relatedGroupName: String = "",
    val isRead: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

