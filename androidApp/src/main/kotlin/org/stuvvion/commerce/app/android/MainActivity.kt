package org.stuvvion.commerce.app.android

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import org.stuvvion.commerce.app.AppContainer
import org.stuvvion.commerce.app.auth.AndroidSecureStorage
import org.stuvvion.commerce.app.auth.SecureTokenStore
import org.stuvvion.commerce.app.core.AppConfig
import org.stuvvion.commerce.app.ui.App

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val app = container ?: AppContainer(
            AppConfig(BuildConfig.MANAGEMENT_URL, BuildConfig.COMMERCE_URL),
            SecureTokenStore(AndroidSecureStorage(applicationContext)),
        ).also { container = it }
        setContent { App(app) }
    }

    private companion object {
        // Una instancia por proceso: sobrevive a rotaciones y cambios de configuración.
        var container: AppContainer? = null
    }
}
