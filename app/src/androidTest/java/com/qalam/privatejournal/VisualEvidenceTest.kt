package com.qalam.privatejournal

import android.graphics.Bitmap
import android.text.style.StyleSpan
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.EditText
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Rule
import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.runner.RunWith
import java.io.File

/** Captures synthetic-only emulator screens; production FLAG_SECURE is never changed by app code. */
@RunWith(AndroidJUnit4::class)
class VisualEvidenceTest {
    @get:Rule val compose=createAndroidComposeRule<MainActivity>()

    private fun nativeEditor(view: View): EditText? {
        if (view is EditText) return view
        if (view !is ViewGroup) return null
        for (index in 0 until view.childCount) nativeEditor(view.getChildAt(index))?.let { return it }
        return null
    }

    private fun capture(name:String) {
        val instrumentation=InstrumentationRegistry.getInstrumentation()
        val directory=(InstrumentationRegistry.getArguments().getString("additionalTestOutputDir")?.let(::File)
            ?: File(instrumentation.targetContext.filesDir, "qalam-evidence")).apply { mkdirs() }
        compose.activityRule.scenario.onActivity { it.window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE) }
        try {
            instrumentation.waitForIdleSync()
            compose.waitForIdle()
            val screen=requireNotNull(instrumentation.uiAutomation.takeScreenshot())
            File(directory,"$name.png").outputStream().use{ check(screen.compress(Bitmap.CompressFormat.PNG,100,it)) }
            screen.recycle()
        } finally {
            compose.activityRule.scenario.onActivity { it.window.addFlags(WindowManager.LayoutParams.FLAG_SECURE) }
        }
    }

    @Test fun syntheticVisualPath() {
        capture("01-decoy")
        repeat(8){compose.onNodeWithText("build 0.1.0").performClick()}
        capture("02-authentication")
        compose.onNodeWithText("Password",substring=false).performTextInput("synthetic-visual-password")
        if(compose.onAllNodesWithText("Confirm password").fetchSemanticsNodes().isNotEmpty()) {
            compose.onNodeWithText("Confirm password").performTextInput("synthetic-visual-password")
            compose.onNodeWithText("Create sanctuary").performScrollTo().performClick()
        } else compose.onNodeWithText("Enter",substring=false).performScrollTo().performClick()
        compose.waitUntil(30_000){compose.onAllNodesWithText("Begin writing").fetchSemanticsNodes().isNotEmpty()}
        capture("03-evergreen")
        compose.onNodeWithText("Begin writing").performClick()
        compose.waitUntil(15_000){compose.onAllNodesWithText("‹ Back").fetchSemanticsNodes().isNotEmpty()}
        capture("04-writing-studio")
        compose.onNodeWithText("‹ Back").performClick()
        compose.onNodeWithText("Memories",substring=false).performScrollTo().performClick()
        capture("05-memories")
        compose.onNodeWithText("‹ Sanctuary").performClick()
        compose.onNodeWithText("Calendar",substring=false).performScrollTo().performClick()
        capture("06-calendar")
        compose.onNodeWithText("‹ Sanctuary").performClick()
        compose.onNodeWithText("Settings",substring=false).performScrollTo().performClick()
        capture("07-settings")
        compose.onNodeWithText("Export encrypted backup").performScrollTo().performClick()
        capture("10-backup-passphrase")
        compose.onNodeWithText("Cancel", substring=false).performClick()
        compose.onNodeWithText("Reverie",substring=true).performScrollTo().performClick()
        capture("08-reverie-preview")
        compose.onNodeWithText("Make this my sanctuary").performClick()
        compose.onNodeWithText("‹ Sanctuary").performScrollTo().performClick()
        capture("09-reverie")
        compose.onNodeWithText("Begin writing").performClick()
        compose.onNodeWithText("Untitled", substring=false).performTextInput("A synthetic afternoon")
        val words = "The paths looked quiet after the rain.\nصبح بخیر\nأهلاً وسهلاً"
        compose.activityRule.scenario.onActivity { activity ->
            val editor = requireNotNull(nativeEditor(activity.window.decorView))
            assertTrue(activity.window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE != 0)
            editor.setText(words)
            editor.setSelection(0, 9)
        }
        compose.onNodeWithContentDescription("Bold").performClick()
        compose.activityRule.scenario.onActivity { activity ->
            val editor = requireNotNull(nativeEditor(activity.window.decorView))
            assertEquals(1, editor.text.getSpans(0, editor.text.length, StyleSpan::class.java).size)
        }
        capture("11-formatted-writing")
        compose.onNodeWithText("Focus", substring=false).performClick()
        capture("12-focus")
        compose.activityRule.scenario.recreate()
        compose.onNodeWithText("Layout playground").assertIsDisplayed()
        capture("13-concealed")
        repeat(8){compose.onNodeWithText("build 0.1.0").performClick()}
        capture("14-password")
        compose.onNodeWithText("Password",substring=false).performTextInput("synthetic-visual-password")
        compose.onNodeWithText("Enter",substring=false).performScrollTo().performClick()
        compose.waitUntil(30_000) { compose.onAllNodesWithText("A synthetic afternoon", substring=false).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Memories",substring=false).performScrollTo().performClick()
        compose.onNodeWithText("A synthetic afternoon",substring=false).performClick()
        compose.waitUntil(15_000) { compose.onAllNodesWithText("Focus", substring=false).fetchSemanticsNodes().isNotEmpty() }
        compose.activityRule.scenario.onActivity { activity ->
            val editor = requireNotNull(nativeEditor(activity.window.decorView))
            assertEquals(words, editor.text.toString())
            assertEquals(1, editor.text.getSpans(0, editor.text.length, StyleSpan::class.java).size)
        }
    }
}
