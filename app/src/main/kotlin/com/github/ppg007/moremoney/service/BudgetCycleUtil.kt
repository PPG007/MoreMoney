package com.github.ppg007.moremoney.service

import com.github.ppg007.moremoney.models.BudgetCycle
import com.github.ppg007.moremoney.util.DateRange
import com.github.ppg007.moremoney.util.DateUtil
import java.time.LocalDate
import java.time.LocalTime

/**
 * 预算周期计算与展示文案。
 *
 * 一个账本只保存一个“周期 + 金额”，金额就是该周期的总预算；
 * 不做月均/日均或跨周期折算，避免出现平均月预算、平均日预算这类派生值。
 */
object BudgetCycleUtil {
  fun startOf(cycle: BudgetCycle, today: LocalDate = DateUtil.today()): LocalDate =
    when (cycle) {
      BudgetCycle.YEAR -> today.withDayOfYear(1)
      BudgetCycle.QUARTER -> {
        val firstMonth = ((today.monthValue - 1) / 3) * 3 + 1
        LocalDate.of(today.year, firstMonth, 1)
      }
      BudgetCycle.MONTH -> today.withDayOfMonth(1)
    }

  fun endOf(cycle: BudgetCycle, today: LocalDate = DateUtil.today()): LocalDate =
    when (cycle) {
      BudgetCycle.YEAR -> startOf(cycle, today).plusYears(1).minusDays(1)
      BudgetCycle.QUARTER -> startOf(cycle, today).plusMonths(3).minusDays(1)
      BudgetCycle.MONTH -> startOf(cycle, today).plusMonths(1).minusDays(1)
    }

  fun range(cycle: BudgetCycle, today: LocalDate = DateUtil.today()): DateRange {
    val zone = DateUtil.zone()
    val start = startOf(cycle, today)
    val end = endOf(cycle, today)
    return DateRange(
      startMs = start.atStartOfDay(zone).toInstant().toEpochMilli(),
      endMs = end.atTime(LocalTime.of(23, 59, 59, 999_000_000)).atZone(zone).toInstant().toEpochMilli(),
    )
  }

  /** 按周期前后平移：月度 ±n 月、季度 ±3n 月、年度 ±n 年。 */
  fun shift(cycle: BudgetCycle, date: LocalDate, periods: Int): LocalDate =
    when (cycle) {
      BudgetCycle.YEAR -> date.plusYears(periods.toLong())
      BudgetCycle.QUARTER -> date.plusMonths(3L * periods)
      BudgetCycle.MONTH -> date.plusMonths(periods.toLong())
    }

  /**
   * 周期展示文案：同年省略年份（`12月` / `第4季度`），跨年补全年份（`2027年3月`）。
   */
  fun periodLabel(cycle: BudgetCycle, date: LocalDate, today: LocalDate = DateUtil.today()): String =
    when (cycle) {
      BudgetCycle.YEAR -> "${date.year}年"
      BudgetCycle.QUARTER -> {
        val quarter = (date.monthValue - 1) / 3 + 1
        if (date.year == today.year) "第${quarter}季度" else "${date.year}年第${quarter}季度"
      }
      BudgetCycle.MONTH ->
        if (date.year == today.year) "${date.monthValue}月" else "${date.year}年${date.monthValue}月"
    }

  fun label(cycle: BudgetCycle): String =
    when (cycle) {
      BudgetCycle.YEAR -> "年度预算"
      BudgetCycle.QUARTER -> "季度预算"
      BudgetCycle.MONTH -> "月度预算"
    }

  fun shortLabel(cycle: BudgetCycle): String =
    when (cycle) {
      BudgetCycle.YEAR -> "本年"
      BudgetCycle.QUARTER -> "本季"
      BudgetCycle.MONTH -> "本月"
    }

  fun repeatLabel(cycle: BudgetCycle): String =
    when (cycle) {
      BudgetCycle.YEAR -> "每年"
      BudgetCycle.QUARTER -> "每季度"
      BudgetCycle.MONTH -> "每月"
    }
}
