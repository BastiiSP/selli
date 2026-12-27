package com.prehmus.selli.data.notes

import com.prehmus.selli.domain.model.NoteFolder
import com.prehmus.selli.domain.model.NoteFolderColor
import com.prehmus.selli.domain.model.NoteFolderType
import com.prehmus.selli.domain.model.Person
import java.time.Instant
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NoteFolderRowTest {
    @Test
    fun `from and toDomain preserve every field`() {
        val folder = NoteFolder(
            id = "folder-1",
            name = "Rezepte",
            createdBy = Person.MELLI,
            createdAt = Instant.parse("2026-09-14T10:00:00Z"),
            type = NoteFolderType.COLLECTION,
            color = NoteFolderColor.PEACH,
        )

        assertEquals(folder, NoteFolderRow.from(folder).toDomain())
    }

    @Test
    fun `old schema JSON decodes as checklist without color`() {
        val row = Json.decodeFromString<NoteFolderRow>(legacyJson)

        assertEquals("CHECKLIST", row.folderType)
        assertNull(row.colorKey)
        assertEquals(NoteFolderType.CHECKLIST, row.toDomain()?.type)
        assertNull(row.toDomain()?.color)
    }

    @Test
    fun `unknown type and color retain the folder with safe defaults`() {
        val row = Json.decodeFromString<NoteFolderRow>(legacyJson)
            .copy(folderType = "FUTURE_TYPE", colorKey = "future_color")

        assertEquals("folder-1", row.toDomain()?.id)
        assertEquals(NoteFolderType.CHECKLIST, row.toDomain()?.type)
        assertNull(row.toDomain()?.color)
    }

    @Test
    fun `all types and colors survive JSON roundtrip`() {
        val base = checkNotNull(Json.decodeFromString<NoteFolderRow>(legacyJson).toDomain())
        for (type in NoteFolderType.entries) {
            for (color in NoteFolderColor.entries + listOf(null)) {
                val folder = base.copy(type = type, color = color)
                val encoded = Json.encodeToString(NoteFolderRow.from(folder))

                assertEquals(folder, Json.decodeFromString<NoteFolderRow>(encoded).toDomain())
            }
        }
    }

    @Test
    fun `inserts explicitly encode default type and null color`() {
        val row = Json.decodeFromString<NoteFolderRow>(legacyJson)
        val encoded = Json.parseToJsonElement(Json.encodeToString(row)).jsonObject

        assertEquals("CHECKLIST", encoded.getValue("folder_type").jsonPrimitive.content)
        assertEquals(JsonNull, encoded.getValue("color_key"))
    }

    @Test
    fun `invalid person yields null instead of throwing`() {
        val row = NoteFolderRow(
            id = "folder-2",
            name = "Kaputt",
            createdBy = "UNKNOWN",
            createdAt = "2026-09-14T10:00:00Z",
        )

        assertNull(row.toDomain())
    }

    private val legacyJson = """
        {"id":"folder-1","name":"Rezepte","created_by":"MELLI","created_at":"2026-09-14T10:00:00Z"}
    """.trimIndent()
}
