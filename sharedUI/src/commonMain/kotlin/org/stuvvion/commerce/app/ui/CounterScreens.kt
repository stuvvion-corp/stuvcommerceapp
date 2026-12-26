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
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.stuvvion.commerce.app.commerce.GiftCard
import org.stuvvion.commerce.app.commerce.Product
import org.stuvvion.commerce.app.commerce.Quote
import org.stuvvion.commerce.app.commerce.formatMoney
import org.stuvvion.commerce.app.core.ApiResult
import org.stuvvion.commerce.app.core.localTime
import org.stuvvion.commerce.app.state.GiftCardsModel
import org.stuvvion.commerce.app.state.PosModel

private val TENDERS = listOf("CASH" to "Efectivo", "CARD_TERMINAL" to "Datáfono", "TRANSFER" to "Transferencia")

/** Caja: vender en el local con las mismas existencias, códigos y factura que la tienda en línea. */
@Composable
fun PosScreen(model: PosModel, compact: Boolean, onSold: () -> Unit) {
    val ticket by model.ticket.collectAsStateWithLifecycle()
    val quote by model.quote.collectAsStateWithLifecycle()
    var query by remember { mutableStateOf("") }
    var found by remember { mutableStateOf<List<Product>>(emptyList()) }
    var tender by remember { mutableStateOf("CASH") }
    var message by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    // Aparte: recalcular el total no debe borrar por qué falló el cobro.
    var priceError by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(query) {
        delay(300)
        when (val r = model.search(query)) { is ApiResult.Ok -> found = r.value; is ApiResult.Failure -> error = r.error.userMessage() }
    }
    LaunchedEffect(ticket, quote == null) { if (quote == null && ticket.lines.isNotEmpty()) { delay(500); priceError = model.price() } }

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        PageHeader("Caja", "Vende en el local: descuenta existencias y emite la factura", compact)
        message?.let { Text(it, color = Brand.Muted) }
        FormSection("Productos") {
            SearchField(query, { query = it }, "Buscar por nombre o SKU", Modifier.fillMaxWidth())
            found.forEach { p ->
                p.variants.filter { it.active }.forEach { v ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            CellText(if (v.title.isBlank()) p.name else "${p.name} · ${v.title}", bold = true)
                            CellText("${v.sku} · ${formatMoney(v.priceCents, p.currency)}", muted = true)
                        }
                        OutlinedButton(onClick = { message = null; model.add(p, v) }) { Text("Añadir") }
                    }
                }
            }
        }
        if (ticket.lines.isNotEmpty()) FormSection("Venta") {
            ticket.lines.forEach { l ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) { CellText(l.name, bold = true); CellText("${l.quantity} × ${formatMoney(l.unitCents, l.currency)}", muted = true) }
                    TextButton(onClick = { model.setQuantity(l.sku, l.quantity - 1) }) { Text("−") }
                    Text("${l.quantity}", fontWeight = FontWeight.SemiBold)
                    TextButton(onClick = { model.setQuantity(l.sku, l.quantity + 1) }) { Text("+") }
                }
            }
            FieldRow(compact,
                { m -> Input(ticket.email, { v -> model.edit { it.copy(email = v) } }, "Correo del cliente (opcional)", m, KeyboardType.Email) },
                { m -> Input(ticket.discountCode, { v -> model.edit { it.copy(discountCode = v) } }, "Código de descuento", m) },
                { m -> Input(ticket.giftCardCode, { v -> model.edit { it.copy(giftCardCode = v) } }, "Tarjeta regalo", m) },
            )
            val q = quote
            if (q?.invoiceOffered == true) {
                if (q.billingRequired) CellText("Por el valor, la factura necesita identificación", muted = true)
                else Toggle("Factura con datos", "Si no, sale a consumidor final", ticket.withBilling) { v -> model.edit { it.copy(withBilling = v) } }
                if (ticket.withBilling || q.billingRequired) FieldRow(compact,
                    { m -> Box(m) { Choice("Documento", listOf("CEDULA" to "Cédula", "RUC" to "RUC", "PASSPORT" to "Pasaporte"), ticket.idType) { v -> model.edit { it.copy(idType = v) } } } },
                    { m -> Input(ticket.idNumber, { v -> model.edit { it.copy(idNumber = v) } }, "Número", m) },
                    { m -> Input(ticket.billingName, { v -> model.edit { it.copy(billingName = v) } }, "Nombre o razón social", m) },
                )
            }
            Choice("Forma de pago", TENDERS, tender) { tender = it }
            if (q == null) CellText("Calculando…", muted = true) else Totals(q)
            ErrorText(error)
            ErrorText(priceError)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    enabled = !busy && q != null,
                    onClick = {
                        busy = true
                        scope.launch {
                            val (sale, failed) = model.sell(tender)
                            busy = false; error = failed
                            if (sale != null) {
                                message = if (sale.status == "COMPLETED") "Venta registrada: pedido #${sale.orderId?.take(8)}" else "La venta está en curso. Revísala en Pedidos en un momento."
                                onSold()
                            }
                        }
                    },
                ) { Text(if (busy) "Registrando…" else "Cobrar ${q?.let { formatMoney(it.amountDueCents, it.currency) }.orEmpty()}") }
                TextButton(onClick = { model.clear(); error = null; priceError = null }, enabled = !busy) { Text("Vaciar") }
            }
        } else error?.let { ErrorText(it) }
    }
}

