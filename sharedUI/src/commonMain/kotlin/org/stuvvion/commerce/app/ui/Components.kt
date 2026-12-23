package org.stuvvion.commerce.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage

/** Breakpoints únicos para toda la app (mismos que Material 3 window size classes). */
enum class WidthClass { Compact, Medium, Expanded }
fun widthClass(width: Dp): WidthClass = when { width < 600.dp -> WidthClass.Compact; width < 1200.dp -> WidthClass.Medium; else -> WidthClass.Expanded }

@Composable
fun PageHeader(title: String, subtitle: String?, compact: Boolean, actions: @Composable RowScope.() -> Unit = {}) {
    if (compact) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
            subtitle?.let { Text(it, color = Brand.Muted, fontSize = 13.sp) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), content = actions)
        }
    } else {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, fontSize = 24.sp, fontWeight = FontWeight.SemiBold)
                subtitle?.let { Text(it, color = Brand.Muted, fontSize = 14.sp) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), content = actions)
        }
    }
}

@Composable
fun Panel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) =
    Column(modifier.background(Color.White, RoundedCornerShape(12.dp)).border(1.dp, Brand.Border, RoundedCornerShape(12.dp)), content = content)

enum class Tone { Success, Danger, Neutral, Accent }

@Composable
fun StatusPill(text: String, tone: Tone) {
    val (fg, bg) = when (tone) {
        Tone.Success -> Brand.Success to Brand.SuccessBg
        Tone.Danger -> Brand.Danger to Brand.DangerBg
        Tone.Neutral -> Brand.Neutral to Brand.NeutralBg
        Tone.Accent -> Brand.Accent to Color(0xFFEEF2FF)
    }
    Text(text, color = fg, fontSize = 12.sp, fontWeight = FontWeight.Medium, modifier = Modifier.background(bg, RoundedCornerShape(50)).padding(horizontal = 10.dp, vertical = 3.dp))
}

@Composable
fun Avatar(label: String, size: Dp = 32.dp) {
    val initials = label.split(' ', '@', '.', '-').filter { it.isNotBlank() }.take(2).joinToString("") { it.first().uppercase() }.ifEmpty { "?" }
    Box(Modifier.size(size).background(Color(0xFFE0E7FF), CircleShape), contentAlignment = Alignment.Center) {
        Text(initials, color = Brand.Accent, fontWeight = FontWeight.SemiBold, fontSize = (size.value * 0.38f).sp)
    }
}

/** Foto del producto; sin foto, o si no se puede cargar, sus iniciales. */
@Composable
fun Photo(url: String?, name: String, size: Dp = 36.dp) {
    var loaded by remember(url) { mutableStateOf(false) }
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        if (!loaded) Avatar(name, size)
        if (url != null) AsyncImage(url, null, Modifier.matchParentSize().clip(RoundedCornerShape(8.dp)), contentScale = ContentScale.Crop, onSuccess = { loaded = true })
    }
}

/** Columna de una tabla adaptable: en pantallas anchas se muestra como tabla; en móvil cada fila pasa a tarjeta. */
class TableColumn<T>(val title: String, val weight: Float, val cell: @Composable (T) -> Unit)

@Composable
fun <T> AdaptiveTable(items: List<T>, columns: List<TableColumn<T>>, compact: Boolean, key: (T) -> Any, card: @Composable (T) -> Unit) {
    Panel(Modifier.fillMaxWidth()) {
        if (compact) {
            items.forEachIndexed { i, item ->
                if (i > 0) HorizontalDivider(color = Brand.Border)
                Box(Modifier.padding(14.dp)) { card(item) }
            }
        } else {
            Row(Modifier.fillMaxWidth().background(Brand.NeutralBg, RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp)).padding(horizontal = 16.dp, vertical = 10.dp)) {
                columns.forEach { Text(it.title.uppercase(), Modifier.weight(it.weight), color = Brand.Muted, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.6.sp) }
            }
            items.forEach { item ->
                HorizontalDivider(color = Brand.Border)
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    columns.forEach { c -> Box(Modifier.weight(c.weight)) { c.cell(item) } }
                }
            }
        }
    }
}

@Composable
fun CellText(text: String, muted: Boolean = false, bold: Boolean = false) =
    Text(text, color = if (muted) Brand.Muted else Color.Unspecified, fontWeight = if (bold) FontWeight.Medium else FontWeight.Normal, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)

@Composable
fun StateMessage(loading: Boolean, error: String?, empty: Boolean, emptyText: String, onRetry: () -> Unit) {
    when {
        loading -> Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        error != null -> Panel(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(error, color = Brand.Danger)
                OutlinedButton(onClick = onRetry) { Text("Reintentar") }
            }
        }
        empty -> Panel(Modifier.fillMaxWidth()) { Text(emptyText, Modifier.padding(24.dp), color = Brand.Muted) }
    }
}

@Composable
fun SearchField(value: String, onChange: (String) -> Unit, placeholder: String, modifier: Modifier = Modifier) =
    OutlinedTextField(value, onChange, modifier, placeholder = { Text(placeholder) }, singleLine = true, shape = RoundedCornerShape(10.dp))
