package com.prehmus.selli.data.household

import com.prehmus.selli.data.supabase.SelliSupabaseClient
import com.prehmus.selli.domain.household.HouseholdPeriod
import com.prehmus.selli.domain.household.HouseholdTask
import com.prehmus.selli.domain.household.HouseholdTotal
import com.prehmus.selli.domain.model.Account
import com.prehmus.selli.domain.model.CloudSyncException
import com.prehmus.selli.domain.model.Person
import com.prehmus.selli.domain.model.SessionState
import com.prehmus.selli.domain.repository.GoogleIdTokenProvider
import com.prehmus.selli.domain.repository.SessionRepository
import java.time.Instant
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class SupabaseHouseholdRepositoryTest {
    @Test
    fun previousCloudAccountCannotActAfterGoogleAccountSwitch() {
        val first = Account("a", "a@example.invalid", "A", Person.BASTI)
        val second = Account("b", "b@example.invalid", "B", Person.MELLI)
        val linked = SessionState.Linked(second, first)
        requireHouseholdAccount(linked, "B@example.invalid")
        for (email in listOf(first.email, null, "")) {
            assertThrows(CloudSyncException.ReconfirmationRequired::class.java) {
                requireHouseholdAccount(linked, email)
            }
        }
        assertThrows(CloudSyncException.ReconfirmationRequired::class.java) {
            requireHouseholdAccount(SessionState.SignedOut, second.email)
        }
    }

    @Test
    fun snapshotUsesServerTotalsAndHistoricalValues() {
        val response = """
            {
                "own_person":"MELLI",
                "tasks":[{"id":"task","name":"Abwaschen","points":4}],
                "recent":[{"id":"entry","name":"Abwasch","points":2,"person":"BASTI",
                           "completed_at":"2026-10-25T02:15:00.123456+02:00"}],
                "basti":{"count":41,"points":90},
                "melli":{"count":20,"points":60}
            }
        """
        val snapshot = Json.decodeFromString<HouseholdSnapshotRow>(response).toDomain()
        assertEquals(Person.MELLI, snapshot.ownPerson)
        assertEquals(HouseholdTask("task", "Abwaschen", 4), snapshot.tasks.single())
        assertEquals(HouseholdTotal(41, 90), snapshot.basti)
        assertEquals(61L, snapshot.totalCount)
        assertEquals(40, snapshot.percent(Person.MELLI))
        val entry = snapshot.recent.single()
        assertEquals("Abwasch", entry.name)
        assertEquals(2, entry.points)
        assertEquals(Person.BASTI, entry.person)
        assertEquals(Instant.parse("2026-10-25T00:15:00.123456Z"), entry.completedAt)
    }

    @Test
    fun insertOmitsIdentityAndTime() {
        val payload = Json.encodeToString(NewHouseholdEntry("entry", "task", "Abwasch", 2))
        assertEquals(
            Json.parseToJsonElement("""{"id":"entry","task_id":"task","name":"Abwasch","points":2}"""),
            Json.parseToJsonElement(payload),
        )
    }

    @Test
    fun unconfiguredCloudCannotMasqueradeAsEmptyHouseholdOrSuccessfulWrite() = runTest {
        val client = SelliSupabaseClient("", "", object : GoogleIdTokenProvider {
            override fun lastGoogleIdToken(): String? = null
            override suspend fun freshGoogleIdTokenSilently(): Result<String> = error("No sign-in expected")
        })
        val repository = SupabaseHouseholdRepository(client, object : SessionRepository {
            override suspend fun sessionState() = SessionState.SignedOut
            override suspend fun resetSession() = Unit
        })
        val task = HouseholdTask("task", "Abwaschen", 2)
        val results = listOf(
            repository.load(HouseholdPeriod.WEEK),
            repository.addTask(task.name, task.points),
            repository.updateTask(task, task.name, 3),
            repository.removeTask(task),
            repository.complete(task),
            repository.undo("entry"),
        )
        results.forEach { assertTrue(it.exceptionOrNull() is CloudSyncException.NotConfigured) }
    }
}
