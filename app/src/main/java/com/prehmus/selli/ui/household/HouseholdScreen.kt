package com.prehmus.selli.ui.household

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.prehmus.selli.R
import com.prehmus.selli.domain.household.HouseholdEntry
import com.prehmus.selli.domain.household.HouseholdPeriod
import com.prehmus.selli.domain.household.HouseholdSnapshot
import com.prehmus.selli.domain.household.HouseholdTask
import com.prehmus.selli.domain.model.Person
import com.prehmus.selli.ui.components.CloudInitialLoading
import com.prehmus.selli.ui.components.CloudIssue
import com.prehmus.selli.ui.components.CloudIssueBanner
import com.prehmus.selli.ui.components.CloudLoadFailedState
import com.prehmus.selli.ui.components.CloudReconfirmUi
import com.prehmus.selli.ui.components.PersonAvatar
import com.prehmus.selli.ui.components.StoryArt
import com.prehmus.selli.ui.components.StoryMotif
import com.prehmus.selli.ui.components.storyPaper
import com.prehmus.selli.ui.theme.personColor

/** Unterseite von „Wir" — bewusst kein eigenes Ziel in der Bottom-Navigation. */
const val HOUSEHOLD_ROUTE = "household"

private const val SUBJECT = "Haushaltsdaten"

/** Darstellungsreihenfolge passend zum Lila-Grün-Verlauf: Melli links, Basti rechts. */
private val PersonOrder = listOf(Person.MELLI, Person.BASTI)

