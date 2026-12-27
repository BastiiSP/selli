package com.prehmus.selli.ui.ideen

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.prehmus.selli.domain.model.CloudAccessState
import com.prehmus.selli.domain.model.NoteFolder
import com.prehmus.selli.domain.model.NoteFolderColor
import com.prehmus.selli.domain.model.NoteFolderType
import com.prehmus.selli.domain.model.NoteItem
import com.prehmus.selli.domain.model.Person
import com.prehmus.selli.domain.notes.archivedItems
import com.prehmus.selli.domain.notes.mainItems
import com.prehmus.selli.domain.repository.CloudSessionRepository
import com.prehmus.selli.domain.repository.NoteRepository
import com.prehmus.selli.ui.components.CloudIssue
import com.prehmus.selli.ui.components.cloudActionMessage
import com.prehmus.selli.ui.components.toCloudIssue
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class IdeenUiState(
    val folders: List<NoteFolder> = emptyList(),
    /** Unveränderte Punkte je Ordner — der Ordnertyp bestimmt die sichtbaren Listen. */
    val itemsByFolder: Map<String, List<NoteItem>> = emptyMap(),
    val openCountByFolder: Map<String, Int> = emptyMap(),
    val totalCountByFolder: Map<String, Int> = emptyMap(),
    /** Welche Ordner gerade aufgeklappt sind. Mehrere gleichzeitig sind erlaubt. */
    val expandedFolderIds: Set<String> = emptySet(),
    /** Ordner, in denen zusätzlich der „Erledigt"-Bereich ausgeklappt ist. */
    val expandedArchiveFolderIds: Set<String> = emptySet(),
    val isRefreshing: Boolean = false,
    /**
     * Ob die Ordner seit dem Öffnen schon einmal erfolgreich geladen wurden. Erst dann ist eine
     * leere Liste ein echter Leerzustand — vorher heißt leer nur „noch nichts bekannt".
     */
    val hasLoaded: Boolean = false,
    /** Warum der angezeigte Stand nicht frisch ist; null nach erfolgreichem Laden. */
    val loadIssue: CloudIssue? = null,
    val isCreateFolderSheetOpen: Boolean = false,
    val editingFolder: NoteFolder? = null,
    val deletingFolder: NoteFolder? = null,
    /** Ordner, für den gerade das „Punkt hinzufügen"-Sheet offen ist. */
    val addingItemToFolder: String? = null,
    val editingItem: NoteItem? = null,
    val deletingItem: NoteItem? = null,
    val isSavingItem: Boolean = false,
    val isSavingFolder: Boolean = false,
    val folderSaveError: String? = null,
    val userMessage: String? = null,
) {
    private fun folderType(folderId: String) =
        folders.find { it.id == folderId }?.type ?: NoteFolderType.CHECKLIST

    fun mainItems(folderId: String): List<NoteItem> =
        itemsByFolder[folderId].orEmpty().mainItems(folderType(folderId))

    fun archivedItems(folderId: String): List<NoteItem> =
        itemsByFolder[folderId].orEmpty().archivedItems(folderType(folderId))
}

/**
 * Trägt seit dem Inline-Aufklappen (siehe [IdeenScreen]) auch die Punkte der Ordner — die
 * frühere Ordner-Detailseite samt eigenem ViewModel ist entfallen.
 *
 * Das kostet keinen zusätzlichen Ladevorgang: [refresh] hat die Punkte jedes Ordners schon
 * vorher geladen, um die „N offen"-Zähler zu bilden; sie werden jetzt zusätzlich behalten.
 * Aufklappen ist damit reine UI-Umschaltung ohne Nachladen.
 *
 * Kein Realtime-Sync (siehe Spec): [refresh] wird beim Öffnen des Tabs, per
 * Pull-to-Refresh und nach jeder eigenen Änderung aufgerufen.
 */
