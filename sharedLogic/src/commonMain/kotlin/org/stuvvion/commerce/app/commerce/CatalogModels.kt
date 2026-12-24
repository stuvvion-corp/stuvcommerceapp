package org.stuvvion.commerce.app.commerce

import kotlinx.serialization.Serializable

@Serializable
enum class ProductStatus { DRAFT, ACTIVE, ARCHIVED }

@Serializable
data class ProductOption(val name: String, val values: List<String>)

@Serializable
data class ProductImage(val url: String, val alt: String? = null)

@Serializable
data class Variant(
    val sku: String, val title: String = "", val priceCents: Long, val compareAtCents: Long? = null, val optionValues: List<String> = emptyList(),
    val imageUrl: String? = null, val active: Boolean = true,
)

@Serializable
data class Product(
    val id: String, val slug: String, val name: String, val description: String = "", val brand: String? = null, val status: ProductStatus, val currency: String,
    val options: List<ProductOption> = emptyList(), val variants: List<Variant>, val images: List<ProductImage> = emptyList(), val categoryIds: List<String> = emptyList(),
    val seoTitle: String? = null, val seoDescription: String? = null, val vatPercent: Int? = null,
) {
    /** "USD 12.50", o el rango si sus variantes cuestan distinto. */
    fun priceLabel(): String {
        val low = variants.minOf { it.priceCents }
        val high = variants.maxOf { it.priceCents }
        return if (low == high) formatMoney(low, currency) else "${formatMoney(low, currency)} – ${moneyText(high)}"
    }
    fun variantLabel(): String = if (variants.size == 1) variants.first().sku else "${variants.size} variantes"
}

@Serializable
data class ProductPage(val items: List<Product>, val nextPage: Int? = null)

/** La ficha entera: lo que no va, se borra. */
@Serializable
data class SaveProduct(
    val name: String, val currency: String, val variants: List<SaveVariant>, val slug: String? = null, val description: String, val brand: String? = null, val status: ProductStatus,
    val options: List<ProductOption>, val images: List<ProductImage>, val categoryIds: List<String>, val seoTitle: String? = null, val seoDescription: String? = null, val vatPercent: Int? = null,
)

@Serializable
data class SaveVariant(
    val sku: String, val priceCents: Long, val compareAtCents: Long? = null, val optionValues: List<String>, val imageUrl: String? = null, val active: Boolean,
)

@Serializable
data class SetProductStatus(val status: ProductStatus)

@Serializable
data class Stock(val sku: String, val onHand: Long, val reserved: Long, val available: Long)

@Serializable
data class SetStock(val onHand: Long)

@Serializable
data class Category(val id: String, val parentId: String? = null, val slug: String, val name: String, val description: String = "", val imageUrl: String? = null, val position: Int = 0)

@Serializable
data class SaveCategory(val name: String, val slug: String? = null, val parentId: String? = null, val description: String = "", val imageUrl: String? = null, val position: Int = 0)

/** Las categorías en el orden en que se leen, cada una con su nivel (0 = principal). */
fun categoryTree(categories: List<Category>): List<Pair<Category, Int>> {
    val children = categories.groupBy { it.parentId }
    fun below(parent: String?, level: Int): List<Pair<Category, Int>> =
        children[parent].orEmpty().sortedWith(compareBy({ it.position }, { it.name.lowercase() })).flatMap { listOf(it to level) + below(it.id, level + 1) }
    return below(null, 0)
}

@Serializable
data class UploadedPhoto(val url: String)
