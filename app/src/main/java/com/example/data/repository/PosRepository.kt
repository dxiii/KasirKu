package com.example.data.repository

import androidx.compose.runtime.Immutable
import androidx.room.withTransaction
import com.example.data.local.DailySummaryProjection
import com.example.data.local.ExpenseEntity
import com.example.data.local.HeldOrderEntity
import com.example.data.local.HourlySalesProjection
import com.example.data.local.KasirDatabase
import com.example.data.local.PaymentBreakdownProjection
import com.example.data.local.ProductEntity
import com.example.data.local.StockMovementEntity
import com.example.data.local.TopProductProjection
import com.example.data.local.TransactionEntity
import com.example.data.local.TransactionItemEntity
import com.example.data.local.TransactionWithItems
import com.example.util.FormatUtils
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Immutable
@Serializable
data class CartEntry(
    val product: ProductEntity,
    val quantity: Int,
    val itemDiscount: Long = 0L
) {
    val isWholesaleActive: Boolean
        get() = product.wholesalePrice > 0L &&
            product.wholesaleMinQty > 0 &&
            quantity >= product.wholesaleMinQty

    val effectiveUnitPrice: Long
        get() = if (isWholesaleActive) product.wholesalePrice else product.price

    val grossSubtotal: Long
        get() = effectiveUnitPrice * quantity

    val safeItemDiscount: Long
        get() = itemDiscount.coerceIn(0L, grossSubtotal)

    val subtotal: Long
        get() = (grossSubtotal - safeItemDiscount).coerceAtLeast(0L)

    val totalCost: Long
        get() = product.costPrice * quantity
}

data class ImportSummary(
    val insertedCount: Int,
    val updatedCount: Int,
    val skippedCount: Int
)

class PosRepository(private val database: KasirDatabase) {
    private val productDao = database.productDao()
    private val transactionDao = database.transactionDao()
    private val operationsDao = database.operationsDao()
    private val json = Json { ignoreUnknownKeys = true }

    val allProducts: Flow<List<ProductEntity>> = productDao.getAllProducts()
    val allCategories: Flow<List<String>> = productDao.getAllCategories()
    val allHeldOrders: Flow<List<HeldOrderEntity>> = operationsDao.getAllHeldOrders()
    val unpaidKasbonTransactions: Flow<List<TransactionWithItems>> =
        transactionDao.getUnpaidKasbonTransactions()
    val recentStockMovements: Flow<List<StockMovementEntity>> =
        operationsDao.getRecentStockMovements()

    suspend fun getAllProductsOnce(): List<ProductEntity> = productDao.getAllProductsOnce()

    suspend fun findProductByBarcode(barcode: String): ProductEntity? {
        return findProductByBarcodeCandidates(listOf(barcode))
    }

    suspend fun findProductByBarcodeCandidates(rawCodes: List<String>): ProductEntity? {
        val candidates = linkedSetOf<String>()
        for (raw in rawCodes) {
            val code = raw.trim()
            if (code.isEmpty()) continue
            candidates.add(code)
            if (code.length == 12 && code.all { it.isDigit() }) {
                candidates.add("0$code")
            } else if (code.length == 13 && code.startsWith("0") && code.all { it.isDigit() }) {
                candidates.add(code.drop(1))
            }
            val noLeadingZeros = code.trimStart('0')
            if (noLeadingZeros.length >= 6) {
                candidates.add(noLeadingZeros)
            }
        }
        if (candidates.isEmpty()) return null
        return productDao.findByBarcodeCandidates(candidates.toList())
    }

    suspend fun saveProduct(product: ProductEntity): Long {
        val normalized = product.copy(
            barcode = product.barcode.trim(),
            name = product.name.trim(),
            category = product.category.trim().ifBlank { "Umum" },
            unit = product.unit.trim().ifBlank { "pcs" },
            wholesalePrice = product.wholesalePrice.coerceAtLeast(0L),
            wholesaleMinQty = if (product.wholesalePrice > 0L) product.wholesaleMinQty.coerceAtLeast(0) else 0,
            updatedAt = System.currentTimeMillis()
        )
        return productDao.insertProduct(normalized)
    }

