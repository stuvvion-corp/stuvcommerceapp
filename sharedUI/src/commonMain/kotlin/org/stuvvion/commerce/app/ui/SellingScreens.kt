package org.stuvvion.commerce.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.stuvvion.commerce.app.commerce.Discount
import org.stuvvion.commerce.app.commerce.DiscountKind
import org.stuvvion.commerce.app.commerce.ShippingRate
import org.stuvvion.commerce.app.commerce.Store
import org.stuvvion.commerce.app.commerce.StoreKey
import org.stuvvion.commerce.app.commerce.formatMoney
import org.stuvvion.commerce.app.core.localTime
import org.stuvvion.commerce.app.state.DiscountDraft
import org.stuvvion.commerce.app.state.DiscountState
import org.stuvvion.commerce.app.state.DiscountsModel
import org.stuvvion.commerce.app.state.InvoicingModel
import org.stuvvion.commerce.app.state.MailModel
import org.stuvvion.commerce.app.state.ShippingModel
import org.stuvvion.commerce.app.state.ShippingRateDraft
import org.stuvvion.commerce.app.state.StoreKeysModel
import org.stuvvion.commerce.app.state.stateAt
import org.stuvvion.commerce.app.state.valueLabel

@Composable
fun ShippingScreen(model: ShippingModel, currency: String, canWrite: Boolean, compact: Boolean) {
    val st by model.state.collectAsStateWithLifecycle()
    var creating by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<ShippingRate?>(null) }
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        PageHeader("Envíos", "Cuánto cuesta enviar y a dónde", compact) { if (canWrite) Button(onClick = { creating = true }) { Text("Nueva forma de envío") } }
        StateMessage(st.loading && st.items.isEmpty(), st.error, st.isEmpty, "Todavía no cobras el envío: tus compradores pagan solo los productos. Añade una forma de envío para cobrarlo.") { model.refresh() }
        if (st.items.isNotEmpty()) AdaptiveTable(
            st.items,
            listOf(
                TableColumn("Forma de envío", 2.4f) { r: ShippingRate -> Column { CellText(r.name, bold = true); CellText(r.places(), muted = true) } },
                TableColumn("Precio", 1.4f) { CellText(formatMoney(it.priceCents, it.currency)) },
                TableColumn("Gratis desde", 1.4f) { r -> CellText(r.freeFromCents?.let { formatMoney(it, r.currency) } ?: "—", muted = true) },
                TableColumn("Entrega", 1.2f) { CellText(it.days() ?: "—", muted = true) },
                TableColumn("Estado", 1.2f) { ActivePill(it.active) },
                TableColumn("", 1f) { r -> if (canWrite) TextButton(onClick = { editing = r }) { Text("Editar") } },
            ),
            compact, key = { it.id },
        ) { r ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    CellText(r.name, bold = true)
                    CellText(listOfNotNull(formatMoney(r.priceCents, r.currency), r.days()).joinToString(" · "))
                    CellText(r.places(), muted = true)
                    r.freeFromCents?.let { CellText("Gratis desde ${formatMoney(it, r.currency)}", muted = true) }
                }
                Column(horizontalAlignment = Alignment.End) { ActivePill(r.active); if (canWrite) TextButton(onClick = { editing = r }) { Text("Editar") } }
            }
        }
    }
    if (creating) ShippingDialog(model, null, ShippingRateDraft(currency = currency)) { creating = false }
    editing?.let { r -> ShippingDialog(model, r, ShippingRateDraft.of(r)) { editing = null } }
}

private fun ShippingRate.places() = when {
    cities.isNotEmpty() -> cities.joinToString { it.replaceFirstChar(Char::uppercase) } + " (${countries.joinToString()})"
    countries.isNotEmpty() -> countries.joinToString()
    else -> "Todos los países"
}
private fun ShippingRate.days(): String? = when {
    minDays == null -> null
    maxDays == null || maxDays == minDays -> if (minDays == 1) "1 día" else "$minDays días"
    else -> "$minDays a $maxDays días"
}

@Composable
private fun ActivePill(active: Boolean) = StatusPill(if (active) "Activo" else "Inactivo", if (active) Tone.Success else Tone.Neutral)

