package org.stuvvion.commerce.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import org.stuvvion.commerce.app.commerce.Product
import org.stuvvion.commerce.app.commerce.ProductImage
import org.stuvvion.commerce.app.commerce.ProductStatus
import org.stuvvion.commerce.app.commerce.categoryTree
import org.stuvvion.commerce.app.state.CategoriesModel
import org.stuvvion.commerce.app.state.OptionDraft
import org.stuvvion.commerce.app.state.ProductDraft
import org.stuvvion.commerce.app.state.ProductsModel
import org.stuvvion.commerce.app.state.VariantDraft

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProductEditor(model: ProductsModel, categories: CategoriesModel, product: Product?, currency: String, compact: Boolean, onClose: () -> Unit, onSaved: (Product) -> Unit) {
    val initial = remember { product?.let(ProductDraft::of) ?: ProductDraft(currency = currency, status = ProductStatus.ACTIVE) }
    var draft by remember { mutableStateOf(initial) }
    var error by remember { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }
    var leaving by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val tree by categories.state.collectAsStateWithLifecycle()
    fun close() { if (draft == initial) onClose() else leaving = true }
    val buttons: @Composable RowScope.() -> Unit = {
        OutlinedButton(onClick = ::close, enabled = !saving) { Text("Cancelar") }
        Button(enabled = !saving, onClick = {
            saving = true
            scope.launch { var saved: Product? = null; error = model.save(product, draft) { saved = it }; saving = false; saved?.let(onSaved) }
        }) { Text(if (saving) "Guardando…" else "Guardar") }
    }

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        PageHeader(if (product == null) "Nuevo producto" else product.name, null, compact, buttons)
        FormSection("Información") {
            Input(draft.name, { draft = draft.copy(name = it) }, "Nombre")
            Input(draft.description, { draft = draft.copy(description = it) }, "Descripción", lines = 4)
            FieldRow(compact, { m -> Input(draft.brand, { draft = draft.copy(brand = it) }, "Marca", m) }, { m -> Input(draft.currency, { draft = draft.copy(currency = it) }, "Moneda", m) })
            Choice("Estado", listOf(ProductStatus.ACTIVE to "Publicado: se ve en la tienda", ProductStatus.DRAFT to "Borrador: solo lo ves tú", ProductStatus.ARCHIVED to "Archivado: ya no lo vendes"), draft.status) { draft = draft.copy(status = it) }
            Choice("IVA", listOf(null to "El general de la tienda", 15 to "15 %", 5 to "5 %", 0 to "0 %"), draft.vatPercent) { draft = draft.copy(vatPercent = it) }
        }
        FormSection("Fotos", "La primera es la portada. Súbelas desde este dispositivo o pega su dirección https.") {
            Photos(draft.images, draft.name, { draft = draft.copy(images = it) }, model::uploadPhoto, { url -> draft = draft.copy(images = draft.images + ProductImage(url)) })
        }
        FormSection("Opciones", "Si se vende en varias tallas, colores o tamaños, escribe los valores separados por comas.") {
            draft.options.forEachIndexed { i, o ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    fun change(next: OptionDraft) { draft = draft.withOptions(draft.options.mapIndexed { j, old -> if (j == i) next else old }) }
                    Box(Modifier.weight(1f)) { FieldRow(compact, { m -> Input(o.name, { change(o.copy(name = it)) }, "Opción (ej. Talla)", m) }, { m -> Input(o.values, { change(o.copy(values = it)) }, "Valores (ej. S, M, L)", m) }) }
                    TextButton(onClick = { draft = draft.withOptions(draft.options.filterIndexed { j, _ -> j != i }) }) { Text("Quitar", color = Brand.Danger) }
                }
            }
            if (draft.options.size < ProductDraft.MAX_OPTIONS) OutlinedButton(onClick = { draft = draft.copy(options = draft.options + OptionDraft()) }) { Text("Añadir opción") }
        }
        FormSection(if (draft.variants.size == 1) "Precio" else "Variantes (${draft.variants.size})", "Si dejas el SKU vacío se crea a partir del nombre. El precio anterior se muestra tachado.") {
            draft.variants.forEachIndexed { i, v ->
                if (i > 0) HorizontalDivider(color = Brand.Border)
                VariantFields(v, compact) { change -> draft = draft.withVariant(i, change) }
            }
        }
        if (tree.items.isNotEmpty()) FormSection("Categorías") {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                categoryTree(tree.items).forEach { (c, _) ->
                    val chosen = c.id in draft.categoryIds
                    FilterChip(chosen, { draft = draft.copy(categoryIds = if (chosen) draft.categoryIds - c.id else draft.categoryIds + c.id) }, { Text(c.name) })
                }
            }
        }
        FormSection("Buscadores", "Cómo aparece en Google. Si lo dejas vacío se usan el nombre y la descripción.") {
            Input(draft.slug, { draft = draft.copy(slug = it) }, "Dirección (ej. camiseta-basica)")
            Input(draft.seoTitle, { draft = draft.copy(seoTitle = it) }, "Título")
            Input(draft.seoDescription, { draft = draft.copy(seoDescription = it) }, "Descripción", lines = 2)
        }
        ErrorText(error)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), content = buttons)
    }
    if (leaving) AlertDialog(modifier = Modifier.wideDialog(), properties = WideDialogProperties, 
        onDismissRequest = { leaving = false },
        title = { Text("¿Salir sin guardar?") },
        text = { Text("Se perderán los cambios de este producto.") },
        confirmButton = { Button(onClick = onClose) { Text("Salir sin guardar") } },
        dismissButton = { TextButton(onClick = { leaving = false }) { Text("Seguir editando") } },
    )
}

