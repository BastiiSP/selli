package com.prehmus.selli.ui.ideen

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.prehmus.selli.domain.model.NoteFolder
import com.prehmus.selli.domain.model.NoteFolderColor
import com.prehmus.selli.domain.model.NoteFolderType
import com.prehmus.selli.domain.model.NoteItem
import com.prehmus.selli.ui.components.CloudInitialLoading
import com.prehmus.selli.ui.components.CloudIssueBanner
import com.prehmus.selli.ui.components.CloudLoadFailedState
import com.prehmus.selli.ui.components.CloudReconfirmUi
import com.prehmus.selli.ui.components.MascotMood
import com.prehmus.selli.ui.components.MeadowPortrait
import com.prehmus.selli.ui.components.SelliMascot
import com.prehmus.selli.ui.components.StoryArt
import com.prehmus.selli.ui.components.StoryMotif
import com.prehmus.selli.ui.components.storyPaper
import com.prehmus.selli.ui.theme.folderAccentColor

/**
 * Sitzt in `SelliShell` zwischen `SelliTopBar`/`SelliBottomBar` — `contentWindowInsets`
 * bleibt deshalb auf 0 (siehe Begründung im Kalender-Bugfix vom 14.09.2026: dieses
 * Scaffold berührt nie die echten Bildschirmkanten, ein Reservieren von Systemleisten-
 * Insets hier würde nur einen ungenutzten schwarzen Balken erzeugen).
 *
 * Ordner klappen seit dem 15.09.2026 direkt hier auf, statt auf eine eigene Unterseite zu
 * führen — der Weg zum eigentlichen Inhalt war sonst ein Klick zu lang. [initialExpandedFolderId]
 * hält die Navigation von außen am Leben (Route `ideen/{folderId}`, Benachrichtigung „Neue
 * Idee"): der genannte Ordner startet aufgeklappt.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IdeenScreen(
    viewModel: IdeenViewModel,
    reconfirm: CloudReconfirmUi,
    onReconfirm: () -> Unit,
    modifier: Modifier = Modifier,
    initialExpandedFolderId: String? = null,
) {
    val uiState by viewModel.uiState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(initialExpandedFolderId) {
        initialExpandedFolderId?.let(viewModel::expandFolder)
    }

    LaunchedEffect(uiState.userMessage) {
        uiState.userMessage?.let { message ->
            snackbarHostState.showSnackbar(message)
            viewModel.consumeUserMessage()
        }
    }

    // Kein Realtime-Sync (siehe Spec): Der Tab hängt an der NavHost-Backstack-Entry und
    // überlebt dank saveState/restoreState den Tab-Wechsel — ohne diesen Hook würde nach
    // dem allerersten Besuch nie wieder automatisch nachgeladen, nur noch per Pull-to-Refresh.
    LifecycleResumeEffect(Unit) {
        viewModel.refresh()
        onPauseOrDispose { }
    }

    Scaffold(
        modifier = modifier.fillMaxSize().storyPaper(),
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = { IdeenHeading("Ideen", modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)) },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        floatingActionButton = {
            FloatingActionButton(
                onClick = viewModel::openCreateFolderSheet,
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            ) {
                Icon(imageVector = Icons.Default.Add, contentDescription = "Ordner anlegen")
            }
        },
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
                // Noch nie erfolgreich geladen: Fehler bzw. Laden zeigen, nicht „Noch keine Ordner".
                !uiState.hasLoaded && loadIssue != null -> CloudLoadFailedState(
                    issue = loadIssue,
                    subject = "Ideen",
                    reconfirm = reconfirm,
                    onRetry = viewModel::retry,
                    onReconfirm = onReconfirm,
                    modifier = Modifier.fillMaxSize(),
                )
                !uiState.hasLoaded -> CloudInitialLoading(
                    subject = "Ideen",
                    modifier = Modifier.fillMaxSize(),
                )
                else -> LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 88.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (loadIssue != null) {
                        item(key = "cloud-issue") {
                            CloudIssueBanner(
                                issue = loadIssue,
                                subject = "Ideen",
                                reconfirm = reconfirm,
                                onRetry = viewModel::retry,
                                onReconfirm = onReconfirm,
                            )
                        }
                    }
                    if (uiState.folders.isEmpty()) {
                        item(key = "empty") {
                            IdeenEmptyHint(modifier = Modifier.fillParentMaxSize())
                        }
                    }
                    items(items = uiState.folders, key = { it.id }) { folder ->
                        FolderCard(
                            folder = folder,
                            openCount = uiState.openCountByFolder[folder.id] ?: 0,
                            totalCount = uiState.totalCountByFolder[folder.id] ?: 0,
                            isExpanded = folder.id in uiState.expandedFolderIds,
                            mainItems = uiState.mainItems(folder.id),
                            archivedItems = uiState.archivedItems(folder.id),
                            isArchiveExpanded = folder.id in uiState.expandedArchiveFolderIds,
                            onToggleExpanded = { viewModel.toggleFolderExpanded(folder.id) },
                            onToggleArchive = { viewModel.toggleArchiveExpanded(folder.id) },
                            onAddItem = { viewModel.openAddItemSheet(folder.id) },
                            onItemCheckedChange = viewModel::setChecked,
                            onItemClick = viewModel::beginEditingItem,
                            onEdit = { viewModel.beginEditingFolder(folder) },
                            onDelete = { viewModel.beginDeleting(folder) },
                        )
                    }
                }
            }
        }
    }

    if (uiState.isCreateFolderSheetOpen) {
        FolderSheet(
            title = "Ordner anlegen",
            initialName = "",
            isSaving = uiState.isSavingFolder,
            error = uiState.folderSaveError,
            onSave = viewModel::createFolder,
            onDismiss = viewModel::dismissCreateFolderSheet,
        )
    }

    uiState.editingFolder?.let { folder ->
        FolderSheet(
            title = "Ordner bearbeiten",
            initialName = folder.name,
            initialType = folder.type,
            initialColor = folder.color,
            isSaving = uiState.isSavingFolder,
            error = uiState.folderSaveError,
            onSave = viewModel::saveFolderEdit,
            onDismiss = viewModel::dismissEditingFolder,
        )
    }

    if (uiState.addingItemToFolder != null) {
        NoteItemSheet(
            title = "Punkt hinzufügen",
            initialText = "",
            initialUrl = "",
            isSaving = uiState.isSavingItem,
            onSave = viewModel::addItem,
            onDismiss = viewModel::dismissAddItemSheet,
        )
    }

    uiState.editingItem?.let { item ->
        NoteItemSheet(
            title = "Punkt bearbeiten",
            initialText = item.text,
            initialUrl = item.url.orEmpty(),
            isSaving = false,
            onSave = viewModel::saveItemEdit,
            onDismiss = viewModel::dismissEditingItem,
            onDelete = { viewModel.beginDeletingItem(item) },
        )
    }

    uiState.deletingItem?.let { item ->
        AlertDialog(
            onDismissRequest = viewModel::dismissDeletingItem,
            containerColor = MaterialTheme.colorScheme.surface,
            icon = { StoryArt(StoryMotif.MEADOW, modifier = Modifier.size(48.dp)) },
            title = { Text("Punkt löschen?") },
            text = { Text("\"${item.text}\" wird endgültig entfernt.") },
            confirmButton = {
                TextButton(onClick = viewModel::confirmDeleteItem) {
                    Text("Löschen", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismissDeletingItem) { Text("Abbrechen") }
            },
        )
    }

    uiState.deletingFolder?.let { folder ->
        val total = uiState.totalCountByFolder[folder.id] ?: 0
        AlertDialog(
            onDismissRequest = viewModel::dismissDeleting,
            containerColor = MaterialTheme.colorScheme.surface,
            icon = { StoryArt(StoryMotif.MEADOW, modifier = Modifier.size(48.dp)) },
            title = { Text("Ordner löschen?") },
            text = {
                Text("\"${folder.name}\" und alle $total Punkte darin werden endgültig gelöscht.")
            },
            confirmButton = {
                TextButton(onClick = viewModel::confirmDelete) {
                    Text("Löschen", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismissDeleting) { Text("Abbrechen") }
            },
        )
    }
}

/**
 * Ordnerkarte mit aufklappbarem Inhalt. Kopfzeile und Punkte liegen in derselben Karte,
 * damit ein aufgeklappter Ordner als ein zusammenhängendes Stück lesbar bleibt.
 */
