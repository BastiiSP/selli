package com.prehmus.selli.ui.ideen

import com.prehmus.selli.domain.model.NoteFolderColor
import com.prehmus.selli.domain.model.NoteFolderType

internal fun folderTypeLabel(type: NoteFolderType): String = when (type) {
    NoteFolderType.CHECKLIST -> "Checkliste"
    NoteFolderType.COLLECTION -> "Sammlung"
}

internal fun folderSubtitle(type: NoteFolderType, openCount: Int, totalCount: Int): String = when (type) {
    NoteFolderType.CHECKLIST -> "$openCount offen"
    NoteFolderType.COLLECTION -> if (totalCount == 1) "1 Eintrag" else "$totalCount Einträge"
}

internal fun folderColorDescription(color: NoteFolderColor?, selected: Boolean): String {
    val name = color?.displayName ?: "Standard"
    return if (selected) "$name, ausgewählt" else name
}
