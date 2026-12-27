package com.prehmus.selli.ui.location

import com.prehmus.selli.domain.location.FollowSignal
import com.prehmus.selli.domain.location.MapOrientationMode
import com.prehmus.selli.domain.location.MapViewNotice
import com.prehmus.selli.domain.model.Person
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MapViewLabelsTest {
    @Test
    fun `orientation modes have distinct titles and short labels`() {
        assertEquals("Frei drehen", MapOrientationMode.FREE.title())
        assertEquals("Norden oben", MapOrientationMode.NORTH_UP.title())
        assertEquals("Bewegungsrichtung oben", MapOrientationMode.HEADING_UP.title())
        assertEquals(3, MapOrientationMode.entries.map { it.shortLabel() }.toSet().size)
        assertTrue(MapOrientationMode.NORTH_UP.controlDescription().contains("Norden oben"))
    }

    @Test
    fun `heading mode explains the wait for a first movement`() {
        assertEquals(
            "Norden oben, bis eine Bewegung erkannt wird.",
            MapOrientationMode.HEADING_UP.description(headingKnown = false),
        )
        assertEquals(
            "Die Karte dreht sich in Bewegungsrichtung.",
            MapOrientationMode.HEADING_UP.description(headingKnown = true),
        )
    }

    @Test
    fun `notices name the right person`() {
        assertEquals(
            "Deine Position ist noch nicht bekannt.",
            MapViewNotice.OWN_POSITION_UNKNOWN.message(Person.BASTI, null),
        )
        assertEquals(
            "Von Melli ist noch keine Position bekannt.",
            MapViewNotice.PARTNER_POSITION_UNKNOWN.message(Person.BASTI, null),
        )
        assertEquals(
            "Live-Freigabe von Melli beendet — Folgen beendet.",
            MapViewNotice.FOLLOW_ENDED.message(Person.BASTI, Person.MELLI),
        )
        assertEquals(
            "Basti teilt gerade nicht live — Folgen ist nicht möglich.",
            MapViewNotice.FOLLOW_NOT_AVAILABLE.message(Person.MELLI, Person.BASTI),
        )
    }

    @Test
    fun `follow status distinguishes active paused and stale`() {
        assertEquals("Folgt Melli", followStatusText(Person.MELLI, paused = false, signal = FollowSignal.LIVE))
        assertEquals(
            "Folgt Melli — Signal veraltet, Karte bleibt stehen",
            followStatusText(Person.MELLI, paused = false, signal = FollowSignal.STALE),
        )
        assertEquals(
            "Folgen pausiert — Melli",
            followStatusText(Person.MELLI, paused = true, signal = FollowSignal.STALE),
        )
    }
}
