package com.example.data.model

import com.example.data.local.entities.WholesaleProductEntity

data class FriendRequestItem(
    val id: String = "",
    val senderId: String = "",
    val receiverId: String = "",
    val senderName: String = "",
    val senderHandle: String = "",
    val senderAvatar: String = "",
    val receiverName: String = "",
    val receiverAvatar: String = "",
    val status: String = "PENDING", // "PENDING", "ACCEPTED", "DECLINED"
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

data class VideoCallSession(
    val callId: String = "",
    val callerId: String = "",
    val callerName: String = "",
    val callerAvatar: String = "",
    val calleeId: String = "",
    val calleeName: String = "",
    val calleeAvatar: String = "",
    val channelId: String = "",
    val participants: List<String> = emptyList(),
    val status: String = "RINGING", // "RINGING", "CONNECTED", "DECLINED", "ENDED"
    val callerMicMuted: Boolean = false,
    val callerCameraOn: Boolean = true,
    val calleeMicMuted: Boolean = false,
    val calleeCameraOn: Boolean = true,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

data class CartItem(
    val product: WholesaleProductEntity,
    val quantity: Int = 1
)

data class StoreOrder(
    val id: String = "",
    val buyerId: String = "",
    val buyerName: String = "",
    val buyerPhone: String = "",
    val buyerWilaya: String = "الجزائر (16)",
    val shippingAddress: String = "",
    val sellerId: String = "",
    val sellerName: String = "",
    val productId: String = "",
    val productTitle: String = "",
    val unitPrice: Double = 0.0,
    val quantity: Int = 1,
    val totalPrice: Double = 0.0,
    val status: String = "PENDING", // "PENDING", "CONFIRMED", "SHIPPED", "DELIVERED", "CANCELLED"
    val participants: List<String> = emptyList(),
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

enum class PremiumTier(
    val id: String,
    val titleAr: String,
    val subtitleAr: String,
    val priceDzd: Int,
    val badgeLabel: String,
    val features: List<String>
) {
    FREE(
        id = "FREE",
        titleAr = "الباقة المجانية",
        subtitleAr = "بداية قوية للشبكة الاجتماعية والتجارة",
        priceDzd = 0,
        badgeLabel = "عادي",
        features = listOf(
            "نشر المنشورات والريلز والقصص 24 ساعة",
            "مراسلة سرية مشفرة ومكالمات فيديو",
            "الوصول للمتجر الإلكتروني وطلب المنتجات",
            "نظام المتابعة وطلبات الصداقة"
        )
    ),
    PRO(
        id = "PRO",
        titleAr = "LAIT PRO",
        subtitleAr = "لصنّاع المحتوى والمستقلين المحترفين",
        priceDzd = 1500,
        badgeLabel = "PRO",
        features = listOf(
            "شارة PRO الذهبية على الملف والمنشورات والبحث",
            "أولوية الظهور في البحث المتقدم والاقتراحات",
            "تحليلات التفاعل والوصول الأسبوعي للحساب",
            "رفع مقاطع ريلز وقصص بجودة عالية ودون إعلانات"
        )
    ),
    BUSINESS_VIP(
        id = "BUSINESS_VIP",
        titleAr = "LAIT PRO Business VIP",
        subtitleAr = "للشركات والمتاجر والمستثمرين في الجزائر",
        priceDzd = 4500,
        badgeLabel = "VIP",
        features = listOf(
            "شارة Business VIP الأرجوانية وتوثيق تجاري فوري",
            "أدوات إدارة المتجر الإلكتروني وتتبّع الطلبات",
            "ترويج تلقائي للمنتجات والمشاريع في صفحة التصفح",
            "دعم أولوية 24/7 ومؤشرات استثمارية متقدمة"
        )
    );

    companion object {
        fun fromId(value: String?): PremiumTier {
            return when (value?.uppercase()) {
                "PRO" -> PRO
                "BUSINESS_VIP" -> BUSINESS_VIP
                else -> FREE
            }
        }
    }
}

data class UserSubscription(
    val userId: String = "",
    val planId: String = "FREE",
    val planTitle: String = PremiumTier.FREE.titleAr,
    val priceDzd: Int = 0,
    val status: String = "ACTIVE", // "ACTIVE", "CANCELLED"
    val autoRenew: Boolean = true,
    val startedAt: Long = System.currentTimeMillis(),
    val expiresAt: Long = System.currentTimeMillis() + 30L * 86_400_000L,
    val updatedAt: Long = System.currentTimeMillis()
)

data class ModerationReport(
    val id: String = "",
    val reporterId: String = "",
    val reporterName: String = "",
    val targetType: String = "POST", // "POST", "USER", "PRODUCT"
    val targetId: String = "",
    val targetAuthorId: String = "",
    val targetTitle: String = "",
    val reason: String = "",
    val status: String = "OPEN", // "OPEN", "REVIEWED", "DISMISSED", "ACTION_TAKEN"
    val adminNotes: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

enum class TransportRideType(
    val id: String,
    val titleAr: String,
    val subtitleAr: String,
    val baseFareDzd: Int,
    val perKmDzd: Int
) {
    ECONOMY(
        id = "ECONOMY",
        titleAr = "ياسير كلاسيك",
        subtitleAr = "سيارة اقتصادية يومية سريعة",
        baseFareDzd = 150,
        perKmDzd = 45
    ),
    COMFORT(
        id = "COMFORT",
        titleAr = "ياسير كومفورت",
        subtitleAr = "سيارة حديثة ومكيفة",
        baseFareDzd = 220,
        perKmDzd = 65
    ),
    XL(
        id = "XL",
        titleAr = "عائلي (XL)",
        subtitleAr = "تتسع حتى 6-7 ركاب وأمتعة",
        baseFareDzd = 320,
        perKmDzd = 85
    ),
    INTERCITY(
        id = "INTERCITY",
        titleAr = "نقل بين الولايات",
        subtitleAr = "رحلات مريحة بين 58 ولاية",
        baseFareDzd = 500,
        perKmDzd = 55
    );

    companion object {
        fun fromId(value: String?): TransportRideType {
            return entries.firstOrNull { it.id.equals(value, ignoreCase = true) } ?: ECONOMY
        }
    }
}

data class TransportAccount(
    val userId: String = "",
    val fullName: String = "",
    val handle: String = "",
    val avatarUrl: String = "",
    val phone: String = "",
    val wilaya: String = "الجزائر (16)",
    val role: String = "PASSENGER", // "PASSENGER", "DRIVER"
    val vehicleModel: String = "",
    val vehiclePlate: String = "",
    val vehicleColor: String = "",
    val vehicleType: String = "ECONOMY", // "ECONOMY", "COMFORT", "XL", "INTERCITY"
    val seatsCount: Int = 4,
    val isDriverOnline: Boolean = false,
    val isRegistered: Boolean = true,
    val rating: Double = 5.0,
    val completedRidesCount: Int = 0,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

data class TransportRide(
    val rideId: String = "",
    val passengerId: String = "",
    val passengerName: String = "",
    val passengerPhone: String = "",
    val driverId: String = "",
    val driverName: String = "",
    val driverPhone: String = "",
    val vehicleInfo: String = "",
    val pickupWilaya: String = "الجزائر (16)",
    val pickupAddress: String = "",
    val pickupLat: Double? = null,
    val pickupLng: Double? = null,
    val destinationWilaya: String = "الجزائر (16)",
    val destinationAddress: String = "",
    val dropoffLat: Double? = null,
    val dropoffLng: Double? = null,
    val rideType: String = "ECONOMY",
    val distanceKm: Int = 8,
    val estimatedPriceDzd: Int = 450,
    val passengerNotes: String = "",
    val status: String = "REQUESTED", // "REQUESTED", "ACCEPTED", "ARRIVED", "IN_PROGRESS", "COMPLETED", "CANCELLED"
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

fun estimateTransportDistanceKm(
    pickupWilaya: String,
    destinationWilaya: String,
    pickupAddress: String,
    destinationAddress: String
): Int {
    val sameWilaya = pickupWilaya.trim().equals(destinationWilaya.trim(), ignoreCase = true)
    return if (sameWilaya) {
        val seed = (pickupAddress.trim().length + destinationAddress.trim().length).coerceIn(4, 28)
        seed.coerceAtLeast(3)
    } else {
        val diffHash = kotlin.math.abs(pickupWilaya.hashCode() - destinationWilaya.hashCode()) % 220
        (35 + diffHash).coerceIn(25, 450)
    }
}

fun estimateTransportFareDzd(
    distanceKm: Int,
    rideType: TransportRideType
): Int {
    val safeKm = distanceKm.coerceIn(1, 3000)
    val raw = rideType.baseFareDzd + (safeKm * rideType.perKmDzd)
    return ((raw + 49) / 50) * 50
}

enum class GroupRole(val id: String) {
    LEADER("LEADER"),
    ADMIN("ADMIN"),
    DEPUTY_ADMIN("DEPUTY_ADMIN"),
    MEMBER("MEMBER");

    companion object {
        fun fromId(value: String?): GroupRole {
            return entries.firstOrNull { it.id.equals(value, ignoreCase = true) } ?: MEMBER
        }
    }
}

data class GroupChat(
    val groupId: String = "",
    val name: String = "",
    val description: String = "",
    val leaderId: String = "",
    val leaderName: String = "",
    val adminIds: List<String> = emptyList(),
    val deputyAdminIds: List<String> = emptyList(),
    val memberIds: List<String> = emptyList(),
    val pendingMemberIds: List<String> = emptyList(),
    val memberNames: Map<String, String> = emptyMap(),
    val pendingMemberNames: Map<String, String> = emptyMap(),
    val isDiscoverable: Boolean = true,
    val ephemeral24hEnabled: Boolean = true,
    val lastMessagePreview: String = "",
    val lastMessageAt: Long = System.currentTimeMillis(),
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
) {
    fun roleOf(userId: String): GroupRole? = when {
        userId.isBlank() -> null
        userId == leaderId -> GroupRole.LEADER
        adminIds.contains(userId) -> GroupRole.ADMIN
        deputyAdminIds.contains(userId) -> GroupRole.DEPUTY_ADMIN
        memberIds.contains(userId) -> GroupRole.MEMBER
        else -> null
    }

    fun isMember(userId: String): Boolean = userId.isNotBlank() && memberIds.contains(userId)

    fun isPending(userId: String): Boolean = userId.isNotBlank() && pendingMemberIds.contains(userId)

    fun canModerateMessages(userId: String): Boolean =
        userId == leaderId || adminIds.contains(userId) || deputyAdminIds.contains(userId)
}

data class GroupMessage(
    val messageId: String = "",
    val groupId: String = "",
    val senderId: String = "",
    val senderName: String = "",
    val senderRole: String = GroupRole.MEMBER.id,
    val content: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val expiresAt: Long = System.currentTimeMillis() + 86_400_000L
)

data class DailySnap(
    val snapId: String = "",
    val authorId: String = "",
    val authorName: String = "",
    val authorAvatar: String = "",
    val mediaUrl: String = "",
    val caption: String = "",
    val viewedByIds: List<String> = emptyList(),
    val reactions: Map<String, String> = emptyMap(),
    val createdAt: Long = System.currentTimeMillis(),
    val expiresAt: Long = System.currentTimeMillis() + 86_400_000L,
    val status: String = "ACTIVE"
) {
    fun isViewedBy(userId: String): Boolean =
        userId.isNotBlank() && viewedByIds.contains(userId)

    fun reactionFor(userId: String): String =
        if (userId.isBlank()) "" else reactions[userId].orEmpty()

    fun isExpired(now: Long = System.currentTimeMillis()): Boolean =
        expiresAt <= now || (now - createdAt) >= 86_400_000L
}



