package com.example.data.local

import androidx.compose.runtime.Immutable
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

@Immutable
@Serializable
@Entity(
    tableName = "stock_movements",
    indices = [
        Index(value = ["productId"]),
        Index(value = ["createdAt"])
    ]
)
data class StockMovementEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val productId: Long,
    val productName: String,
    val type: String,
    val delta: Int,
    val stockBefore: Int,
    val stockAfter: Int,
    val note: String = "",
    val createdAt: Long = System.currentTimeMillis()
) {
    companion object {
        const val TYPE_IN = "IN"
        const val TYPE_OUT = "OUT"
        const val TYPE_OPNAME = "OPNAME"
        const val TYPE_SALE = "SALE"
        const val TYPE_VOID = "VOID"
    }
}
