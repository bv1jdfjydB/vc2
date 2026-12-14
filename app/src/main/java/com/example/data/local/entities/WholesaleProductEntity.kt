package com.example.data.local.entities

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "wholesale_products",
    indices = [
        Index(value = ["sellerId"]),
        Index(value = ["category"]),
        Index(value = ["createdAt"])
    ]
)
data class WholesaleProductEntity(
    @PrimaryKey val id: String,
    val title: String,
    val description: String,
    val price: Double,
    val priceUnit: String = "د.ج / كرتونة",
    val minOrderQuantity: String = "5 كراتين",
    val imageUrl: String = "",
    val category: String = "SUPERETTE",
    val saleType: String = "WHOLESALE",
    val wilaya: String = "الجزائر",
    val storeName: String = "",
    val sellerId: String = "",
    val sellerName: String = "",
    val sellerHandle: String = "",
    val sellerAvatar: String = "",
    val sellerPhone: String = "",
    val isVerifiedStore: Boolean = true,
    val availableQuantity: String = "متوفر",
    val isSaved: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)
