package com.hfuu.schedule.ui

import com.hfuu.schedule.ui.theme.FluidEase
import com.hfuu.schedule.ui.theme.PageSpring
import androidx.compose.animation.core.TargetBasedAnimation
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.AnimationVector1D
import com.hfuu.schedule.ui.theme.trackDelta
import com.hfuu.schedule.ui.theme.Release
import com.hfuu.schedule.ui.theme.TAB_MS
import com.hfuu.schedule.ui.theme.DETAIL_MS
import org.junit.Assert.assertTrue
import com.hfuu.schedule.ui.navigation.Routes
import com.hfuu.schedule.ui.navigation.tabDirection
import org.junit.Assert.assertEquals
import org.junit.Test

class NavigationMotionTest {
    @Test fun grabbingOffCenterDoesNotRecenterAndReversalRetracesThePath() {
        for (rtl in listOf(false, true)) {
            val start = 1.36f
            assertEquals(0f, trackDelta(0f, 375, 4, rtl), .0001f)
            val step = trackDelta(42f, 375, 4, rtl)
            assertEquals(if (rtl) -.448f else .448f, step, .0001f)
            assertEquals(start, start + step + trackDelta(-42f, 375, 4, rtl), .0001f)
        }
    }

    @Test fun aFlickCarriesVelocityButCannotSkipAnUnvisitedTab() {
        assertEquals(1, Release(1.4f, 0f).destination(4))
        assertEquals(2, Release(1.4f, 3f).destination(4))
        assertEquals(1, Release(1.6f, -3f).destination(4))
        assertEquals(0, Release(0f, -10f).destination(4))
        assertEquals(3, Release(3f, 10f).destination(4))
        assertEquals(1, Release(1f, 100f).destination(4))
    }

    @Test fun pageTravelIsContinuousAtCommonRefreshRates() {
        for (hz in listOf(60, 90, 120)) for (duration in listOf(TAB_MS, DETAIL_MS)) {
            val frames = (duration * hz + 999) / 1000
            val values = (0..frames).map { frame ->
                val fraction = (frame * 1000f / (hz * duration)).coerceAtMost(1f)
                FluidEase.transform(fraction)
            }
            val steps = values.zipWithNext { a, b -> b - a }
            assertTrue(steps.first() < .06f)
            assertTrue(steps.all { it in 0f..0.20f })
            assertTrue(steps.last() < .03f)
            println("refresh=$hz duration=$duration first=${steps.first()} max=${steps.max()}")
        }
    }

    @Test fun interruptedSpringStartsAtFingerPositionAndSpeed() {
        for (speed in listOf(-2f, 0f, 2f)) {
            val motion = TargetBasedAnimation(PageSpring, Float.VectorConverter,
                1.4f, 2f, AnimationVector1D(speed))
            assertEquals(1.4f, motion.getValueFromNanos(0), .0001f)
            assertEquals(speed, motion.getVelocityVectorFromNanos(0).value, .001f)
            assertEquals(2f, motion.getValueFromNanos(motion.durationNanos), .001f)
        }
    }

    private val tabs = listOf(Routes.SCHEDULE, Routes.STUDY, Routes.AGENDA, Routes.PROFILE)

    @Test fun tabSwitchesFollowVisualOrderEvenWhenSkippingTabs() {
        tabs.forEachIndexed { i, from ->
            tabs.forEachIndexed { j, to ->
                assertEquals(j.compareTo(i), tabDirection(from, to))
            }
        }
    }

    @Test fun detailsAndStartupNeverLookLikeTabSwitches() {
        val details = listOf(null, Routes.AGENDA_EDITOR, Routes.JWXT_IMPORT, Routes.CHAOXING_LOGIN,
            Routes.ACCOUNT_MANAGE, Routes.TIME_SETTINGS, Routes.SEMESTER_SETTINGS, Routes.UI_STYLE)
        for (tab in tabs) for (detail in details) {
            assertEquals(0, tabDirection(tab, detail))
            assertEquals(0, tabDirection(detail, tab))
        }
    }
}
