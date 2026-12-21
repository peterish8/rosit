package com.peterish8.rosit.ui

import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.peterish8.rosit.design.RositTheme
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.TemporalAdjusters
import java.time.temporal.WeekFields
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class CalendarLayoutTest {
    @get:Rule val compose = createComposeRule()

    @Test fun narrowCalendarKeepsWeekdaysInSevenColumns() {
        val month = YearMonth.of(2026, 12)
        val start = month.atDay(1).with(TemporalAdjusters.nextOrSame(WeekFields.of(Locale.getDefault()).firstDayOfWeek))
        val dates = (0L..7L).map(start::plusDays).toSet()
        var selected: LocalDate? = null
        compose.setContent {
            RositTheme(darkTheme = false, reducedMotion = true) {
                androidx.compose.foundation.layout.Box(Modifier.width(300.dp)) {
                    Calendar(month, dates, null, {}, { selected = it })
                }
            }
        }
        fun node(date: LocalDate) = compose.onNodeWithContentDescription("${date.display()}, has memories")
        val first = node(start).fetchSemanticsNode().boundsInRoot
        val next = node(start.plusDays(1)).fetchSemanticsNode().boundsInRoot
        val followingWeek = node(start.plusDays(7)).fetchSemanticsNode().boundsInRoot
        assertTrue(next.center.x > first.center.x)
        assertEquals(first.center.x, followingWeek.center.x, 1f)
        node(start.plusDays(1)).assertHasClickAction().performClick()
        compose.runOnIdle { assertEquals(start.plusDays(1), selected) }
    }

    @Test fun largeTextKeepsCalendarAvailable() {
        val month = YearMonth.of(2026, 12)
        val date = month.atDay(8)
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, 2f)) {
                RositTheme(darkTheme = false, reducedMotion = true) {
                    androidx.compose.foundation.layout.Box(Modifier.width(300.dp)) {
                        Calendar(month, setOf(date), null, {}, {})
                    }
                }
            }
        }
        compose.onNodeWithContentDescription("${date.display()}, has memories").assertHasClickAction()
    }
}
