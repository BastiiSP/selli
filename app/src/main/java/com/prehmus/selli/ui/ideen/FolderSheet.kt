package com.prehmus.selli.ui.ideen

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.prehmus.selli.domain.model.NoteFolderColor
import com.prehmus.selli.domain.model.NoteFolderType
import com.prehmus.selli.ui.theme.folderAccentColor
import com.prehmus.selli.ui.theme.folderSoftColor
import com.prehmus.selli.ui.theme.onAccentColor

// Beide Symbole sind im bereits eingebundenen material-icons-core enthalten.
private fun folderIcon(type: NoteFolderType): ImageVector = when (type) {
    NoteFolderType.CHECKLIST -> Icons.Default.CheckCircle
    NoteFolderType.COLLECTION -> Icons.AutoMirrored.Filled.List
}

@Composable
internal fun FolderSymbol(type: NoteFolderType, color: NoteFolderColor?) {
    Box(
        modifier = Modifier
            .size(40.dp)
            .background(color?.let { folderSoftColor(it) } ?: MaterialTheme.colorScheme.surfaceVariant, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = folderIcon(type),
            contentDescription = folderTypeLabel(type),
            tint = color?.let { folderAccentColor(it) } ?: MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(24.dp),
        )
    }
}

/** Gemeinsames Sheet für neue und bestehende Ordner; die Vorschau folgt jeder Eingabe. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun FolderSheet(
    title: String,
    initialName: String,
    initialType: NoteFolderType = NoteFolderType.CHECKLIST,
    initialColor: NoteFolderColor? = null,
    isSaving: Boolean,
    error: String?,
    onSave: (String, NoteFolderType, NoteFolderColor?) -> Unit,
    onDismiss: () -> Unit,
) {
    var name by rememberSaveable { mutableStateOf(initialName) }
    var type by rememberSaveable { mutableStateOf(initialType) }
    var color by rememberSaveable { mutableStateOf(initialColor) }
    ModalBottomSheet(
        onDismissRequest = { if (!isSaving) onDismiss() },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            IdeenHeading(title)
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Name") },
                singleLine = true,
                enabled = !isSaving,
                modifier = Modifier.fillMaxWidth(),
            )
            Text("Ordnertyp", style = MaterialTheme.typography.titleSmall)
            Column(
                modifier = Modifier.selectableGroup(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                NoteFolderType.entries.forEach { option ->
                    val selected = type == option
                    val accent = color?.let { folderAccentColor(it) } ?: MaterialTheme.colorScheme.primary
                    val fill = color?.let { folderSoftColor(it) } ?: MaterialTheme.colorScheme.primaryContainer
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(if (selected) fill else MaterialTheme.colorScheme.surface)
                            .border(
                                if (selected) 2.dp else 1.dp,
                                if (selected) accent else MaterialTheme.colorScheme.outline,
                                RoundedCornerShape(16.dp),
                            )
                            .selectable(
                                selected = selected,
                                enabled = !isSaving,
                                role = Role.RadioButton,
                                onClick = { type = option },
                            )
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(
                            imageVector = folderIcon(option),
                            contentDescription = null,
                            tint = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(folderTypeLabel(option), style = MaterialTheme.typography.titleSmall)
                            Text(
                                if (option == NoteFolderType.CHECKLIST) "Einträge abhaken" else "Einträge nur sammeln",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (selected) {
                                    MaterialTheme.colorScheme.onSurface
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            )
                        }
                        RadioButton(selected = selected, onClick = null, enabled = !isSaving)
                    }
                }
            }
            if (initialType == NoteFolderType.CHECKLIST && type == NoteFolderType.COLLECTION) {
                Text(
                    "Häkchen bleiben gespeichert und erscheinen bei Checkliste wieder.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text("Vorschau", style = MaterialTheme.typography.titleSmall)
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 2.dp,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().folderAccentStripe(color).padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    FolderSymbol(type, color)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(name.ifBlank { "Dein Ordner" }, style = MaterialTheme.typography.titleMedium)
                        Text(
                            folderTypeLabel(type),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            Text("Ordnerfarbe", style = MaterialTheme.typography.titleSmall)
            FlowRow(
                modifier = Modifier.fillMaxWidth().selectableGroup(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                (listOf<NoteFolderColor?>(null) + NoteFolderColor.entries).forEach { option ->
                    val isSelected = color == option
                    val fill = option?.let { folderAccentColor(it) } ?: MaterialTheme.colorScheme.surfaceVariant
                    val onFill = if (option == null) MaterialTheme.colorScheme.onSurfaceVariant else onAccentColor()
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .selectable(
                                selected = isSelected,
                                enabled = !isSaving,
                                role = Role.RadioButton,
                                onClick = { color = option },
                            )
                            .semantics {
                                selected = isSelected
                                contentDescription = folderColorDescription(option, isSelected)
                            }
                            .border(
                                if (isSelected) 3.dp else 1.dp,
                                if (isSelected) MaterialTheme.colorScheme.onSurface else Color.Transparent,
                                CircleShape,
                            )
                            .padding(5.dp)
                            .background(fill, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (isSelected || option == null) {
                            Icon(
                                if (isSelected) Icons.Default.Check else Icons.Default.Favorite,
                                contentDescription = null,
                                tint = onFill,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }
                }
            }
            error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            Button(
                onClick = { onSave(name, type, color) },
                enabled = name.isNotBlank() && !isSaving,
                modifier = Modifier.fillMaxWidth(),
            ) { Text(if (isSaving) "Wird gespeichert …" else "Speichern") }
        }
    }
}
