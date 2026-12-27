package com.prehmus.selli.ui.home

import androidx.compose.material3.Surface
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.prehmus.selli.domain.model.Person
import com.prehmus.selli.ui.preview.PreviewDependencies
import com.prehmus.selli.ui.shell.SelliShell
import com.prehmus.selli.ui.theme.SelliTheme
import org.junit.Rule
import org.junit.Test

class WirNavigationTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun wirCardsOpenTheirExistingDestinationsAndAllowReturningHome() {
        val dependencies = PreviewDependencies()
        // Die Reise zeichnet fortlaufend. Wir steuern die Uhr für die Navigationswechsel selbst.
        compose.mainClock.autoAdvance = false
        compose.setContent {
            SelliTheme { Surface { SelliShell(dependencies, Person.BASTI, onSwitchAccount = {}) } }
        }
        finishTransition()

        compose.onNodeWithText("Wir").assertIsSelected()
        compose.onNodeWithText("Nächste gemeinsame Termine").assertDoesNotExist()
        val isTab = SemanticsMatcher.keyIsDefined(SemanticsProperties.Selected)
        compose.onNode(hasText("Ideen") and isTab).assertDoesNotExist()
        compose.onNode(hasText("Kosten") and isTab).assertDoesNotExist()
        openCard("Haushalt")
        compose.onNodeWithText("Übersicht").assertIsDisplayed()
        returnViaWir()

        openCard("Ideen")
        compose.onNodeWithContentDescription("Ordner anlegen").assertIsDisplayed()
        returnViaWir()

        openCard("Kosten")
        compose.onNodeWithContentDescription("Ausgabe eintragen").assertIsDisplayed()
        returnViaWir()
    }

    private fun returnViaWir() {
        compose.onNodeWithText("Wir").assertIsSelected().performClick()
        finishTransition()
        compose.onNodeWithText("Wir").assertIsSelected()
        for (label in listOf("Haushalt", "Ideen", "Kosten")) {
            compose.onNode(hasText(label) and hasClickAction()).assertExists()
        }
    }

    private fun openCard(label: String) {
        compose.onNode(hasText(label) and hasClickAction())
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()
        finishTransition()
    }

    private fun finishTransition() {
        compose.mainClock.advanceTimeBy(600L)
        compose.waitForIdle()
    }
}
