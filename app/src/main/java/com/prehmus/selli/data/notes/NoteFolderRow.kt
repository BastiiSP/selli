package com.prehmus.selli.data.notes

import com.prehmus.selli.domain.model.NoteFolder
import com.prehmus.selli.domain.model.NoteFolderColor
import com.prehmus.selli.domain.model.NoteFolderType
import com.prehmus.selli.domain.model.Person
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter
import kotlinx.serialization.EncodeDefault
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Fehlende neue Spalten bleiben lesbar. Inserts senden Typ und Farbe auch bei Defaults mit:
 * Die Migration für folder_type/color_key muss deshalb vor Auslieferung angewendet sein.
 */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class NoteFolderRow(
    @SerialName("id") val id: String,
    @SerialName("name") val name: String,
    @SerialName("created_by") val createdBy: String,
    @SerialName("created_at") val createdAt: String,
    @EncodeDefault(EncodeDefault.Mode.ALWAYS)
    @SerialName("folder_type") val folderType: String = "CHECKLIST",
    @EncodeDefault(EncodeDefault.Mode.ALWAYS)
    @SerialName("color_key") val colorKey: String? = null,
) {
    companion object
}

fun NoteFolderRow.toDomain(): NoteFolder? {
    val mappedPerson = runCatching { Person.valueOf(createdBy) }.getOrNull() ?: return null
    val mappedCreatedAt = runCatching { OffsetDateTime.parse(createdAt).toInstant() }.getOrNull()
        ?: return null
    return NoteFolder(
        id = id,
        name = name,
        createdBy = mappedPerson,
        createdAt = mappedCreatedAt,
        type = NoteFolderType.entries.firstOrNull { it.name == folderType } ?: NoteFolderType.CHECKLIST,
        color = NoteFolderColor.entries.firstOrNull { it.key == colorKey },
    )
}

fun NoteFolderRow.Companion.from(folder: NoteFolder): NoteFolderRow = NoteFolderRow(
    id = folder.id,
    name = folder.name,
    createdBy = folder.createdBy.name,
    createdAt = DateTimeFormatter.ISO_INSTANT.format(folder.createdAt),
    folderType = folder.type.name,
    colorKey = folder.color?.key,
)