/**
 * Haushalt: Aufgaben per Tap als erledigt eintragen, die aktuellen Erledigungen sehen und
 * die Verteilung pro Zeitraum vergleichen. Sitzt im Gerüst (globaler Header und
 * Bottom-Navigation bleiben, „Wir" ist hervorgehoben) und bringt eine eigene Zurück-Leiste mit.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HouseholdScreen(
    viewModel: HouseholdViewModel,
    reconfirm: CloudReconfirmUi,
    onReconfirm: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val uiState by viewModel.uiState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(uiState.userMessage) {
        uiState.userMessage?.let { message ->
            snackbarHostState.showSnackbar(message)
            viewModel.consumeUserMessage()
        }
    }

    // Kein Realtime-Sync: beim Wiederkehren nachladen (das erste Öffnen lädt bereits das ViewModel),
    // sonst nur manuell und nach Änderungen.
    LifecycleResumeEffect(Unit) {
        viewModel.onResume()
        onPauseOrDispose { }
    }

    Column(modifier = modifier.fillMaxSize().storyPaper()) {
        HouseholdTopBar(
            isRefreshing = uiState.isRefreshing,
            onBack = onBack,
            onRefresh = viewModel::refresh,
        )
        Scaffold(
            modifier = Modifier.weight(1f),
            containerColor = Color.Transparent,
            // Liegt zwischen globalem Header und Bottom-Navigation — keine Systemleisten-Insets.
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            snackbarHost = { SnackbarHost(snackbarHostState) },
        ) { innerPadding ->
            PullToRefreshBox(
                isRefreshing = uiState.isRefreshing,
                onRefresh = viewModel::refresh,
                modifier = Modifier
                    .padding(innerPadding)
                    .fillMaxSize(),
            ) {
                val loadIssue = uiState.loadIssue
                when {
                    !uiState.hasLoaded && loadIssue != null -> CloudLoadFailedState(
                        issue = loadIssue,
                        subject = SUBJECT,
                        reconfirm = reconfirm,
                        onRetry = viewModel::retry,
                        onReconfirm = onReconfirm,
                        modifier = Modifier.fillMaxSize(),
                    )
                    !uiState.hasLoaded -> CloudInitialLoading(
                        subject = SUBJECT,
                        modifier = Modifier.fillMaxSize(),
                    )
                    else -> HouseholdContent(
                        uiState = uiState,
                        reconfirm = reconfirm,
                        onRetry = viewModel::retry,
                        onReconfirm = onReconfirm,
                        onSelectPeriod = viewModel::selectPeriod,
                        onComplete = viewModel::complete,
                        onNewTask = viewModel::openNewTask,
                        onEditTask = viewModel::openEditTask,
                        onUndo = viewModel::beginUndo,
                    )
                }
            }
        }
    }

    uiState.editor?.let { editor ->
        HouseholdTaskSheet(
            original = editor.original,
            isSaving = uiState.isWriting,
            showSaveProgress = uiState.pendingWrite == HouseholdWrite.SaveTask,
            error = uiState.editorError,
            onSave = viewModel::saveTask,
            onRemove = { editor.original?.let(viewModel::beginRemoveTask) },
            onDismiss = viewModel::dismissEditor,
        )
    }

    uiState.removingTask?.let { task ->
        val isRemoving = uiState.pendingWrite == HouseholdWrite.RemoveTask(task.id)
        ConfirmDialog(
            title = "Aufgabe entfernen?",
            text = "„${task.name}“ verschwindet aus der Aufgabenliste. Bisherige Erledigungen " +
                "und ihre Punkte bleiben in der Übersicht erhalten.",
            confirmLabel = "Entfernen",
            isDestructive = true,
            isRunning = isRemoving,
            enabled = !uiState.isWriting,
            onConfirm = viewModel::confirmRemoveTask,
            onDismiss = viewModel::dismissRemoveTask,
        )
    }

    uiState.undoingEntry?.let { entry ->
        val isUndoing = uiState.pendingWrite == HouseholdWrite.Undo(entry.id)
        ConfirmDialog(
            title = "Eintrag rückgängig machen?",
            text = "„${entry.name}“ (${pointsLabel(entry.points)}, ${completedAtLabel(entry.completedAt)}) " +
                "wird aus der Übersicht entfernt.",
            confirmLabel = "Rückgängig machen",
            isDestructive = true,
            isRunning = isUndoing,
            enabled = !uiState.isWriting,
            onConfirm = viewModel::confirmUndo,
            onDismiss = viewModel::dismissUndo,
        )
    }
}

@Composable
private fun HouseholdTopBar(
    isRefreshing: Boolean,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Zurück")
        }
        Text(
            text = "Haushalt",
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier
                .weight(1f)
                .semantics { heading() },
        )
        StoryArt(StoryMotif.HOUSEHOLD, modifier = Modifier.padding(end = 8.dp).size(44.dp))
        IconButton(onClick = onRefresh, enabled = !isRefreshing) {
            Icon(Icons.Default.Refresh, contentDescription = "Aktualisieren")
        }
    }
}

@Composable
private fun HouseholdContent(
    uiState: HouseholdUiState,
    reconfirm: CloudReconfirmUi,
    onRetry: () -> Unit,
    onReconfirm: () -> Unit,
    onSelectPeriod: (HouseholdPeriod) -> Unit,
    onComplete: (HouseholdTask) -> Unit,
    onNewTask: () -> Unit,
    onEditTask: (HouseholdTask) -> Unit,
    onUndo: (HouseholdEntry) -> Unit,
) {
    val periodSnapshot = uiState.periodSnapshot
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        uiState.loadIssue?.let { issue ->
            item(key = "cloud-issue") {
                CloudIssueBanner(
                    issue = issue,
                    subject = SUBJECT,
                    reconfirm = reconfirm,
                    onRetry = onRetry,
                    onReconfirm = onReconfirm,
                )
            }
        }
        item(key = "overview") {
            OverviewCard(
                period = uiState.period,
                snapshot = periodSnapshot,
                isRefreshing = uiState.isRefreshing,
                loadIssue = uiState.loadIssue,
                onSelectPeriod = onSelectPeriod,
            )
        }
        item(key = "tasks-heading") {
            SectionHeading(
                title = "Aufgaben",
                action = {
                    TextButton(onClick = onNewTask, enabled = !uiState.isWriting) {
                        Icon(
                            Icons.Default.Add,
                            contentDescription = null,
                            modifier = Modifier
                                .padding(end = 4.dp)
                                .size(18.dp),
                        )
                        Text("Neue Aufgabe")
                    }
                },
            )
        }
        if (uiState.tasks.isEmpty()) {
            item(key = "tasks-empty") {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Image(
                        painter = painterResource(R.drawable.mascot_pondering),
                        contentDescription = null,
                        modifier = Modifier.size(64.dp),
                    )
                    HintText("Noch keine Aufgaben. Legt mit „Neue Aufgabe“ eure erste an.")
                }
            }
        } else {
            items(items = uiState.tasks, key = { "task-${it.id}" }) { task ->
                TaskRow(
                    task = task,
                    isCompleting = uiState.pendingWrite == HouseholdWrite.Complete(task.id),
                    actionsEnabled = !uiState.isWriting,
                    onComplete = { onComplete(task) },
                    onEdit = { onEditTask(task) },
                )
            }
        }
        if (periodSnapshot != null && periodSnapshot.recent.isNotEmpty()) {
            item(key = "recent-heading") {
                SectionHeading(title = uiState.period.recentTitle(), modifier = Modifier.padding(top = 8.dp))
            }
            // Der Server liefert nur die jüngsten Einträge, die Summen aber vollständig.
            if (periodSnapshot.totalCount > periodSnapshot.recent.size) {
                item(key = "recent-limited") {
                    HintText(
                        "Hier stehen die jüngsten ${periodSnapshot.recent.size} von " +
                            "${periodSnapshot.totalCount} Erledigungen. Die Übersicht zählt alle.",
                    )
                }
            }
            items(items = periodSnapshot.recent, key = { "entry-${it.id}" }) { entry ->
                EntryRow(
                    entry = entry,
                    canUndo = uiState.canUndo(entry),
                    undoEnabled = !uiState.isWriting,
                    onUndo = { onUndo(entry) },
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OverviewCard(
    period: HouseholdPeriod,
    snapshot: HouseholdSnapshot?,
    isRefreshing: Boolean,
    loadIssue: CloudIssue?,
    onSelectPeriod: (HouseholdPeriod) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 2.dp,
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = "Übersicht",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.semantics { heading() },
            )
            // Chips statt Segmenten: brechen bei großer Schrift und schmalem Display um, statt
            // die Beschriftungen abzuschneiden.
            FlowRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .selectableGroup(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                HouseholdPeriod.entries.forEach { option ->
                    val selected = option == period
                    FilterChip(
                        selected = selected,
                        onClick = { onSelectPeriod(option) },
                        label = { Text(option.tabLabel()) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer,
                            selectedLeadingIconColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        ),
                        leadingIcon = if (selected) {
                            { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp)) }
                        } else {
                            null
                        },
                    )
                }
            }
            when {
                snapshot == null -> Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (isRefreshing) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    }
                    HintText(
                        when {
                            isRefreshing -> "Übersicht wird geladen …"
                            loadIssue != null -> "Für diesen Zeitraum noch nicht geladen."
                            else -> "Noch keine Daten."
                        },
                    )
                }
                snapshot.totalCount == 0L -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    // Der Text darunter sagt bereits alles — der neutrale Balken bleibt stumm.
                    DistributionBar(shares = emptyList(), description = null)
                    HintText(period.emptyStatsText())
                }
                else -> {
                    val shares = PersonOrder.map { it to snapshot.percent(it) }
                    DistributionBar(
                        shares = shares,
                        description = "Punkteverteilung: " +
                            shares.joinToString(", ") { (person, percent) ->
                                "${person.displayName()} $percent Prozent"
                            },
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        PersonOrder.forEach { person ->
                            PersonStatRow(
                                person = person,
                                isOwn = person == snapshot.ownPerson,
                                count = snapshot.total(person).count,
                                points = snapshot.total(person).points,
                                percent = snapshot.percent(person),
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Anteilsbalken in Personenfarben. Ohne Anteile (nichts erledigt) bleibt er neutral grau
 * statt eine 50/50-Verteilung vorzutäuschen.
 */
