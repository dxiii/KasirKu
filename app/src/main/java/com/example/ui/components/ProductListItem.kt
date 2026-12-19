package com.example.ui.components

import androidx.compose.runtime.Immutable
import com.example.data.local.ProductEntity
import com.example.util.FormatUtils

/**
 * Precomputed, immutable presentation model for product cards in Kasir and Katalog lists.
 * Formatting price, stock text, and lowercase search strings off the main thread prevents
 * allocations and recomputation spikes during 120 Hz scrolling across thousands of items.
 */
@Immutable
data class ProductListItem(
    val entity: ProductEntity,
    val id: Long,
    val name: String,
    val barcode: String,
    val category: String,
    val priceText: String,
    val stockText: String,
    val isOutOfStock: Boolean,
    val isLowStock: Boolean,
    val hasWholesale: Boolean,
    val wholesaleBadge: String,
    val nameLower: String,
    val barcodeLower: String,
    val categoryLower: String
)

fun ProductEntity.toListItem(): ProductListItem {
    val hasWh = wholesalePrice > 0L && wholesaleMinQty > 0
    return ProductListItem(
        entity = this,
        id = id,
        name = name,
        barcode = barcode,
        category = category,
        priceText = FormatUtils.formatRupiah(price),
        stockText = "Stok: $stock $unit",
        isOutOfStock = stock <= 0,
        isLowStock = stock <= 5,
        hasWholesale = hasWh,
        wholesaleBadge = if (hasWh) "Grosir ≥$wholesaleMinQty" else "",
        nameLower = name.lowercase(),
        barcodeLower = barcode.lowercase(),
        categoryLower = category.lowercase()
    )
}
