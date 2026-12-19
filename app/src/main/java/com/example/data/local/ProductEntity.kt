package com.example.data.local

import androidx.compose.runtime.Immutable
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

@Immutable
@Serializable
@Entity(
    tableName = "products",
    indices = [
        Index(value = ["barcode"]),
        Index(value = ["name"])
    ]
)
data class ProductEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val barcode: String = "",
    val name: String,
    val category: String = "Umum",
    val price: Long,
    val costPrice: Long = 0,
    val stock: Int = 0,
    val unit: String = "pcs",
    val wholesalePrice: Long = 0,
    val wholesaleMinQty: Int = 0,
    val updatedAt: Long = System.currentTimeMillis()
)