    suspend fun deleteProduct(product: ProductEntity) {
        productDao.deleteProduct(product)
    }

    suspend fun adjustStock(
        product: ProductEntity,
        type: String,
        value: Int,
        note: String
    ) {
        database.withTransaction {
            val now = System.currentTimeMillis()
            val fresh = productDao.findById(product.id) ?: return@withTransaction
            val before = fresh.stock
            val after = when (type) {
                StockMovementEntity.TYPE_IN -> before + value.coerceAtLeast(0)
                StockMovementEntity.TYPE_OUT -> (before - value.coerceAtLeast(0)).coerceAtLeast(0)
                StockMovementEntity.TYPE_OPNAME -> value.coerceAtLeast(0)
                else -> before
            }
            val delta = after - before
            productDao.setStock(fresh.id, after, now)
            operationsDao.insertStockMovement(
                StockMovementEntity(
                    productId = fresh.id,
                    productName = fresh.name,
                    type = type,
                    delta = delta,
                    stockBefore = before,
                    stockAfter = after,
                    note = note.trim(),
                    createdAt = now
                )
            )
        }
    }

    suspend fun importProducts(
        incoming: List<ProductEntity>,
        updateExisting: Boolean
    ): ImportSummary {
        var inserted = 0
        var updated = 0
        var skipped = 0

        database.withTransaction {
            val now = System.currentTimeMillis()
            for (raw in incoming) {
                val cleanName = raw.name.trim()
                val cleanBarcode = raw.barcode.trim()
                if (cleanName.isBlank()) {
                    skipped++
                    continue
                }

                val existing = when {
                    cleanBarcode.isNotEmpty() -> productDao.findByBarcode(cleanBarcode)
                    else -> productDao.findByExactName(cleanName)
                }

                if (existing != null) {
                    if (updateExisting) {
                        productDao.updateProduct(
                            existing.copy(
                                barcode = cleanBarcode.ifEmpty { existing.barcode },
                                name = cleanName,
                                category = raw.category.trim().ifBlank { existing.category },
                                price = raw.price,
                                costPrice = if (raw.costPrice > 0) raw.costPrice else existing.costPrice,
                                stock = raw.stock,
                                unit = raw.unit.trim().ifBlank { existing.unit },
                                wholesalePrice = if (raw.wholesalePrice > 0) raw.wholesalePrice else existing.wholesalePrice,
                                wholesaleMinQty = if (raw.wholesaleMinQty > 0) raw.wholesaleMinQty else existing.wholesaleMinQty,
                                updatedAt = now
                            )
                        )
                        updated++
                    } else {
                        skipped++
                    }
                } else {
                    productDao.insertProduct(
                        raw.copy(
                            id = 0,
                            barcode = cleanBarcode,
                            name = cleanName,
                            category = raw.category.trim().ifBlank { "Umum" },
                            unit = raw.unit.trim().ifBlank { "pcs" },
                            updatedAt = now
                        )
                    )
                    inserted++
                }
            }
        }
        return ImportSummary(inserted, updated, skipped)
    }

    // Held Orders
    suspend fun holdCurrentCart(
        label: String,
        cartItems: List<CartEntry>,
        discountAmount: Long,
        note: String
    ): Long {
        val subtotal = cartItems.sumOf { it.subtotal }
        val totalAmount = (subtotal - discountAmount.coerceIn(0L, subtotal)).coerceAtLeast(0L)
        val encoded = json.encodeToString(cartItems)
        val order = HeldOrderEntity(
            label = label.trim().ifBlank { "Antrean ${FormatUtils.formatTimeOnly(System.currentTimeMillis())}" },
            itemsJson = encoded,
            discountAmount = discountAmount.coerceAtLeast(0L),
            note = note.trim(),
            itemCount = cartItems.sumOf { it.quantity },
            totalAmount = totalAmount,
            createdAt = System.currentTimeMillis()
        )
        return operationsDao.insertHeldOrder(order)
    }

