package com.example.data.local

import androidx.compose.runtime.Immutable
import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Immutable
data class DailySummaryProjection(
    val transactionCount: Int,
    val totalRevenue: Long,
    val totalCost: Long,
    val totalItems: Int
)

@Immutable
data class HourlySalesProjection(
    val hourOfDay: Int,
    val totalRevenue: Long,
    val transactionCount: Int
)

@Immutable
data class TopProductProjection(
    val productName: String,
    val totalQuantity: Int,
    val totalRevenue: Long
)

@Immutable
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
    suspend fun insertTransactions(transactions: List<TransactionEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTransactionItems(items: List<TransactionItemEntity>)

    @Query("SELECT * FROM transactions ORDER BY createdAt DESC")
    suspend fun getAllTransactionsOnce(): List<TransactionEntity>

    @Query("SELECT * FROM transaction_items")
    suspend fun getAllTransactionItemsOnce(): List<TransactionItemEntity>

    @Query("DELETE FROM transactions")
    suspend fun deleteAllTransactions()

    @Transaction
    @Query("SELECT * FROM transactions WHERE dateKey BETWEEN :startDate AND :endDate ORDER BY createdAt DESC")
    fun getTransactionsInRange(startDate: String, endDate: String): Flow<List<TransactionWithItems>>

    @Transaction
    @Query("SELECT * FROM transactions WHERE dateKey BETWEEN :startDate AND :endDate ORDER BY createdAt DESC")
    suspend fun getTransactionsInRangeOnce(startDate: String, endDate: String): List<TransactionWithItems>

    @Transaction
    @Query("SELECT * FROM transactions WHERE paymentStatus = 'UNPAID' AND status = 'COMPLETED' ORDER BY createdAt DESC")
    fun getUnpaidKasbonTransactions(): Flow<List<TransactionWithItems>>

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
        WHERE dateKey BETWEEN :startDate AND :endDate AND status = 'COMPLETED'
        """
    )
    fun getSummaryInRange(startDate: String, endDate: String): Flow<DailySummaryProjection>

    @Query(
        """
        SELECT 
            hourOfDay,
            COALESCE(SUM(totalAmount), 0) AS totalRevenue,
            COUNT(*) AS transactionCount
        FROM transactions
        WHERE dateKey BETWEEN :startDate AND :endDate AND status = 'COMPLETED'
        GROUP BY hourOfDay
        ORDER BY hourOfDay ASC
        """
    )
    fun getHourlySalesInRange(startDate: String, endDate: String): Flow<List<HourlySalesProjection>>

    @Query(
        """
        SELECT 
            ti.productName AS productName,
            COALESCE(SUM(ti.quantity), 0) AS totalQuantity,
            COALESCE(SUM(ti.subtotal), 0) AS totalRevenue
        FROM transaction_items ti
        INNER JOIN transactions t ON t.id = ti.transactionId
        WHERE t.dateKey BETWEEN :startDate AND :endDate AND t.status = 'COMPLETED'
        GROUP BY ti.productName
        ORDER BY totalQuantity DESC, totalRevenue DESC
        LIMIT 10
        """
    )
    fun getTopProductsInRange(startDate: String, endDate: String): Flow<List<TopProductProjection>>

    @Query(
        """
        SELECT 
            paymentMethod,
            COUNT(*) AS transactionCount,
            COALESCE(SUM(totalAmount), 0) AS totalRevenue
        FROM transactions
        WHERE dateKey BETWEEN :startDate AND :endDate AND status = 'COMPLETED'
        GROUP BY paymentMethod
        ORDER BY totalRevenue DESC
        """
    )
    fun getPaymentBreakdownInRange(startDate: String, endDate: String): Flow<List<PaymentBreakdownProjection>>

    @Query("UPDATE transactions SET status = :status WHERE id = :transactionId")
    suspend fun updateTransactionStatus(transactionId: Long, status: String)

    @Query(
        """
        UPDATE transactions 
        SET paymentStatus = 'PAID', 
            paymentMethod = :paymentMethod, 
            paidAmount = totalAmount, 
            changeAmount = 0,
            settledAt = :settledAt
        WHERE id = :transactionId
        """
    )
    suspend fun settleKasbon(transactionId: Long, paymentMethod: String, settledAt: Long)

    @Transaction
    @Query("SELECT * FROM transactions WHERE id = :id LIMIT 1")
    suspend fun getTransactionWithItemsById(id: Long): TransactionWithItems?
}
