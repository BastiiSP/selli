package com.prehmus.selli.domain.household

import com.prehmus.selli.domain.model.Person
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HouseholdTest {
    @Test
    fun totalsIncludeCompletionsOutsideRecentHistory() {
        val snapshot = snapshot(1, 3)
        assertEquals(42L, snapshot.totalCount)
        assertEquals(HouseholdTotal(40, 1), snapshot.total(Person.BASTI))
        assertEquals(HouseholdTotal(2, 3), snapshot.total(Person.MELLI))
        assertEquals(25, snapshot.percent(Person.BASTI))
        assertEquals(75, snapshot.percent(Person.MELLI))
    }

    @Test
    fun emptyScoresGiveBothZero() {
        val snapshot = snapshot(0, 0)
        assertEquals(0, snapshot.percent(Person.BASTI))
        assertEquals(0, snapshot.percent(Person.MELLI))
    }

    @Test
    fun sharesRoundToNearestPercentAndAlwaysSumTo100() {
        for (points in 0L..200L) {
            val snapshot = snapshot(points, 200 - points)
            val bastiShare = snapshot.percent(Person.BASTI)
            assertEquals(((points + 1) / 2).toInt(), bastiShare)
            assertEquals(100, bastiShare + snapshot.percent(Person.MELLI))
        }
    }

    @Test
    fun sharesHandleLargeTotalsAndValuesJustBelowRoundingThreshold() {
        val equal = snapshot(Long.MAX_VALUE, Long.MAX_VALUE)
        assertEquals(50, equal.percent(Person.BASTI))
        assertEquals(50, equal.percent(Person.MELLI))

        val belowHalfPercent = snapshot(1_000_000_000_000_000, 199_000_000_000_000_001)
        assertEquals(0, belowHalfPercent.percent(Person.BASTI))
        assertEquals(100, belowHalfPercent.percent(Person.MELLI))
    }

    @Test
    fun taskNameCountsTrimmedUnicodeCodePoints() {
        val name = "🧹".repeat(60)
        assertTrue(isValidTask("  $name  ", 1))
        assertFalse(isValidTask("${name}🧹", 1))
        assertFalse(isValidTask(" \t\u00A0 ", 1))
    }

    @Test
    fun taskNameRejectsLineBreaksIncludingAtEdges() {
        for (separator in "\n\r\u000B\u000C\u0085\u2028\u2029") {
            assertFalse(isValidTask("Wäsche${separator}falten", 1))
            assertFalse(isValidTask("Wäsche$separator", 1))
        }
    }

    @Test
    fun taskPointsRequireOneToNinetyNine() {
        assertFalse(isValidTask("Wäsche", 0))
        assertTrue(isValidTask("Wäsche", 1))
        assertTrue(isValidTask("Wäsche", 99))
        assertFalse(isValidTask("Wäsche", 100))
    }

    private fun snapshot(bastiPoints: Long, melliPoints: Long) = HouseholdSnapshot(
        tasks = emptyList(),
        recent = emptyList(),
        basti = HouseholdTotal(40, bastiPoints),
        melli = HouseholdTotal(2, melliPoints),
        ownPerson = Person.MELLI,
    )
}
