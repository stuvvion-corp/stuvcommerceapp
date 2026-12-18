package org.stuvvion.commerce.app.core

import io.ktor.client.call.body
import io.ktor.client.statement.HttpResponse
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.Serializable

/** Resultado de una llamada: nunca lanza por errores HTTP o de red; la UI decide qué mostrar. */
sealed class ApiResult<out T> {
    data class Ok<T>(val value: T) : ApiResult<T>()
    data class Failure(val error: ApiError) : ApiResult<Nothing>()

    fun getOrNull(): T? = (this as? Ok)?.value
}

/** `status` 0 = fallo de red. `code` viene del cuerpo de error de StuvCommerce (`not_found`, `conflict`, `subscription_required`…). */
data class ApiError(val status: Int, val code: String, val message: String) {
    val isUnauthorized: Boolean get() = status == 401
    val isForbidden: Boolean get() = status == 403
    val isPlanLimit: Boolean get() = status == 402

    /** Texto para la persona: nunca trazas ni detalles internos. */
    fun userMessage(): String = when {
        status == 0 -> "Sin conexión con el servidor. Revisa tu red e inténtalo de nuevo."
        isUnauthorized -> "Tu sesión expiró. Vuelve a iniciar sesión."
        isForbidden -> "Solo el propietario de la organización puede hacer este cambio."
        isPlanLimit -> "Tu plan no permite esta operación ($message)."
        status == 404 -> "No se encontró el recurso."
        status == 409 -> "Ya existe un registro con esos datos."
        status in 400..499 -> message
        else -> "El servicio no está disponible en este momento. Inténtalo más tarde."
    }
}

@Serializable
internal data class ErrorBody(val code: String = "error", val message: String = "")

internal suspend inline fun <reified T> safeCall(block: () -> HttpResponse): ApiResult<T> = try {
    val response = block()
    if (response.status.isSuccess()) {
        ApiResult.Ok(response.body<T>())
    } else {
        val body = runCatching { response.body<ErrorBody>() }.getOrNull()
        ApiResult.Failure(ApiError(response.status.value, body?.code ?: "http_${response.status.value}", body?.message ?: response.status.description))
    }
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    ApiResult.Failure(ApiError(0, "network", e.message ?: "network error"))
}
