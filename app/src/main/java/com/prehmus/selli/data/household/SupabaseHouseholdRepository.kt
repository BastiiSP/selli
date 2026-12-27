package com.prehmus.selli.data.household

import com.prehmus.selli.data.supabase.SelliSupabaseClient
import com.prehmus.selli.domain.household.HouseholdPeriod
import com.prehmus.selli.domain.household.HouseholdSnapshot
import com.prehmus.selli.domain.household.HouseholdTask
import com.prehmus.selli.domain.household.isValidTask
import com.prehmus.selli.domain.model.CloudSyncException
import com.prehmus.selli.domain.model.SessionState
import com.prehmus.selli.domain.repository.HouseholdRepository
import com.prehmus.selli.domain.repository.SessionRepository
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Columns
import io.github.jan.supabase.postgrest.query.PostgrestRequestBuilder
import java.util.UUID
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

class SupabaseHouseholdRepository(
    private val client: SelliSupabaseClient,
    private val session: SessionRepository,
) : HouseholdRepository {
    // Nach „Konto wechseln“ kann Supabase noch mit dem vorherigen Konto verbunden sein.
    // Auch nach einer automatischen Sitzungserneuerung vor jedem Zugriff erneut abgleichen.
    private suspend fun <T> withAccount(block: suspend (SupabaseClient) -> T): Result<T> =
        client.withSession { supabase ->
            requireHouseholdAccount(session.sessionState(), supabase.auth.currentUserOrNull()?.email)
            block(supabase)
        }

    override suspend fun load(period: HouseholdPeriod): Result<HouseholdSnapshot> = withAccount { supabase ->
        supabase.postgrest.rpc(
            "household_snapshot",
            buildJsonObject { put("p_period", period.name) },
        ).decodeAs<HouseholdSnapshotRow>().toDomain()
    }

    override suspend fun addTask(name: String, points: Int): Result<Unit> {
        val task = HouseholdTaskRow(UUID.randomUUID().toString(), name.trim(), points)
        return withAccount { supabase ->
            require(isValidTask(name, points))
            supabase.from(TASKS).insert(task)
            Unit
        }
    }

    override suspend fun updateTask(original: HouseholdTask, name: String, points: Int): Result<Unit> = withAccount { supabase ->
        require(isValidTask(name, points))
        supabase.from(TASKS).update({
            set("name", name.trim())
            set("points", points)
        }) { expectOne(original.id, original) }
        Unit
    }

    override suspend fun removeTask(original: HouseholdTask): Result<Unit> = withAccount { supabase ->
        supabase.from(TASKS).delete { expectOne(original.id, original) }
        Unit
    }

    override suspend fun complete(task: HouseholdTask): Result<Unit> {
        // Stabile ID auch bei erneuter Anmeldung. Der Server prüft Name und Wert
        // zusammen mit dem Insert, falls die Aufgabe inzwischen geändert wurde.
        val entry = NewHouseholdEntry(UUID.randomUUID().toString(), task.id, task.name, task.points)
        return withAccount { supabase ->
            supabase.from(ENTRIES).insert(entry)
            Unit
        }
    }

    override suspend fun undo(entryId: String): Result<Unit> = withAccount { supabase ->
        supabase.from(ENTRIES).delete { expectOne(entryId) }
        Unit
    }

    /** PostgREST soll auch bei null Treffern (veralteter Stand, RLS) einen Fehler melden. */
    private fun PostgrestRequestBuilder.expectOne(id: String, original: HouseholdTask? = null) {
        filter {
            eq("id", id)
            if (original != null) {
                eq("name", original.name)
                eq("points", original.points)
            }
        }
        select(Columns.list("id"))
        single()
    }

    private companion object {
        const val TASKS = "household_tasks"
        const val ENTRIES = "household_entries"
    }
}

internal fun requireHouseholdAccount(session: SessionState, cloudEmail: String?) {
    val own = (session as? SessionState.Linked)?.ownAccount
    if (cloudEmail.isNullOrBlank() || !cloudEmail.equals(own?.email, ignoreCase = true)) {
        throw CloudSyncException.ReconfirmationRequired()
    }
}
