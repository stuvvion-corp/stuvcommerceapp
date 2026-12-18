package org.stuvvion.commerce.app.core

/**
 * Direcciones de los servicios. La app habla con dos backends:
 * - Management: inicio de sesión del cliente (`/api/v1/tenant/auth/...`), que emite el JWT con `org_id` y `role`.
 * - StuvCommerce: API del comerciante (`/api/v1/admin/...`), que valida ese JWT con el JWKS de Management.
 */
data class AppConfig(val managementUrl: String, val commerceUrl: String) {
    init {
        require(managementUrl.startsWith("http")) { "managementUrl must be an http(s) URL" }
        require(commerceUrl.startsWith("http")) { "commerceUrl must be an http(s) URL" }
    }
    val management: String get() = managementUrl.trimEnd('/')
    val commerce: String get() = commerceUrl.trimEnd('/')
}
