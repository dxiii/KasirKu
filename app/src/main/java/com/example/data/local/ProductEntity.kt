package com.example.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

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
    val updatedAt: Long = System.currentTimeMillis()
)
