package org.stuvvion.commerce.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import org.stuvvion.commerce.app.commerce.Order
import org.stuvvion.commerce.app.commerce.Product
import org.stuvvion.commerce.app.commerce.Store
import org.stuvvion.commerce.app.commerce.formatMoney
import org.stuvvion.commerce.app.core.localTime
import org.stuvvion.commerce.app.state.OrdersModel
import org.stuvvion.commerce.app.state.ProductsModel
import org.stuvvion.commerce.app.state.StoresModel
import org.stuvvion.commerce.app.state.summarize

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OverviewScreen(orders: OrdersModel, stores: StoresModel, products: ProductsModel, compact: Boolean) {
    val o by orders.state.collectAsStateWithLifecycle()
    val s by stores.state.collectAsStateWithLifecycle()
    val p by products.state.collectAsStateWithLifecycle()
    val sum = summarize(o.items)
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        PageHeader("Resumen", "Últimos ${o.items.size} pedidos de tu organización", compact)
        val cards = listOf(
            "Ventas confirmadas" to (sum.currency?.let { formatMoney(sum.revenueCents, it) } ?: "—"),
            "Ticket promedio" to (sum.currency?.let { formatMoney(sum.averageCents, it) } ?: "—"),
            "Pedidos" to "${sum.confirmed} / ${sum.orders}",
            "Tiendas activas" to "${s.items.count { it.active }}",
            "Productos publicados" to "${p.items.count { it.active }}",
        )
        // Rejilla fluida: 1 columna en móvil, 2–3 en tableta, 5 en escritorio.
        FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp), maxItemsInEachRow = if (compact) 2 else 5) {
            cards.forEach { (label, value) ->
                Panel(Modifier.weight(1f).widthIn(min = 150.dp)) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(label, color = Brand.Muted, fontSize = 13.sp)
                        Text(value, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
        StateMessage(o.loading && o.items.isEmpty(), o.error, false, "", orders::refresh)
        if (o.items.isNotEmpty()) {
            Text("Pedidos recientes", fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
            OrdersTable(o.items.take(8), compact)
        }
    }
}

@Composable
fun StoresScreen(model: StoresModel, canWrite: Boolean, compact: Boolean) {
    val st by model.state.collectAsStateWithLifecycle()
    var creating by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        PageHeader("Tiendas", "Cada tienda tiene su propia moneda, idioma y zona horaria", compact) {
            if (canWrite) Button(onClick = { creating = true }) { Text("Nueva tienda") }
        }
        SearchField(st.query, model::search, "Buscar por nombre o código", Modifier.fillMaxWidth())
        StateMessage(st.loading && st.items.isEmpty(), st.error, st.isEmpty, "Todavía no tienes tiendas. Crea la primera para empezar a vender.", model::refresh)
        val items = model.visible(st)
        if (items.isNotEmpty()) AdaptiveTable(
            items,
            listOf(
                TableColumn("Tienda", 3f) { s: Store -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) { Avatar(s.name); Column { CellText(s.name, bold = true); CellText(s.code, muted = true) } } },
                TableColumn("Moneda", 1f) { CellText(it.defaultCurrency) },
                TableColumn("Idioma", 1f) { CellText(it.defaultLocale) },
                TableColumn("Zona horaria", 2f) { CellText(it.timezone, muted = true) },
                TableColumn("Estado", 1.4f) { StatusPill(if (it.active) "Activa" else "Inactiva", if (it.active) Tone.Success else Tone.Neutral) },
                TableColumn("", 1.4f) { s -> if (canWrite) TextButton(onClick = { scope.launch { model.setActive(s, !s.active) } }) { Text(if (s.active) "Desactivar" else "Activar") } },
            ),
            compact, key = { it.id },
        ) { s ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Avatar(s.name, 40.dp)
                Column(Modifier.weight(1f)) {
                    CellText(s.name, bold = true)
                    CellText("${s.code} · ${s.defaultCurrency} · ${s.defaultLocale}", muted = true)
                }
                Column(horizontalAlignment = Alignment.End) {
                    StatusPill(if (s.active) "Activa" else "Inactiva", if (s.active) Tone.Success else Tone.Neutral)
                    if (canWrite) TextButton(onClick = { scope.launch { model.setActive(s, !s.active) } }) { Text(if (s.active) "Desactivar" else "Activar") }
                }
            }
        }
    }
    if (creating) FormDialog(
        title = "Nueva tienda",
        fields = listOf(Field("Código (ej. tienda-quito)"), Field("Nombre"), Field("Moneda", "USD"), Field("Idioma", "es-EC"), Field("Zona horaria", "America/Guayaquil")),
        onDismiss = { creating = false },
    ) { v -> model.create(v[0], v[1], v[2], v[3], v[4]) }
}

