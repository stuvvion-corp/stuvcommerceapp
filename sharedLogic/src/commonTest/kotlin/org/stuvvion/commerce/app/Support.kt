package org.stuvvion.commerce.app

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi
import org.stuvvion.commerce.app.core.AppConfig
import org.stuvvion.commerce.app.core.commonConfig

val testConfig = AppConfig("https://management.test", "https://commerce.test")
const val ORG = "11111111-1111-1111-1111-111111111111"

@OptIn(ExperimentalEncodingApi::class)
fun jwt(role: String = "OWNER", org: String? = ORG, exp: Long = 4_102_444_800): String {
    val enc = { s: String -> Base64.UrlSafe.withPadding(Base64.PaddingOption.ABSENT).encode(s.encodeToByteArray()) }
    val orgPart = if (org == null) "" else "\"org_id\":\"$org\","
    return enc("{\"alg\":\"none\"}") + "." + enc("{$orgPart\"role\":\"$role\",\"email\":\"ana@shop.ec\",\"exp\":$exp}") + ".sig"
}

fun MockRequestHandleScope.json(body: String, status: HttpStatusCode = HttpStatusCode.OK): HttpResponseData =
    respond(body, status, headersOf(HttpHeaders.ContentType, "application/json"))

fun mockClient(handler: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData): HttpClient =
    HttpClient(MockEngine { handler(it) }) { commonConfig() }
