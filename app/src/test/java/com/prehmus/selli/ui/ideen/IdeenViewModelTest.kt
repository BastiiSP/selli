package com.prehmus.selli.ui.ideen

import com.prehmus.selli.domain.model.CloudAccessState
import com.prehmus.selli.domain.model.CloudReconfirmResult
import com.prehmus.selli.domain.model.CloudSyncException
import com.prehmus.selli.domain.model.NoteFolder
import com.prehmus.selli.domain.model.NoteFolderType
import com.prehmus.selli.domain.model.NoteFolderColor
import com.prehmus.selli.domain.model.NoteItem
import com.prehmus.selli.domain.model.Person
import com.prehmus.selli.domain.repository.CloudSessionRepository
import com.prehmus.selli.domain.repository.NoteRepository
import com.prehmus.selli.ui.calendar.MainDispatcherRule
import com.prehmus.selli.ui.components.CloudIssue
import com.prehmus.selli.ui.components.cloudActionMessage
import java.time.Instant
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class IdeenViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun `failed first load does not present an empty result`() = runTest(mainDispatcherRule.dispatcher) {
        val repository = FakeNotes().apply {
            folderResult = Result.failure(CloudSyncException.ReconfirmationRequired())
        }
        val viewModel = IdeenViewModel(repository, Person.BASTI, FakeSession())
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.hasLoaded)
        assertEquals(CloudIssue.RECONFIRM, viewModel.uiState.value.loadIssue)
        assertTrue(viewModel.uiState.value.folders.isEmpty())
    }

    @Test
    fun `successful empty load is a real empty result`() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = IdeenViewModel(FakeNotes(), Person.BASTI, FakeSession())
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.hasLoaded)
        assertTrue(viewModel.uiState.value.folders.isEmpty())
        assertNull(viewModel.uiState.value.loadIssue)
    }

    @Test
    fun `offline refresh preserves previously loaded folders`() = runTest(mainDispatcherRule.dispatcher) {
        val folder = folder()
        val repository = FakeNotes().apply { folderResult = Result.success(listOf(folder)) }
        val viewModel = IdeenViewModel(repository, Person.BASTI, FakeSession())
        advanceUntilIdle()

        repository.folderResult = Result.failure(CloudSyncException.Offline())
        viewModel.refresh()
        advanceUntilIdle()

        assertEquals(listOf(folder), viewModel.uiState.value.folders)
        assertTrue(viewModel.uiState.value.hasLoaded)
        assertEquals(CloudIssue.OFFLINE, viewModel.uiState.value.loadIssue)
    }

    @Test
    fun `connected access retries a failed load automatically`() = runTest(mainDispatcherRule.dispatcher) {
        val repository = FakeNotes().apply { folderResult = Result.failure(CloudSyncException.Offline()) }
        val session = FakeSession()
        val viewModel = IdeenViewModel(repository, Person.BASTI, session)
        advanceUntilIdle()
        assertEquals(CloudIssue.OFFLINE, viewModel.uiState.value.loadIssue)

        repository.folderResult = Result.success(listOf(folder()))
        session.state.value = CloudAccessState.CONNECTED
        advanceUntilIdle()

        assertEquals(2, repository.loadCalls)
        assertTrue(viewModel.uiState.value.hasLoaded)
        assertNull(viewModel.uiState.value.loadIssue)
    }

    @Test
    fun `retry checks access and loads again`() = runTest(mainDispatcherRule.dispatcher) {
        val repository = FakeNotes().apply { folderResult = Result.failure(CloudSyncException.Offline()) }
        val session = FakeSession()
        val viewModel = IdeenViewModel(repository, Person.BASTI, session)
        advanceUntilIdle()

        repository.folderResult = Result.success(emptyList())
        viewModel.retry()
        advanceUntilIdle()

        assertEquals(1, session.ensureCalls)
        assertEquals(2, repository.loadCalls)
        assertTrue(viewModel.uiState.value.hasLoaded)
        assertNull(viewModel.uiState.value.loadIssue)
    }

    @Test
    fun `failed add folder shows friendly text without raw token error`() = runTest(mainDispatcherRule.dispatcher) {
        val error = CloudSyncException.ReconfirmationRequired(IllegalArgumentException("Bad ID token"))
        val repository = FakeNotes().apply { addResult = Result.failure(error) }
        val viewModel = IdeenViewModel(repository, Person.BASTI, FakeSession())
        advanceUntilIdle()

        viewModel.createFolder("Reise")
        advanceUntilIdle()

        assertEquals(
            error.cloudActionMessage("Ordner konnte nicht angelegt werden."),
            viewModel.uiState.value.userMessage,
        )
        assertFalse(viewModel.uiState.value.userMessage.orEmpty().contains("Bad ID token"))
    }

    @Test
    fun `create folder persists chosen type and color`() = runTest(mainDispatcherRule.dispatcher) {
        val repository = FakeNotes().apply { addResult = Result.success(folder()) }
        val viewModel = IdeenViewModel(repository, Person.BASTI, FakeSession())
        advanceUntilIdle()
        viewModel.openCreateFolderSheet()
        viewModel.createFolder("  Rezepte  ", NoteFolderType.COLLECTION, NoteFolderColor.PEACH)
        advanceUntilIdle()

        assertEquals(Triple("Rezepte", NoteFolderType.COLLECTION, NoteFolderColor.PEACH), repository.addedFolder)
        assertEquals(Person.BASTI, repository.addedBy)
        assertFalse(viewModel.uiState.value.isCreateFolderSheetOpen)
        assertFalse(viewModel.uiState.value.isSavingFolder)
        assertEquals(0, repository.itemWriteCalls)
    }

    @Test
    fun `type roundtrip preserves items checks archive expansion and folder expansion`() = runTest(mainDispatcherRule.dispatcher) {
        val original = folder().copy(color = NoteFolderColor.ROSE)
        val checked = item("checked", true, Instant.EPOCH.plusSeconds(10))
        val open = item("open", false, Instant.EPOCH)
        val repository = FakeNotes().apply {
            folderResult = Result.success(listOf(original))
            items = listOf(open, checked)
        }
        val viewModel = IdeenViewModel(repository, Person.BASTI, FakeSession())
        advanceUntilIdle()
        viewModel.expandFolder(original.id)
        viewModel.toggleArchiveExpanded(original.id)
        assertEquals(listOf(open), viewModel.uiState.value.mainItems(original.id))
        assertEquals(listOf(checked), viewModel.uiState.value.archivedItems(original.id))

        viewModel.beginEditingFolder(original)
        viewModel.saveFolderEdit("Sammlung", NoteFolderType.COLLECTION, NoteFolderColor.SKY)
        advanceUntilIdle()
        val collection = viewModel.uiState.value.folders.single()
        assertEquals(original.copy(name = "Sammlung", type = NoteFolderType.COLLECTION, color = NoteFolderColor.SKY), collection)
        assertEquals(listOf(checked, open), viewModel.uiState.value.mainItems(original.id))
        assertTrue(viewModel.uiState.value.archivedItems(original.id).isEmpty())
        assertEquals(2, viewModel.uiState.value.totalCountByFolder[original.id])
        assertTrue(original.id in viewModel.uiState.value.expandedArchiveFolderIds)
        assertTrue(original.id in viewModel.uiState.value.expandedFolderIds)
        assertNull(viewModel.uiState.value.editingFolder)

        viewModel.beginEditingFolder(collection)
        viewModel.saveFolderEdit("Checkliste", NoteFolderType.CHECKLIST, null)
        advanceUntilIdle()
        assertEquals(listOf(open), viewModel.uiState.value.mainItems(original.id))
        assertEquals(listOf(checked), viewModel.uiState.value.archivedItems(original.id))
        assertNull(viewModel.uiState.value.folders.single().color)
        assertEquals(listOf(open, checked), repository.items)
        assertEquals(0, repository.itemWriteCalls)
        assertEquals(2, repository.folderWriteCalls)
        assertTrue(original.id in viewModel.uiState.value.expandedArchiveFolderIds)
    }

    @Test
    fun `failed folder edit stays open and exposes safe visible error`() = runTest(mainDispatcherRule.dispatcher) {
        val original = folder()
        val repository = FakeNotes().apply {
            folderResult = Result.success(listOf(original))
            updateFolderResult = Result.failure(IllegalStateException("column folder_type does not exist"))
        }
        val viewModel = IdeenViewModel(repository, Person.BASTI, FakeSession())
        advanceUntilIdle()
        viewModel.beginEditingFolder(original)
        viewModel.saveFolderEdit("Neu", NoteFolderType.COLLECTION, NoteFolderColor.HONEY)
        advanceUntilIdle()

        assertEquals(original, viewModel.uiState.value.editingFolder)
        assertEquals(listOf(original), viewModel.uiState.value.folders)
        assertEquals("Ordner konnte nicht gespeichert werden. Bitte versuch es gleich noch einmal.", viewModel.uiState.value.userMessage)
        assertEquals(viewModel.uiState.value.userMessage, viewModel.uiState.value.folderSaveError)
        assertFalse(viewModel.uiState.value.isSavingFolder)
        assertEquals(0, repository.itemWriteCalls)
    }

    @Test
    fun `missing schema on create keeps sheet and error visible`() = runTest(mainDispatcherRule.dispatcher) {
        val repository = FakeNotes().apply {
            addResult = Result.failure(IllegalStateException("column color_key does not exist"))
        }
        val viewModel = IdeenViewModel(repository, Person.BASTI, FakeSession())
        advanceUntilIdle()
        viewModel.openCreateFolderSheet()
        viewModel.createFolder("Rezepte", NoteFolderType.COLLECTION, null)
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.isCreateFolderSheetOpen)
        assertFalse(viewModel.uiState.value.isSavingFolder)
        assertEquals("Ordner konnte nicht angelegt werden. Bitte versuch es gleich noch einmal.", viewModel.uiState.value.folderSaveError)
        viewModel.consumeUserMessage()
        assertEquals("Ordner konnte nicht angelegt werden. Bitte versuch es gleich noch einmal.", viewModel.uiState.value.folderSaveError)
    }

    private fun item(id: String, checked: Boolean, created: Instant) = NoteItem(
        id = id, folderId = "folder-1", text = id, url = "https://example.org/recipe",
        previewTitle = "Rezept", previewImageUrl = null, isChecked = checked,
        checkedAt = if (checked) created.plusSeconds(20) else null,
        createdBy = Person.BASTI, createdAt = created,
    )

    private fun folder() = NoteFolder("folder-1", "Reise", Person.BASTI, Instant.EPOCH)

    private class FakeSession : CloudSessionRepository {
        val state = MutableStateFlow(CloudAccessState.OFFLINE)
        override val accessState: StateFlow<CloudAccessState> = state
        var ensureCalls = 0
        override suspend fun ensureAccess(): Result<Unit> {
            ensureCalls++
            return Result.success(Unit)
        }
        override suspend fun reconfirmInteractively(): CloudReconfirmResult = CloudReconfirmResult.Success
    }

    private class FakeNotes : NoteRepository {
        var folderResult: Result<List<NoteFolder>> = Result.success(emptyList())
        var addResult: Result<NoteFolder> = Result.failure(UnsupportedOperationException())
        var loadCalls = 0
        var items: List<NoteItem> = emptyList()
        var itemWriteCalls = 0
        var folderWriteCalls = 0
        var addedFolder: Triple<String, NoteFolderType, NoteFolderColor?>? = null
        var addedBy: Person? = null
        var updateFolderResult: Result<Unit> = Result.success(Unit)
        override suspend fun loadFolders(): List<NoteFolder> = folderResult.getOrDefault(emptyList())
        override suspend fun loadFoldersResult(): Result<List<NoteFolder>> {
            loadCalls++
            return folderResult
        }
        override suspend fun addFolder(
            name: String, createdBy: Person, type: NoteFolderType, color: NoteFolderColor?,
        ): Result<NoteFolder> {
            addedFolder = Triple(name, type, color)
            addedBy = createdBy
            return addResult
        }
        override suspend fun updateFolder(
            id: String, name: String, type: NoteFolderType, color: NoteFolderColor?,
        ): Result<Unit> {
            folderWriteCalls++
            if (updateFolderResult.isSuccess) {
                folderResult = folderResult.map { folders ->
                    folders.map { if (it.id == id) it.copy(name = name, type = type, color = color) else it }
                }
            }
            return updateFolderResult
        }
        override suspend fun deleteFolder(id: String): Result<Unit> = Result.success(Unit)
        override suspend fun loadItems(folderId: String): List<NoteItem> = items
        override suspend fun loadItemsResult(folderId: String): Result<List<NoteItem>> = Result.success(items)
        override suspend fun addItem(
            folderId: String,
            text: String,
            url: String?,
            createdBy: Person,
        ): Result<NoteItem> {
            itemWriteCalls++
            return Result.failure(UnsupportedOperationException())
        }
        override suspend fun updateItem(id: String, text: String, url: String?): Result<Unit> {
            itemWriteCalls++
            return Result.success(Unit)
        }
        override suspend fun setChecked(id: String, checked: Boolean): Result<Unit> {
            itemWriteCalls++
            return Result.success(Unit)
        }
        override suspend fun deleteItem(id: String): Result<Unit> {
            itemWriteCalls++
            return Result.success(Unit)
        }
    }
}
