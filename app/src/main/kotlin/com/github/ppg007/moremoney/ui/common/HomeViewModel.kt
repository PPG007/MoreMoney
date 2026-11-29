package com.github.ppg007.moremoney.ui.common

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.ppg007.moremoney.AppContainer
import com.github.ppg007.moremoney.data.db.entity.BookEntity
import com.github.ppg007.moremoney.data.db.entity.BudgetEntity
import com.github.ppg007.moremoney.data.db.entity.CategoryEntity
import com.github.ppg007.moremoney.data.db.entity.TxnEntity
import com.github.ppg007.moremoney.models.BudgetCycle
import com.github.ppg007.moremoney.service.BudgetCycleUtil
import com.github.ppg007.moremoney.ui.theme.SeedColors
import com.github.ppg007.moremoney.util.DateUtil
import com.github.ppg007.moremoney.util.ErrorUtil
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate

data class LedgerDayGroup(
  val dayKey: String,
  val cents: Long,
  val txns: List<TxnEntity>,
)

data class HomeData(
  val books: List<BookEntity> = emptyList(),
  val categories: Map<String, CategoryEntity> = emptyMap(),
  val bookById: Map<String, BookEntity> = emptyMap(),
  val txns: List<TxnEntity> = emptyList(),
  val budgets: List<BudgetEntity> = emptyList(),
)

/** 首页摘要卡的预算展示方式。 */
enum class BudgetSummaryMode {
  /** 当前范围没有预算。 */
  NONE,

  /** 单账本：按该账本的预算周期展示总预算、周期内已用与剩余。 */
  CYCLE,

  /** 全账本：预算按账本各自周期设置，不在首页做汇总折算。 */
  PER_BOOK,
}

data class LedgerUiState(
  val loading: Boolean = true,
  val error: String = "",
  val books: List<BookEntity> = emptyList(),
  val categories: Map<String, CategoryEntity> = emptyMap(),
  val bookById: Map<String, BookEntity> = emptyMap(),
  val selectedBookId: String = "",
  val monthKey: String = DateUtil.monthKey(DateUtil.today()),
  val days: List<LedgerDayGroup> = emptyList(),
  /** 摘要卡大数字对应的支出：有预算时为预算周期内支出，否则为当前查看月份支出。 */
  val spentCents: Long = 0,
  /** 摘要卡大数字的标签，如“本年支出”“11月支出”。 */
  val summaryLabel: String = "本月支出",
  val budgetCents: Long = 0,
  /** 预算统计的标签，如“年度预算”，明确金额对应设定周期。 */
  val budgetLabel: String = "预算",
  val budgetMode: BudgetSummaryMode = BudgetSummaryMode.NONE,
  val txnCount: Int = 0,
) {
  fun categoryOf(id: String): CategoryEntity? = categories[id]

  fun categoryName(id: String): String = categories[id]?.name ?: "未分类"

  fun categoryIcon(id: String): String = categories[id]?.icon ?: "ic_cat_other"

  fun categoryColor(id: String): String = categories[id]?.color ?: SeedColors.neutral
}

/**
 * 首页数据与操作：账本/月份切换、预算摘要、删除撤销。
 *
 * 所有数据来自 Room Flow，任何一笔新增/编辑都会自动刷新本月汇总与预算。
 */
class HomeViewModel(private val container: AppContainer) : ViewModel() {
  private val monthKey = MutableStateFlow(DateUtil.monthKey(DateUtil.today()))
  private val selectedBook = MutableStateFlow<String?>(null)

  private val dataFlow =
    combine(
      container.bookRepository.observeAll(),
      container.categoryRepository.observeAll(),
      container.txnRepository.observeActive(),
      container.budgetRepository.observeAll(),
    ) { books, categories, txns, budgets ->
      HomeData(
        books = books,
        categories = categories.associateBy { it.id },
        bookById = books.associateBy { it.id },
        txns = txns,
        budgets = budgets,
      )
    }

  init {
    viewModelScope.launch {
      container.ui.savedTxn.collect {
        val saved = container.ui.consumeSavedTxn() ?: return@collect
        // 只跟随账本，不改变当前查看的月份：记账选到其他月份（尤其是未来）时，
        // 返回首页后仍停留在原来的月份，避免被新流水带着跳走。
        selectedBook.value = saved.bookId
      }
    }
  }

  private val inputsFlow = combine(monthKey, selectedBook) { month, book -> month to book }

