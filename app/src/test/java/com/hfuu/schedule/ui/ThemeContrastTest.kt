package com.hfuu.schedule.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.hfuu.schedule.ui.theme.DefaultAppColors
import com.hfuu.schedule.ui.theme.MassesAppColors
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeContrastTest {
    private fun readable(text: Color, surface: Color) {
        val a = text.luminance()
        val b = surface.luminance()
        val ratio = (maxOf(a, b) + .05f) / (minOf(a, b) + .05f)
        assertTrue("$text on $surface has contrast $ratio", ratio >= 4.5f)
    }

    @Test fun navigationAndBodyText() {
        for (theme in listOf(DefaultAppColors, MassesAppColors)) {
            with(theme) {
                for (bg in listOf(surface, background)) {
                    readable(textPrimary, bg)
                    readable(textSecondary, bg)
                    readable(textTertiary, bg)
                    readable(primary, bg)
                }
                readable(surface, ink)
                readable(surface, primary)
                readable(primaryDeep, primaryLight)
            }
        }
    }

    @Test fun everyCoursePalette() {
        for (theme in listOf(DefaultAppColors, MassesAppColors)) {
            theme.coursePalettes.forEach { readable(it.onContainer, it.container) }
        }
    }
}
