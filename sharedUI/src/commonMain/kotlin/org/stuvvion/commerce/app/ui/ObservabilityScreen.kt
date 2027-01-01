package org.stuvvion.commerce.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.stuvvion.commerce.app.commerce.ApiHealth
import org.stuvvion.commerce.app.commerce.Attention
import org.stuvvion.commerce.app.commerce.CheckoutPoint
import org.stuvvion.commerce.app.commerce.NoticeHealth
import org.stuvvion.commerce.app.commerce.ObservabilityOverview
import org.stuvvion.commerce.app.commerce.RecordedRequest
import org.stuvvion.commerce.app.commerce.RouteStats
import org.stuvvion.commerce.app.commerce.formatDuration
import org.stuvvion.commerce.app.commerce.reasonText
import org.stuvvion.commerce.app.core.localTime
import org.stuvvion.commerce.app.state.ObservabilityModel
import org.stuvvion.commerce.app.state.ObservedPeriod
import org.stuvvion.commerce.app.state.RequestFilter

@Composable
fun ObservabilityScreen(model: ObservabilityModel, compact: Boolean) {
    val st by model.state.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { model.refresh() }
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        PageHeader("Observabilidad", "Cómo van las compras, los pagos y tu API. Hora de Ecuador", compact) {
            Choice(ObservedPeriod.entries, st.period, { it.label }, model::select)
        }
        StateMessage(st.loading && st.overview == null, st.error, false, "", model::refresh)
        st.overview?.let { o ->
            AttentionPanel(o.attention)
            Tiles(o, compact)
            CheckoutsChart(o.series, hourly = o.period == ObservedPeriod.Day.key)
            SideBySide(
                compact,
                { ReasonsPanel("Por qué fallaron las compras", o.failures.map { reasonText(it.reason) to it.count }, "Ninguna compra falló", it) },
                { ReasonsPanel("Por qué se rechazaron los pagos", o.declines.map { reasonText(it.reason) to it.count }, "Ningún pago rechazado", it) },
            )
            NoticesPanel(o.notices)
            ApiPanel(o.api, compact)
            Requests(st.requests, st.filter, st.nextBefore != null, st.loading, compact, model)
        }
    }
}

@Composable
private fun <T> Choice(options: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit) = Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    options.forEach { FilterChip(it == selected, { onSelect(it) }, { Text(label(it), maxLines = 1) }) }
}

@Composable
private fun SideBySide(compact: Boolean, first: @Composable (Modifier) -> Unit, second: @Composable (Modifier) -> Unit) {
    if (compact) { first(Modifier.fillMaxWidth()); second(Modifier.fillMaxWidth()) }
    else Row(Modifier.height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(12.dp)) { first(Modifier.weight(1f).fillMaxHeight()); second(Modifier.weight(1f).fillMaxHeight()) }
}

@Composable
private fun TitledPanel(title: String, modifier: Modifier = Modifier.fillMaxWidth(), content: @Composable ColumnScope.() -> Unit) = Panel(modifier) {
    Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(title, fontWeight = FontWeight.SemiBold)
        content()
    }
}

@Composable
private fun AttentionPanel(a: Attention) = TitledPanel("Necesita tu atención") {
    if (a.isEmpty) Text("Nada pendiente.", color = Brand.Muted, fontSize = 14.sp)
    if (!a.paymentsReady) AttentionLine("Cobro sin configurar", "Tu tienda no puede cobrar. Revisa tu pasarela en Integraciones o en Pagos.")
    if (a.unconfirmedPayments > 0) AttentionLine("Pagos sin confirmar: ${a.unconfirmedPayments}", "La pasarela no confirmó si cobró. Resuélvelos en Pagos.")
    if (a.paymentsInReview > 0) AttentionLine("Pagos por revisar: ${a.paymentsInReview}", "Cobros que no cuadran con su pedido. Devuélvelos desde el panel de tu pasarela.")
    if (a.stuckCheckouts > 0) AttentionLine("Compras detenidas: ${a.stuckCheckouts}", "Continúan solas cuando se resuelve su pago.")
}