@Composable
private fun Totals(q: Quote) {
    if (q.discountCents > 0) CellText("Descuento −${formatMoney(q.discountCents, q.currency)}", muted = true)
    q.discountIssue?.let { ErrorText("Ese código de descuento no se puede usar") }
    q.giftCardIssue?.let { ErrorText("Esa tarjeta regalo no se puede usar") }
    Text("Total ${formatMoney(q.totalCents, q.currency)}", fontSize = 18.sp, fontWeight = FontWeight.Bold)
    if (q.giftCardCents > 0) CellText("Tarjeta regalo −${formatMoney(q.giftCardCents, q.currency)} · por cobrar ${formatMoney(q.amountDueCents, q.currency)}")
}

@Composable
fun GiftCardsScreen(model: GiftCardsModel, currency: String, canWrite: Boolean, compact: Boolean) {
    val st by model.state.collectAsStateWithLifecycle()
    var creating by remember { mutableStateOf(false) }
    var issued by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    var error by remember { mutableStateOf<String?>(null) }
    fun toggle(c: GiftCard) { scope.launch { error = model.setActive(c, !c.active) } }
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        PageHeader("Tarjetas regalo", "Saldo que tu cliente gasta en la tienda o en el local", compact) { if (canWrite) Button(onClick = { creating = true }) { Text("Emitir tarjeta") } }
        SearchField(st.query, model::search, "Buscar por los últimos 4 o la nota", Modifier.fillMaxWidth())
        StateMessage(st.loading && st.items.isEmpty(), st.error, st.isEmpty, "Todavía no has emitido tarjetas regalo.") { model.refresh() }
        ErrorText(error)
        val items = model.visible(st)
        if (items.isNotEmpty()) AdaptiveTable(
            items,
            listOf(
                TableColumn("Tarjeta", 2f) { c: GiftCard -> Column { CellText("•••• ${c.codeLast4}", bold = true); c.note?.let { CellText(it, muted = true) } } },
                TableColumn("Saldo", 1.4f) { CellText(formatMoney(it.balanceCents, it.currency), bold = true) },
                TableColumn("De", 1.4f) { CellText(formatMoney(it.initialCents, it.currency), muted = true) },
                TableColumn("Vence", 1.4f) { c -> CellText(c.expiresAt?.let { localTime(it).take(10) } ?: "Sin fecha", muted = true) },
                TableColumn("Estado", 1.2f) { StatusPill(if (it.active) "Activa" else "Inactiva", if (it.active) Tone.Success else Tone.Neutral) },
                TableColumn("", 1.4f) { c -> if (canWrite) TextButton(onClick = { toggle(c) }) { Text(if (c.active) "Desactivar" else "Activar") } },
            ),
            compact, key = { it.id },
        ) { c ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { CellText("•••• ${c.codeLast4}", bold = true); CellText("Saldo ${formatMoney(c.balanceCents, c.currency)} de ${formatMoney(c.initialCents, c.currency)}", muted = true) }
                if (canWrite) TextButton(onClick = { toggle(c) }) { Text(if (c.active) "Desactivar" else "Activar") }
            }
        }
    }
    if (creating) {
        var amount by remember { mutableStateOf("") }
        var until by remember { mutableStateOf("") }
        var note by remember { mutableStateOf("") }
        WriteDialog("Emitir tarjeta regalo", { creating = false }, onSubmit = { model.issue(amount, currency, until, note) { issued = it } }) {
            Input(amount, { amount = it }, "Importe en $currency", keyboard = KeyboardType.Decimal, help = "Emítela cuando ya hayas recibido el dinero")
            Input(until, { until = it }, "Vence", help = "AAAA-MM-DD. Vacío: no vence")
            Input(note, { note = it }, "Nota (para quién o por qué)")
        }
    }
    issued?.let { code ->
        AlertDialog(modifier = Modifier.wideDialog(), properties = WideDialogProperties, 
            onDismissRequest = {},
            title = { Text("Entrega este código") },
            text = { Column(verticalArrangement = Arrangement.spacedBy(10.dp)) { Text("No lo volverás a ver."); SelectionContainer { Text(code, fontWeight = FontWeight.SemiBold, fontSize = 20.sp) } } },
            confirmButton = { Button(onClick = { issued = null }) { Text("Ya lo copié") } },
        )
    }
}
