package com.example.data.local

import androidx.compose.runtime.Immutable
import androidx.room.Entity
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

@Immutable
@Serializable
@Entity(tableName = "held_orders")
data class HeldOrderEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val label: String,
    val itemsJson: String,
    val discountAmount: Long = 0,
    val note: String = "",
    val itemCount: Int = 0,
    val totalAmount: Long = 0,
    val createdAt: Long = System.currentTimeMillis()
)