    fun decodeHeldOrderItems(order: HeldOrderEntity): List<CartEntry> {
        return try {
            json.decodeFromString<List<CartEntry>>(order.itemsJson)
        } catch (_: Exception) {
            emptyList()
        }
    }

    suspend fun deleteHeldOrder(orderId: Long) {
        operationsDao.deleteHeldOrderById(orderId)
    }

    // Checkout & Void
    suspend fun completeCheckout(
        cartItems: List<CartEntry>,
        discount: Long,
        taxAmount: Long,
        paidAmount: Long,
        paymentMethod: String,
        note: String,
        customerName: String = ""
    ): TransactionWithItems {
        return database.withTransaction {
            val now = System.currentTimeMillis()
            val dateKey = FormatUtils.dateKeyFromMillis(now)
            val hourOfDay = FormatUtils.currentHourOfDay(now)
            val existingTodayCount = transactionDao.countTransactionsByDate(dateKey)
            val receiptNumber = FormatUtils.generateReceiptNumber(dateKey, existingTodayCount)

            val subtotal = cartItems.sumOf { it.subtotal }
            val totalCost = cartItems.sumOf { it.totalCost }
            val safeDiscount = discount.coerceIn(0L, subtotal)
            val totalAmount = (subtotal - safeDiscount + taxAmount).coerceAtLeast(0L)
            val isKasbon = paymentMethod == "KASBON"
            val safePaid = when {
                isKasbon -> 0L
                paymentMethod == "TUNAI" -> paidAmount
                else -> totalAmount
            }
            val changeAmount = if (isKasbon) 0L else (safePaid - totalAmount).coerceAtLeast(0L)
            val totalQty = cartItems.sumOf { it.quantity }
            val paymentStatus = if (isKasbon) {
                TransactionEntity.PAYMENT_UNPAID
            } else {
                TransactionEntity.PAYMENT_PAID
            }

            val transactionEntity = TransactionEntity(
                receiptNumber = receiptNumber,
                createdAt = now,
                dateKey = dateKey,
                hourOfDay = hourOfDay,
                subtotal = subtotal,
                discount = safeDiscount,
                taxAmount = taxAmount,
                totalAmount = totalAmount,
                totalCost = totalCost,
                paidAmount = safePaid,
                changeAmount = changeAmount,
                paymentMethod = paymentMethod,
                itemCount = totalQty,
                note = note.trim(),
                status = TransactionEntity.STATUS_COMPLETED,
                customerName = customerName.trim(),
                paymentStatus = paymentStatus,
                settledAt = if (isKasbon) null else now
            )

            val txId = transactionDao.insertTransaction(transactionEntity)

            val itemEntities = cartItems.map { entry ->
                TransactionItemEntity(
                    transactionId = txId,
                    productId = entry.product.id,
                    productName = entry.product.name,
                    barcode = entry.product.barcode,
                    unitPrice = entry.effectiveUnitPrice,
                    costPrice = entry.product.costPrice,
                    quantity = entry.quantity,
                    itemDiscount = entry.safeItemDiscount,
                    subtotal = entry.subtotal
                )
            }
            transactionDao.insertTransactionItems(itemEntities)

            for (entry in cartItems) {
                if (entry.product.id > 0L) {
                    val fresh = productDao.findById(entry.product.id)
                    val before = fresh?.stock ?: entry.product.stock
                    val after = (before - entry.quantity).coerceAtLeast(0)
                    productDao.setStock(entry.product.id, after, now)
                    operationsDao.insertStockMovement(
                        StockMovementEntity(
                            productId = entry.product.id,
                            productName = entry.product.name,
                            type = StockMovementEntity.TYPE_SALE,
                            delta = after - before,
                            stockBefore = before,
                            stockAfter = after,
                            note = receiptNumber,
                            createdAt = now
                        )
                    )
                }
            }

            TransactionWithItems(
                transaction = transactionEntity.copy(id = txId),
                items = itemEntities
            )
        }
    }

