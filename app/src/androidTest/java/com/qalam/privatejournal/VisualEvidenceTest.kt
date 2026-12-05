package com.qalam.privatejournal

import android.graphics.Bitmap
import android.os.SystemClock
import android.text.style.StyleSpan
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.WindowManager
import android.widget.EditText
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.window.DialogWindowProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Rule
import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.runner.RunWith
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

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

    private fun capture(name: String, expectedText: String) {
        val expected = compose.onNodeWithText(expectedText, substring = false)
        compose.waitUntil(15_000) { runCatching { expected.isDisplayed() }.getOrDefault(false) }
        compose.waitForIdle()
        expected.assertIsDisplayed()
        val view = (expected.fetchSemanticsNode().root as ViewRootForTest).view
        val instrumentation=InstrumentationRegistry.getInstrumentation()
        val directory=(InstrumentationRegistry.getArguments().getString("additionalTestOutputDir")?.let(::File)
            ?: File(instrumentation.targetContext.filesDir, "qalam-evidence")).apply { mkdirs() }
        val frame = CountDownLatch(1)
        val secureWindows = mutableListOf<Window>()
        var hasDialog = false
        compose.activityRule.scenario.onActivity {
            val dialog = generateSequence<View>(view) { child -> child.parent as? View }
                .filterIsInstance<DialogWindowProvider>().firstOrNull()?.window
            hasDialog = dialog != null
            for (window in listOfNotNull(it.window, dialog).distinct()) {
                if (window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE != 0) {
                    secureWindows += window
                    window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                }
            }
            val decor = (dialog ?: it.window).decorView
            if (decor.isHardwareAccelerated) {
                decor.viewTreeObserver.registerFrameCommitCallback { frame.countDown() }
            } else {
                decor.postOnAnimation { frame.countDown() }
            }
            decor.postInvalidateOnAnimation()
        }
        try {
            frame.await(3, TimeUnit.SECONDS)
            // Compose can be idle before the Android window transaction is visible on the display.
            SystemClock.sleep(400)
            val deadline = SystemClock.elapsedRealtime() + 3_000
            while (SystemClock.elapsedRealtime() < deadline) {
                val screen = instrumentation.uiAutomation.takeScreenshot()
                if (screen != null) {
                    try {
                        val centerVisible = !hasDialog ||
                            screen.getPixel(screen.width / 2, screen.height / 2) and 0x00ffffff != 0
                        if (centerVisible && hasVisibleContent(screen)) {
                            File(directory, "$name.png").outputStream().use {
                                check(screen.compress(Bitmap.CompressFormat.PNG, 100, it))
                            }
                            return
                        }
                    } finally {
                        screen.recycle()
                    }
                }
                SystemClock.sleep(120)
            }
            error("No rendered screenshot for $name")
        } finally {
            compose.activityRule.scenario.onActivity {
                secureWindows.forEach { it.addFlags(WindowManager.LayoutParams.FLAG_SECURE) }
            }
        }
    }

    private fun hasVisibleContent(screen: Bitmap): Boolean {
        val colors = HashSet<Int>()
        for (row in 1..24) for (column in 1..16) {
            colors += screen.getPixel(screen.width * column / 17, screen.height * row / 25)
            if (colors.size >= 4) return true
        }
        return false
    }

    @Test fun syntheticVisualPath() {
        capture("01-decoy", "Layout playground")
        repeat(8){compose.onNodeWithText("build 0.1.0").performClick()}
        capture("02-authentication", "Password")
        compose.onNodeWithText("Password",substring=false).performTextInput("synthetic-visual-password")
        if(compose.onAllNodesWithText("Confirm password").fetchSemanticsNodes().isNotEmpty()) {
            compose.onNodeWithText("Confirm password").performTextInput("synthetic-visual-password")
            compose.onNodeWithText("Create sanctuary").assertIsEnabled().performSemanticsAction(SemanticsActions.OnClick)
        } else compose.onNodeWithText("Enter",substring=false).assertIsEnabled().performSemanticsAction(SemanticsActions.OnClick)
        compose.waitUntil(30_000){compose.onAllNodesWithText("Begin writing").fetchSemanticsNodes().isNotEmpty()}
        capture("03-evergreen", "Begin writing")
        compose.onNodeWithText("Begin writing").performClick()
        compose.waitUntil(15_000){compose.onAllNodesWithText("‹ Back").fetchSemanticsNodes().isNotEmpty()}
        capture("04-writing-studio", "Focus")
        compose.onNodeWithText("‹ Back").performClick()
        compose.onNodeWithText("Memories",substring=false).performClick()
        capture("05-memories", "Search your journal")
        compose.onNodeWithText("Journal", substring = false).performClick()
        compose.onNodeWithText("Calendar",substring=false).performClick()
        capture("06-calendar", "Today")
        val today = java.time.LocalDate.now()
        val dateLabel = today.format(java.time.format.DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy"))
        val writtenDate = "$dateLabel, 1 entry"
        compose.waitUntil(15_000) {
            compose.onAllNodesWithContentDescription(writtenDate).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithContentDescription(writtenDate).performScrollTo().performClick()
        compose.waitUntil(15_000) {
            compose.onAllNodesWithText("‹ Calendar", substring = false).fetchSemanticsNodes().isNotEmpty()
        }
        capture("06b-calendar-day", "Continue writing")
        compose.onNodeWithText("‹ Calendar").performClick()
        compose.onNodeWithText("Journal", substring = false).performClick()
        compose.onNodeWithText("Settings",substring=false).performScrollTo().performClick()
        capture("07-settings", "Living environment")
        compose.onNodeWithText("Export encrypted backup").performScrollTo().performClick()
        capture("10-backup-passphrase", "Protect your backup")
        compose.onNodeWithText("Cancel", substring=false).performClick()
        compose.onNodeWithText("Reverie",substring=true).performScrollTo().performClick()
        capture("08-reverie-preview", "Make this my sanctuary")
        compose.onNodeWithText("Make this my sanctuary").performClick()
        compose.onNodeWithText("‹ Sanctuary").performScrollTo().performClick()
        capture("09-reverie", "Continue writing")
        compose.onNodeWithText("Continue writing").performClick()
        compose.onNode(hasSetTextAction()).performTextInput("A synthetic afternoon")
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
        capture("11-formatted-writing", "Focus")
        compose.onNodeWithText("Focus", substring=false).performClick()
        capture("12-focus", "Done")
        compose.activityRule.scenario.recreate()
        compose.onNodeWithText("Layout playground").assertIsDisplayed()
        capture("13-concealed", "Layout playground")
        repeat(8){compose.onNodeWithText("build 0.1.0").performClick()}
        capture("14-password", "Password")
        compose.onNodeWithText("Password",substring=false).performTextInput("synthetic-visual-password")
        compose.onNodeWithText("Enter",substring=false).assertIsEnabled().performSemanticsAction(SemanticsActions.OnClick)
        compose.waitUntil(30_000) { compose.onAllNodesWithText("A synthetic afternoon", substring=false).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Memories",substring=false).performClick()
        compose.waitUntil(15_000) {
            compose.onAllNodesWithText("A synthetic afternoon", substring = false).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("A synthetic afternoon",substring=false).performClick()
        compose.waitUntil(15_000) { compose.onAllNodesWithText("Focus", substring=false).fetchSemanticsNodes().isNotEmpty() }
        compose.activityRule.scenario.onActivity { activity ->
            val editor = requireNotNull(nativeEditor(activity.window.decorView))
            assertEquals(words, editor.text.toString())
            assertEquals(1, editor.text.getSpans(0, editor.text.length, StyleSpan::class.java).size)
        }
    }
}
