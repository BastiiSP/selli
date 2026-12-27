package com.prehmus.selli.domain.household

import com.prehmus.selli.domain.model.Person
import java.math.RoundingMode
import java.time.Instant

enum class HouseholdPeriod { WEEK, MONTH, ALL }

data class HouseholdTask(val id: String, val name: String, val points: Int)

data class HouseholdEntry(
    val id: String,
    val name: String,
    val points: Int,
    val person: Person,
    val completedAt: Instant,
)

data class HouseholdTotal(val count: Long, val points: Long)

data class HouseholdSnapshot(
    val tasks: List<HouseholdTask>,
    val recent: List<HouseholdEntry>,
    val basti: HouseholdTotal,
    val melli: HouseholdTotal,
    val ownPerson: Person,
) {
    val totalCount: Long get() = basti.count + melli.count

    fun total(person: Person): HouseholdTotal = when (person) {
        Person.BASTI -> basti
        Person.MELLI -> melli
    }

    fun percent(person: Person): Int {
        val combined = basti.points.toBigDecimal() + melli.points.toBigDecimal()
        if (combined.signum() == 0) return 0

        // Nur einmal runden, damit auch bei halben Prozenten die Summe 100 bleibt.
        val bastiShare = basti.points.toBigDecimal()
            .movePointRight(2)
            .divide(combined, 0, RoundingMode.HALF_UP)
            .toInt()
        return if (person == Person.BASTI) bastiShare else 100 - bastiShare
    }
}

fun isValidTask(name: String, points: Int): Boolean {
    val trimmed = name.trim()
    return points in 1..99 &&
        trimmed.isNotEmpty() &&
        trimmed.codePointCount(0, trimmed.length) <= 60 &&
        name.none { it in "\n\r\u000B\u000C\u0085\u2028\u2029" }
}