@Composable
private fun DistributionBar(
    shares: List<Pair<Person, Int>>,
    description: String?,
    modifier: Modifier = Modifier,
) {
    val visible = shares.filter { (_, percent) -> percent > 0 }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(14.dp)
            .clip(RoundedCornerShape(50))
            .clearAndSetSemantics { description?.let { contentDescription = it } },
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        if (visible.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.surfaceVariant),
            )
        } else {
            visible.forEach { (person, percent) ->
                Box(
                    modifier = Modifier
                        .weight(percent.toFloat())
                        .fillMaxHeight()
                        .background(personColor(person)),
                )
            }
        }
    }
}

@Composable
private fun PersonStatRow(
    person: Person,
    isOwn: Boolean,
    count: Long,
    points: Long,
    percent: Int,
    modifier: Modifier = Modifier,
) {
    val name = person.displayName() + if (isOwn) " (du)" else ""
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clearAndSetSemantics {
                contentDescription = "$name: $count-mal erledigt, ${pointsLabel(points)}, $percent Prozent"
            },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        PersonAvatar(person = person, size = 36.dp)
        Column(modifier = Modifier.weight(1f)) {
            Text(text = name, style = MaterialTheme.typography.titleSmall)
            Text(
                text = "${countLabel(count)} · ${pointsLabel(points)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(text = "$percent %", style = MaterialTheme.typography.titleLarge)
    }
}

@Composable
private fun TaskRow(
    task: HouseholdTask,
    isCompleting: Boolean,
    actionsEnabled: Boolean,
    onComplete: () -> Unit,
    onEdit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 1.dp,
    ) {
        BoxWithConstraints(
            modifier = Modifier.padding(start = 16.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
        ) {
            val compact = maxWidth < 260.dp * LocalDensity.current.fontScale
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = task.name,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = pointsLabel(task.points),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = onEdit, enabled = actionsEnabled) {
                    Icon(Icons.Default.Edit, contentDescription = "„${task.name}“ bearbeiten")
                }
                val completeAction = Modifier.semantics { contentDescription = "„${task.name}“ als erledigt eintragen" }
                if (compact) {
                    FilledTonalIconButton(onClick = onComplete, enabled = actionsEnabled, modifier = completeAction) {
                        CompletionIcon(isCompleting)
                    }
                } else {
                    FilledTonalButton(
                        onClick = onComplete,
                        enabled = actionsEnabled,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                        modifier = completeAction,
                    ) {
                        CompletionIcon(isCompleting)
                        Spacer(Modifier.size(6.dp))
                        Text("Erledigt", modifier = Modifier.clearAndSetSemantics { })
                    }
                }
            }
        }
    }
}

