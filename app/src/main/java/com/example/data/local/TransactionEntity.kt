package com.example.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "transactions",
    indices = [
        Index(value = ["dateKey"]),
        Index(value = ["receiptNumber"])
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
    val status: String = STATUS_COMPLETED
) {
    companion object {
        const val STATUS_COMPLETED = "COMPLETED"
        const val STATUS_VOIDED = "VOIDED"
    }
}
