package org.stuvvion.commerce.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import org.stuvvion.commerce.app.commerce.Category
import org.stuvvion.commerce.app.commerce.Product
import org.stuvvion.commerce.app.commerce.ProductStatus
import org.stuvvion.commerce.app.commerce.Stock
import org.stuvvion.commerce.app.commerce.categoryTree
import org.stuvvion.commerce.app.core.ApiResult
import org.stuvvion.commerce.app.state.CategoriesModel
import org.stuvvion.commerce.app.state.ProductsModel

private sealed interface Editing { data object New : Editing; data class Existing(val product: Product) : Editing }

@Composable
fun ProductsScreen(model: ProductsModel, categories: CategoriesModel, currency: String, canWrite: Boolean, compact: Boolean, scrollToTop: suspend () -> Unit) {
    var editing by remember { mutableStateOf<Editing?>(null) }
    var stockOf by remember { mutableStateOf<Product?>(null) }
    var showCategories by remember { mutableStateOf(false) }
    LaunchedEffect(editing) { scrollToTop() }
    when (val e = editing) {
        null -> Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            PageHeader("Productos", "Lo que vendes y cómo se ordena en tu tienda", compact) {
                if (canWrite && !showCategories) Button(onClick = { editing = Editing.New }) { Text("Nuevo producto") }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(!showCategories, { showCategories = false }, { Text("Productos") })
                FilterChip(showCategories, { showCategories = true }, { Text("Categorías") })
            }
            if (showCategories) Categories(categories, canWrite) else ProductList(model, canWrite, compact, { editing = Editing.Existing(it) }, { stockOf = it })
        }
        else -> ProductEditor(model, categories, (e as? Editing.Existing)?.product, currency, compact, onClose = { editing = null }) { saved ->
            editing = null
            // Un producto nuevo sale «agotado» hasta que tenga existencias.
            if (e == Editing.New) stockOf = saved
        }
    }
    stockOf?.let { p -> StockDialog(model, p) { stockOf = null } }
}

private val FILTERS = listOf(null to "Todos", ProductStatus.ACTIVE to "Publicados", ProductStatus.DRAFT to "Borradores", ProductStatus.ARCHIVED to "Archivados")

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProductList(model: ProductsModel, canWrite: Boolean, compact: Boolean, onEdit: (Product) -> Unit, onStock: (Product) -> Unit) {
    val st by model.state.collectAsStateWithLifecycle()
    val status by model.status.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var error by remember { mutableStateOf<String?>(null) }
    val actions: @Composable (Product) -> Unit = { p ->
        if (canWrite) Row {
            TextButton(onClick = { onEdit(p) }) { Text("Editar") }
            TextButton(onClick = { onStock(p) }) { Text("Existencias") }
            TextButton(onClick = { scope.launch { error = model.setStatus(p, if (p.status == ProductStatus.ACTIVE) ProductStatus.DRAFT else ProductStatus.ACTIVE) } }) { Text(if (p.status == ProductStatus.ACTIVE) "Ocultar" else "Publicar") }
        }
    }
    SearchField(st.query, model::search, "Buscar por nombre, marca o SKU", Modifier.fillMaxWidth())
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { FILTERS.forEach { (value, label) -> FilterChip(status == value, { model.filter(value) }, { Text(label) }) } }
    ErrorText(error)
    val filtered = st.query.isNotBlank() || status != null
    StateMessage(st.loading && st.items.isEmpty(), st.error, st.isEmpty, if (filtered) "Ningún producto coincide con lo que buscas." else "Aún no hay productos.") { model.refresh() }
    if (st.items.isNotEmpty()) AdaptiveTable(
        st.items,
        listOf(
            TableColumn("Producto", 3f) { p: Product ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) { Photo(p.images.firstOrNull()?.url, p.name); Column { CellText(p.name, bold = true); CellText(p.variantLabel(), muted = true) } }
            },
            TableColumn("Precio", 1.8f) { CellText(it.priceLabel()) },
            TableColumn("Estado", 1.2f) { ProductPill(it.status) },
            TableColumn("", 2.8f) { p -> actions(p) },
        ),
        compact, key = { it.id },
    ) { p ->
        Column {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Photo(p.images.firstOrNull()?.url, p.name, 48.dp)
                Column(Modifier.weight(1f)) { CellText(p.name, bold = true); CellText("${p.priceLabel()} · ${p.variantLabel()}", muted = true) }
                ProductPill(p.status)
            }
            actions(p)
        }
    }
    if (st.hasMore) OutlinedButton(onClick = model::loadMore, enabled = !st.loading) { Text(if (st.loading) "Cargando…" else "Ver más productos") }
}

