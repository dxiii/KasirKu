package com.example.data.repository

import androidx.room.withTransaction
import com.example.data.local.DailySummaryProjection
import com.example.data.local.HourlySalesProjection
import com.example.data.local.KasirDatabase
import com.example.data.local.PaymentBreakdownProjection
import com.example.data.local.ProductEntity
import com.example.data.local.TopProductProjection
import com.example.data.local.TransactionEntity
import com.example.data.local.TransactionItemEntity
import com.example.data.local.TransactionWithItems
import com.example.util.FormatUtils
import kotlinx.coroutines.flow.Flow

data class CartEntry(
    val product: ProductEntity,
    val quantity: Int
) {
    val subtotal: Long get() = product.price * quantity
    val totalCost: Long get() = product.costPrice * quantity
}

data class ImportSummary(
    val insertedCount: Int,
    val updatedCount: Int,
    val skippedCount: Int
)

class PosRepository(private val database: KasirDatabase) {
    private val productDao = database.productDao()
    private val transactionDao = database.transactionDao()

    val allProducts: Flow<List<ProductEntity>> = productDao.getAllProducts()
    val allCategories: Flow<List<String>> = productDao.getAllCategories()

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
            updatedAt = System.currentTimeMillis()
        )
        return productDao.insertProduct(normalized)
    }

    suspend fun deleteProduct(product: ProductEntity) {
        productDao.deleteProduct(product)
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

    suspend fun completeCheckout(
        cartItems: List<CartEntry>,
        discount: Long,
        taxAmount: Long,
        paidAmount: Long,
        paymentMethod: String,
        note: String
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
            val safePaid = if (paymentMethod == "TUNAI") paidAmount else totalAmount
            val changeAmount = (safePaid - totalAmount).coerceAtLeast(0L)
            val totalQty = cartItems.sumOf { it.quantity }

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
                status = TransactionEntity.STATUS_COMPLETED
            )

            val txId = transactionDao.insertTransaction(transactionEntity)

            val itemEntities = cartItems.map { entry ->
                TransactionItemEntity(
                    transactionId = txId,
                    productId = entry.product.id,
                    productName = entry.product.name,
                    barcode = entry.product.barcode,
                    unitPrice = entry.product.price,
                    costPrice = entry.product.costPrice,
                    quantity = entry.quantity,
                    subtotal = entry.subtotal
                )
            }
            transactionDao.insertTransactionItems(itemEntities)

            for (entry in cartItems) {
                if (entry.product.id > 0L) {
                    productDao.decrementStock(entry.product.id, entry.quantity, now)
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
                    productDao.incrementStock(item.productId, item.quantity, now)
                }
            }
        }
    }

    fun getTransactionsByDate(dateKey: String): Flow<List<TransactionWithItems>> =
        transactionDao.getTransactionsByDate(dateKey)

    suspend fun getTransactionsByDateOnce(dateKey: String): List<TransactionWithItems> =
        transactionDao.getTransactionsByDateOnce(dateKey)

    fun getDailySummary(dateKey: String): Flow<DailySummaryProjection> =
        transactionDao.getDailySummary(dateKey)

    fun getHourlySales(dateKey: String): Flow<List<HourlySalesProjection>> =
        transactionDao.getHourlySales(dateKey)

    fun getTopProductsByDate(dateKey: String): Flow<List<TopProductProjection>> =
        transactionDao.getTopProductsByDate(dateKey)

    fun getPaymentBreakdownByDate(dateKey: String): Flow<List<PaymentBreakdownProjection>> =
        transactionDao.getPaymentBreakdownByDate(dateKey)
}