@Composable
private fun FolderCard(
    folder: NoteFolder,
    openCount: Int,
    totalCount: Int,
    isExpanded: Boolean,
    mainItems: List<NoteItem>,
    archivedItems: List<NoteItem>,
    isArchiveExpanded: Boolean,
    onToggleExpanded: () -> Unit,
    onToggleArchive: () -> Unit,
    onAddItem: () -> Unit,
    onItemCheckedChange: (NoteItem, Boolean) -> Unit,
    onItemClick: (NoteItem) -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val chevronRotation by animateFloatAsState(
        targetValue = if (isExpanded) 180f else 0f,
        label = "folderChevron",
    )

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 1.dp,
    ) {
        Column(modifier = Modifier.folderAccentStripe(folder.color)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggleExpanded)
                    .padding(start = 16.dp, top = 12.dp, bottom = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FolderSymbol(folder.type, folder.color)
                Column(modifier = Modifier.weight(1f).padding(start = 12.dp)) {
                    Text(text = folder.name, style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = folderSubtitle(folder.type, openCount, totalCount),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Icon(
                    imageVector = Icons.Default.KeyboardArrowDown,
                    contentDescription = if (isExpanded) "Ordner zuklappen" else "Ordner aufklappen",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    // Wert erst im Layout-/Draw-Schritt lesen statt im Composable-Rumpf.
                    modifier = Modifier.graphicsLayer { rotationZ = chevronRotation },
                )
                Box {
                    IconButton(onClick = { menuExpanded = true }) {
                        Icon(imageVector = Icons.Default.MoreVert, contentDescription = "Optionen")
                    }
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false },
                    ) {
                        DropdownMenuItem(
                            text = { Text("Bearbeiten") },
                            onClick = { menuExpanded = false; onEdit() },
                        )
                        DropdownMenuItem(
                            text = { Text("Löschen") },
                            onClick = { menuExpanded = false; onDelete() },
                        )
                    }
                }
            }

            AnimatedVisibility(visible = isExpanded) {
                Column(modifier = Modifier.padding(bottom = 4.dp)) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    if (mainItems.isEmpty()) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            if (archivedItems.isEmpty()) {
                                StoryArt(StoryMotif.MEADOW, modifier = Modifier.size(40.dp))
                                Text(
                                    text = "Noch keine Punkte",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            } else if (folder.type == NoteFolderType.CHECKLIST) {
                                SelliMascot(
                                    mood = MascotMood.HAPPY,
                                    decorative = true,
                                    modifier = Modifier.size(40.dp),
                                )
                                Text("Alles erledigt", style = MaterialTheme.typography.titleSmall)
                            }
                        }
                    }

                    mainItems.forEach { item ->
                        NoteItemCard(
                            item = item,
                            isCollection = folder.type == NoteFolderType.COLLECTION,
                            folderColor = folder.color,
                            onCheckedChange = { checked -> onItemCheckedChange(item, checked) },
                            onClick = { onItemClick(item) },
                        )
                    }

                    if (folder.type == NoteFolderType.CHECKLIST && archivedItems.isNotEmpty()) {
                        TextButton(
                            onClick = onToggleArchive,
                            modifier = Modifier.padding(start = 4.dp),
                        ) {
                            Text(
                                if (isArchiveExpanded) {
                                    "Erledigt (${archivedItems.size}) ausblenden"
                                } else {
                                    "Erledigt (${archivedItems.size})"
                                },
                            )
                        }
                        AnimatedVisibility(visible = isArchiveExpanded) {
                            Column {
                                archivedItems.forEach { item ->
                                    NoteItemCard(
                                        item = item,
                                        onCheckedChange = { checked ->
                                            onItemCheckedChange(item, checked)
                                        },
                                        onClick = { onItemClick(item) },
                                    )
                                }
                            }
                        }
                    }

                    TextButton(onClick = onAddItem, modifier = Modifier.padding(start = 4.dp)) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(text = "Punkt hinzufügen", modifier = Modifier.padding(start = 8.dp))
                    }
                }
            }
        }
    }
}

@Composable
internal fun IdeenHeading(title: String, modifier: Modifier = Modifier) {
    Row(modifier = modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.weight(1f).semantics { heading() },
        )
        StoryArt(StoryMotif.IDEAS, modifier = Modifier.size(44.dp))
    }
}

@Composable
private fun IdeenEmptyHint(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier.verticalScroll(rememberScrollState()),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            MeadowPortrait(MascotMood.PONDERING, size = 104.dp)
            Text(
                text = "Noch keine Ordner",
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center,
            )
            Text(
                text = "Mit + legst du euren ersten Ordner an.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}

/** Der Akzent bleibt am logischen Zeilenanfang; Textflächen bleiben neutral. */
@Composable
internal fun Modifier.folderAccentStripe(color: NoteFolderColor?): Modifier {
    val accent = color?.let { folderAccentColor(it) } ?: return this
    return drawBehind {
        val width = 4.dp.toPx()
        val left = if (layoutDirection == androidx.compose.ui.unit.LayoutDirection.Ltr) 0f else size.width - width
        drawRect(accent, topLeft = Offset(left, 0f), size = Size(width, size.height))
    }
}
