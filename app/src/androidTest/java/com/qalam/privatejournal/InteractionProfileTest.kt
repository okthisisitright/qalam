package com.qalam.privatejournal

import android.content.Context
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import android.view.FrameMetrics
import android.view.accessibility.AccessibilityNodeInfo
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.ceil

@RunWith(AndroidJUnit4::class)
class InteractionProfileTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    private var realRecording = false

    @Test fun journalInteraction() {
        val mode = InstrumentationRegistry.getArguments().getString("qalamProfile")
        assumeTrue(mode in setOf("measure", "record"))
        val recorder = Frames()
        val recording = mode == "record"
        realRecording = recording
        if (recording) compose.mainClock.autoAdvance = false
        compose.activityRule.scenario.onActivity { activity ->
            recorder.attach(activity.window)
            if (recording) activity.window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
        try {
            repeat(8) { tap("build 0.1.0") }
            compose.onNodeWithText("Password", substring = false).performTextInput("synthetic performance password")
            compose.onNodeWithText("Confirm password", substring = false).performTextInput("synthetic performance password")
            compose.onNodeWithText("Create sanctuary").performScrollTo().performClick()
            await("Begin writing")
            idle(recording)
            if (!recording) {
                tap("Begin writing")
                await("Focus")
                val content = buildString {
                    repeat(1_500) { append("Morning light reached the windowsill. I noticed the sound of rain and the warmth of tea.\n") }
                }
                lateinit var editor: EditText
                compose.activityRule.scenario.onActivity {
                    editor = requireNotNull(findEditor(it.window.decorView))
                    editor.setText(content)
                    for (index in 0 until 750) {
                        val start = index * 174
                        editor.text.setSpan(android.text.style.StyleSpan(1), start, start + 11, 33)
                    }
                    editor.setSelection(editor.length())
                }
                SystemClock.sleep(1500)
                recorder.phase("keyboard") {
                    compose.activityRule.scenario.onActivity {
                        editor.requestFocus()
                        (it.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).showSoftInput(editor, InputMethodManager.SHOW_IMPLICIT)
                    }
                    SystemClock.sleep(650)
                }
                val commits = mutableListOf<Long>()
                recorder.phase("typing") {
                    lateinit var connection: android.view.inputmethod.InputConnection
                    compose.activityRule.scenario.onActivity { connection = editor.onCreateInputConnection(EditorInfo())!! }
                    repeat(125) {
                        compose.activityRule.scenario.onActivity {
                            val start = System.nanoTime()
                            check(connection.commitText("x", 1))
                            commits += System.nanoTime() - start
                        }
                        SystemClock.sleep(22)
                    }
                    SystemClock.sleep(750)
                }
                check(editor.length() == content.length + 125)
                summarize("ime_commit", commits)
                compose.activityRule.scenario.onActivity {
                    val manager = it.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
                    manager.hideSoftInputFromWindow(editor.windowToken, 0)
                }
                tap("‹ Back")
            }
            recorder.phase("navigation") {
                if (recording) {
                    listOf("Calendar", "Memories", "Journal", "Memories", "Calendar", "Journal").forEach { tab ->
                        compose.onNode(hasText(tab, substring = false) and hasClickAction()).performClick()
                        playFrames(4)
                    }
                    idle(true)
                }
                tap("Calendar")
                await("Today")
                idle(recording)
                tap("Memories")
                await("Search your journal")
                idle(recording)
                tap("Journal")
                await(if (recording) "Begin writing" else "Continue writing")
                idle(recording)
                tap("Calendar")
                val date = java.time.LocalDate.now()
                val dateLabel = date.format(java.time.format.DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy"))
                val day = compose.onNodeWithContentDescription(dateLabel, substring = true)
                day.performScrollTo().performClick()
                await("‹ Calendar")
                idle(recording)
                tap(if (recording) "Write for this day" else "Continue writing")
                await("Focus")
                idle(recording)
                tap("‹ Back")
                tap("‹ Calendar")
            }
            recorder.phase("month_scrolling") {
                repeat(3) {
                    compose.onNodeWithContentDescription("Next month").performClick()
                    idle(recording)
                }
                tap("Today")
                val calendar = compose.onNodeWithText("Today")
                calendar.performTouchInput { swipeUp(startY = centerY, endY = centerY - 90f) }
            }
            if (recording) recordPhoto()
        } finally {
            compose.activityRule.scenario.onActivity {
                recorder.detach(it.window)
                if (recording) it.window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
            }
        }
    }

    private fun idle(recording: Boolean) {
        if (recording) playFrames(38) else SystemClock.sleep(270)
    }

    private fun tap(label: String) {
        compose.onNodeWithText(label, substring = false).performClick()
        if (realRecording) playFrames(5)
    }

    private fun await(label: String) = compose.waitUntil(30_000) {
        if (realRecording) playFrames(1)
        compose.onAllNodesWithText(label, substring = false).fetchSemanticsNodes().isNotEmpty()
    }

    private fun playFrames(count: Int) {
        repeat(count) {
            compose.mainClock.advanceTimeByFrame()
            SystemClock.sleep(16)
        }
    }

    private fun recordPhoto() {
        tap("Journal")
        await("Continue writing")
        tap("Continue writing")
        await("Focus")
        tap("Add photo")
        val downloads = documentNode {
            it.text?.toString() == "Downloads" || it.contentDescription?.toString() in setOf("Show roots", "Show navigation drawer")
        }
        if (downloads.text?.toString() != "Downloads") {
            clickDocument(downloads)
            clickDocument(documentNode { it.text?.toString() == "Downloads" })
        }
        clickDocument(documentNode { it.text?.toString() == "qalam-synthetic-art.webp" })
        await("Unlock and import")
        compose.onNodeWithText("Password", substring = false).performTextInput("synthetic performance password")
        compose.onNodeWithText("Unlock and import").performScrollTo().performClick()
        await("Focus")
        compose.waitUntil(15_000) {
            playFrames(1)
            compose.onAllNodesWithContentDescription("Journal photo").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithContentDescription("Journal photo").performClick()
        idle(true)
        tap("‹ Entry")
        idle(true)
    }

    private fun documentNode(matches: (AccessibilityNodeInfo) -> Boolean): AccessibilityNodeInfo {
        fun find(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
            if (node.isVisibleToUser && matches(node)) return node
            repeat(node.childCount) { node.getChild(it)?.let { child -> find(child)?.let { return it } } }
            return null
        }
        val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
        val deadline = SystemClock.elapsedRealtime() + 15_000
        while (SystemClock.elapsedRealtime() < deadline) {
            val root = automation.rootInActiveWindow
            if (root?.packageName?.toString()?.endsWith("documentsui") == true) find(root)?.let { return it }
            SystemClock.sleep(90)
        }
        error("The document picker did not expose the synthetic photo.")
    }

    private fun clickDocument(node: AccessibilityNodeInfo) {
        val target = generateSequence(node) { it.parent }.firstOrNull { it.isClickable }
        check(target?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true)
    }

    private fun findEditor(view: View): EditText? {
        if (view is EditText) return view
        if (view is ViewGroup) repeat(view.childCount) { findEditor(view.getChildAt(it))?.let { editor -> return editor } }
        return null
    }

    private class Frames {
        private val thread = HandlerThread("Qalam frame metrics").apply { start() }
        private val phase = AtomicReference<ConcurrentLinkedQueue<Long>?>(null)
        private val listener = Window.OnFrameMetricsAvailableListener { _, metric, _ ->
            if (metric.getMetric(FrameMetrics.FIRST_DRAW_FRAME) == 0L) {
                phase.get()?.add(metric.getMetric(FrameMetrics.TOTAL_DURATION))
            }
        }

        fun attach(window: Window) = window.addOnFrameMetricsAvailableListener(listener, Handler(thread.looper))
        fun detach(window: Window) {
            window.removeOnFrameMetricsAvailableListener(listener)
            thread.quitSafely()
        }
        fun phase(name: String, action: () -> Unit) {
            val samples = ConcurrentLinkedQueue<Long>()
            phase.set(samples)
            try { action() } finally {
                phase.set(null)
                summarize(name, samples.toList())
            }
        }
    }

    companion object {
        private fun summarize(name: String, values: List<Long>) {
            val sorted = values.sorted()
            fun percentile(p: Double) = sorted.getOrNull(ceil(sorted.size * p).toInt() - 1)?.div(1_000_000.0)
            android.util.Log.i("QalamProfile", "$name count=${values.size} p50_ms=${percentile(.5)} p95_ms=${percentile(.95)} " +
                "p99_ms=${percentile(.99)} over_16_67ms=${values.count { it > 16_666_667 }}")
        }
    }
}
