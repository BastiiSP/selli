package com.prehmus.selli.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.prehmus.selli.domain.model.NoteFolderColor
import org.junit.Assert.assertTrue
import org.junit.Test

class FolderColorContrastTest {
    @Test
    fun `folder symbols and selection checks remain legible in both themes`() {
        for (dark in listOf(false, true)) {
            for (color in NoteFolderColor.entries) {
                val accent = folderAccentColor(color, dark)
                assertTrue(
                    "$color symbol, dark=$dark",
                    contrast(accent, folderSoftColor(color, dark)) >= 4.5f,
                )
                assertTrue(
                    "$color selection check, dark=$dark",
                    contrast(onAccentColor(dark), accent) >= 4.5f,
                )
            }
        }
    }

    private fun contrast(a: Color, b: Color): Float {
        val first = a.luminance()
        val second = b.luminance()
        return (maxOf(first, second) + 0.05f) / (minOf(first, second) + 0.05f)
    }
}
