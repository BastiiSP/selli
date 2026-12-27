package com.prehmus.selli.ui.ideen

import com.prehmus.selli.domain.model.NoteFolderColor
import com.prehmus.selli.domain.model.NoteFolderType
import org.junit.Assert.assertEquals
import org.junit.Test

class FolderLabelsTest {
    @Test
    fun `checklist subtitle counts only open items`() {
        assertEquals("0 offen", folderSubtitle(NoteFolderType.CHECKLIST, 0, 5))
        assertEquals("1 offen", folderSubtitle(NoteFolderType.CHECKLIST, 1, 5))
        assertEquals("3 offen", folderSubtitle(NoteFolderType.CHECKLIST, 3, 5))
    }

    @Test
    fun `collection subtitle uses total and correct singular`() {
        assertEquals("0 Einträge", folderSubtitle(NoteFolderType.COLLECTION, 0, 0))
        assertEquals("1 Eintrag", folderSubtitle(NoteFolderType.COLLECTION, 0, 1))
        assertEquals("5 Einträge", folderSubtitle(NoteFolderType.COLLECTION, 2, 5))
    }

    @Test
    fun `all colors and standard have accessible selection labels`() {
        (listOf<NoteFolderColor?>(null) + NoteFolderColor.entries).forEach { color ->
            val expected = color?.displayName ?: "Standard"
            assertEquals(expected, folderColorDescription(color, false))
            assertEquals("$expected, ausgewählt", folderColorDescription(color, true))
        }
    }

    @Test
    fun `type labels distinguish preview and symbol semantics`() {
        assertEquals("Checkliste", folderTypeLabel(NoteFolderType.CHECKLIST))
        assertEquals("Sammlung", folderTypeLabel(NoteFolderType.COLLECTION))
    }
}
