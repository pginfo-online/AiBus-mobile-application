package com.worknai.aibus.feature.offers

import androidx.lifecycle.*
import com.worknai.aibus.data.Repository
import com.worknai.aibus.domain.*
import com.worknai.aibus.feature.errorText
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import retrofit2.HttpException

data class Catalog(
    val type: String? = null,
    val items: List<Offer> = emptyList(),
    val next: Int? = null,
    val loading: Boolean = true,
    val error: String? = null,
    val query: String = "",
    val sort: String? = null,
    val refreshing: Boolean = false,
)

data class OfferDetailState(
    val code: String? = null,
    val offer: Offer? = null,
    val loading: Boolean = false,
    val error: String? = null,
)

data class OffersHubState(
    val summary: OffersSummary = OffersSummary(),
    val summaryLoading: Boolean = false,
    val routeBuses: List<Bus> = emptyList(),
    val routeBusesLoading: Boolean = false,
    val routeKey: String? = null,
)

@HiltViewModel
class OffersViewModel
@Inject
constructor(
    private val repo: Repository,
    private val saved: SavedStateHandle,
) : ViewModel() {
    private val current = MutableStateFlow(Catalog())
    val state = current.asStateFlow()

    private val featured = MutableStateFlow<List<Offer>>(emptyList())
    val preview = featured.asStateFlow()

    private val detailCurrent = MutableStateFlow(OfferDetailState())
    val detailState = detailCurrent.asStateFlow()

    private val hubCurrent = MutableStateFlow(OffersHubState())
    val hubState = hubCurrent.asStateFlow()

    private var request: Job? = null
    private var detailJob: Job? = null
    private var summaryJob: Job? = null
    private var routeDealsJob: Job? = null

    init {
        load()
        saved.get<String>("offerCode")?.takeIf { it.isNotBlank() }?.let { openOffer(it) }
    }

    fun load(
        type: String? = current.value.type,
        more: Boolean = false,
        query: String = current.value.query,
        sort: String? = current.value.sort,
        refreshing: Boolean = false,
    ) {
        val old = current.value
        if (more && (old.next == null || request?.isActive == true)) return
        val page = if (more) old.next ?: return else 1
        request?.cancel()
        val sameCriteria = type == old.type && query == old.query && sort == old.sort
        current.value =
            if (sameCriteria) {
                old.copy(loading = !refreshing, refreshing = refreshing, error = null)
            } else {
                Catalog(
                    type = type,
                    items = emptyList(),
                    loading = true,
                    query = query,
                    sort = sort,
                    refreshing = refreshing,
                )
            }
        request =
            viewModelScope.launch {
                try {
                    val response =
                        repo.offers(
                            page = page,
                            type = type,
                            q = query.takeIf { it.isNotBlank() },
                            sort = sort,
                        )
                    ensureActive()
                    val items =
                        (if (more) old.items + response.data else response.data).distinctBy {
                            it.code
                        }
                    current.value =
                        Catalog(
                            type = type,
                            items = items,
                            next = if (response.meta.pagination.hasNextPage) page + 1 else null,
                            loading = false,
                            query = query,
                            sort = sort,
                            refreshing = false,
                        )
                    if (type == null && query.isBlank() && sort == null && !more) {
                        featured.value = items.take(6)
                    }
                } catch (c: CancellationException) {
                    throw c
                } catch (e: Exception) {
                    ensureActive()
                    current.update {
                        it.copy(
                            loading = false,
                            refreshing = false,
                            error = errorText(e, false),
                        )
                    }
                }
            }
    }

    fun setQuery(query: String) {
        val cleaned = query.take(60)
        if (cleaned == current.value.query) return
        load(
            type = current.value.type,
            more = false,
            query = cleaned,
            sort = current.value.sort,
        )
    }

    fun setSort(sort: String?) {
        if (sort == current.value.sort) return
        load(
            type = current.value.type,
            more = false,
            query = current.value.query,
            sort = sort,
        )
    }

    fun refresh(signedIn: Boolean, route: Route?) {
        load(more = false, refreshing = true)
        loadSummary(signedIn)
        if (route != null) {
            hubCurrent.update { it.copy(routeKey = null) }
            loadRouteDeals(route)
        }
    }

    fun loadSummary(signedIn: Boolean) {
        summaryJob?.cancel()
        if (!signedIn) {
            hubCurrent.update { it.copy(summary = OffersSummary(), summaryLoading = false) }
            return
        }
        hubCurrent.update { it.copy(summaryLoading = true) }
        summaryJob =
            viewModelScope.launch {
                try {
                    val summary = repo.offersSummary()
                    ensureActive()
                    hubCurrent.update { it.copy(summary = summary, summaryLoading = false) }
                } catch (c: CancellationException) {
                    throw c
                } catch (_: Exception) {
                    ensureActive()
                    hubCurrent.update { it.copy(summaryLoading = false) }
                }
            }
    }

    fun loadRouteDeals(route: Route?) {
        if (route == null || route.from.providerCityId == route.to.providerCityId) {
            hubCurrent.update { it.copy(routeBuses = emptyList(), routeKey = null, routeBusesLoading = false) }
            return
        }
        val key = "${route.from.providerCityId}:${route.to.providerCityId}:${route.date}"
        if (hubCurrent.value.routeKey == key && hubCurrent.value.routeBuses.isNotEmpty()) return
        routeDealsJob?.cancel()
        hubCurrent.update { it.copy(routeKey = key, routeBusesLoading = true) }
        routeDealsJob =
            viewModelScope.launch(Dispatchers.IO) {
                try {
                    val buses = repo.search(route).filter { it.IsBookingOpen && it.AvailableSeats > 0 }
                    ensureActive()
                    hubCurrent.update {
                        if (it.routeKey == key) {
                            it.copy(
                                routeBuses = buses.sortedBy { bus -> bus.TotalFare }.take(6),
                                routeBusesLoading = false,
                            )
                        } else it
                    }
                } catch (c: CancellationException) {
                    throw c
                } catch (_: Exception) {
                    ensureActive()
                    hubCurrent.update {
                        if (it.routeKey == key) it.copy(routeBusesLoading = false) else it
                    }
                }
            }
    }

    fun openOffer(code: String) {
        val normalized = code.trim().uppercase()
        saved["offerCode"] = normalized
        val cached =
            (current.value.items + featured.value).firstOrNull {
                it.code.equals(normalized, ignoreCase = true)
            }
        detailJob?.cancel()
        detailCurrent.value =
            OfferDetailState(
                code = normalized,
                offer = cached,
                loading = true,
                error = null,
            )
        detailJob =
            viewModelScope.launch {
                try {
                    val fresh = repo.offer(normalized)
                    ensureActive()
                    detailCurrent.value =
                        OfferDetailState(
                            code = normalized,
                            offer = fresh,
                            loading = false,
                            error = null,
                        )
                } catch (c: CancellationException) {
                    throw c
                } catch (e: Exception) {
                    ensureActive()
                    val msg =
                        if (e is HttpException && e.code() == 404)
                            "This offer is no longer available."
                        else errorText(e, false)
                    detailCurrent.update {
                        it.copy(
                            loading = false,
                            error = if (it.offer != null && !(e is HttpException && e.code() == 404)) null else msg,
                        )
                    }
                }
            }
    }

    fun retryOffer() {
        val code = detailCurrent.value.code ?: return
        openOffer(code)
    }

    fun closeOffer() {
        saved.remove<String>("offerCode")
        detailJob?.cancel()
        detailCurrent.value = OfferDetailState()
    }

    suspend fun detail(code: String) = repo.offer(code)
}