@Composable
fun ProductsScreen(model: ProductsModel, canWrite: Boolean, compact: Boolean) {
    val st by model.state.collectAsStateWithLifecycle()
    var creating by remember { mutableStateOf(false) }
    var stockOf by remember { mutableStateOf<Product?>(null) }
    val scope = rememberCoroutineScope()
    val actions: @Composable (Product) -> Unit = { p ->
        if (canWrite) Row {
            TextButton(onClick = { stockOf = p }) { Text("Existencias") }
            TextButton(onClick = { scope.launch { model.setActive(p, !p.active) } }) { Text(if (p.active) "Ocultar" else "Publicar") }
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        PageHeader("Productos", "${st.items.size} productos en el catálogo", compact) {
            if (canWrite) Button(onClick = { creating = true }) { Text("Nuevo producto") }
        }
        SearchField(st.query, model::search, "Buscar por nombre o SKU", Modifier.fillMaxWidth())
        StateMessage(st.loading && st.items.isEmpty(), st.error, st.isEmpty, "Aún no hay productos.", model::refresh)
        val items = model.visible(st)
        if (items.isNotEmpty()) AdaptiveTable(
            items,
            listOf(
                TableColumn("Producto", 3f) { p: Product -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) { Avatar(p.name); CellText(p.name, bold = true) } },
                TableColumn("SKU", 1.6f) { CellText(it.sku, muted = true) },
                TableColumn("Precio", 1.6f) { CellText(formatMoney(it.priceCents, it.currency)) },
                TableColumn("Estado", 1.4f) { StatusPill(if (it.active) "Publicado" else "Oculto", if (it.active) Tone.Success else Tone.Neutral) },
                TableColumn("", 2.6f) { p -> actions(p) },
            ),
            compact, key = { it.sku },
        ) { p ->
            Column {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Avatar(p.name, 40.dp)
                    Column(Modifier.weight(1f)) { CellText(p.name, bold = true); CellText("${p.sku} · ${formatMoney(p.priceCents, p.currency)}", muted = true) }
                    StatusPill(if (p.active) "Publicado" else "Oculto", if (p.active) Tone.Success else Tone.Neutral)
                }
                actions(p)
            }
        }
    }
    stockOf?.let { p -> StockDialog(model, p) { stockOf = null } }
    if (creating) FormDialog(
        title = "Nuevo producto",
        fields = listOf(Field("SKU"), Field("Nombre"), Field("Precio (ej. 12.50)"), Field("Moneda", "USD")),
        onDismiss = { creating = false },
    ) { v -> model.create(v[0], v[1], v[2], v[3]) }
}

@Composable
fun OrdersScreen(model: OrdersModel, compact: Boolean) {
    val st by model.state.collectAsStateWithLifecycle()
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        PageHeader("Pedidos", "Pedidos con precios congelados al momento de la compra", compact)
        SearchField(st.query, model::search, "Buscar por correo, estado o número", Modifier.fillMaxWidth())
        StateMessage(st.loading && st.items.isEmpty(), st.error, st.isEmpty, "Todavía no hay pedidos.", model::refresh)
        val items = model.visible(st)
        if (items.isNotEmpty()) OrdersTable(items, compact)
    }
}

@Composable
private fun OrdersTable(items: List<Order>, compact: Boolean) {
    var opened by remember { mutableStateOf<Order?>(null) }
    opened?.let { OrderDialog(it) { opened = null } }
    AdaptiveTable(
        items,
        listOf(
            TableColumn("Pedido", 1.4f) { o: Order -> CellText("#" + o.id.take(8), bold = true) },
            TableColumn("Cliente", 3f) { o -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) { Avatar(o.customerEmail); CellText(o.customerEmail) } },
            TableColumn("Fecha", 2f) { CellText(localTime(it.createdAt), muted = true) },
            TableColumn("Total", 1.6f) { CellText(formatMoney(it.totalCents, it.currency), bold = true) },
            TableColumn("Estado", 1.4f) { OrderStatus(it.status) },
            TableColumn("", 1f) { o -> TextButton(onClick = { opened = o }) { Text("Ver") } },
        ),
        compact, key = { it.id },
    ) { o ->
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Avatar(o.customerEmail, 40.dp)
            Column(Modifier.weight(1f)) { CellText(o.customerEmail, bold = true); CellText("#${o.id.take(8)} · ${formatMoney(o.totalCents, o.currency)}", muted = true) }
            Column(horizontalAlignment = Alignment.End) { OrderStatus(o.status); TextButton(onClick = { opened = o }) { Text("Ver") } }
        }
    }
}

@Composable
internal fun OrderStatus(status: String) = when (status) {
    "CONFIRMED" -> StatusPill("Confirmado", Tone.Success)
    "CANCELLED" -> StatusPill("Cancelado", Tone.Danger)
    else -> StatusPill("Pendiente", Tone.Accent)
}

class Field(val label: String, val initial: String = "")

/** Formulario genérico: muestra el error del servidor dentro del diálogo y solo se cierra al guardar con éxito. */
@Composable
fun FormDialog(title: String, fields: List<Field>, onDismiss: () -> Unit, onSubmit: suspend (List<String>) -> String?) {
    val values = remember { fields.map { mutableStateOf(it.initial) } }
    var error by remember { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    AlertDialog(
        onDismissRequest = { if (!saving) onDismiss() },
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                fields.forEachIndexed { i, f -> OutlinedTextField(values[i].value, { values[i].value = it }, label = { Text(f.label) }, singleLine = true, modifier = Modifier.fillMaxWidth()) }
                error?.let { Text(it, color = Brand.Danger, fontSize = 13.sp) }
            }
        },
        confirmButton = {
            Button(enabled = !saving, onClick = {
                saving = true
                scope.launch { error = onSubmit(values.map { it.value }); saving = false; if (error == null) onDismiss() }
            }) { Text(if (saving) "Guardando…" else "Guardar") }
        },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !saving) { Text("Cancelar") } },
    )
}
