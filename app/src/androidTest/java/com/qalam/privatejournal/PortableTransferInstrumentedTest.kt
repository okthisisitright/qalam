package com.qalam.privatejournal

import android.os.Bundle
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Run the two phases separately, with a fresh application sandbox between them. */
@RunWith(AndroidJUnit4::class)
class PortableTransferInstrumentedTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val instrumentation = InstrumentationRegistry.getInstrumentation()

    @Before fun requireTransferRunner() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("qalamTransfer") == "true")
    }

    @Test fun exportThroughDocumentsUi() {
        entrance()
        enterPassword("synthetic source password", isNew = true)
        compose.onNodeWithText("Create sanctuary").assertIsEnabled().performSemanticsAction(SemanticsActions.OnClick)
        await("Begin writing")
        compose.onNodeWithText("Begin writing").performClick()
        await("Focus")
        compose.onNode(hasSetTextAction()).performTextInput(TITLE)
        compose.onNodeWithText("‹ Back").performClick()
        compose.onNodeWithText("Settings").performScrollTo().performClick()
        compose.onNodeWithText("Export encrypted backup").performScrollTo().performClick()
        compose.onNodeWithText("Backup passphrase").performTextInput(PASSPHRASE)
        compose.onNodeWithText("Confirm passphrase").performTextInput(PASSPHRASE)
        compose.onNodeWithText("Choose file").performClick()

        enterDownloads()
        val nameField = waitForNode { it.isEditable && it.className == "android.widget.EditText" }
        assertTrue(nameField.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, ARCHIVE)
        }))
        click(waitForNode { it.text?.toString().equals("Save", ignoreCase = true) })
        await("Layout playground")

        entrance()
        enterPassword("synthetic source password", isNew = false)
        compose.onNodeWithText("Enter", substring = false).assertIsEnabled().performSemanticsAction(SemanticsActions.OnClick)
        await("Backup exported and verified.")
    }

    @Test fun restoreThroughDocumentsUiIntoFreshInstall() {
        entrance()
        compose.onNodeWithText("Make a place of your own.").assertIsDisplayed()
        compose.onNodeWithText("Restore existing sanctuary").performScrollTo().performClick()
        enterDownloads()
        click(waitForNode { it.text?.toString() == ARCHIVE })
        await("Restore your sanctuary.")
        enterPassword("synthetic replacement password", isNew = true)
        compose.onNodeWithText("Backup passphrase").performScrollTo().performTextInput(PASSPHRASE)
        compose.onNodeWithText("Restore backup", substring = false).assertIsEnabled().performSemanticsAction(SemanticsActions.OnClick)
        await("Backup restored.")
        compose.onNodeWithText("Memories").performClick()
        await(TITLE)
        compose.onNodeWithText(TITLE).assertIsDisplayed()
    }

    private fun entrance() {
        await("Layout playground")
        repeat(8) { compose.onNodeWithText("build 0.1.0").performClick() }
    }

    private fun enterPassword(password: String, isNew: Boolean) {
        compose.onNodeWithText("Password", substring = false).performTextInput(password)
        if (isNew) compose.onNodeWithText("Confirm password", substring = false).performTextInput(password)
    }

    private fun await(text: String) {
        compose.waitUntil(45_000) { compose.onAllNodesWithText(text, substring = false).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun enterDownloads() {
        val root = waitForNode {
            it.text?.toString() == "Downloads" ||
                it.contentDescription?.toString() in setOf("Show roots", "Show navigation drawer")
        }
        if (root.text?.toString() == "Downloads") return
        click(root)
        click(waitForNode { it.text?.toString() == "Downloads" })
    }

    private fun waitForNode(matches: (AccessibilityNodeInfo) -> Boolean): AccessibilityNodeInfo {
        val deadline = SystemClock.elapsedRealtime() + 25_000
        while (SystemClock.elapsedRealtime() < deadline) {
            val root = instrumentation.uiAutomation.rootInActiveWindow
            if (root?.packageName?.toString()?.endsWith("documentsui") == true) {
                find(root, matches)?.let { return it }
            }
            SystemClock.sleep(100)
        }
        error("The Android document picker did not expose the expected control.")
    }

    private fun find(node: AccessibilityNodeInfo, matches: (AccessibilityNodeInfo) -> Boolean): AccessibilityNodeInfo? {
        if (node.isVisibleToUser && matches(node)) return node
        for (index in 0 until node.childCount) {
            node.getChild(index)?.let { find(it, matches) }?.let { return it }
        }
        return null
    }

    private fun click(node: AccessibilityNodeInfo) {
        var target: AccessibilityNodeInfo? = node
        while (target != null && !target.isClickable) target = target.parent
        assertTrue("The document-picker control should be clickable", target?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true)
    }

    private companion object {
        const val TITLE = "Synthetic entry from a different vault"
        const val PASSPHRASE = "synthetic portable passphrase"
        const val ARCHIVE = "Qalam-portable-verification.qalam"
    }
}