@Composable
private fun AttentionLine(what: String, how: String) = Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
    StatusPill(what, Tone.Danger)
    Text(how, color = Brand.Muted, fontSize = 14.sp, modifier = Modifier.weight(1f))
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Tiles(o: ObservabilityOverview, compact: Boolean) {
    val c = o.checkouts
    val tiles = listOf(
        Triple("Compras", "${c.total}", "${o.previousCheckouts.total} en el periodo anterior"),
        Triple("Completadas", c.completionRate?.let { "$it %" } ?: "—", o.previousCheckouts.completionRate?.let { "$it % en el periodo anterior" } ?: "Sin datos anteriores"),
        Triple("Tiempo hasta confirmar", o.duration.p50Ms?.let(::formatDuration) ?: "—", o.duration.p95Ms?.let { "95 % en menos de ${formatDuration(it)}" } ?: "Sin compras completadas"),
        Triple("Pagos cobrados", "${o.payments.captured}", "Rechazados: ${o.payments.declined}. Devueltos: ${o.payments.refunded}"),
    )
    FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp), maxItemsInEachRow = if (compact) 2 else 4) {
        tiles.forEach { (label, value, note) ->
            Panel(Modifier.weight(1f).widthIn(min = 140.dp)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(label, color = Brand.Muted, fontSize = 13.sp)
                    Text(value, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                    Text(note, color = Brand.Muted, fontSize = 12.sp, minLines = if (compact) 2 else 1)
                }
            }
        }
    }
}

private val PLOT_HEIGHT = 160.dp

@Composable
private fun CheckoutsChart(points: List<CheckoutPoint>, hourly: Boolean) = TitledPanel("Compras por ${if (hourly) "hora" else "día"}") {
    var picked by remember(points) { mutableStateOf<Int?>(null) }
    val top = points.maxOfOrNull { it.total } ?: 0
    fun label(p: CheckoutPoint) = localTime(p.at).let { if (hourly) it.substring(11) else "${it.substring(8, 10)}/${it.substring(5, 7)}" }
    fun detail(p: CheckoutPoint) = "${label(p)}. Compras: ${p.total}. Completadas: ${p.completed}. Fallidas: ${p.failed}"
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Legend("Completadas", Brand.Accent); Legend("Fallidas", Brand.Danger); Legend("Sin terminar", Brand.Unfinished)
    }
    if (top == 0L) { Text("No hubo compras en este periodo.", color = Brand.Muted, fontSize = 14.sp); return@TitledPanel }
    val shown = picked?.let(points::getOrNull)
    Text(
        shown?.let(::detail) ?: "Máximo: $top. Toca una barra para ver el detalle.",
        color = Brand.Muted, fontSize = 13.sp,
    )
    Row(Modifier.fillMaxWidth().height(PLOT_HEIGHT), horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.Bottom) {
        points.forEachIndexed { i, p ->
            val interaction = remember { MutableInteractionSource() }
            val hovered by interaction.collectIsHoveredAsState()
            LaunchedEffect(hovered) { if (hovered) picked = i }
            Column(
                Modifier.weight(1f).fillMaxHeight().hoverable(interaction).clickable(interaction, null) { picked = i }
                    .background(if (picked == i) Brand.NeutralBg else Color.Transparent, RoundedCornerShape(4.dp))
                    .semantics { contentDescription = detail(p) },
                verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.Bottom), horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Segment(p.total - p.completed - p.failed, top, Brand.Unfinished); Segment(p.failed, top, Brand.Danger); Segment(p.completed, top, Brand.Accent)
            }
        }
    }
    HorizontalDivider(color = Brand.Border)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        listOf(points.first(), points[points.size / 2], points.last()).forEach { Text(label(it), color = Brand.Muted, fontSize = 12.sp) }
    }
}

@Composable
private fun Segment(count: Long, top: Long, color: Color) {
    if (count > 0) Box(Modifier.widthIn(max = 28.dp).fillMaxWidth(0.8f).height(((PLOT_HEIGHT - 8.dp) * (count.toFloat() / top)).coerceAtLeast(2.dp)).background(color, RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp)))
}

@Composable
private fun Legend(text: String, color: Color) = Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
    Box(Modifier.size(10.dp).background(color, RoundedCornerShape(3.dp)))
    Text(text, color = Brand.Muted, fontSize = 12.sp)
}

