package org.stuvvion.commerce.app.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.lightColorScheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * Superficies sólidas, sin efecto "glass": barra lateral oscura y contenido claro de alto contraste
 * (referencia visual pedida: vistas de lista tipo Freshworks). Un solo tema para todas las plataformas.
 */
object Brand {
    val Sidebar = Color(0xFF0F172A)
    val SidebarSelected = Color(0xFF1E293B)
    val SidebarText = Color(0xFFCBD5E1)
    val Accent = Color(0xFF4F46E5)
    val AccentBg = Color(0xFFE0E7FF)
    val Canvas = Color(0xFFF6F7FB)
    val Border = Color(0xFFE4E7EE)
    val FieldBorder = Color(0xFFCBD5E1)
    val Muted = Color(0xFF64748B)
    val Success = Color(0xFF15803D)
    val SuccessBg = Color(0xFFDCFCE7)
    val Danger = Color(0xFFB91C1C)
    val DangerBg = Color(0xFFFEE2E2)
    val Neutral = Color(0xFF475569)
    val NeutralBg = Color(0xFFF1F5F9)
    val Unfinished = Color(0xFF94A3B8)
}

private val colors = lightColorScheme(
    primary = Brand.Accent, onPrimary = Color.White,
    secondaryContainer = Brand.AccentBg, onSecondaryContainer = Brand.Accent,
    background = Brand.Canvas, surface = Color.White, onSurface = Color(0xFF0F172A),
    surfaceVariant = Brand.NeutralBg, onSurfaceVariant = Brand.Muted, outline = Brand.FieldBorder, outlineVariant = Brand.Border,
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color.White, surfaceContainer = Color.White, surfaceContainerHigh = Color.White, surfaceContainerHighest = Brand.NeutralBg,
    error = Brand.Danger,
)

private val shapes = Shapes(small = RoundedCornerShape(6.dp), medium = RoundedCornerShape(10.dp), large = RoundedCornerShape(14.dp))

@Composable
fun CommerceTheme(content: @Composable () -> Unit) = MaterialTheme(colorScheme = colors, shapes = shapes, content = content)
