package com.example.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.data.local.entities.WholesaleProductEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface WholesaleProductDao {
    @Query("SELECT * FROM wholesale_products ORDER BY createdAt DESC")
    fun observeAllProducts(): Flow<List<WholesaleProductEntity>>

    @Query("SELECT * FROM wholesale_products WHERE id = :productId LIMIT 1")
    suspend fun getProductById(productId: String): WholesaleProductEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertProduct(product: WholesaleProductEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertProducts(products: List<WholesaleProductEntity>)

    @Query("UPDATE wholesale_products SET isSaved = :saved WHERE id = :productId")
    suspend fun updateSaved(productId: String, saved: Boolean)

    @Query("DELETE FROM wholesale_products WHERE id = :productId")
    suspend fun deleteProductById(productId: String)

    @Query("DELETE FROM wholesale_products")
    suspend fun clearAllProducts()
}
