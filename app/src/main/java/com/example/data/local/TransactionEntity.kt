package com.example.data.local

import androidx.compose.runtime.Immutable
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

@Immutable
@Serializable
@Entity(
    tableName = "transactions",
    indices = [
        Index(value = ["dateKey"]),
        Index(value = ["receiptNumber"]),
        Index(value = ["paymentStatus"])
    ]
)
data class TransactionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val receiptNumber: String,
    val createdAt: Long,
    val dateKey: String,
    val hourOfDay: Int,
    val subtotal: Long,
    val discount: Long = 0,
    val taxAmount: Long = 0,
    val totalAmount: Long,
    val totalCost: Long = 0,
    val paidAmount: Long,
    val changeAmount: Long,
    val paymentMethod: String = "TUNAI",
    val itemCount: Int,
    val note: String = "",
    val status: String = STATUS_COMPLETED,
    val customerName: String = "",
    val paymentStatus: String = PAYMENT_PAID,
    val settledAt: Long? = null
) {
    companion object {
        const val STATUS_COMPLETED = "COMPLETED"
        const val STATUS_VOIDED = "VOIDED"
        const val PAYMENT_PAID = "PAID"
        const val PAYMENT_UNPAID = "UNPAID"
    }
}
