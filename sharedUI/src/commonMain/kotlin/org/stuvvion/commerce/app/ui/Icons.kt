package org.stuvvion.commerce.app.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/** Iconos de trazo propios: los símbolos Unicode dependen de la fuente de cada sistema (algunos salen como emoji). */
object AppIcons {
    val Overview = icon("M4 4h7v7H4z M13 4h7v4h-7z M13 11h7v9h-7z M4 14h7v6H4z")
    val Orders = icon("M6 3h12v18l-3-2-3 2-3-2-3 2z M9 8h6 M9 12h6")
    val Products = icon("M12 3l8 4.5v9L12 21l-8-4.5v-9z M4 7.5l8 4.5 8-4.5 M12 12v9")
    val Customers = icon("M9 11a4 4 0 1 0 0-8a4 4 0 1 0 0 8z M2 21v-1a6 6 0 0 1 6-6h2a6 6 0 0 1 6 6v1 M16 3.5a4 4 0 0 1 0 7 M19 14.5a6 6 0 0 1 3 5.5v1")
    val Integrations = icon("M9 3v5 M15 3v5 M6 8h12v4a6 6 0 0 1-12 0z M12 18v3")
    val Payments = icon("M3 5h18v14H3z M3 10h18 M7 15h4")
    val Shipping = icon("M2 6h12v11H2z M14 10h4l4 4v3h-8z M7 20a2 2 0 1 0 0-4a2 2 0 1 0 0 4z M17 20a2 2 0 1 0 0-4a2 2 0 1 0 0 4z")
    val Discounts = icon("M3 12V4a1 1 0 0 1 1-1h8l9 9-9 9z M8 8h.01")
    val Stores = icon("M4 10v11h16V10 M3 10l2-6h14l2 6z M9 21v-6h6v6")
    val Observability = icon("M3 12h4l3 8 4-16 3 8h4")
    val Counter = icon("M4 10h16v10H4z M7 10V4h10v6 M9 14h.01 M12 14h.01 M15 14h.01 M9 17h6")
    val GiftCards = icon("M3 9h18v4H3z M5 13v8h14v-8 M12 9v12 M12 9C10 3 4 5 8 9 M12 9c2-6 8-4 4 0")
    val More = icon("M5 12h.01 M12 12h.01 M19 12h.01", width = 3f)

    private fun icon(path: String, width: Float = 1.8f): ImageVector = ImageVector.Builder(defaultWidth = 20.dp, defaultHeight = 20.dp, viewportWidth = 24f, viewportHeight = 24f)
        .addPath(addPathNodes(path), stroke = SolidColor(Color.Black), strokeLineWidth = width, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
        .build()
}
