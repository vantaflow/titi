package com.titi.tv.ui.pairing

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.titi.core.cloud.PairingState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w1920dp-h1080dp-land")
class PairingScreenTest {
    @get:Rule val compose = createComposeRule()

    @Test fun `le code, l'adresse et le QR sont affichés`() {
        compose.setContent { PairingScreen(PairingState.ShowingCode("AB2CD3", 0), "https://titi.ipitivi.com", onRetry = {}) }
        compose.onNodeWithTag("code").assertIsDisplayed()
        compose.onNodeWithText("AB2 CD3").assertIsDisplayed()
        compose.onNodeWithText("titi.ipitivi.com", substring = true).assertIsDisplayed()
        compose.onNodeWithTag("qr").assertIsDisplayed()
    }

    @Test fun `sans réseau, message et bouton Réessayer`() {
        var retried = false
        compose.setContent { PairingScreen(PairingState.Offline, "https://titi.ipitivi.com", onRetry = { retried = true }) }
        compose.onNodeWithText("Pas de connexion à Internet").assertIsDisplayed()
        // Sur une télé, on active un bouton avec OK sur la télécommande : focus puis touche centrale.
        compose.onNodeWithTag("retry").requestFocus()
        compose.onNodeWithTag("retry").performKeyInput { pressKey(Key.DirectionCenter) }
        assertTrue(retried)
    }

    @Test fun `le QR ouvre le site avec le code prérempli`() {
        assertEquals("https://titi.ipitivi.com/?c=AB2CD3", pairingUrl("https://titi.ipitivi.com", "AB2CD3"))
        val m = qrMatrix(pairingUrl("https://titi.ipitivi.com", "AB2CD3"))
        assertEquals(m.size, m[0].size)
        assertTrue(m[0][0]) // coin du motif de repérage
    }
}
