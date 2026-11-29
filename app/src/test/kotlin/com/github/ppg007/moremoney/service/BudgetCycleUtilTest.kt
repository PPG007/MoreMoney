package com.github.ppg007.moremoney.service

import com.github.ppg007.moremoney.models.BudgetCycle
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class BudgetCycleUtilTest {
  @Test
  fun monthRangeBoundaries() {
    val today = LocalDate.of(2026, 11, 15)
    assertEquals(LocalDate.of(2026, 11, 1), BudgetCycleUtil.startOf(BudgetCycle.MONTH, today))
    assertEquals(LocalDate.of(2026, 11, 30), BudgetCycleUtil.endOf(BudgetCycle.MONTH, today))
  }

  @Test
  fun quarterRangeCoversThreeMonths() {
    val today = LocalDate.of(2026, 8, 15)
    assertEquals(LocalDate.of(2026, 7, 1), BudgetCycleUtil.startOf(BudgetCycle.QUARTER, today))
    assertEquals(LocalDate.of(2026, 9, 30), BudgetCycleUtil.endOf(BudgetCycle.QUARTER, today))
  }

  @Test
  fun quarterStartsAtCorrectMonth() {
    assertEquals(
      LocalDate.of(2026, 1, 1),
      BudgetCycleUtil.startOf(BudgetCycle.QUARTER, LocalDate.of(2026, 1, 10)),
    )
    assertEquals(
      LocalDate.of(2026, 4, 1),
      BudgetCycleUtil.startOf(BudgetCycle.QUARTER, LocalDate.of(2026, 6, 30)),
    )
    assertEquals(
      LocalDate.of(2026, 7, 1),
      BudgetCycleUtil.startOf(BudgetCycle.QUARTER, LocalDate.of(2026, 7, 1)),
    )
    assertEquals(
      LocalDate.of(2026, 10, 1),
      BudgetCycleUtil.startOf(BudgetCycle.QUARTER, LocalDate.of(2026, 12, 31)),
    )
  }

  @Test
  fun yearRangeBoundaries() {
    val today = LocalDate.of(2026, 8, 15)
    assertEquals(LocalDate.of(2026, 1, 1), BudgetCycleUtil.startOf(BudgetCycle.YEAR, today))
    assertEquals(LocalDate.of(2026, 12, 31), BudgetCycleUtil.endOf(BudgetCycle.YEAR, today))
  }

  @Test
  fun shiftsByCycle() {
    val today = LocalDate.of(2026, 11, 15)
    assertEquals(today, BudgetCycleUtil.shift(BudgetCycle.MONTH, today, 0))
    assertEquals(LocalDate.of(2026, 12, 15), BudgetCycleUtil.shift(BudgetCycle.MONTH, today, 1))
    assertEquals(LocalDate.of(2027, 2, 15), BudgetCycleUtil.shift(BudgetCycle.QUARTER, today, 1))
    assertEquals(LocalDate.of(2027, 11, 15), BudgetCycleUtil.shift(BudgetCycle.YEAR, today, 1))
  }

  @Test
  fun periodLabelsOmitCurrentYear() {
    val today = LocalDate.of(2026, 11, 15)
    assertEquals("11月", BudgetCycleUtil.periodLabel(BudgetCycle.MONTH, today, today))
    assertEquals("12月", BudgetCycleUtil.periodLabel(BudgetCycle.MONTH, LocalDate.of(2026, 12, 1), today))
    assertEquals("2027年2月", BudgetCycleUtil.periodLabel(BudgetCycle.MONTH, LocalDate.of(2027, 2, 1), today))
    assertEquals("第4季度", BudgetCycleUtil.periodLabel(BudgetCycle.QUARTER, today, today))
    assertEquals("2027年第1季度", BudgetCycleUtil.periodLabel(BudgetCycle.QUARTER, LocalDate.of(2027, 2, 1), today))
    assertEquals("2026年", BudgetCycleUtil.periodLabel(BudgetCycle.YEAR, today, today))
    assertEquals("2027年", BudgetCycleUtil.periodLabel(BudgetCycle.YEAR, LocalDate.of(2027, 2, 1), today))
  }

  @Test
  fun labelsAreStable() {
    assertEquals("年度预算", BudgetCycleUtil.label(BudgetCycle.YEAR))
    assertEquals("季度预算", BudgetCycleUtil.label(BudgetCycle.QUARTER))
    assertEquals("月度预算", BudgetCycleUtil.label(BudgetCycle.MONTH))
    assertEquals("本年", BudgetCycleUtil.shortLabel(BudgetCycle.YEAR))
    assertEquals("每季度", BudgetCycleUtil.repeatLabel(BudgetCycle.QUARTER))
  }
}