class IdeenViewModel(
    private val repository: NoteRepository,
    private val ownPerson: Person,
    private val cloudSession: CloudSessionRepository,
) : ViewModel() {
    private val _uiState = MutableStateFlow(IdeenUiState())
    val uiState: StateFlow<IdeenUiState> = _uiState.asStateFlow()

    // Ein erneuter Aufruf (Pull-to-Refresh während des Betretens) darf sich nicht mit einem
    // laufenden Refresh überlappen — sonst überschreibt eine ältere, langsamere Antwort eine
    // frischere (analog CalendarViewModel.refreshJob/ExpensesViewModel).
    private var refreshJob: Job? = null

    init {
        refresh()
        // Nach erfolgreicher Kontobestätigung (egal in welchem Tab) oder wiederhergestellter
        // Verbindung selbst nachladen, statt auf das nächste Pull-to-Refresh zu warten.
        viewModelScope.launch {
            cloudSession.accessState.collect { state ->
                // Nicht in einen laufenden Refresh grätschen: dessen eigener Erfolg meldet
                // ebenfalls CONNECTED und würde ihn sonst abbrechen und neu starten.
                val current = _uiState.value
                if (state == CloudAccessState.CONNECTED && current.loadIssue != null && !current.isRefreshing) {
                    refresh()
                }
            }
        }
    }

    /** „Erneut versuchen": erst die Anmeldung ausdrücklich prüfen lassen, dann neu laden. */
    fun retry() {
        viewModelScope.launch {
            cloudSession.ensureAccess()
            refresh()
        }
    }

    fun refresh() {
        refreshJob?.cancel()
        _uiState.update { it.copy(isRefreshing = true) }
        refreshJob = viewModelScope.launch {
            // Bewusst die Result-Varianten statt loadFolders()/loadItems(): deren Vertrag macht
            // aus jedem Ladefehler (z. B. offline, kurzer Netzwerk-Hänger beim Tab-Wechsel) eine
            // leere Liste — das hätte hier eine bereits sichtbare, nicht-leere Ansicht fälschlich
            // mit "Keine Ideen" überschrieben, bis der nächste Refresh zufällig wieder klappt.
            val foldersResult = repository.loadFoldersResult()
            val folders = foldersResult.getOrNull()
            if (folders == null) {
                // Zuletzt geladene Ordner bleiben stehen; die Hinweiskarte erklärt den Stand.
                val issue = foldersResult.exceptionOrNull()?.toCloudIssue() ?: CloudIssue.FAILED
                _uiState.update { it.copy(isRefreshing = false, loadIssue = issue) }
                return@launch
            }

            val previousItems = _uiState.value.itemsByFolder
            var anyItemLoadFailed = false
            val itemsByFolder = folders.associate { folder ->
                val result = repository.loadItemsResult(folder.id)
                val items = result.getOrNull()
                if (items == null) anyItemLoadFailed = true
                // Bei Fehler lieber die zuletzt bekannten Punkte dieses Ordners behalten als
                // ihn fälschlich leer zu zeigen — betrifft z. B. einen frisch angelegten Ordner
                // noch nicht (dort gibt es schlicht noch keine "letzten" Punkte, leer ist korrekt).
                folder.id to (items ?: previousItems[folder.id].orEmpty())
            }
            _uiState.update { state ->
                state.copy(
                    folders = folders,
                    itemsByFolder = itemsByFolder,
                    openCountByFolder = itemsByFolder.mapValues { (_, items) ->
                        items.count { !it.isChecked }
                    },
                    totalCountByFolder = itemsByFolder.mapValues { (_, items) -> items.size },
                    // Gelöschte Ordner dürfen nicht als „aufgeklappt" zurückbleiben.
                    expandedFolderIds = state.expandedFolderIds.intersect(itemsByFolder.keys),
                    expandedArchiveFolderIds =
                        state.expandedArchiveFolderIds.intersect(itemsByFolder.keys),
                    isRefreshing = false,
                    hasLoaded = true,
                    loadIssue = null,
                    userMessage = if (anyItemLoadFailed) {
                        "Manche Ideen konnten nicht aktualisiert werden."
                    } else {
                        state.userMessage
                    },
                )
            }
        }
    }

    fun toggleFolderExpanded(folderId: String) {
        _uiState.update { state ->
            state.copy(
                expandedFolderIds = if (folderId in state.expandedFolderIds) {
                    state.expandedFolderIds - folderId
                } else {
                    state.expandedFolderIds + folderId
                },
            )
        }
    }

    /**
     * Klappt einen Ordner gezielt auf, ohne ihn bei erneutem Aufruf wieder zuzuklappen —
     * für die Navigation von außen (Benachrichtigung „Neue Idee", Route `ideen/{folderId}`).
     */
    fun expandFolder(folderId: String) {
        _uiState.update { it.copy(expandedFolderIds = it.expandedFolderIds + folderId) }
    }

    fun toggleArchiveExpanded(folderId: String) {
        _uiState.update { state ->
            state.copy(
                expandedArchiveFolderIds = if (folderId in state.expandedArchiveFolderIds) {
                    state.expandedArchiveFolderIds - folderId
                } else {
                    state.expandedArchiveFolderIds + folderId
                },
            )
        }
    }

    fun openCreateFolderSheet() { _uiState.update { it.copy(isCreateFolderSheetOpen = true, folderSaveError = null) } }
    fun dismissCreateFolderSheet() { _uiState.update { it.copy(isCreateFolderSheetOpen = false) } }

    fun createFolder(
        name: String,
        type: NoteFolderType = NoteFolderType.CHECKLIST,
        color: NoteFolderColor? = null,
    ) {
        if (_uiState.value.isSavingFolder || name.isBlank()) return
        _uiState.update { it.copy(isSavingFolder = true, folderSaveError = null) }
        viewModelScope.launch {
            repository.addFolder(name = name.trim(), createdBy = ownPerson, type = type, color = color)
                .onSuccess {
                    _uiState.update { it.copy(isCreateFolderSheetOpen = false, isSavingFolder = false) }
                    refresh()
                }
                .onFailure { error ->
                    _uiState.update {
                        it.copy(
                            isSavingFolder = false,
                            folderSaveError = error.cloudActionMessage("Ordner konnte nicht angelegt werden."),
                            userMessage = error.cloudActionMessage("Ordner konnte nicht angelegt werden."),
                        )
                    }
                }
        }
    }

    fun beginEditingFolder(folder: NoteFolder) { _uiState.update { it.copy(editingFolder = folder, folderSaveError = null) } }
    fun dismissEditingFolder() { _uiState.update { it.copy(editingFolder = null) } }

    fun saveFolderEdit(name: String, type: NoteFolderType, color: NoteFolderColor?) {
        val folder = _uiState.value.editingFolder ?: return
        if (_uiState.value.isSavingFolder || name.isBlank()) return
        _uiState.update { it.copy(isSavingFolder = true, folderSaveError = null) }
        viewModelScope.launch {
            repository.updateFolder(id = folder.id, name = name.trim(), type = type, color = color)
                .onSuccess {
                    _uiState.update { it.copy(editingFolder = null, isSavingFolder = false) }
                    refresh()
                }
                .onFailure { error ->
                    _uiState.update {
                        it.copy(
                            isSavingFolder = false,
                            folderSaveError = error.cloudActionMessage("Ordner konnte nicht gespeichert werden."),
                            userMessage = error.cloudActionMessage("Ordner konnte nicht gespeichert werden."),
                        )
                    }
                }
        }
    }

    fun beginDeleting(folder: NoteFolder) { _uiState.update { it.copy(deletingFolder = folder) } }
    fun dismissDeleting() { _uiState.update { it.copy(deletingFolder = null) } }

    fun confirmDelete() {
        val folder = _uiState.value.deletingFolder ?: return
        viewModelScope.launch {
            repository.deleteFolder(folder.id)
                .onSuccess {
                    _uiState.update { it.copy(deletingFolder = null) }
                    refresh()
                }
                .onFailure { error ->
                    _uiState.update {
                        it.copy(userMessage = error.cloudActionMessage("Ordner konnte nicht gelöscht werden."))
                    }
                }
        }
    }

    fun openAddItemSheet(folderId: String) {
        _uiState.update { it.copy(addingItemToFolder = folderId) }
    }

    fun dismissAddItemSheet() { _uiState.update { it.copy(addingItemToFolder = null) } }

    fun addItem(text: String, url: String?) {
        val folderId = _uiState.value.addingItemToFolder ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isSavingItem = true) }
            repository.addItem(folderId = folderId, text = text, url = url, createdBy = ownPerson)
                .onSuccess {
                    _uiState.update {
                        it.copy(isSavingItem = false, addingItemToFolder = null)
                    }
                    refresh()
                }
                .onFailure { error ->
                    _uiState.update {
                        it.copy(
                            isSavingItem = false,
                            userMessage = error.cloudActionMessage("Punkt konnte nicht gespeichert werden."),
                        )
                    }
                }
        }
    }

    fun setChecked(item: NoteItem, checked: Boolean) {
        viewModelScope.launch {
            repository.setChecked(item.id, checked)
                .onSuccess { refresh() }
                .onFailure { error ->
                    _uiState.update {
                        it.copy(userMessage = error.cloudActionMessage("Änderung konnte nicht gespeichert werden."))
                    }
                }
        }
    }

    fun beginEditingItem(item: NoteItem) { _uiState.update { it.copy(editingItem = item) } }
    fun dismissEditingItem() { _uiState.update { it.copy(editingItem = null) } }

    fun saveItemEdit(text: String, url: String?) {
        val item = _uiState.value.editingItem ?: return
        viewModelScope.launch {
            repository.updateItem(id = item.id, text = text, url = url)
                .onSuccess {
                    _uiState.update { it.copy(editingItem = null) }
                    refresh()
                }
                .onFailure { error ->
                    _uiState.update {
                        it.copy(userMessage = error.cloudActionMessage("Änderung konnte nicht gespeichert werden."))
                    }
                }
        }
    }

    fun beginDeletingItem(item: NoteItem) { _uiState.update { it.copy(deletingItem = item) } }
    fun dismissDeletingItem() { _uiState.update { it.copy(deletingItem = null) } }

    fun confirmDeleteItem() {
        val item = _uiState.value.deletingItem ?: return
        viewModelScope.launch {
            repository.deleteItem(item.id)
                .onSuccess {
                    // Das Bearbeiten-Sheet hängt am selben Punkt — mit wegräumen.
                    _uiState.update { it.copy(deletingItem = null, editingItem = null) }
                    refresh()
                }
                .onFailure { error ->
                    _uiState.update {
                        it.copy(
                            deletingItem = null,
                            userMessage = error.cloudActionMessage("Punkt konnte nicht gelöscht werden."),
                        )
                    }
                }
        }
    }

    /** Snackbar im Screen hat die Meldung gezeigt — State wieder leeren (analog ExpensesViewModel). */
    fun consumeUserMessage() = _uiState.update { it.copy(userMessage = null) }

    companion object {
        fun factory(
            repository: NoteRepository,
            ownPerson: Person,
            cloudSession: CloudSessionRepository,
        ) =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    IdeenViewModel(repository, ownPerson, cloudSession) as T
            }
    }
}
