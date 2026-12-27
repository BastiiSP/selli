package com.prehmus.selli.ui.household

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.prehmus.selli.domain.household.HouseholdEntry
import com.prehmus.selli.domain.household.HouseholdPeriod
import com.prehmus.selli.domain.household.HouseholdSnapshot
import com.prehmus.selli.domain.household.HouseholdTask
import com.prehmus.selli.domain.household.isValidTask
import com.prehmus.selli.domain.model.CloudAccessState
import com.prehmus.selli.domain.repository.CloudSessionRepository
import com.prehmus.selli.domain.repository.HouseholdRepository
import com.prehmus.selli.ui.components.CloudIssue
import com.prehmus.selli.ui.components.cloudActionMessage
import com.prehmus.selli.ui.components.toCloudIssue
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Welcher Schreibvorgang gerade läuft — es gibt immer höchstens einen. */
sealed interface HouseholdWrite {
    data class Complete(val taskId: String) : HouseholdWrite
    data object SaveTask : HouseholdWrite
    data class RemoveTask(val taskId: String) : HouseholdWrite
    data class Undo(val entryId: String) : HouseholdWrite
}

/** Offenes Aufgaben-Sheet; [original] ist null beim Anlegen einer neuen Aufgabe. */
data class HouseholdTaskEditor(val original: HouseholdTask? = null)

data class HouseholdUiState(
    val period: HouseholdPeriod = HouseholdPeriod.WEEK,
    /** Zuletzt erfolgreich geladener Stand; bleibt bei Ladefehlern stehen. */
    val snapshot: HouseholdSnapshot? = null,
    /** Zeitraum, für den [snapshot] geladen wurde. */
    val snapshotPeriod: HouseholdPeriod? = null,
    val isRefreshing: Boolean = false,
    /** Warum der angezeigte Stand nicht frisch ist; null nach erfolgreichem Laden. */
    val loadIssue: CloudIssue? = null,
    val pendingWrite: HouseholdWrite? = null,
    val editor: HouseholdTaskEditor? = null,
    val editorError: String? = null,
    val removingTask: HouseholdTask? = null,
    val undoingEntry: HouseholdEntry? = null,
    val userMessage: String? = null,
) {
    val hasLoaded: Boolean get() = snapshot != null
    val isWriting: Boolean get() = pendingWrite != null
    val tasks: List<HouseholdTask> get() = snapshot?.tasks.orEmpty()

    /**
     * Summen und Erledigungen gelten nur für den Zeitraum, für den sie geladen wurden — nach
     * einem Zeitraumwechsel sind sie bis zum nächsten erfolgreichen Laden null statt falsch
     * beschriftet.
     */
    val periodSnapshot: HouseholdSnapshot?
        get() = snapshot?.takeIf { snapshotPeriod == period }

    /** Nur eigene Einträge lassen sich rückgängig machen; die eigene Person liefert der Server. */
    fun canUndo(entry: HouseholdEntry): Boolean = snapshot?.ownPerson == entry.person
}

/**
 * Haushalt: wiederverwendbare Aufgaben mit Punkten, Erledigungen je Tap und eine Übersicht pro
 * Zeitraum. Alle Zahlen kommen fertig vom Server (siehe [HouseholdRepository]); hier wird nur
 * gesteuert, was wann geladen oder geschrieben wird.
 *
 * - Laden beim Öffnen (init), bei späterem Resume, manuell und nach jedem eigenen Schreiben.
 *   Eine veraltete Ladeantwort (älter als der zuletzt gestartete Ladevorgang) wird verworfen.
 * - Höchstens ein Schreibvorgang gleichzeitig, einschließlich des Nachladens danach — so lässt
 *   sich eine Aufgabe nicht doppelt eintragen, bevor der neue Stand sichtbar ist. Neu,
 *   Bearbeiten, Entfernen, Erledigt und Rückgängig bleiben bis dahin gesperrt; ein
 *   Zeitraumwechsel ist erlaubt und verschiebt die Freigabe auf sein eigenes Laden.
 * - Schreiben wird nie automatisch wiederholt.
 */
