package org.stuvvion.commerce.app.android

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import org.stuvvion.commerce.app.AppContainer
import org.stuvvion.commerce.app.core.AppConfig
import org.stuvvion.commerce.app.ui.App

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent { App(container) }
    }

    private companion object {
        // Una instancia por proceso: sobrevive a rotaciones y cambios de configuración.
        val container by lazy { AppContainer(AppConfig(BuildConfig.MANAGEMENT_URL, BuildConfig.COMMERCE_URL)) }
    }
}
