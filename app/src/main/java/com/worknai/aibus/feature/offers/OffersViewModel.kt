package com.worknai.aibus.feature.offers

import androidx.lifecycle.*
import com.worknai.aibus.data.Repository
import com.worknai.aibus.domain.*
import com.worknai.aibus.feature.errorText
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

data class Catalog(
    val type: String? = null,
    val items: List<Offer> = emptyList(),
    val next: Int? = null,
    val loading: Boolean = true,
    val error: String? = null,
)

@HiltViewModel
class OffersViewModel @Inject constructor(private val repo: Repository) : ViewModel() {
    var selectedCode: String? = null
    private val current = MutableStateFlow(Catalog())
    val state = current.asStateFlow()
    private val featured = MutableStateFlow<List<Offer>>(emptyList())
    val preview = featured.asStateFlow()
    private var request: Job? = null

    init {
        load()
    }

    fun load(type: String? = current.value.type, more: Boolean = false) {
        val old = current.value
        val page = if (more) old.next ?: return else 1
        request?.cancel()
        current.value =
            if (type == old.type) old.copy(loading = true, error = null) else Catalog(type)
        request =
            viewModelScope.launch {
                try {
                    val response = repo.offers(page, type)
                    ensureActive()
                    val items =
                        (if (more) old.items + response.data else response.data).distinctBy {
                            it.code
                        }
                    current.value =
                        Catalog(
                            type,
                            items,
                            if (response.meta.pagination.hasNextPage) page + 1 else null,
                            false,
                        )
                    if (type == null && !more) featured.value = items.take(5)
                } catch (e: Exception) {
                    ensureActive()
                    current.update { it.copy(loading = false, error = errorText(e, false)) }
                }
            }
    }

    suspend fun detail(code: String) = repo.offer(code)
}
