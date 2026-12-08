package com.personalvault.app.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import org.junit.Rule
import org.junit.Test

class MainActivitySmokeTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun launch_opensHomeScreenDirectlyWithoutPasswordFriction() {
        composeRule.onNodeWithText("Personal Vault").assertIsDisplayed()
        composeRule.onNodeWithText("Brankas Anda").assertIsDisplayed()
    }
}
