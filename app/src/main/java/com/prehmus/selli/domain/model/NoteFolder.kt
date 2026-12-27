package com.prehmus.selli.domain.model

import java.time.Instant

enum class NoteFolderType { CHECKLIST, COLLECTION }

enum class NoteFolderColor(val key: String, val displayName: String) {
    LAVENDER("lavender", "Lavendel"),
    MEADOW("meadow", "Wiese"),
    PEACH("peach", "Pfirsich"),
    SKY("sky", "Himmel"),
    ROSE("rose", "Rosé"),
    HONEY("honey", "Honig"),
}

data class NoteFolder(
    val id: String,
    val name: String,
    val createdBy: Person,
    val createdAt: Instant,
    val type: NoteFolderType = NoteFolderType.CHECKLIST,
    val color: NoteFolderColor? = null,
)

data class NoteItem(
    val id: String,
    val folderId: String,
    val text: String,
    val url: String?,
    val previewTitle: String?,
    val previewImageUrl: String?,
    val isChecked: Boolean,
    val checkedAt: Instant?,
    val createdBy: Person,
    val createdAt: Instant,
)