@Composable
private fun VariantFields(v: VariantDraft, compact: Boolean, change: ((VariantDraft) -> VariantDraft) -> Unit) {
    if (v.values.isNotEmpty()) Row(verticalAlignment = Alignment.CenterVertically) {
        Text(v.title, Modifier.weight(1f), fontWeight = FontWeight.Medium)
        Text(if (v.active) "A la venta" else "No se vende", color = Brand.Muted, fontSize = 13.sp, modifier = Modifier.padding(end = 8.dp))
        Switch(v.active, { on -> change { it.copy(active = on) } })
    }
    FieldRow(
        compact,
        { m -> Input(v.price, { t -> change { it.copy(price = t) } }, "Precio", m, keyboard = KeyboardType.Decimal) },
        { m -> Input(v.compareAt, { t -> change { it.copy(compareAt = t) } }, "Precio anterior", m, keyboard = KeyboardType.Decimal) },
        { m -> Input(v.sku, { t -> change { it.copy(sku = t) } }, "SKU", m) },
    )
}

@Composable
private fun Photos(
    images: List<ProductImage>, name: String, onChange: (List<ProductImage>) -> Unit,
    upload: suspend (ByteArray) -> Pair<String?, String?>, onUploaded: (String) -> Unit,
) {
    var uploading by remember { mutableStateOf(0) }
    var problem by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val pick = rememberPhotoPicker { photos ->
        problem = null
        uploading = photos.size
        scope.launch {
            // Una a una: se conserva el orden elegido y la portada es la primera.
            for (bytes in photos) {
                if (bytes.size > MAX_PHOTO_BYTES) problem = "Una foto pesa más de 5 MB. Redúcela y vuelve a intentarlo."
                else upload(bytes).let { (url, error) -> url?.let(onUploaded); error?.let { problem = it } }
                uploading--
            }
        }
    }
    images.forEachIndexed { i, image ->
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Photo(image.url, name, 64.dp)
            Column(Modifier.weight(1f)) {
                Input(image.alt.orEmpty(), { alt -> onChange(images.mapIndexed { j, old -> if (j == i) old.copy(alt = alt.ifEmpty { null }) else old }) }, "Qué se ve en la foto")
                Row {
                    if (i > 0) TextButton(onClick = { onChange(listOf(image) + images.filterIndexed { j, _ -> j != i }) }) { Text("Usar de portada") }
                    TextButton(onClick = { onChange(images.filterIndexed { j, _ -> j != i }) }) { Text("Quitar", color = Brand.Danger) }
                }
            }
        }
    }
    Button(onClick = pick, enabled = uploading == 0) { Text(if (uploading == 0) "Subir fotos" else "Subiendo ($uploading)…") }
    ErrorText(problem)
    var url by remember { mutableStateOf("") }
    val clean = url.trim()
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Input(url, { url = it }, "Dirección de la foto (https://…)", Modifier.weight(1f))
        OutlinedButton(enabled = clean.startsWith("https://") && images.none { it.url == clean }, onClick = { onChange(images + ProductImage(clean)); url = "" }) { Text("Añadir") }
    }
}
