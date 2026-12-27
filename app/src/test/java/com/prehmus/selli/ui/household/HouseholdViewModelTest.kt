package com.prehmus.selli.ui.household

import com.prehmus.selli.domain.household.HouseholdEntry
import com.prehmus.selli.domain.household.HouseholdPeriod
import com.prehmus.selli.domain.household.HouseholdSnapshot
import com.prehmus.selli.domain.household.HouseholdTask
import com.prehmus.selli.domain.household.HouseholdTotal
import com.prehmus.selli.domain.model.CloudAccessState
import com.prehmus.selli.domain.model.CloudReconfirmResult
import com.prehmus.selli.domain.model.CloudSyncException
import com.prehmus.selli.domain.model.Person
import com.prehmus.selli.domain.repository.CloudSessionRepository
import com.prehmus.selli.domain.repository.HouseholdRepository
import com.prehmus.selli.ui.calendar.MainDispatcherRule
import com.prehmus.selli.ui.components.CloudIssue
import java.time.Instant
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class HouseholdViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val task = HouseholdTask("task-1", "Spülen", 4)
    private val own = HouseholdEntry("entry-1", task.name, task.points, Person.MELLI, Instant.EPOCH)
    private val other = own.copy(id = "entry-2", person = Person.BASTI)
    private val week = HouseholdSnapshot(
        tasks = listOf(task),
        recent = listOf(own, other),
        basti = HouseholdTotal(1, 4),
        melli = HouseholdTotal(1, 4),
        ownPerson = Person.MELLI,
    )
    private val repository = FakeHousehold(week)
    private val session = FakeSession()

    @Test
    fun `double taps are blocked immediately and throughout the reload`() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = HouseholdViewModel(repository, session)
        runCurrent()
        val reload = CompletableDeferred<Result<HouseholdSnapshot>>()
        repository.nextLoad = reload

        viewModel.complete(task)
        viewModel.complete(task)
        assertEquals(HouseholdWrite.Complete(task.id), viewModel.uiState.value.pendingWrite)
        runCurrent()
        assertTrue(viewModel.uiState.value.isRefreshing)
        viewModel.complete(task)
        viewModel.openNewTask()
        viewModel.openEditTask(task)
        assertNull(viewModel.uiState.value.editor)
        runCurrent()
        assertEquals(listOf(task), repository.completed)
        assertTrue(viewModel.uiState.value.isWriting)

        val updated = week.copy(melli = HouseholdTotal(2, 8))
        reload.complete(Result.success(updated))
        runCurrent()
        assertEquals(updated, viewModel.uiState.value.periodSnapshot)
        assertFalse(viewModel.uiState.value.isWriting)
        viewModel.complete(task)
        runCurrent()
        assertEquals(listOf(task, task), repository.completed)
    }

    @Test
    fun `a newer pending reload keeps the write lock even after its predecessor finishes`() =
        runTest(mainDispatcherRule.dispatcher) {
            val viewModel = HouseholdViewModel(repository, session)
            runCurrent()
            val first = CompletableDeferred<Result<HouseholdSnapshot>>()
            repository.nextLoad = first
            viewModel.complete(task)
            runCurrent()
            val latest = CompletableDeferred<Result<HouseholdSnapshot>>()
            repository.nextLoad = latest
            viewModel.selectPeriod(HouseholdPeriod.MONTH)
            runCurrent()
            first.complete(Result.success(week))
            runCurrent()
            assertTrue(viewModel.uiState.value.isWriting)
            viewModel.complete(task)
            latest.complete(Result.success(week))
            runCurrent()
            assertFalse(viewModel.uiState.value.isWriting)
            assertEquals(listOf(task), repository.completed)
        }

    @Test
    fun `rejected completion loads the new value and never repeats the write`() =
        runTest(mainDispatcherRule.dispatcher) {
            val viewModel = HouseholdViewModel(repository, session)
            runCurrent()
            val changed = task.copy(points = 8)
            repository.writeResult = Result.failure(CloudSyncException.Failed())
            repository.result = Result.success(week.copy(tasks = listOf(changed)))
            viewModel.complete(task)
            runCurrent()
            assertEquals(listOf(task), repository.completed)
            assertEquals(listOf(changed), viewModel.uiState.value.tasks)
            assertFalse(viewModel.uiState.value.isWriting)
            assertNotNull(viewModel.uiState.value.userMessage)
        }

    @Test
    fun `failed removal keeps the error inside the editor and passes the original task`() =
        runTest(mainDispatcherRule.dispatcher) {
            val viewModel = HouseholdViewModel(repository, session)
            runCurrent()
            repository.writeResult = Result.failure(CloudSyncException.Offline())
            viewModel.openEditTask(task)
            viewModel.beginRemoveTask(task)
            viewModel.confirmRemoveTask()
            runCurrent()
            viewModel.consumeUserMessage()
            assertEquals(listOf(task), repository.removed)
            assertNull(viewModel.uiState.value.removingTask)
            assertEquals(task, viewModel.uiState.value.editor?.original)
            assertNotNull(viewModel.uiState.value.editorError)
        }

    @Test
    fun `only the server identified owner can undo an entry`() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = HouseholdViewModel(repository, session)
        runCurrent()
        viewModel.beginUndo(other)
        assertNull(viewModel.uiState.value.undoingEntry)
        viewModel.confirmUndo()
        runCurrent()
        assertTrue(repository.undone.isEmpty())

        viewModel.beginUndo(own)
        assertEquals(own, viewModel.uiState.value.undoingEntry)
        viewModel.confirmUndo()
        runCurrent()
        assertEquals(listOf(own.id), repository.undone)
        assertNull(viewModel.uiState.value.undoingEntry)
    }

    @Test
    fun `period switch hides old totals and ignores a late response from the previous period`() =
        runTest(mainDispatcherRule.dispatcher) {
            val viewModel = HouseholdViewModel(repository, session)
            runCurrent()
            val oldRefresh = CompletableDeferred<Result<HouseholdSnapshot>>()
            repository.nextLoad = oldRefresh
            viewModel.refresh()
            runCurrent()

            val month = week.copy(basti = HouseholdTotal(3, 12))
            repository.result = Result.success(month)
            viewModel.selectPeriod(HouseholdPeriod.MONTH)
            assertNull(viewModel.uiState.value.periodSnapshot)
            assertEquals(week.tasks, viewModel.uiState.value.tasks)
            runCurrent()
            oldRefresh.complete(Result.success(week))
            runCurrent()

            assertEquals(
                listOf(HouseholdPeriod.WEEK, HouseholdPeriod.WEEK, HouseholdPeriod.MONTH),
                repository.periods,
            )
            assertEquals(month, viewModel.uiState.value.periodSnapshot)
            assertFalse(viewModel.uiState.value.isRefreshing)
        }

    @Test
    fun `late failure after a write cannot invalidate a newer period`() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = HouseholdViewModel(repository, session)
        runCurrent()
        val reload = CompletableDeferred<Result<HouseholdSnapshot>>()
        repository.nextLoad = reload
        viewModel.complete(task)
        runCurrent()

        val all = week.copy(melli = HouseholdTotal(5, 20))
        repository.result = Result.success(all)
        viewModel.selectPeriod(HouseholdPeriod.ALL)
        runCurrent()
        reload.complete(Result.failure(CloudSyncException.Offline()))
        runCurrent()

        assertEquals(all, viewModel.uiState.value.periodSnapshot)
        assertNull(viewModel.uiState.value.loadIssue)
        assertFalse(viewModel.uiState.value.isWriting)
        assertEquals(listOf(task), repository.completed)
    }

    @Test
    fun `failed reload preserves the last snapshot and reports the successful write`() =
        runTest(mainDispatcherRule.dispatcher) {
            val viewModel = HouseholdViewModel(repository, session)
            runCurrent()
            repository.result = Result.failure(CloudSyncException.Offline())
            viewModel.complete(task)
            runCurrent()

            val state = viewModel.uiState.value
            assertEquals(week, state.periodSnapshot)
            assertEquals(CloudIssue.OFFLINE, state.loadIssue)
            assertFalse(state.isWriting)
            assertFalse(state.isRefreshing)
            assertTrue(state.userMessage.orEmpty().contains("als erledigt eingetragen"))
            assertTrue(state.userMessage.orEmpty().contains("nicht aktualisiert"))
            viewModel.consumeUserMessage()
            assertEquals(CloudIssue.OFFLINE, viewModel.uiState.value.loadIssue)

            repository.result = Result.success(week)
            viewModel.retry()
            runCurrent()
            assertEquals(1, session.accessChecks)
            assertNull(viewModel.uiState.value.loadIssue)
            assertEquals(listOf(task), repository.completed)
        }

    @Test
    fun `creating and editing validate input and pass trimmed names with the correct task id`() =
        runTest(mainDispatcherRule.dispatcher) {
            val viewModel = HouseholdViewModel(repository, session)
            runCurrent()
            viewModel.openNewTask()
            viewModel.saveTask("  ", 4)
            viewModel.saveTask("Fegen", 100)
            runCurrent()
            assertNotNull(viewModel.uiState.value.editorError)
            assertTrue(repository.added.isEmpty())

            viewModel.saveTask(" Fegen ", 2)
            runCurrent()
            assertEquals(listOf("Fegen" to 2), repository.added)
            assertNull(viewModel.uiState.value.editor)
            assertNull(viewModel.uiState.value.editorError)

            viewModel.openEditTask(task)
            viewModel.saveTask(" Abwasch ", 6)
            runCurrent()
            assertEquals(listOf(task.copy(name = "Abwasch", points = 6)), repository.updated)
            assertNull(viewModel.uiState.value.editor)
        }

    @Test
    fun `failed save keeps the editor error after the snackbar is consumed`() =
        runTest(mainDispatcherRule.dispatcher) {
            val viewModel = HouseholdViewModel(repository, session)
            runCurrent()
            repository.writeResult = Result.failure(CloudSyncException.ReconfirmationRequired())
            viewModel.openEditTask(task)
            viewModel.saveTask("Abwasch", 6)
            runCurrent()

            val error = viewModel.uiState.value.editorError
            assertNotNull(error)
            assertEquals(error, viewModel.uiState.value.userMessage)
            viewModel.consumeUserMessage()
            assertNull(viewModel.uiState.value.userMessage)
            assertEquals(error, viewModel.uiState.value.editorError)
            assertEquals(task, viewModel.uiState.value.editor?.original)
            assertEquals(CloudIssue.RECONFIRM, viewModel.uiState.value.loadIssue)
            assertFalse(viewModel.uiState.value.isWriting)
            assertEquals(1, repository.updated.size)
            assertEquals(1, repository.periods.size)
        }

    @Test
    fun `account confirmation recovers a failed first load`() = runTest(mainDispatcherRule.dispatcher) {
        repository.result = Result.failure(CloudSyncException.ReconfirmationRequired())
        val viewModel = HouseholdViewModel(repository, session)
        runCurrent()
        assertFalse(viewModel.uiState.value.hasLoaded)
        assertEquals(CloudIssue.RECONFIRM, viewModel.uiState.value.loadIssue)

        repository.result = Result.success(week)
        session.accessState.value = CloudAccessState.CONNECTED
        runCurrent()
        assertEquals(week, viewModel.uiState.value.periodSnapshot)
        assertNull(viewModel.uiState.value.loadIssue)
    }

    private class FakeSession : CloudSessionRepository {
        override val accessState = MutableStateFlow(CloudAccessState.OFFLINE)
        var accessChecks = 0

        override suspend fun ensureAccess(): Result<Unit> {
            accessChecks++
            return Result.success(Unit)
        }

        override suspend fun reconfirmInteractively(): CloudReconfirmResult = CloudReconfirmResult.Success
    }

    private class FakeHousehold(initial: HouseholdSnapshot) : HouseholdRepository {
        var result = Result.success(initial)
        var nextLoad: CompletableDeferred<Result<HouseholdSnapshot>>? = null
        var writeResult = Result.success(Unit)
        val periods = mutableListOf<HouseholdPeriod>()
        val completed = mutableListOf<HouseholdTask>()
        val undone = mutableListOf<String>()
        val added = mutableListOf<Pair<String, Int>>()
        val updated = mutableListOf<HouseholdTask>()
        val removed = mutableListOf<HouseholdTask>()

        override suspend fun load(period: HouseholdPeriod): Result<HouseholdSnapshot> {
            periods += period
            val delayed = nextLoad ?: return result
            nextLoad = null
            // Simulate a server response that arrives even after cancellation.
            return withContext(NonCancellable) { delayed.await() }
        }

        override suspend fun complete(task: HouseholdTask): Result<Unit> {
            completed += task
            return writeResult
        }

        override suspend fun undo(entryId: String): Result<Unit> {
            undone += entryId
            return writeResult
        }

        override suspend fun addTask(name: String, points: Int): Result<Unit> {
            added += name to points
            return writeResult
        }

        override suspend fun updateTask(original: HouseholdTask, name: String, points: Int): Result<Unit> {
            updated += original.copy(name = name, points = points)
            return writeResult
        }

        override suspend fun removeTask(original: HouseholdTask): Result<Unit> {
            removed += original
            return writeResult
        }
    }
}
