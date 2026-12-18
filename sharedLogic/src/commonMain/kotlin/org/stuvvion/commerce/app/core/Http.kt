package org.stuvvion.commerce.app.core

import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json

val AppJson = Json { ignoreUnknownKeys = true; explicitNulls = false; encodeDefaults = true }

/** Cliente con el motor de cada plataforma (OkHttp, Darwin, JS). Los tests usan MockEngine con [configure]. */
expect fun platformHttpClient(configure: HttpClientConfig<*>.() -> Unit = {}): HttpClient

fun HttpClientConfig<*>.commonConfig() {
    expectSuccess = false
    install(ContentNegotiation) { json(AppJson) }
    install(HttpTimeout) { requestTimeoutMillis = 20_000; connectTimeoutMillis = 10_000 }
}
