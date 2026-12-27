package com.prehmus.selli.ui.household

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.prehmus.selli.domain.household.HouseholdTask
import com.prehmus.selli.domain.household.isValidTask
import com.prehmus.selli.ui.components.StoryArt
import com.prehmus.selli.ui.components.StoryMotif

private const val MAX_NAME_LENGTH = 60
private const val MIN_POINTS = 1
private const val MAX_POINTS = 99
private val LineBreaks = Regex("[\\n\\r\\u000B\\u000C\\u0085\\u2028\\u2029]")

/**
 * Anlegen bzw. Bearbeiten einer wiederverwendbaren Aufgabe. Name und Punkte leben nur hier,
 * bis gespeichert wird; die Gültigkeit prüft dieselbe Domänenregel wie das ViewModel.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun HouseholdTaskSheet(
    original: HouseholdTask?,
    /** Irgendein Schreibvorgang läuft (inkl. Nachladen) — dann ist alles gesperrt. */
    isSaving: Boolean,
    /** Fortschritt am Speichern-Button nur, wenn gerade diese Aufgabe gespeichert wird. */
    showSaveProgress: Boolean,
    error: String?,
    onSave: (name: String, points: Int) -> Unit,
    onRemove: () -> Unit,
    onDismiss: () -> Unit,
) {
    var name by rememberSaveable(original?.id) { mutableStateOf(original?.name.orEmpty()) }
    var points by rememberSaveable(original?.id) { mutableIntStateOf(original?.points ?: MIN_POINTS) }
    val nameLength = name.trim().let { it.codePointCount(0, it.length) }
    val canSave = isValidTask(name, points) && !isSaving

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
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = if (original == null) "Aufgabe anlegen" else "Aufgabe bearbeiten",
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f).semantics { heading() },
                )
                StoryArt(StoryMotif.HOUSEHOLD, modifier = Modifier.size(44.dp))
            }
            OutlinedTextField(
                value = name,
                // Einzeilig: Zeilenumbrüche aus Einfügungen werden zu Leerzeichen.
                onValueChange = { input -> name = input.replace(LineBreaks, " ") },
                label = { Text("Name") },
                placeholder = { Text("z. B. Bad putzen") },
                singleLine = true,
                isError = nameLength > MAX_NAME_LENGTH,
                supportingText = {
                    Text(
                        text = "$nameLength / $MAX_NAME_LENGTH",
                        modifier = Modifier.fillMaxWidth(),
                        textAlign = TextAlign.End,
                    )
                },
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Sentences,
                    imeAction = ImeAction.Done,
                ),
                enabled = !isSaving,
                modifier = Modifier.fillMaxWidth(),
            )
            PointsStepper(
                points = points,
                enabled = !isSaving,
                onChange = { points = it.coerceIn(MIN_POINTS, MAX_POINTS) },
            )
            if (error != null) {
                Text(
                    text = error,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
            // Bricht bei schmalem Display und großer Schrift um, damit „Speichern" erreichbar bleibt.
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (original != null) {
                    TextButton(onClick = onRemove, enabled = !isSaving) {
                        Text(
                            text = "Entfernen",
                            color = if (isSaving) Color.Unspecified else MaterialTheme.colorScheme.error,
                        )
                    }
                }
                TextButton(onClick = onDismiss, enabled = !isSaving) { Text("Abbrechen") }
                Button(onClick = { onSave(name, points) }, enabled = canSave) {
                    if (showSaveProgress) {
                        CircularProgressIndicator(
                            modifier = Modifier
                                .padding(end = 8.dp)
                                .size(16.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary,
                        )
                    }
                    Text("Speichern")
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PointsStepper(
    points: Int,
    enabled: Boolean,
    onChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Column(modifier = Modifier.widthIn(min = 132.dp).weight(1f).align(Alignment.CenterVertically)) {
            Text("Punkte", style = MaterialTheme.typography.titleSmall)
            Text(
                text = "Wie aufwendig ist die Aufgabe? 1 bis 99.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilledTonalIconButton(
                onClick = { onChange(points - 1) },
                enabled = enabled && points > MIN_POINTS,
                modifier = Modifier.semantics { contentDescription = "Einen Punkt weniger" },
            ) {
                Text("−", style = MaterialTheme.typography.titleLarge, modifier = Modifier.clearAndSetSemantics {})
            }
            Text(
                text = points.toString(),
                style = MaterialTheme.typography.headlineSmall,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .widthIn(min = 40.dp)
                    .semantics(mergeDescendants = true) {
                        contentDescription = pointsLabel(points)
                        liveRegion = LiveRegionMode.Polite
                    },
            )
            FilledTonalIconButton(
                onClick = { onChange(points + 1) },
                enabled = enabled && points < MAX_POINTS,
            ) {
                Icon(Icons.Default.Add, contentDescription = "Einen Punkt mehr")
            }
        }
    }
}