@Composable
private fun ShippingDialog(model: ShippingModel, rate: ShippingRate?, initial: ShippingRateDraft, onDismiss: () -> Unit) {
    var d by remember { mutableStateOf(initial) }
    WriteDialog(if (rate == null) "Nueva forma de envío" else "Editar forma de envío", onDismiss, onSubmit = { model.save(rate, d) }) {
        Input(d.name, { d = d.copy(name = it) }, "Nombre (ej. A domicilio en Quito)")
        FieldRow(false, { m -> Input(d.price, { d = d.copy(price = it) }, "Precio", m, KeyboardType.Decimal) }, { m -> Input(d.currency, { d = d.copy(currency = it) }, "Moneda", m) })
        Input(d.freeFrom, { d = d.copy(freeFrom = it) }, "Gratis en compras desde", keyboard = KeyboardType.Decimal, help = "Vacío: siempre se cobra")
        Input(d.countries, { d = d.copy(countries = it) }, "Países", help = "Códigos de dos letras separados por comas. Vacío: todos")
        Input(d.cities, { d = d.copy(cities = it) }, "Ciudades", help = "Separadas por comas. Vacío: todo el país")
        FieldRow(false, { m -> Input(d.minDays, { d = d.copy(minDays = it) }, "Días mínimo", m, KeyboardType.Number) }, { m -> Input(d.maxDays, { d = d.copy(maxDays = it) }, "Días máximo", m, KeyboardType.Number) })
        Toggle("Activo", if (d.active) "Se ofrece al pagar" else "No se ofrece", d.active) { d = d.copy(active = it) }
    }
}

@Composable
fun DiscountsScreen(model: DiscountsModel, currency: String, canWrite: Boolean, compact: Boolean) {
    val st by model.state.collectAsStateWithLifecycle()
    var creating by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Discount?>(null) }
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        PageHeader("Descuentos", "Códigos que tus compradores escriben al pagar", compact) { if (canWrite) Button(onClick = { creating = true }) { Text("Nuevo descuento") } }
        SearchField(st.query, model::search, "Buscar por código", Modifier.fillMaxWidth())
        StateMessage(st.loading && st.items.isEmpty(), st.error, st.isEmpty, "Todavía no tienes códigos de descuento.") { model.refresh() }
        val items = model.visible(st)
        if (items.isNotEmpty()) AdaptiveTable(
            items,
            listOf(
                TableColumn("Código", 2f) { d: Discount -> CellText(d.code, bold = true) },
                TableColumn("Descuento", 1.6f) { CellText(it.valueLabel()) },
                TableColumn("Usos", 1f) { CellText(it.uses(), muted = true) },
                TableColumn("Termina", 1.4f) { CellText(DiscountDraft.of(it).until.ifEmpty { "Sin fecha" }, muted = true) },
                TableColumn("Estado", 1.4f) { DiscountPill(it) },
                TableColumn("", 1f) { d -> if (canWrite) TextButton(onClick = { editing = d }) { Text("Editar") } },
            ),
            compact, key = { it.id },
        ) { d ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { CellText(d.code, bold = true); CellText("${d.valueLabel()} · ${d.uses()} usos", muted = true) }
                Column(horizontalAlignment = Alignment.End) { DiscountPill(d); if (canWrite) TextButton(onClick = { editing = d }) { Text("Editar") } }
            }
        }
    }
    if (creating) DiscountDialog(model, null, DiscountDraft(currency = currency)) { creating = false }
    editing?.let { d -> DiscountDialog(model, d, DiscountDraft.of(d)) { editing = null } }
}

private fun Discount.uses() = if (usageLimit == null) "$used" else "$used de $usageLimit"

@Composable
private fun DiscountPill(d: Discount) = when (d.stateAt()) {
    DiscountState.ACTIVE -> StatusPill("Activo", Tone.Success)
    DiscountState.SCHEDULED -> StatusPill("Programado", Tone.Accent)
    DiscountState.EXPIRED -> StatusPill("Vencido", Tone.Neutral)
    DiscountState.USED_UP -> StatusPill("Agotado", Tone.Neutral)
    DiscountState.OFF -> StatusPill("Inactivo", Tone.Neutral)
}

