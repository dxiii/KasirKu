package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

data class DailySummaryProjection(
    val transactionCount: Int,
    val totalRevenue: Long,
    val totalCost: Long,
    val totalItems: Int
)

data class HourlySalesProjection(
    val hourOfDay: Int,
    val totalRevenue: Long,
    val transactionCount: Int
)

data class TopProductProjection(
    val productName: String,
    val totalQuantity: Int,
    val totalRevenue: Long
)

data class PaymentBreakdownProjection(
    val paymentMethod: String,
    val transactionCount: Int,
    val totalRevenue: Long
)

@Dao
interface TransactionDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTransaction(transaction: TransactionEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTransactionItems(items: List<TransactionItemEntity>)

    @Transaction
    @Query("SELECT * FROM transactions WHERE dateKey = :dateKey ORDER BY createdAt DESC")
    fun getTransactionsByDate(dateKey: String): Flow<List<TransactionWithItems>>

    @Transaction
    @Query("SELECT * FROM transactions WHERE dateKey = :dateKey ORDER BY createdAt DESC")
    suspend fun getTransactionsByDateOnce(dateKey: String): List<TransactionWithItems>

    @Query("SELECT COUNT(*) FROM transactions WHERE dateKey = :dateKey")
    suspend fun countTransactionsByDate(dateKey: String): Int

    @Query(
        """
        SELECT 
            COUNT(*) AS transactionCount,
            COALESCE(SUM(totalAmount), 0) AS totalRevenue,
            COALESCE(SUM(totalCost), 0) AS totalCost,
            COALESCE(SUM(itemCount), 0) AS totalItems
        FROM transactions
        WHERE dateKey = :dateKey AND status = 'COMPLETED'
        """
    )
    fun getDailySummary(dateKey: String): Flow<DailySummaryProjection>

    @Query(
        """
        SELECT 
            hourOfDay,
            COALESCE(SUM(totalAmount), 0) AS totalRevenue,
            COUNT(*) AS transactionCount
        FROM transactions
        WHERE dateKey = :dateKey AND status = 'COMPLETED'
        GROUP BY hourOfDay
        ORDER BY hourOfDay ASC
        """
    )
    fun getHourlySales(dateKey: String): Flow<List<HourlySalesProjection>>

    @Query(
        """
        SELECT 
            ti.productName AS productName,
            COALESCE(SUM(ti.quantity), 0) AS totalQuantity,
            COALESCE(SUM(ti.subtotal), 0) AS totalRevenue
        FROM transaction_items ti
        INNER JOIN transactions t ON t.id = ti.transactionId
        WHERE t.dateKey = :dateKey AND t.status = 'COMPLETED'
        GROUP BY ti.productName
        ORDER BY totalQuantity DESC, totalRevenue DESC
        LIMIT 10
        """
    )
    fun getTopProductsByDate(dateKey: String): Flow<List<TopProductProjection>>

    @Query(
        """
        SELECT 
            paymentMethod,
            COUNT(*) AS transactionCount,
            COALESCE(SUM(totalAmount), 0) AS totalRevenue
        FROM transactions
        WHERE dateKey = :dateKey AND status = 'COMPLETED'
        GROUP BY paymentMethod
        ORDER BY totalRevenue DESC
        """
    )
    fun getPaymentBreakdownByDate(dateKey: String): Flow<List<PaymentBreakdownProjection>>

    @Query("UPDATE transactions SET status = :status WHERE id = :transactionId")
    suspend fun updateTransactionStatus(transactionId: Long, status: String)

    @Transaction
    @Query("SELECT * FROM transactions WHERE id = :id LIMIT 1")
    suspend fun getTransactionWithItemsById(id: Long): TransactionWithItems?
}