@Composable
private fun ProductPill(status: ProductStatus) = when (status) {
    ProductStatus.ACTIVE -> StatusPill("Publicado", Tone.Success)
    ProductStatus.DRAFT -> StatusPill("Borrador", Tone.Neutral)
    ProductStatus.ARCHIVED -> StatusPill("Archivado", Tone.Neutral)
}

@Composable
private fun Categories(model: CategoriesModel, canWrite: Boolean) {
    val st by model.state.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf<Category?>(null) }
    var creatingIn by remember { mutableStateOf<String?>(null) }
    var creating by remember { mutableStateOf(false) }
    if (canWrite) OutlinedButton(onClick = { creatingIn = null; creating = true }) { Text("Nueva categoría") }
    StateMessage(st.loading && st.items.isEmpty(), st.error, st.isEmpty, "Las categorías ayudan a encontrar tus productos. Todavía no hay ninguna.") { model.refresh() }
    if (st.items.isNotEmpty()) Panel(Modifier.fillMaxWidth()) {
        categoryTree(st.items).forEachIndexed { i, (c, level) ->
            if (i > 0) HorizontalDivider(color = Brand.Border)
            Row(Modifier.fillMaxWidth().padding(start = 16.dp + 24.dp * level, end = 8.dp).heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) { CellText(c.name, bold = level == 0) }
                if (canWrite) {
                    TextButton(onClick = { creatingIn = c.id; creating = true }) { Text("Añadir dentro") }
                    TextButton(onClick = { editing = c }) { Text("Editar") }
                }
            }
        }
    }
    if (creating) CategoryDialog(model, null, creatingIn, st.items) { creating = false }
    editing?.let { c -> CategoryDialog(model, c, c.parentId, st.items) { editing = null } }
}

@Composable
private fun CategoryDialog(model: CategoriesModel, category: Category?, parentId: String?, all: List<Category>, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf(category?.name.orEmpty()) }
    var parent by remember { mutableStateOf(parentId) }
    // Una categoría no puede ir dentro de sí misma ni de las que cuelgan de ella.
    val below = remember(all) {
        buildSet<String> {
            fun include(id: String) { add(id); all.filter { it.parentId == id }.forEach { include(it.id) } }
            category?.let { include(it.id) }
        }
    }
    WriteDialog(
        if (category == null) "Nueva categoría" else "Editar categoría", onDismiss, onSubmit = { model.save(category, name, parent) },
        danger = category?.let { c -> DangerAction("Borrar categoría", "¿Borrar «${c.name}»?", "Sus productos se conservan, pero dejan de estar en esta categoría.") { model.delete(c) } },
    ) {
        Input(name, { name = it }, "Nombre")
        Choice("Dentro de", listOf<Pair<String?, String>>(null to "Ninguna (principal)") + categoryTree(all).filter { it.first.id !in below }.map { (c, level) -> c.id to "    ".repeat(level) + c.name }, parent) { parent = it }
    }
}

@Composable
fun StockDialog(model: ProductsModel, product: Product, onDismiss: () -> Unit) {
    var stock by remember { mutableStateOf<List<Stock>?>(null) }
    val units = remember { mutableStateMapOf<String, String>() }
    var failure by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(product.id) {
        when (val r = model.stock(product)) {
            is ApiResult.Ok -> { r.value.forEach { units[it.sku] = it.onHand.toString() }; stock = r.value }
            is ApiResult.Failure -> failure = r.error.userMessage()
        }
    }
    WriteDialog("Existencias de ${product.name}", onDismiss, enabled = stock != null, onSubmit = {
        val before = stock.orEmpty().associate { it.sku to it.onHand.toString() }
        model.setStock(units.filter { (sku, v) -> v != before[sku] })
    }) {
        ErrorText(failure)
        if (stock == null && failure == null) Text("Consultando existencias…", color = Brand.Muted, fontSize = 13.sp)
        stock?.forEach { s ->
            val title = product.variants.first { it.sku == s.sku }.title.ifEmpty { s.sku }
            Input(units[s.sku].orEmpty(), { units[s.sku] = it }, "$title: unidades en total", keyboard = KeyboardType.Number,
                help = "${s.available} disponibles" + if (s.reserved > 0) " · ${s.reserved} reservadas en compras en curso" else "")
        }
    }
}
