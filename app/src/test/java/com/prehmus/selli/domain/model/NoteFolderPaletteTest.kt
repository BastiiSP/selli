package com.prehmus.selli.domain.model

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NoteFolderPaletteTest {
    @Test
    fun `palette keys are unique lowercase identifiers with names`() {
        val colors = NoteFolderColor.entries

        assertEquals(colors.size, colors.map { it.key }.toSet().size)
        assertTrue(colors.all { it.key.matches(Regex("[a-z]+(?:_[a-z]+)*")) })
        assertTrue(colors.all { it.displayName.isNotBlank() })
    }

    @Test
    fun `migration constraints exactly match domain palette and types`() {
        val projectRoot = generateSequence(File(checkNotNull(System.getProperty("user.dir")))) { it.parentFile }
            .first { File(it, "supabase/migrations").isDirectory }
        val sql = File(
            projectRoot,
            "supabase/migrations/20261024120000_selli_note_folder_type_color.sql",
        ).readText()

        assertEquals(NoteFolderColor.entries.map { it.key }.toSet(), constraintValues(sql, "color_key"))
        assertEquals(NoteFolderType.entries.map { it.name }.toSet(), constraintValues(sql, "folder_type"))
    }

    private fun constraintValues(sql: String, column: String): Set<String> {
        val values = checkNotNull(Regex("$column\\s+in\\s*\\(([^)]+)\\)").find(sql)) {
            "Missing SQL constraint for $column"
        }.groupValues[1]
        return Regex("'([^']+)'").findAll(values).map { it.groupValues[1] }.toSet()
    }
}