  val state: StateFlow<LedgerUiState> =
    combine(dataFlow, inputsFlow, container.settings.state) { data, input, settings ->
      buildState(data, input.first, input.second, settings.defaultBookId)
    }
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LedgerUiState())

  private fun buildState(
    data: HomeData,
    month: String,
    rawSelectedBook: String?,
    settingsBookId: String,
  ): LedgerUiState {
    val activeBooks = data.books.filter { !it.archived }
    val bookIds = activeBooks.map { it.id }
    val effectiveBook =
      when {
        rawSelectedBook == null ->
          settingsBookId.takeIf { it.isNotBlank() && it in bookIds }
            ?: activeBooks.firstOrNull { it.isDefault }?.id
            ?: ""
        rawSelectedBook in bookIds -> rawSelectedBook
        else -> ""
      }
    val selectedIds = if (effectiveBook.isEmpty()) bookIds else listOf(effectiveBook)
    val filteredTxns =
      data.txns.filter {
        it.dayKey.startsWith(month) &&
          (effectiveBook.isEmpty() || it.bookId == effectiveBook)
      }
    val days = ArrayList<LedgerDayGroup>()
    for (txn in filteredTxns) {
      val current = days.lastOrNull()
      if (current == null || current.dayKey != txn.dayKey) {
        days.add(LedgerDayGroup(txn.dayKey, txn.amountCents, listOf(txn)))
      } else {
        days[days.size - 1] = current.copy(cents = current.cents + txn.amountCents, txns = current.txns + txn)
      }
    }
    val today = DateUtil.today()
    val viewDate = DateUtil.parseMonthKey(month).atDay(1)
    val monthSummaryLabel =
      if (month == DateUtil.monthKey(today)) {
        "本月支出"
      } else {
        "${DateUtil.formatMonthCnWithYearIfNeeded(month, today)}支出"
      }
    val monthlySpent = filteredTxns.sumOf { it.amountCents }
    val budgets = data.budgets.filter { it.bookId in selectedIds && it.amountCents > 0 }

    var summaryLabel = monthSummaryLabel
    var summarySpent = monthlySpent
    var budgetCents = 0L
    var budgetLabel = "预算"
    var budgetMode = BudgetSummaryMode.NONE
    if (budgets.isNotEmpty()) {
      val budget = budgets.firstOrNull { it.bookId == effectiveBook }
      if (effectiveBook.isNotEmpty() && budget != null) {
        // 单账本按自身预算周期展示：年预算统计本年、季预算统计本季、月预算统计本月，
        // 金额始终是设定周期的总预算，不折算月均/日均。
        val range = BudgetCycleUtil.range(budget.cycle, viewDate)
        val startKey = DateUtil.dayKey(range.startMs)
        val endKey = DateUtil.dayKey(range.endMs)
        summarySpent =
          data.txns
            .filter { it.bookId == effectiveBook && it.dayKey in startKey..endKey }
            .sumOf { it.amountCents }
        summaryLabel = cycleSummaryLabel(budget.cycle, viewDate, month, today)
        budgetCents = budget.amountCents
        budgetLabel = BudgetCycleUtil.label(budget.cycle)
        budgetMode = BudgetSummaryMode.CYCLE
      } else if (effectiveBook.isEmpty()) {
        // 全账本视图下各账本周期可能不同，不做汇总折算，只提示按账本设置。
        budgetMode = BudgetSummaryMode.PER_BOOK
      }
    }

    return LedgerUiState(
      loading = false,
      books = activeBooks,
      categories = data.categories,
      bookById = data.bookById,
      selectedBookId = effectiveBook,
      monthKey = month,
      days = days,
      spentCents = summarySpent,
      summaryLabel = summaryLabel,
      budgetCents = budgetCents,
      budgetLabel = budgetLabel,
      budgetMode = budgetMode,
      txnCount = filteredTxns.size,
    )
  }

  /** 摘要卡标签：当前周期用“本X支出”，其他周期给出明确的月份/季度/年份。 */
  private fun cycleSummaryLabel(
    cycle: BudgetCycle,
    viewDate: LocalDate,
    month: String,
    today: LocalDate,
  ): String =
    when (cycle) {
      BudgetCycle.MONTH ->
        if (month == DateUtil.monthKey(today)) {
          "本月支出"
        } else {
          "${BudgetCycleUtil.periodLabel(BudgetCycle.MONTH, viewDate, today)}支出"
        }
      BudgetCycle.QUARTER ->
        if (viewDate.year == today.year && (viewDate.monthValue - 1) / 3 == (today.monthValue - 1) / 3) {
          "本季支出"
        } else {
          "${BudgetCycleUtil.periodLabel(BudgetCycle.QUARTER, viewDate, today)}支出"
        }
      BudgetCycle.YEAR ->
        if (viewDate.year == today.year) "本年支出" else "${viewDate.year}年支出"
    }

  fun selectBook(bookId: String) {
    selectedBook.value = bookId
  }

  fun changeMonth(delta: Int) {
    monthKey.value = DateUtil.addMonths(monthKey.value, delta)
  }

  fun deleteTxn(txn: TxnEntity) {
    viewModelScope.launch {
      try {
        container.deleteService.deleteTxn(txn.id)
        container.ui.showSnack("已删除 1 笔", "撤销", 5000) {
          viewModelScope.launch {
            try {
              container.deleteService.undoDelete(txn.id)
            } catch (error: Exception) {
              container.ui.showSnack("撤销失败：${ErrorUtil.messageOf(error)}")
            }
          }
        }
      } catch (error: Exception) {
        container.ui.showSnack("删除失败：${ErrorUtil.messageOf(error)}")
      }
    }
  }
}
