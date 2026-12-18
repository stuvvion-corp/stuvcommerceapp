package org.stuvvion.commerce.app.desktop

import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import org.stuvvion.commerce.app.AppContainer
import org.stuvvion.commerce.app.core.AppConfig
import org.stuvvion.commerce.app.ui.App

/** URLs por variables de entorno (por defecto, servicios locales de desarrollo). */
fun main() = application {
    val container = AppContainer(
        AppConfig(
            managementUrl = System.getenv("STUVCOMMERCE_MANAGEMENT_URL") ?: "http://localhost:8080",
            commerceUrl = System.getenv("STUVCOMMERCE_COMMERCE_URL") ?: "http://localhost:8081",
        ),
    )
    Window(onCloseRequest = ::exitApplication, title = "StuvCommerce", state = rememberWindowState(width = 1280.dp, height = 820.dp)) { App(container) }
}
