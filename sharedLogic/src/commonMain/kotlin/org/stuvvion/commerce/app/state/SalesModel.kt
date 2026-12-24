package org.stuvvion.commerce.app.state

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.stuvvion.commerce.app.commerce.CommerceApi
import org.stuvvion.commerce.app.commerce.SalesReport
import org.stuvvion.commerce.app.core.ApiResult

class SalesModel(private val api: CommerceApi) {
    private val _state = MutableStateFlow<SalesReport?>(null)
    val state: StateFlow<SalesReport?> = _state.asStateFlow()

    /** Devuelve el error, o null. Al fallar no deja a la vista cifras de otro periodo. */
    suspend fun load(days: Int, zone: String): String? = when (val r = api.salesReport(days, zone)) {
        is ApiResult.Ok -> { _state.value = r.value; null }
        is ApiResult.Failure -> { _state.value = null; r.error.userMessage() }
    }
}
