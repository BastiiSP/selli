package com.prehmus.selli.ui

import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import com.prehmus.selli.domain.model.Person
import com.prehmus.selli.ui.auth.AuthUiState
import com.prehmus.selli.ui.auth.SignInScreen
import com.prehmus.selli.ui.preview.PreviewDependencies
import com.prehmus.selli.ui.shell.SelliShell
import com.prehmus.selli.ui.theme.SelliTheme
import org.junit.Rule
import org.junit.Test

class StoryScreenTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun accountSelectionAndSignInRemainReachableWithLargeText() {
        largeText {
            SignInScreen(
                state = AuthUiState.SignedOut,
                onSignIn = {},
                onConnectPartner = {},
                onConsentResult = { _, _ -> },
                onDismissError = {},
            )
        }
        val login = compose.onNodeWithText("Mit Google anmelden")
        login.assertIsNotEnabled()
        compose.onNodeWithText("Basti").performScrollTo().performClick().assertIsSelected()
        login.performScrollTo().assertIsDisplayed().assertIsEnabled()
    }

    @Test
    fun calendarCreationIsAvailableBesideAllViewModes() {
        val dependencies = PreviewDependencies()
        largeText { SelliShell(dependencies, Person.BASTI, onSwitchAccount = {}) }
        compose.onNodeWithText("Kalender").performClick()
        val add = compose.onNodeWithContentDescription("Termin anlegen")
        for (mode in listOf("Woche", "Tag", "Monat")) {
            compose.onNodeWithText(mode).performClick().assertIsSelected()
            add.assertIsDisplayed().assertIsEnabled()
        }
        add.performClick()
        compose.onNodeWithText("Neuer Termin").assertIsDisplayed()
    }

    private fun largeText(content: @Composable () -> Unit) {
        compose.setContent {
            val density = Density(LocalDensity.current.density, fontScale = 2f)
            CompositionLocalProvider(LocalDensity provides density) {
                SelliTheme { Surface { content() } }
            }
        }
    }
}
