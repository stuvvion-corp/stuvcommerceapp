package org.stuvvion.commerce.app.state

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.stuvvion.commerce.app.commerce.CommerceApi
import org.stuvvion.commerce.app.commerce.ObservabilityOverview
import org.stuvvion.commerce.app.commerce.RecordedRequest
import org.stuvvion.commerce.app.core.ApiResult

enum class ObservedPeriod(val key: String, val label: String) { Day("24h", "24 horas"), Week("7d", "7 días"), Month("30d", "30 días") }
enum class RequestFilter(val status: String?, val label: String) { All(null, "Todas"), ClientErrors("4xx", "Errores 4xx"), ServerErrors("5xx", "Errores 5xx") }

data class ObservabilityState(
    val period: ObservedPeriod = ObservedPeriod.Week,
    val filter: RequestFilter = RequestFilter.All,
    val overview: ObservabilityOverview? = null,
    val requests: List<RecordedRequest> = emptyList(),
    val nextBefore: Long? = null,
    val loading: Boolean = false,
    val error: String? = null,
)

/** Los datos anteriores siguen a la vista mientras se recarga; una carga nueva cancela la que estuviera en curso. */
class ObservabilityModel(private val api: CommerceApi, private val scope: CoroutineScope) {
    private val _state = MutableStateFlow(ObservabilityState())
    val state: StateFlow<ObservabilityState> = _state.asStateFlow()
    private var job: Job? = null

    fun select(period: ObservedPeriod) { _state.update { it.copy(period = period) }; refresh() }

    fun refresh() = load {
        val s = state.value
        when (val r = api.observability(s.period.key)) {
            is ApiResult.Failure -> _state.update { it.copy(error = r.error.userMessage()) }
            is ApiResult.Ok -> { _state.update { it.copy(overview = r.value) }; page(null) }
        }
    }

    fun filter(filter: RequestFilter) { _state.update { it.copy(filter = filter) }; load { page(null) } }
    fun more() { state.value.nextBefore?.let { before -> load { page(before) } } }

    private suspend fun page(before: Long?) {
        val s = state.value
        when (val r = api.requests(s.period.key, s.filter.status, before)) {
            is ApiResult.Failure -> _state.update { it.copy(error = r.error.userMessage()) }
            is ApiResult.Ok -> _state.update { it.copy(requests = if (before == null) r.value.items else it.requests + r.value.items, nextBefore = r.value.nextBefore) }
        }
    }

    private fun load(block: suspend () -> Unit) {
        job?.cancel()
        _state.update { it.copy(loading = true, error = null) }
        job = scope.launch { block(); _state.update { it.copy(loading = false) } }
    }
}