class HouseholdViewModel(
    private val repository: HouseholdRepository,
    private val cloudSession: CloudSessionRepository,
) : ViewModel() {
    private val _uiState = MutableStateFlow(HouseholdUiState())
    val uiState: StateFlow<HouseholdUiState> = _uiState.asStateFlow()

    private var refreshJob: Job? = null
    private var loadGeneration = 0

    /** Das Laden beim Öffnen übernimmt init — das erste Resume darf es nicht wiederholen. */
    private var hasSeenFirstResume = false

    /**
     * Gesetzt, solange ein Schreibvorgang auf sein Nachladen wartet. Erst der zuletzt gestartete
     * Ladevorgang gibt die Sperre frei — auch wenn ein Zeitraumwechsel ihn neu gestartet hat.
     */
    private var reloadAfterWrite: ReloadAfterWrite? = null

    private data class ReloadAfterWrite(val messageIfReloadFails: String?)

    init {
        refresh()
        // Nach erfolgreicher Kontobestätigung (egal in welchem Bereich) selbst nachladen.
        viewModelScope.launch {
            cloudSession.accessState.collect { state ->
                val current = _uiState.value
                if (state == CloudAccessState.CONNECTED && current.loadIssue != null && !current.isRefreshing) {
                    refresh()
                }
            }
        }
    }

    fun refresh() {
        refreshJob?.cancel()
        refreshJob = viewModelScope.launch { load() }
    }

    /** Vom Screen bei jedem Resume aufgerufen; beim ersten Öffnen lädt bereits init. */
    fun onResume() {
        if (hasSeenFirstResume) refresh() else hasSeenFirstResume = true
    }

    /** „Erneut versuchen": erst die Anmeldung ausdrücklich prüfen lassen, dann neu laden. */
    fun retry() {
        viewModelScope.launch {
            cloudSession.ensureAccess()
            refresh()
        }
    }

    fun selectPeriod(period: HouseholdPeriod) {
        if (period == _uiState.value.period) return
        _uiState.update { it.copy(period = period) }
        refresh()
    }

    fun complete(task: HouseholdTask) = write(
        write = HouseholdWrite.Complete(task.id),
        successMessage = "„${task.name}“ als erledigt eingetragen.",
        failedAction = "Erledigung konnte nicht eingetragen werden.",
        unconfirmedMessage = "Erledigung nicht bestätigt. $CHECK_STATE",
        action = { repository.complete(task) },
    )

    fun openNewTask() {
        if (_uiState.value.isWriting) return
        _uiState.update { it.copy(editor = HouseholdTaskEditor(), editorError = null) }
    }

    fun openEditTask(task: HouseholdTask) {
        if (_uiState.value.isWriting) return
        _uiState.update { it.copy(editor = HouseholdTaskEditor(task), editorError = null) }
    }

    fun dismissEditor() {
        val pending = _uiState.value.pendingWrite
        if (pending == HouseholdWrite.SaveTask || pending is HouseholdWrite.RemoveTask) return
        _uiState.update { it.copy(editor = null, editorError = null) }
    }

    fun saveTask(name: String, points: Int) {
        val editor = _uiState.value.editor ?: return
        if (!isValidTask(name, points)) {
            _uiState.update { it.copy(editorError = "Bitte einen Namen (höchstens 60 Zeichen) und 1 bis 99 Punkte angeben.") }
            return
        }
        val trimmed = name.trim()
        val original = editor.original
        write(
            write = HouseholdWrite.SaveTask,
            successMessage = if (original == null) "Aufgabe „$trimmed“ angelegt." else "Aufgabe „$trimmed“ gespeichert.",
            failedAction = if (original == null) {
                "Aufgabe konnte nicht angelegt werden."
            } else {
                "Aufgabe konnte nicht gespeichert werden."
            },
            unconfirmedMessage = if (original == null) {
                "Anlegen nicht bestätigt. $CHECK_STATE"
            } else {
                "Speichern nicht bestätigt. $CHECK_STATE $REOPEN_TASK"
            },
            action = {
                if (original == null) {
                    repository.addTask(trimmed, points)
                } else {
                    // Die ursprünglich geladene Aufgabe — der Server erkennt so zwischenzeitliche Änderungen.
                    repository.updateTask(original, trimmed, points)
                }
            },
            onSuccess = { it.copy(editor = null, editorError = null) },
            onFailure = { state, message -> state.copy(editorError = message) },
        )
    }

    fun beginRemoveTask(task: HouseholdTask) {
        if (_uiState.value.isWriting) return
        _uiState.update { it.copy(removingTask = task) }
    }

    fun dismissRemoveTask() = _uiState.update { it.copy(removingTask = null) }

    fun confirmRemoveTask() {
        val task = _uiState.value.removingTask ?: return
        write(
            write = HouseholdWrite.RemoveTask(task.id),
            successMessage = "Aufgabe „${task.name}“ entfernt. Bisherige Erledigungen bleiben erhalten.",
            failedAction = "Aufgabe konnte nicht entfernt werden.",
            unconfirmedMessage = "Entfernen nicht bestätigt. $CHECK_STATE $REOPEN_TASK",
            action = { repository.removeTask(task) },
            // Das Bearbeiten-Sheet hängt an derselben Aufgabe — mit wegräumen.
            onSuccess = { state ->
                state.copy(
                    removingTask = null,
                    editor = state.editor?.takeUnless { it.original?.id == task.id },
                )
            },
            // Fehler inline im noch offenen Bearbeiten-Sheet, aus dem entfernt wurde.
            onFailure = { state, message -> state.copy(removingTask = null, editorError = message) },
        )
    }

    fun beginUndo(entry: HouseholdEntry) {
        if (_uiState.value.isWriting || !_uiState.value.canUndo(entry)) return
        _uiState.update { it.copy(undoingEntry = entry) }
    }

    fun dismissUndo() = _uiState.update { it.copy(undoingEntry = null) }

    fun confirmUndo() {
        val entry = _uiState.value.undoingEntry ?: return
        write(
            write = HouseholdWrite.Undo(entry.id),
            successMessage = "Eintrag „${entry.name}“ rückgängig gemacht.",
            failedAction = "Eintrag konnte nicht rückgängig gemacht werden.",
            unconfirmedMessage = "Rückgängig machen nicht bestätigt. $CHECK_STATE",
            action = { repository.undo(entry.id) },
            onSuccess = { it.copy(undoingEntry = null) },
            onFailure = { state, _ -> state.copy(undoingEntry = null) },
        )
    }

    /** Snackbar hat die Meldung gezeigt — State wieder leeren. */
    fun consumeUserMessage() = _uiState.update { it.copy(userMessage = null) }

    /**
     * Gemeinsamer Ablauf aller Schreibvorgänge: sperren, schreiben, nachladen und erst danach
     * wieder freigeben. Das Sperren passiert synchron, damit ein zweiter Tap im selben Frame
     * bereits abgewiesen wird. Geschrieben wird nie automatisch erneut.
     *
     * - Erfolg: Bestätigung, dann nachladen.
     * - Unklarer Ausgang (offline/Serverfehler): Das Schreiben kann trotzdem angekommen sein —
     *   statt zur Wiederholung zu ermutigen, einmal nachladen und um Prüfung bitten.
     * - Anmeldung abgelaufen/nicht eingerichtet: kein Nachladen; die Bestätigungs-Karte zeigt
     *   den bestehenden Weg „Konto bestätigen".
     */
    private fun write(
        write: HouseholdWrite,
        successMessage: String,
        failedAction: String,
        unconfirmedMessage: String,
        action: suspend () -> Result<Unit>,
        onSuccess: (HouseholdUiState) -> HouseholdUiState = { it },
        onFailure: (HouseholdUiState, String) -> HouseholdUiState = { state, _ -> state },
    ) {
        if (_uiState.value.isWriting) return
        _uiState.update { it.copy(pendingWrite = write) }
        viewModelScope.launch {
            val error = action().exceptionOrNull()
            if (error == null) {
                _uiState.update { onSuccess(it).copy(userMessage = successMessage) }
                reloadThenRelease("$successMessage Die Ansicht konnte aber nicht aktualisiert werden.")
                return@launch
            }
            when (val issue = error.toCloudIssue()) {
                CloudIssue.OFFLINE, CloudIssue.FAILED -> {
                    _uiState.update { onFailure(it, unconfirmedMessage).copy(userMessage = unconfirmedMessage) }
                    // Hinweiskarte erklärt einen scheiternden Nachladeversuch bereits.
                    reloadThenRelease(messageIfReloadFails = null)
                }
                CloudIssue.RECONFIRM, CloudIssue.NOT_CONFIGURED -> {
                    val message = error.cloudActionMessage(failedAction)
                    _uiState.update { state ->
                        onFailure(state, message).copy(
                            pendingWrite = null,
                            userMessage = message,
                            loadIssue = if (issue == CloudIssue.RECONFIRM) issue else state.loadIssue,
                        )
                    }
                }
            }
        }
    }

    private fun reloadThenRelease(messageIfReloadFails: String?) {
        reloadAfterWrite = ReloadAfterWrite(messageIfReloadFails)
        refresh()
    }

    private suspend fun load() {
        val generation = ++loadGeneration
        val period = _uiState.value.period
        _uiState.update { it.copy(isRefreshing = true) }
        val result = repository.load(period)
        // Inzwischen wurde neuer geladen (z. B. Zeitraumwechsel) — diese Antwort ist veraltet;
        // auch eine wartende Schreibsperre gibt erst der neuere Ladevorgang frei.
        if (generation != loadGeneration) return
        val snapshot = result.getOrNull()
        val waitingWrite = reloadAfterWrite
        reloadAfterWrite = null
        _uiState.update { state ->
            val loaded = if (snapshot != null) {
                state.copy(snapshot = snapshot, snapshotPeriod = period, isRefreshing = false, loadIssue = null)
            } else {
                state.copy(
                    isRefreshing = false,
                    loadIssue = result.exceptionOrNull()?.toCloudIssue() ?: CloudIssue.FAILED,
                )
            }
            if (waitingWrite == null) {
                loaded
            } else {
                loaded.copy(
                    pendingWrite = null,
                    userMessage = waitingWrite.messageIfReloadFails
                        ?.takeIf { snapshot == null }
                        ?: loaded.userMessage,
                )
            }
        }
    }

    companion object {
        private const val CHECK_STATE = "Bitte prüfe den aktuellen Stand."
        private const val REOPEN_TASK = "Falls sich die Aufgabe geändert hat, öffne sie bei Bedarf erneut."

        fun factory(
            repository: HouseholdRepository,
            cloudSession: CloudSessionRepository,
        ) = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                HouseholdViewModel(repository, cloudSession) as T
        }
    }
}
