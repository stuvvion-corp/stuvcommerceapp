package org.stuvvion.commerce.app.web

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.window.ComposeViewport
import kotlinx.browser.document
import org.stuvvion.commerce.app.AppContainer
import org.stuvvion.commerce.app.core.AppConfig
import org.stuvvion.commerce.app.ui.App

/** Las URLs se leen de `<meta name="stuvcommerce:*">` en index.html para cambiar de ambiente sin recompilar. */
private fun meta(name: String, default: String): String =
    document.querySelector("meta[name='stuvcommerce:$name']")?.getAttribute("content")?.takeIf { it.isNotBlank() } ?: default

@OptIn(ExperimentalComposeUiApi::class)
fun main() {
    val container = AppContainer(AppConfig(meta("management-url", "http://localhost:8080"), meta("commerce-url", "http://localhost:8081")))
    ComposeViewport(document.body!!) { App(container) }
}