@Composable
private fun DiscountDialog(model: DiscountsModel, discount: Discount?, initial: DiscountDraft, onDismiss: () -> Unit) {
    var d by remember { mutableStateOf(initial) }
    WriteDialog(if (discount == null) "Nuevo descuento" else "Editar descuento", onDismiss, onSubmit = { model.save(discount, d) }) {
        Input(d.code, { d = d.copy(code = it) }, "Código (ej. NAVIDAD10)")
        Choice("Tipo", listOf(DiscountKind.PERCENT to "Porcentaje", DiscountKind.FIXED to "Importe fijo", DiscountKind.FREE_SHIPPING to "Envío gratis"), d.kind) { d = d.copy(kind = it, value = "") }
        if (d.kind == DiscountKind.PERCENT) Input(d.value, { d = d.copy(value = it) }, "Porcentaje", keyboard = KeyboardType.Number)
        if (d.kind == DiscountKind.FIXED) Input(d.value, { d = d.copy(value = it) }, "Importe en ${d.currency}", keyboard = KeyboardType.Decimal)
        Input(d.minimum, { d = d.copy(minimum = it) }, "Compra mínima en ${d.currency}", keyboard = KeyboardType.Decimal, help = "Vacío: sin mínimo")
        Input(d.usageLimit, { d = d.copy(usageLimit = it) }, "Usos en total", keyboard = KeyboardType.Number, help = "Vacío: sin límite")
        FieldRow(false, { m -> Input(d.from, { d = d.copy(from = it) }, "Desde", m, help = "AAAA-MM-DD") }, { m -> Input(d.until, { d = d.copy(until = it) }, "Hasta", m, help = "Incluido ese día") })
        Toggle("Una vez por comprador", "Se comprueba con su correo", d.oncePerCustomer) { d = d.copy(oncePerCustomer = it) }
        Toggle("Activo", if (d.active) "Se puede usar" else "No se puede usar", d.active) { d = d.copy(active = it) }
    }
}

/** Claves con las que un sitio web o StuvGraph leen el catálogo. */
@Composable
fun StoreKeysPanel(model: StoreKeysModel, stores: List<Store>, canWrite: Boolean) {
    val st by model.state.collectAsStateWithLifecycle()
    var creating by remember { mutableStateOf(false) }
    var created by remember { mutableStateOf<String?>(null) }
    var revoking by remember { mutableStateOf<StoreKey?>(null) }
    FormSection("Claves de tienda", "Conectan tu sitio web o StuvGraph con tu catálogo. Son públicas: solo permiten ver lo que está a la venta y comprar.") {
        StateMessage(st.loading && st.items.isEmpty(), st.error, false, "") { model.refresh() }
        st.items.forEach { k ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { CellText(k.label, bold = true); CellText("Creada el ${localTime(k.createdAt).take(10)}", muted = true) }
                if (canWrite) TextButton(onClick = { revoking = k }) { Text("Anular", color = Brand.Danger) }
            }
        }
        if (canWrite) OutlinedButton(onClick = { creating = true }) { Text("Crear clave") }
    }
    if (creating) {
        var label by remember { mutableStateOf("") }
        var store by remember { mutableStateOf(stores.firstOrNull()?.id) }
        WriteDialog("Nueva clave de tienda", { creating = false }, onSubmit = { model.create(label, store) { created = it.key } }) {
            Input(label, { label = it }, "Para qué es (ej. Sitio web)")
            if (stores.size > 1) Choice("Tienda", stores.map { it.id to it.name }, store) { store = it }
        }
    }
    created?.let { key ->
        AlertDialog(modifier = Modifier.wideDialog(), properties = WideDialogProperties, 
            onDismissRequest = {},
            title = { Text("Copia tu clave") },
            text = { Column(verticalArrangement = Arrangement.spacedBy(10.dp)) { Text("No la volverás a ver. Si la pierdes, crea otra."); SelectionContainer { Text(key, fontWeight = FontWeight.Medium, fontSize = 13.sp) } } },
            confirmButton = { Button(onClick = { created = null }) { Text("Ya la copié") } },
        )
    }
    revoking?.let { k -> ConfirmDialog(DangerAction("Anular clave", "¿Anular «${k.label}»?", "Los sitios que la usan dejarán de mostrar tus productos y de vender.") { model.revoke(k) }, { revoking = null }, { revoking = null }) }
}