@Composable
private fun CompletionIcon(isCompleting: Boolean) {
    if (isCompleting) {
        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
    } else {
        Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EntryRow(
    entry: HouseholdEntry,
    canUndo: Boolean,
    undoEnabled: Boolean,
    onUndo: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val time = completedAtLabel(entry.completedAt)
    val person = entry.person.displayName()
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
    ) {
        FlowRow(
            modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
            horizontalArrangement = Arrangement.End,
        ) {
            Row(
                modifier = Modifier
                    .align(Alignment.CenterVertically)
                    .widthIn(min = 148.dp)
                    .weight(1f)
                    .clearAndSetSemantics {
                        contentDescription = "${entry.name}, ${pointsLabel(entry.points)}, von $person, $time"
                    },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                PersonAvatar(person = entry.person, size = 32.dp)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = entry.name,
                        style = MaterialTheme.typography.bodyLarge,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "$person · $time · +${entry.points}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (canUndo) {
                TextButton(
                    onClick = onUndo,
                    enabled = undoEnabled,
                    modifier = Modifier
                        .align(Alignment.CenterVertically)
                        .semantics { contentDescription = "„${entry.name}“ ($time) rückgängig machen" },
                ) {
                    Text("Rückgängig", modifier = Modifier.clearAndSetSemantics { })
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SectionHeading(
    title: String,
    modifier: Modifier = Modifier,
    action: (@Composable () -> Unit)? = null,
) {
    FlowRow(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier
                .align(Alignment.CenterVertically)
                .semantics { heading() },
        )
        action?.invoke()
    }
}

@Composable
private fun HintText(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier,
    )
}

@Composable
private fun ConfirmDialog(
    title: String,
    text: String,
    confirmLabel: String,
    isDestructive: Boolean,
    isRunning: Boolean,
    enabled: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = { if (!isRunning) onDismiss() },
        containerColor = MaterialTheme.colorScheme.surface,
        icon = { StoryArt(StoryMotif.MEADOW, modifier = Modifier.size(48.dp)) },
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = {
            TextButton(onClick = onConfirm, enabled = enabled) {
                if (isRunning) {
                    CircularProgressIndicator(
                        modifier = Modifier
                            .padding(end = 8.dp)
                            .size(16.dp),
                        strokeWidth = 2.dp,
                    )
                }
                Text(
                    text = confirmLabel,
                    color = if (isDestructive && enabled) MaterialTheme.colorScheme.error else Color.Unspecified,
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isRunning) { Text("Abbrechen") }
        },
    )
}
