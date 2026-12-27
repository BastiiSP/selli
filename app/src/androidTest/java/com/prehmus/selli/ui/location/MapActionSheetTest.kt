package com.prehmus.selli.ui.location

import android.content.ActivityNotFoundException
import android.content.ContextWrapper
import android.content.Intent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.platform.app.InstrumentationRegistry
import com.prehmus.selli.domain.location.FollowState
import com.prehmus.selli.domain.location.GeoPoint
import com.prehmus.selli.domain.location.LiveShare
import com.prehmus.selli.domain.location.MapPlace
import com.prehmus.selli.domain.location.NearbyCategory
import com.prehmus.selli.domain.location.PartnerRoute
import com.prehmus.selli.domain.location.TravelMode
import com.prehmus.selli.domain.model.Person
import com.prehmus.selli.domain.model.PersonLocation
import com.prehmus.selli.domain.repository.OwnLiveShareState
import com.prehmus.selli.ui.theme.SelliTheme
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class MapActionSheetTest {
    @get:Rule val compose = createComposeRule()

    private val now = Instant.parse("2026-01-01T10:00:00Z")
    private val fix = PersonLocation(
        Person.MELLI, 2.5, 1.0, null, null, false, now.minusSeconds(150), now.plusSeconds(600),
    )
    private val route = PartnerRoute.from(listOf(fix), Person.BASTI, now)!!
    private val opened = mutableListOf<String>()
    private var dismissed = false

    @Test
    fun lostPartnerWhileChoosingBlocksTheHandoffAndAllowsCancel() {
        val current = mutableStateOf<PartnerRoute?>(route)
        compose.setContent {
            SelliTheme {
                PartnerRouteSheet(
                    Person.MELLI, current.value, now, PartnerRoute::mapsUrl, opened::add, { dismissed = true },
                )
            }
        }
        compose.onNodeWithText("Live-Signal veraltet", substring = true).assertExists()
        compose.onNodeWithText("Genauigkeit unbekannt", substring = true).assertExists()
        tap("Rad")
        compose.onNodeWithText("Rad").assertIsSelected()
        compose.runOnIdle { current.value = null }
        compose.onNodeWithText("Route in Google Maps öffnen").assertDoesNotExist()
        tap("Abbrechen")
        compose.runOnIdle {
            assertTrue(dismissed)
            assertTrue(opened.isEmpty())
        }
    }

    @Test
    fun placeCardOpensOnlyOnExplicitActionAndReportsMissingHandler() {
        val place = MapPlace("Stadtpark", "example-id", GeoPoint(1.0, 2.0))
        compose.setContent {
            SelliTheme {
                PlaceSheet(place, onOpen = { opened.add(it) && opened.size > 1 }, onDismiss = { dismissed = true })
            }
        }
        tap("In Google Maps öffnen")
        compose.onNodeWithText("Google Maps konnte nicht", substring = true).assertExists()
        tap("ÖPNV")
        compose.runOnIdle {
            assertFalse(dismissed)
            assertEquals(listOf(place.detailsUrl()), opened)
        }
        tap("Route in Google Maps öffnen")
        compose.runOnIdle {
            assertTrue(dismissed)
            assertEquals(listOf(place.detailsUrl(), place.mapsUrl(TravelMode.TRANSIT)), opened)
        }
    }

    @Test
    fun nearbyWithoutOwnFixOffersOnlyCategorySearch() {
        compose.setContent {
            SelliTheme {
                NearbySheet(null, now, { error("Keine eigene Position") }, opened::add, { dismissed = true })
            }
        }
        compose.onNodeWithText("Orte auf der Selli-Karte zeigen").assertDoesNotExist()
        val button = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button)
        NearbyCategory.entries.forEach { compose.onNode(hasText(it.label) and button).assertExists() }
        tap("Cafés")
        compose.runOnIdle {
            assertEquals(listOf(NearbyCategory.CAFES.searchUrl()), opened)
            assertTrue(dismissed)
        }
    }

    @Test
    fun partnerMeasurementAndBothStopActionsRemainDistinct() {
        var stoppedFollow = false
        var stoppedSharing = false
        compose.setContent {
            SelliTheme {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    LiveSharePanel(
                        ownPerson = Person.BASTI,
                        ownState = OwnLiveShareState(LiveShare(now, now.plusSeconds(600))),
                        locations = listOf(fix),
                        now = now,
                        follow = FollowState(Person.MELLI, paused = true),
                        onFollow = {},
                        onResumeFollow = {},
                        onStopFollow = { stoppedFollow = true },
                        startProblem = null,
                        showBackgroundHint = false,
                        onStartRequest = {},
                        onStop = { stoppedSharing = true },
                        onDismissProblem = {},
                        onOpenSettings = {},
                    )
                }
            }
        }
        compose.onNodeWithContentDescription("Melli").assertDoesNotExist()
        compose.onNode(hasText("Melli teilt live") and hasText("Gemessen", substring = true)).assertExists()
        compose.onNodeWithContentDescription("Folgen beenden").performScrollTo().performClick()
        compose.runOnIdle {
            assertTrue(stoppedFollow)
            assertFalse(stoppedSharing)
        }
        compose.onNodeWithContentDescription("Eigene Live-Freigabe beenden").performScrollTo().performClick()
        compose.runOnIdle { assertTrue(stoppedSharing) }
    }

    @Test
    fun mapsFallbackUsesSameHttpsWithoutPackageOrExtrasAndCatchesFailure() {
        val attempts = mutableListOf<Intent>()
        val context = object : ContextWrapper(InstrumentationRegistry.getInstrumentation().targetContext) {
            override fun startActivity(intent: Intent) {
                attempts.add(intent)
                if (intent.`package` != null) throw ActivityNotFoundException()
                if (attempts.size > 2) throw SecurityException()
            }
        }
        val url = route.mapsUrl(TravelMode.CAR)
        assertTrue(openMaps(context, url))
        assertEquals("com.google.android.apps.maps", attempts.first().`package`)
        assertNull(attempts.last().`package`)
        assertFalse(openMaps(context, url))
        assertEquals(4, attempts.size)
        for (intent in attempts) {
            assertEquals(Intent.ACTION_VIEW, intent.action)
            assertEquals(url, intent.dataString)
            assertNull(intent.extras)
        }
    }

    private fun tap(text: String) {
        compose.onNodeWithText(text).performScrollTo().assertIsDisplayed().performClick()
    }
}