@Composable
private fun ReasonsPanel(title: String, rows: List<Pair<String, Long>>, empty: String, modifier: Modifier) = TitledPanel(title, modifier) {
    if (rows.isEmpty()) Text(empty, color = Brand.Muted, fontSize = 14.sp)
    rows.forEach { (reason, count) ->
        Row { Text(reason, Modifier.weight(1f), fontSize = 14.sp); Text("$count", fontSize = 14.sp, fontWeight = FontWeight.Medium) }
    }
}

@Composable
private fun NoticesPanel(n: NoticeHealth) = TitledPanel("Avisos de la pasarela") {
    Text(
        if (n.accepted + n.rejected + n.retried == 0L) "No llegó ningún aviso en este periodo."
        else "Recibidos: ${n.accepted}. Rechazados: ${n.rejected}. Por reintentar: ${n.retried}" + (n.lastAcceptedAt?.let { ". Último: ${localTime(it)}" } ?: ""),
        color = Brand.Muted, fontSize = 14.sp,
    )
    if (n.rejected > 0) Text("Los avisos rechazados no traen una firma válida. Si son de tu cuenta, comprueba la clave de servidor en Pagos.", color = Brand.Danger, fontSize = 13.sp)
}

@Composable
private fun ApiPanel(api: ApiHealth, compact: Boolean) {
    TitledPanel("Uso de la API") {
        Text(
            if (api.requests == 0L) "No hubo peticiones en este periodo."
            else "${api.requests} peticiones. Errores: ${api.errors4xx} de la petición (4xx) y ${api.errors5xx} del servidor (5xx). La mitad responde en ${formatDuration(api.p50Ms)} y el 95 % en ${formatDuration(api.p95Ms)}.",
            color = Brand.Muted, fontSize = 14.sp,
        )
    }
    if (api.routes.isNotEmpty()) AdaptiveTable(
        api.routes,
        listOf(
            TableColumn("Ruta", 4f) { r: RouteStats -> CellText("${r.method} ${r.route}", bold = true) },
            TableColumn("Peticiones", 1.2f) { CellText("${it.requests}") },
            TableColumn("Con error", 1.2f) { CellText("${it.errors}") },
            TableColumn("95 % en", 1.2f) { CellText(formatDuration(it.p95Ms), muted = true) },
        ),
        compact, key = { it.method + it.route },
    ) { r -> Column { CellText("${r.method} ${r.route}", bold = true); CellText("Peticiones: ${r.requests}. Con error: ${r.errors}. 95 % en ${formatDuration(r.p95Ms)}", muted = true) } }
}

@Composable
private fun Requests(items: List<RecordedRequest>, filter: RequestFilter, more: Boolean, loading: Boolean, compact: Boolean, model: ObservabilityModel) {
    Text("Peticiones", fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
    Choice(RequestFilter.entries, filter, { it.label }, model::filter)
    if (items.isEmpty()) Panel(Modifier.fillMaxWidth()) { Text(if (loading) "Cargando…" else "No hay peticiones con este filtro.", Modifier.padding(24.dp), color = Brand.Muted) }
    else AdaptiveTable(
        items,
        listOf(
            TableColumn("Fecha", 1.8f) { r: RecordedRequest -> CellText(localTime(r.createdAt), muted = true) },
            TableColumn("Ruta", 4f) { CellText("${it.method} ${it.route}", bold = true) },
            TableColumn("Estado", 1f) { StatusCode(it.status) },
            TableColumn("Error", 2f) { CellText(it.errorCode ?: "—", muted = true) },
            TableColumn("Duración", 1.2f) { CellText(formatDuration(it.durationMs.toLong()), muted = true) },
        ),
        compact, key = { it.id },
    ) { r ->
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f)) {
                CellText("${r.method} ${r.route}", bold = true)
                CellText(listOfNotNull(localTime(r.createdAt), formatDuration(r.durationMs.toLong()), r.errorCode).joinToString(" · "), muted = true)
            }
            StatusCode(r.status)
        }
    }
    if (more) OutlinedButton(onClick = model::more, enabled = !loading) { Text("Ver más") }
}

@Composable
private fun StatusCode(status: Int) = StatusPill("$status", when { status >= 500 -> Tone.Danger; status >= 400 -> Tone.Neutral; else -> Tone.Success })
