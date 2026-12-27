package com.prehmus.selli.domain.repository

import com.prehmus.selli.domain.household.HouseholdPeriod
import com.prehmus.selli.domain.household.HouseholdSnapshot
import com.prehmus.selli.domain.household.HouseholdTask

interface HouseholdRepository {
    /**
     * Woche ab Montag und Monat jeweils in Europe/Berlin. Die Summen umfassen den
     * gesamten Zeitraum, die Historie enthält höchstens die 30 neuesten Einträge.
     */
    suspend fun load(period: HouseholdPeriod): Result<HouseholdSnapshot>

    suspend fun addTask(name: String, points: Int): Result<Unit>

    /** Änderungen nur anwenden, solange die angezeigte Vorlage noch aktuell ist. */
    suspend fun updateTask(original: HouseholdTask, name: String, points: Int): Result<Unit>

    suspend fun removeTask(original: HouseholdTask): Result<Unit>

    /** Der Server bestimmt Person und Zeitpunkt und prüft Name und Punkte gegen die Vorlage. */
    suspend fun complete(task: HouseholdTask): Result<Unit>

    /** Nur eigene Einträge lassen sich rückgängig machen. */
    suspend fun undo(entryId: String): Result<Unit>
}
