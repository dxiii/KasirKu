package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface OperationsDao {
    // Held Orders
    @Query("SELECT * FROM held_orders ORDER BY createdAt DESC")
    fun getAllHeldOrders(): Flow<List<HeldOrderEntity>>

    @Query("SELECT * FROM held_orders ORDER BY createdAt DESC")
    suspend fun getAllHeldOrdersOnce(): List<HeldOrderEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertHeldOrder(order: HeldOrderEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertHeldOrders(orders: List<HeldOrderEntity>)

    @Query("DELETE FROM held_orders WHERE id = :id")
    suspend fun deleteHeldOrderById(id: Long)

    @Query("DELETE FROM held_orders")
    suspend fun deleteAllHeldOrders()

    // Stock Movements
    @Query("SELECT * FROM stock_movements ORDER BY createdAt DESC LIMIT 200")
    fun getRecentStockMovements(): Flow<List<StockMovementEntity>>

    @Query("SELECT * FROM stock_movements WHERE productId = :productId ORDER BY createdAt DESC LIMIT 100")
    fun getStockMovementsForProduct(productId: Long): Flow<List<StockMovementEntity>>

    @Query("SELECT * FROM stock_movements ORDER BY createdAt DESC")
    suspend fun getAllStockMovementsOnce(): List<StockMovementEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertStockMovement(movement: StockMovementEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertStockMovements(movements: List<StockMovementEntity>)

    @Query("DELETE FROM stock_movements")
    suspend fun deleteAllStockMovements()

    // Expenses
    @Query("SELECT * FROM expenses WHERE dateKey BETWEEN :startDate AND :endDate ORDER BY createdAt DESC")
    fun getExpensesInRange(startDate: String, endDate: String): Flow<List<ExpenseEntity>>

    @Query("SELECT COALESCE(SUM(amount), 0) FROM expenses WHERE dateKey BETWEEN :startDate AND :endDate")
    fun getTotalExpensesInRange(startDate: String, endDate: String): Flow<Long>

    @Query("SELECT * FROM expenses ORDER BY createdAt DESC")
    suspend fun getAllExpensesOnce(): List<ExpenseEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertExpense(expense: ExpenseEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertExpenses(expenses: List<ExpenseEntity>)

    @Query("DELETE FROM expenses WHERE id = :id")
    suspend fun deleteExpenseById(id: Long)

    @Query("DELETE FROM expenses")
    suspend fun deleteAllExpenses()
}
