package com.example.itv.presentation.usage

import java.time.YearMonth
import java.time.temporal.ChronoUnit

/**
 * Pure page-index <-> YearMonth mapping for HorizontalPager-based calendars.
 *
 * The rightmost page ([LATEST_PAGE_INDEX]) always represents [currentYearMonth],
 * so native HorizontalPager physics naturally allow swiping right into past months
 * and smoothly block swiping past the current month into the future.
 */
internal object CalendarMonthPagerPolicy {
    const val TOTAL_MONTH_PAGES: Int = 120
    val LATEST_PAGE_INDEX: Int = TOTAL_MONTH_PAGES - 1

    fun monthForPage(page: Int, currentYearMonth: YearMonth): YearMonth {
        val monthsBack = (LATEST_PAGE_INDEX - page).coerceIn(0, LATEST_PAGE_INDEX).toLong()
        return currentYearMonth.minusMonths(monthsBack)
    }

    fun pageForMonth(month: YearMonth, currentYearMonth: YearMonth): Int {
        val monthsBack = ChronoUnit.MONTHS.between(month, currentYearMonth).toInt()
        return (LATEST_PAGE_INDEX - monthsBack).coerceIn(0, LATEST_PAGE_INDEX)
    }
}
