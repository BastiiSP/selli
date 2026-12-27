package com.prehmus.selli.domain.location

import com.prehmus.selli.domain.model.Person
import com.prehmus.selli.domain.model.PersonLocation
import com.prehmus.selli.domain.model.isLiveSharing
import java.time.Duration
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LiveShareTest {
    private val now = Instant.parse("2026-10-23T12:00:00Z")

    @Test
    fun `all durations start live and end at the exact deadline`() {
        val minutes = listOf(15L, 30L, 60L, 90L, 120L, 240L, 360L, 480L)
        assertEquals(minutes.size, LiveShareDuration.entries.size)
        LiveShareDuration.entries.zip(minutes).forEach { (duration, length) ->
            val share = startLiveShare(now, duration)
            assertEquals(now, share.startedAt)
            assertEquals(now.plusSeconds(length * 60), share.endsAt)
            assertEquals(share, share.validAt(now))
            assertEquals(share, share.validAt(share.endsAt.minusNanos(1)))
            assertEquals(SharingMode.LIVE, sharingModeAt(share, now))
            assertEquals(SharingMode.LIVE, sharingModeAt(share, share.endsAt.minusNanos(1)))
            val location = PersonLocation(Person.BASTI, 0.0, 0.0, 5.0, null, false, now, share.endsAt)
            assertTrue(location.isLiveSharing(now))
            assertTrue(location.isLiveSharing(share.endsAt.minusNanos(1)))
            assertFalse(location.isLiveSharing(share.endsAt))
            assertFalse(location.isLiveSharing(share.endsAt.plusNanos(1)))
            assertTrue(share.isActive(share.endsAt.minusNanos(1)))
            assertFalse(share.isActive(share.endsAt))
            assertEquals(Duration.ZERO, share.remaining(share.endsAt.plusSeconds(1)))
            assertNull(share.validAt(share.endsAt))
            assertEquals(SharingMode.NORMAL, sharingModeAt(share, share.endsAt))
        }
    }

    @Test
    fun `durations are strictly ascending with an eight hour maximum`() {
        val durations = LiveShareDuration.entries.map { it.duration }
        assertTrue(durations.zipWithNext().all { (a, b) -> a < b })
        assertEquals(Duration.ofHours(8), durations.last())
        assertEquals(MAX_LIVE_SHARE_DURATION, durations.maxOrNull())
    }

    @Test
    fun `clock rollback tolerance is one minute`() {
        val share = startLiveShare(now, LiveShareDuration.HOURS_8)
        assertEquals(share, share.validAt(now.minusSeconds(60)))
        assertNull(share.validAt(now.minusSeconds(60).minusNanos(1)))
        assertNull(null.validAt(now))
        assertEquals(SharingMode.NORMAL, sharingModeAt(null, now))
    }
}
