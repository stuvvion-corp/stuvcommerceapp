package org.stuvvion.commerce.app.ui

import androidx.compose.ui.window.ComposeUIViewController
import org.stuvvion.commerce.app.AppContainer
import org.stuvvion.commerce.app.auth.KeychainSecureStorage
import org.stuvvion.commerce.app.auth.SecureTokenStore
import org.stuvvion.commerce.app.core.AppConfig

private var container: AppContainer? = null

/** Llamado desde Swift con las URLs del Info.plist del ambiente. */
fun MainViewController(managementUrl: String, commerceUrl: String) = ComposeUIViewController {
    val c = container ?: AppContainer(AppConfig(managementUrl, commerceUrl), SecureTokenStore(KeychainSecureStorage())).also { container = it }
    App(c)
}
