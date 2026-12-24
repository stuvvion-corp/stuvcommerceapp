package org.stuvvion.commerce.app.state

import org.stuvvion.commerce.app.commerce.Product
import org.stuvvion.commerce.app.commerce.ProductImage
import org.stuvvion.commerce.app.commerce.ProductOption
import org.stuvvion.commerce.app.commerce.ProductStatus
import org.stuvvion.commerce.app.commerce.SaveProduct
import org.stuvvion.commerce.app.commerce.SaveVariant
import org.stuvvion.commerce.app.commerce.moneyText
import org.stuvvion.commerce.app.commerce.parseMoney

/** Opción tal como se escribe: los valores, separados por comas. */
data class OptionDraft(val name: String = "", val values: String = "") {
    val list: List<String> get() = values.split(',').map { it.trim() }.filter { it.isNotEmpty() }.distinct()
}

data class VariantDraft(
    val values: List<String> = emptyList(), val sku: String = "", val price: String = "", val compareAt: String = "", val active: Boolean = true, val imageUrl: String? = null,
) { val title: String get() = values.joinToString(" / ") }

/** Ficha de un producto mientras se edita. */
data class ProductDraft(
    val name: String = "", val description: String = "", val brand: String = "", val currency: String = "USD", val status: ProductStatus = ProductStatus.DRAFT,
    val options: List<OptionDraft> = emptyList(), val variants: List<VariantDraft> = listOf(VariantDraft()), val images: List<ProductImage> = emptyList(), val categoryIds: Set<String> = emptySet(),
    val slug: String = "", val seoTitle: String = "", val seoDescription: String = "",
    /** null = el IVA general de la tienda. */
    val vatPercent: Int? = null,
) {
    /**
     * Cambia las opciones y vuelve a combinar sus valores. Cada variante conserva lo escrito si sigue existiendo, si solo cambió el nombre de un valor
     * o si se le añadió una opción; las nuevas empiezan con el precio de la primera.
     */
    fun withOptions(next: List<OptionDraft>): ProductDraft {
        val combinations = next.filter { it.list.isNotEmpty() }.fold(listOf(emptyList<String>())) { all, option -> all.flatMap { base -> option.list.map { base + it } } }
        if (combinations.size > MAX_VARIANTS) return copy(options = next)
        val exact = variants.associateBy { it.values }
        val free = variants.filterNot { it.values in combinations }.toMutableList()
        val renamed = combinations.size == variants.size
        val rows = combinations.mapIndexed { i, values ->
            exact[values] ?: run {
                val same = if (renamed) variants[i].takeIf { it in free } else free.firstOrNull { old -> old.values.zip(values).all { (a, b) -> a == b } }
                val from = same?.also { free -= it } ?: VariantDraft(price = variants.first().price, compareAt = variants.first().compareAt)
                from.copy(values = values, sku = if (from.sku.isBlank() || from.sku == suggestSku(name, from.values)) suggestSku(name, values) else from.sku)
            }
        }
        return copy(options = next, variants = rows)
    }

    fun withVariant(index: Int, change: (VariantDraft) -> VariantDraft) = copy(variants = variants.mapIndexed { i, v -> if (i == index) change(v) else v })

    /** Lo que se envía al servidor. [fail] recibe lo que falta por corregir. */
    inline fun toSave(fail: (String) -> Nothing): SaveProduct {
        if (name.isBlank()) fail("El nombre es obligatorio")
        if (options.any { it.name.isBlank() || it.list.isEmpty() }) fail("Cada opción necesita un nombre y al menos un valor")
        if (options.map { it.name.trim().lowercase() }.toSet().size != options.size) fail("Hay dos opciones con el mismo nombre")
        if (options.fold(1) { n, o -> n * o.list.size } > MAX_VARIANTS) fail("Un producto puede tener hasta $MAX_VARIANTS variantes")
        val rows = variants.map { v ->
            val where = if (v.values.isEmpty()) "" else " en ${v.title}"
            val price = parseMoney(v.price) ?: fail("Precio no válido$where (usa por ejemplo 12.50)")
            val before = if (v.compareAt.isBlank()) null else parseMoney(v.compareAt) ?: fail("Precio anterior no válido$where")
            if (before != null && before <= price) fail("El precio anterior debe ser mayor que el actual$where")
            SaveVariant(v.sku.trim().uppercase().ifEmpty { suggestSku(name, v.values) }, price, before, v.values, v.imageUrl, v.active)
        }
        if (rows.map { it.sku }.toSet().size != rows.size) fail("Hay dos variantes con el mismo SKU")
        if (images.any { !it.url.startsWith("https://") }) fail("La dirección de cada foto debe empezar por https://")
        return SaveProduct(
            name.trim(), currency.trim().uppercase(), rows, slug.trim().ifEmpty { null }, description.trim(), brand.trim().ifEmpty { null }, status,
            options.map { ProductOption(it.name.trim(), it.list) }, images, categoryIds.toList(), seoTitle.trim().ifEmpty { null }, seoDescription.trim().ifEmpty { null }, vatPercent,
        )
    }

    companion object {
        const val MAX_VARIANTS = 100
        const val MAX_OPTIONS = 3

        fun of(p: Product) = ProductDraft(
            p.name, p.description, p.brand.orEmpty(), p.currency, p.status, p.options.map { OptionDraft(it.name, it.values.joinToString(", ")) },
            p.variants.map { VariantDraft(it.optionValues, it.sku, moneyText(it.priceCents), it.compareAtCents?.let(::moneyText).orEmpty(), it.active, it.imageUrl) },
            p.images, p.categoryIds.toSet(), p.slug, p.seoTitle.orEmpty(), p.seoDescription.orEmpty(), p.vatPercent,
        )

        /** "Camiseta básica" + "Rojo", "M" → "CAMISETA-BASICA-ROJO-M". */
        fun suggestSku(name: String, values: List<String>): String = (listOf(name) + values).joinToString("-") { part ->
            part.lowercase().map { ACCENTS[it] ?: it }.joinToString("").uppercase().replace(Regex("[^A-Z0-9]+"), "-").trim('-')
        }.trim('-').take(64).trimEnd('-')

        private val ACCENTS = "áàâäéèêëíìîïóòôöúùûüñç".zip("aaaaeeeeiiiioooouuuunc").toMap()
    }
}