    suspend fun voidTransaction(transactionWithItems: TransactionWithItems) {
        if (transactionWithItems.transaction.status == TransactionEntity.STATUS_VOIDED) return
        database.withTransaction {
            val now = System.currentTimeMillis()
            transactionDao.updateTransactionStatus(
                transactionWithItems.transaction.id,
                TransactionEntity.STATUS_VOIDED
            )
            for (item in transactionWithItems.items) {
                if (item.productId > 0L) {
                    val fresh = productDao.findById(item.productId)
                    val before = fresh?.stock ?: 0
                    val after = before + item.quantity
                    productDao.setStock(item.productId, after, now)
                    operationsDao.insertStockMovement(
                        StockMovementEntity(
                            productId = item.productId,
                            productName = item.productName,
                            type = StockMovementEntity.TYPE_VOID,
                            delta = item.quantity,
                            stockBefore = before,
                            stockAfter = after,
                            note = "Batal ${transactionWithItems.transaction.receiptNumber}",
                            createdAt = now
                        )
                    )
                }
            }
        }
    }

    suspend fun settleKasbon(transactionId: Long, paymentMethod: String) {
        transactionDao.settleKasbon(transactionId, paymentMethod, System.currentTimeMillis())
    }

    // Expenses
    suspend fun addExpense(dateKey: String, title: String, amount: Long, note: String) {
        if (title.isBlank() || amount <= 0L) return
        operationsDao.insertExpense(
            ExpenseEntity(
                dateKey = dateKey,
                title = title.trim(),
                amount = amount,
                note = note.trim(),
                createdAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun deleteExpense(expenseId: Long) {
        operationsDao.deleteExpenseById(expenseId)
    }

    fun getExpensesInRange(startDate: String, endDate: String): Flow<List<ExpenseEntity>> =
        operationsDao.getExpensesInRange(startDate, endDate)

    fun getTotalExpensesInRange(startDate: String, endDate: String): Flow<Long> =
        operationsDao.getTotalExpensesInRange(startDate, endDate)

    // Reports
    fun getTransactionsInRange(startDate: String, endDate: String): Flow<List<TransactionWithItems>> =
        transactionDao.getTransactionsInRange(startDate, endDate)

    suspend fun getTransactionsInRangeOnce(startDate: String, endDate: String): List<TransactionWithItems> =
        transactionDao.getTransactionsInRangeOnce(startDate, endDate)

    fun getSummaryInRange(startDate: String, endDate: String): Flow<DailySummaryProjection> =
        transactionDao.getSummaryInRange(startDate, endDate)

    fun getHourlySalesInRange(startDate: String, endDate: String): Flow<List<HourlySalesProjection>> =
        transactionDao.getHourlySalesInRange(startDate, endDate)

    fun getTopProductsInRange(startDate: String, endDate: String): Flow<List<TopProductProjection>> =
        transactionDao.getTopProductsInRange(startDate, endDate)

    fun getPaymentBreakdownInRange(startDate: String, endDate: String): Flow<List<PaymentBreakdownProjection>> =
        transactionDao.getPaymentBreakdownInRange(startDate, endDate)

    // Backwards-compatible helpers for existing callers/tests
    fun getDailySummary(dateKey: String): Flow<DailySummaryProjection> =
        getSummaryInRange(dateKey, dateKey)

    fun getTransactionsByDate(dateKey: String): Flow<List<TransactionWithItems>> =
        getTransactionsInRange(dateKey, dateKey)

    suspend fun getTransactionsByDateOnce(dateKey: String): List<TransactionWithItems> =
        getTransactionsInRangeOnce(dateKey, dateKey)
}
