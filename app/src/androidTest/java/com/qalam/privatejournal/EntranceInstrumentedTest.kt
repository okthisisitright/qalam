package com.qalam.privatejournal

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class EntranceInstrumentedTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test fun coldStartAndConcealedEntrance() {
        compose.onNodeWithText("Layout playground").assertIsDisplayed()
        repeat(7) { compose.onNodeWithText("build 0.1.0").performClick() }
        compose.onNodeWithText("Layout playground").assertIsDisplayed()
        compose.onNodeWithText("build 0.1.0").performClick()
        compose.onNodeWithText("Password").assertIsDisplayed()
        compose.onNodeWithText("‹ Back").performClick()
        compose.onNodeWithText("Layout playground").assertIsDisplayed()
    }

    @Test fun recreationReturnsToDecoy() {
        repeat(8) { compose.onNodeWithText("build 0.1.0").performClick() }
        compose.onNodeWithText("Password").assertIsDisplayed()
        compose.activityRule.scenario.recreate()
        compose.onNodeWithText("Layout playground").assertIsDisplayed()
    }
}
