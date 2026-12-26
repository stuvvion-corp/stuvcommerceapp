package org.stuvvion.commerce.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import kotlinx.coroutines.launch
import org.stuvvion.commerce.app.commerce.Customer
import org.stuvvion.commerce.app.commerce.Store
import org.stuvvion.commerce.app.commerce.TradeStatement
import org.stuvvion.commerce.app.commerce.formatMoney
import org.stuvvion.commerce.app.commerce.moneyText
import org.stuvvion.commerce.app.core.ApiResult
import org.stuvvion.commerce.app.core.localTime
import org.stuvvion.commerce.app.state.CustomersModel
import org.stuvvion.commerce.app.state.StoresModel

/** Condiciones de empresa de un cliente, lo que debe y los cobros. */
@Composable
internal fun TradeDialog(model: CustomersModel, customer: Customer, currency: String, canWrite: Boolean, onDismiss: () -> Unit) {
    var statement by remember { mutableStateOf<TradeStatement?>(null) }
    var company by remember { mutableStateOf("") }
    var discount by remember { mutableStateOf("0") }
    var days by remember { mutableStateOf("0") }
    var limit by remember { mutableStateOf("0.00") }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    fun show(r: ApiResult<TradeStatement>) = when (r) {
        is ApiResult.Ok -> {
            statement = r.value; error = null
            r.value.account?.let { company = it.companyName; discount = "${it.discountPercent}"; days = "${it.creditDays}"; limit = moneyText(it.creditLimitCents) }
            Unit
        }
        is ApiResult.Failure -> error = r.error.userMessage()
    }
    LaunchedEffect(customer.id) { show(model.trade(customer)) }

    AlertDialog(modifier = Modifier.wideDialog(), properties = WideDialogProperties, 
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text("Cliente de empresa") },
        text = {
            DialogBody {
                CellText(customer.email, muted = true)
                Input(company, { company = it }, "Razón social")
                Input(discount, { discount = it }, "Descuento %", keyboard = KeyboardType.Number, help = "Se aplica solo al comprar con su cuenta")
                Input(days, { days = it }, "Días de crédito", keyboard = KeyboardType.Number, help = "0: paga al comprar")
                Input(limit, { limit = it }, "Cupo de crédito en $currency", keyboard = KeyboardType.Decimal)
                statement?.takeIf { it.charges.isNotEmpty() }?.let { s ->
                    Text("Debe ${formatMoney(s.owedCents, s.account?.currency ?: currency)}", fontWeight = FontWeight.SemiBold)
                    s.charges.forEach { c ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                CellText("${formatMoney(c.amountCents, c.currency)} · ${localTime(c.createdAt).take(10)}")
                                CellText(if (c.releasedAt != null) "Anulada" else if (c.settledAt != null) "Cobrada" else "Vence el ${localTime(c.dueAt).take(10)}", muted = true)
                            }
                            if (canWrite && c.owed) TextButton(enabled = !busy, onClick = { busy = true; scope.launch { show(model.settle(customer, c.ref)); busy = false } }) { Text("Marcar cobrada") }
                        }
                    }
                }
                ErrorText(error)
            }
        },
        confirmButton = {
            if (canWrite) Button(enabled = !busy, onClick = {
                busy = true
                scope.launch {
                    error = model.saveTrade(customer, company, currency, discount, days, limit)
                    busy = false
                    if (error == null) onDismiss()
                }
            }) { Text(if (busy) "Guardando…" else "Guardar") }
        },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !busy) { Text("Cerrar") } },
    )
}

/** Monedas en las que cada tienda muestra precios orientativos. */
@Composable
internal fun DisplayCurrenciesPanel(model: StoresModel, stores: List<Store>, canWrite: Boolean) {
    var editing by remember { mutableStateOf<Store?>(null) }
    if (stores.isEmpty()) return
    FormSection("Precios en otras monedas", "Tu tienda muestra un precio orientativo con la tasa que escribas. El cobro siempre es en la moneda de la tienda.") {
        stores.forEach { s ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    CellText(s.name, bold = true)
                    CellText(if (s.displayRates.isEmpty()) "Solo ${s.defaultCurrency}" else s.displayRates.entries.joinToString { "1 ${s.defaultCurrency} = ${it.value.toString().removeSuffix(".0")} ${it.key}" }, muted = true)
                }
                if (canWrite) TextButton(onClick = { editing = s }) { Text("Editar") }
            }
        }
    }
    editing?.let { s ->
        var text by remember(s.id) { mutableStateOf(s.displayRates.entries.joinToString(", ") { "${it.key}=${it.value}" }) }
        WriteDialog("Monedas de ${s.name}", { editing = null }, onSubmit = { model.setRates(s, text) }) {
            Input(text, { text = it }, "Tasas", help = "Ejemplo: EUR=0.92, COP=4100")
        }
    }
}
