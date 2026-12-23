package org.stuvvion.commerce.app.desktop

import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import java.awt.Dimension
import javax.imageio.ImageIO
import org.stuvvion.commerce.app.AppContainer
import org.stuvvion.commerce.app.auth.SecureTokenStore
import org.stuvvion.commerce.app.core.AppConfig
import org.stuvvion.commerce.app.ui.App

/** Las URLs quedan fijadas al crear el instalador (ver `build.gradle.kts`). */
fun main() {
    fun url(name: String) = System.getProperty("stuvcommerce.$name") ?: error("Missing -Dstuvcommerce.$name")
    val container = AppContainer(AppConfig(url("managementUrl"), url("commerceUrl")), SecureTokenStore(desktopSecureStorage("org.stuvvion.commerce")))
    val icon = BitmapPainter(ImageIO.read(object {}.javaClass.getResource("/icon.png")).toComposeImageBitmap())
    application {
        Window(onCloseRequest = ::exitApplication, title = "StuvCommerce", icon = icon, state = rememberWindowState(width = 1280.dp, height = 820.dp)) {
            window.minimumSize = Dimension(380, 560)
            App(container)
        }
    }
}
