package com.prehmus.selli.data.household

import com.prehmus.selli.domain.household.HouseholdEntry
import com.prehmus.selli.domain.household.HouseholdSnapshot
import com.prehmus.selli.domain.household.HouseholdTask
import com.prehmus.selli.domain.household.HouseholdTotal
import com.prehmus.selli.domain.model.Person
import java.time.OffsetDateTime
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
internal data class HouseholdTaskRow(val id: String, val name: String, val points: Int)

/** Person und Zeitpunkt vergibt ausschließlich die Datenbank. */
@Serializable
internal data class NewHouseholdEntry(
    val id: String,
    @SerialName("task_id") val taskId: String,
    val name: String,
    val points: Int,
)

@Serializable
internal data class HouseholdSnapshotRow(
    @SerialName("own_person") val ownPerson: Person,
    val tasks: List<HouseholdTaskRow>,
    val recent: List<Entry>,
    val basti: Total,
    val melli: Total,
) {
    @Serializable
    data class Entry(
        val id: String,
        val name: String,
        val points: Int,
        val person: Person,
        @SerialName("completed_at") val completedAt: String,
    )

    @Serializable
    data class Total(val count: Long, val points: Long)

    fun toDomain() = HouseholdSnapshot(
        tasks = tasks.map { HouseholdTask(it.id, it.name, it.points) },
        recent = recent.map {
            HouseholdEntry(it.id, it.name, it.points, it.person, OffsetDateTime.parse(it.completedAt).toInstant())
        },
        basti = HouseholdTotal(basti.count, basti.points),
        melli = HouseholdTotal(melli.count, melli.points),
        ownPerson = ownPerson,
    )
}
