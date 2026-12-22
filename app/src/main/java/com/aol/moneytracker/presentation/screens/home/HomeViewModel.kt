package com.aol.moneytracker.presentation.screens.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.aol.moneytracker.domain.model.Transaction
import com.aol.moneytracker.domain.model.TransactionType
import com.aol.moneytracker.domain.repository.TransactionRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId

class HomeViewModel(
    private val repository: TransactionRepository
) : ViewModel() {

    private val _filter = MutableStateFlow(TransactionFilter.ALL)
    private val _searchQuery = MutableStateFlow("")

    /** The month shown on Home, or null for everything. */
    private val period = MutableStateFlow<YearMonth?>(null)

    fun setPeriod(month: YearMonth?) {
        period.value = month
    }

    val uiState: StateFlow<HomeUiState> = combine(
        repository.getAllTransactions(),
        period,
        _filter,
        _searchQuery,
        com.aol.moneytracker.util.LanguageManager.currentLanguage
    ) { allTransactions, month, filter, query, _ ->
        val zone = ZoneId.systemDefault()
        val inPeriod = HomePeriod.transactionsIn(allTransactions, month, zone)
        val filtered = inPeriod.filter { item ->
            val matchesFilter = when (filter) {
                TransactionFilter.ALL -> true
                TransactionFilter.EXPENSE -> item.type == TransactionType.EXPENSE
                TransactionFilter.INCOME -> item.type == TransactionType.INCOME
            }
            val matchesQuery = if (query.isBlank()) {
                true
            } else {
                item.title.contains(query, ignoreCase = true) ||
                        item.categoryName.contains(query, ignoreCase = true) ||
                        item.note.contains(query, ignoreCase = true)
            }
            matchesFilter && matchesQuery
        }

        // Grouped by date first, so that each day is named once rather than once per row.
        val grouped = filtered
            .groupBy { Instant.ofEpochMilli(it.dateMillis).atZone(zone).toLocalDate() }
            .values
            .associateBy { com.aol.moneytracker.util.DateFormatter.formatDateGroup(it.first().dateMillis) }

        HomeUiState(
            allTransactions = allTransactions,
            transactions = filtered,
            groupedTransactions = grouped,
            summary = HomePeriod.summaryOf(inPeriod),
            selectedFilter = filter,
            searchQuery = query,
            isLoading = false
        )
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = HomeUiState(isLoading = true)
    )

    fun onFilterChange(filter: TransactionFilter) {
        _filter.value = filter
    }

    fun onSearchQueryChange(query: String) {
        _searchQuery.value = query
    }

    fun deleteTransaction(id: Long) {
        viewModelScope.launch {
            repository.deleteTransaction(id)
        }
    }

    fun addTransaction(transaction: Transaction, onResult: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            val success = runCatching { repository.insertTransaction(transaction) }.isSuccess
            onResult(success)
        }
    }

    fun updateTransaction(transaction: Transaction) {
        viewModelScope.launch {
            repository.updateTransaction(transaction)
        }
    }

    companion object {
        fun provideFactory(repository: TransactionRepository): ViewModelProvider.Factory {
            return object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return HomeViewModel(repository) as T
                }
            }
        }
    }
}
