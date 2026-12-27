package com.prehmus.selli.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import com.prehmus.selli.domain.model.Person
import org.junit.Assert.assertTrue
import org.junit.Test

class StoryContrastTest {
    @Test
    fun `text on measured sky veil remains readable even against the darkest or brightest pixel`() {
        checkContrast(InkText, WarmSurface.copy(alpha = 0.76f).compositeOver(Color.Black))
        checkContrast(MilkText, NightBackground.copy(alpha = 0.76f).compositeOver(Color.White))
    }

    @Test
    fun `paper and cards keep primary and secondary text legible in both themes`() {
        for (ink in listOf(InkText, InkTextSoft)) {
            checkContrast(ink, Color.Black.copy(alpha = 0.12f).compositeOver(WarmBackground))
            checkContrast(ink, WarmSurfaceVariant)
            checkContrast(ink, WarmSurface)
        }
        for (ink in listOf(MilkText, MilkTextSoft)) {
            checkContrast(ink, Color.White.copy(alpha = 0.14f).compositeOver(NightBackground))
            checkContrast(ink, NightSurfaceVariant)
            checkContrast(ink, NightSurface)
        }
    }

    @Test
    fun `both people have legible labels in both modes`() {
        for (dark in listOf(false, true)) {
            for (person in Person.entries) {
                checkContrast(onAccentColor(dark), personLabelColor(person, dark))
            }
        }
    }

    private fun checkContrast(text: Color, background: Color) {
        val a = text.luminance()
        val b = background.luminance()
        val ratio = (maxOf(a, b) + 0.05f) / (minOf(a, b) + 0.05f)
        assertTrue("Text $text on $background has contrast $ratio", ratio >= 4.5f)
    }
}
