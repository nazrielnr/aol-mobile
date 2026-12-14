package com.aol.moneytracker.presentation.screens.stats

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.aol.moneytracker.domain.model.FinancialSummary
import com.aol.moneytracker.domain.model.Transaction
import com.aol.moneytracker.domain.model.TransactionType
import com.aol.moneytracker.domain.repository.TransactionRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId
import kotlinx.coroutines.flow.MutableStateFlow

data class CategoryStat(
    val categoryId: String,
    val categoryName: String,
    val totalAmount: Long,
    val count: Int,
    val percentageOfTotal: Float = 0f
)

data class StatsUiState(
    val summary: FinancialSummary = FinancialSummary(),
    val expenseCategories: List<CategoryStat> = emptyList(),
    val incomeCategories: List<CategoryStat> = emptyList(),
    val isLoading: Boolean = false
)

class StatsViewModel(
    repository: TransactionRepository
) : ViewModel() {

    /** The month being reported, or null for everything. */
    private val period = MutableStateFlow<YearMonth?>(null)

    fun setPeriod(month: YearMonth?) {
        period.value = month
    }

    val uiState: StateFlow<StatsUiState> = combine(
        repository.getAllTransactions(),
        period
    ) { all, month ->
        val zone = ZoneId.systemDefault()
        val transactions = all.filter {
            !it.isTransfer && !it.categoryId.equals("transfer", ignoreCase = true) &&
                (month == null || YearMonth.from(Instant.ofEpochMilli(it.dateMillis).atZone(zone)) == month)
        }
        val expenseStats = groupByCategory(transactions.filter { it.type == TransactionType.EXPENSE })
        val incomeStats = groupByCategory(transactions.filter { it.type == TransactionType.INCOME })
        val expense = expenseStats.sumOf { it.totalAmount }
        val income = incomeStats.sumOf { it.totalAmount }

        StatsUiState(
            summary = FinancialSummary(
                totalIncome = income,
                totalExpense = expense
            ),
            expenseCategories = expenseStats,
            incomeCategories = incomeStats,
            isLoading = false
        )
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = StatsUiState(isLoading = true)
    )

    private fun groupByCategory(list: List<Transaction>): List<CategoryStat> {
        val grandTotal = list.sumOf { it.amount }
        return list.groupBy { it.categoryId }
            .map { (catId, items) ->
                val amount = items.sumOf { it.amount }
                val percentage = if (grandTotal > 0) amount.toFloat() / grandTotal.toFloat() else 0f
                CategoryStat(
                    categoryId = catId,
                    categoryName = items.first().categoryName,
                    totalAmount = amount,
                    count = items.size,
                    percentageOfTotal = percentage
                )
            }
            .sortedByDescending { it.totalAmount }
    }

    companion object {
        fun provideFactory(repository: TransactionRepository): ViewModelProvider.Factory {
            return object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return StatsViewModel(repository) as T
                }
            }
        }
    }
}