@Composable
fun MailPanel(model: MailModel, canWrite: Boolean) {
    val saved by model.state.collectAsStateWithLifecycle()
    var error by remember { mutableStateOf<String?>(null) }
    var editing by remember { mutableStateOf(false) }
    LaunchedEffect(model) { error = model.load() }
    FormSection("Correos de los pedidos", "El comprador recibe un correo cuando pagó, cuando envías su pedido, cuando llega y si lo reembolsas. Tú recibes uno por cada pedido nuevo.") {
        ErrorText(error)
        saved?.let { s ->
            if (!s.available) Text("El servidor de StuvCommerce todavía no tiene configurado el envío de correos.", color = Brand.Danger, fontSize = 13.sp)
            CellText("A tus compradores: ${if (s.customerEmails) "sí" else "no"}")
            CellText("A ti: ${if (!s.merchantEmails) "no" else s.contactEmail ?: "falta tu correo"}")
            CellText("Aviso de carrito abandonado: ${if (s.cartReminders) "sí" else "no"}")
            if (canWrite) OutlinedButton(onClick = { editing = true }) { Text("Editar") }
        }
    }
    val s = saved
    if (editing && s != null) {
        var email by remember { mutableStateOf(s.contactEmail.orEmpty()) }
        var name by remember { mutableStateOf(s.senderName.orEmpty()) }
        var customers by remember { mutableStateOf(s.customerEmails) }
        var merchant by remember { mutableStateOf(s.merchantEmails) }
        var reminders by remember { mutableStateOf(s.cartReminders) }
        WriteDialog("Correos de los pedidos", { editing = false }, onSubmit = { model.save(email, name, customers, merchant, reminders) }) {
            Input(email, { email = it }, "Tu correo", keyboard = KeyboardType.Email, help = "Tus compradores te responden aquí")
            Input(name, { name = it }, "Nombre del remitente", help = "Vacío: el nombre de tu tienda")
            Toggle("Avisar al comprador", if (customers) "Recibe el estado de su pedido" else "No recibe ningún correo", customers) { customers = it }
            Toggle("Avisarme de los pedidos nuevos", if (merchant) "Te llega un correo por cada compra" else "No te llega ninguno", merchant) { merchant = it }
            Toggle("Recordar carritos abandonados", if (reminders) "Un aviso al día siguiente, solo a quien lo permitió" else "No se envía ningún recordatorio", reminders) { reminders = it }
        }
    }
}

@Composable
fun InvoicingPanel(model: InvoicingModel, canWrite: Boolean) {
    val saved by model.state.collectAsStateWithLifecycle()
    val points by model.points.collectAsStateWithLifecycle()
    var error by remember { mutableStateOf<String?>(null) }
    var editing by remember { mutableStateOf(false) }
    LaunchedEffect(model) { error = model.load(canWrite) }
    FormSection("Factura electrónica", "Cada pedido pagado se factura solo y el comprador la recibe por correo. Necesitas tener Facturación contratada, con tu firma y tu punto de emisión.") {
        ErrorText(error)
        saved?.let { s ->
            if (!s.available) Text("El servidor de StuvCommerce todavía no está conectado con Facturación.", color = Brand.Danger, fontSize = 13.sp)
            CellText(if (s.enabled) "Activada · IVA ${s.vatPercent} % incluido en tus precios" else "Desactivada")
            if (s.enabled) points.firstOrNull { it.id == s.emissionPointId }?.let { CellText(it.label, muted = true) }
            if (canWrite && s.available) OutlinedButton(onClick = { editing = true }) { Text("Editar") }
        }
    }
    val s = saved
    if (editing && s != null) {
        var enabled by remember { mutableStateOf(s.enabled) }
        var point by remember { mutableStateOf(s.emissionPointId ?: points.singleOrNull()?.id) }
        var vat by remember { mutableStateOf(s.vatPercent) }
        WriteDialog("Factura electrónica", { editing = false }, onSubmit = { model.save(enabled, point, vat) }) {
            Toggle("Facturar cada pedido", if (enabled) "Se emite al confirmarse el pago" else "No se emite ninguna", enabled) { enabled = it }
            if (points.isEmpty()) Text("No encontramos puntos de emisión activos. Créalos en Facturación.", color = Brand.Muted, fontSize = 13.sp)
            else Choice("Punto de emisión", points.map { it.id to it.label }, point ?: "") { point = it }
            Choice("IVA incluido en tus precios", listOf(15 to "15 %", 5 to "5 %", 0 to "0 %"), vat) { vat = it }
        }
    }
}
