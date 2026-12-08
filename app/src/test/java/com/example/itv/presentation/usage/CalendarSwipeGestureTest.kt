package com.example.itv.presentation.usage

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.YearMonth

class CalendarSwipeGestureTest {

    @Test
    fun `latest page maps to current month and earlier pages walk backward cleanly`() {
        val current = YearMonth.of(2026, 12)
        val latest = CalendarMonthPagerPolicy.LATEST_PAGE_INDEX

        assertEquals(current, CalendarMonthPagerPolicy.monthForPage(latest, current))
        assertEquals(YearMonth.of(2026, 11), CalendarMonthPagerPolicy.monthForPage(latest - 1, current))
        assertEquals(YearMonth.of(2025, 12), CalendarMonthPagerPolicy.monthForPage(latest - 12, current))
    }

    @Test
    fun `pageForMonth round-trips accurately and clamps future or ancient months`() {
        val current = YearMonth.of(2026, 12)
        val latest = CalendarMonthPagerPolicy.LATEST_PAGE_INDEX

        assertEquals(latest, CalendarMonthPagerPolicy.pageForMonth(current, current))
        assertEquals(latest - 1, CalendarMonthPagerPolicy.pageForMonth(YearMonth.of(2026, 11), current))
        assertEquals(latest - 6, CalendarMonthPagerPolicy.pageForMonth(YearMonth.of(2026, 6), current))

        // Future month clamps to latest page (cannot swipe into future)
        assertEquals(latest, CalendarMonthPagerPolicy.pageForMonth(YearMonth.of(2027, 3), current))
        // Very old month clamps to page 0
        assertEquals(0, CalendarMonthPagerPolicy.pageForMonth(YearMonth.of(2000, 1), current))
    }
}
