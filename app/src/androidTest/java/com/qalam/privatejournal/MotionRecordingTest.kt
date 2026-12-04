package com.qalam.privatejournal

import android.graphics.Rect
import android.os.Bundle
import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import android.view.WindowManager
import android.view.accessibility.AccessibilityNodeInfo
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Real-time Android input and compositor. Only the disposable synthetic run may be recorded. */
@RunWith(AndroidJUnit4::class)
class MotionRecordingTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val ui by lazy { instrumentation.uiAutomation }

    @Test fun captureNativeMotion() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("qalamProfile") == "record")
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { it.window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE) }
            try {
                mark("unlock")
                val entrance = Rect().also { await("build 0.1.0").getBoundsInScreen(it) }
                repeat(8) {
                    touch(entrance)
                    SystemClock.sleep(50)
                }
                await("Create sanctuary")
                val password = "synthetic performance password"
                fillPasswordFields(password, 2)
                click("Create sanctuary")
                await("Begin writing")
                pause()

                mark("rapid tabs")
                val locations = listOf("Journal", "Calendar", "Memories").associateWith { label ->
                    Rect().also { tab(label).getBoundsInScreen(it) }
                }
                for (label in listOf("Calendar", "Memories", "Journal", "Memories", "Calendar")) {
                    touch(requireNotNull(locations[label]))
                    SystemClock.sleep(75)
                }
                await("Today")
                pause()

                mark("month paging and date expansion")
                click("Next month")
                pause()
                click("Previous month")
                pause()
                val date = LocalDate.now().format(DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy"))
                actionable(waitFor("current calendar date") { it.contentDescription?.toString()?.startsWith(date) == true })
                await("‹ Calendar")
                pause()
                click("Write for this day")
                await("Focus")
                pause()

                mark("entry preview")
                click("‹ Back")
                click("‹ Calendar")
                touch(requireNotNull(locations["Memories"]))
                await("Search your journal")
                pause()
                click("Gratitude")
                await("Focus")
                pause()

                mark("photo expansion")
                click("Add photo")
                val downloads = waitFor("Downloads or document roots", documents = true) {
                    it.text?.toString() == "Downloads" ||
                        it.contentDescription?.toString() in setOf("Show roots", "Show navigation drawer")
                }
                if (downloads.text?.toString() != "Downloads") {
                    actionable(downloads)
                    actionable(waitFor("Downloads", documents = true) { it.text?.toString() == "Downloads" })
                }
                actionable(waitFor("synthetic photo", documents = true) { it.text?.toString() == "qalam-synthetic-art.webp" })
                await("Unlock and import")
                fillPasswordFields(password, 1)
                click("Unlock and import")
                await("Focus")
                pause()
                click("Journal photo")
                await("‹ Entry")
                pause()
                click("‹ Entry")
                await("Focus")
                pause()
            } finally {
                scenario.onActivity { it.window.addFlags(WindowManager.LayoutParams.FLAG_SECURE) }
            }
        }
    }

    private fun mark(phase: String) = android.util.Log.i("QalamMotion", "${SystemClock.elapsedRealtime()} $phase")
    private fun pause() = SystemClock.sleep(650)
    private fun await(label: String) = waitFor(label) { matches(it, label) }
    private fun click(label: String) = actionable(waitFor(label) { node ->
        matches(node, label) && generateSequence(node) { it.parent }.any { it.isEnabled && it.isClickable }
    })
    private fun matches(node: AccessibilityNodeInfo, label: String): Boolean =
        node.text?.toString() == label || node.contentDescription?.toString() == label

    private fun tab(label: String) = waitFor(label) { node ->
        matches(node, label) && generateSequence(node) { it.parent }.any { it.isClickable }
    }

    private fun actionable(node: AccessibilityNodeInfo) {
        val target = generateSequence(node) { it.parent }.firstOrNull { it.isClickable }
        if (target?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true) return
        val bounds = Rect().also(node::getBoundsInScreen)
        touch(bounds)
    }

    private fun touch(bounds: Rect) {
        check(!bounds.isEmpty) { "Control is outside the viewport." }
        val time = SystemClock.uptimeMillis()
        for (action in listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) {
            val event = MotionEvent.obtain(time, SystemClock.uptimeMillis(), action,
                bounds.exactCenterX(), bounds.exactCenterY(), 0)
            try {
                event.source = InputDevice.SOURCE_TOUCHSCREEN
                check(ui.injectInputEvent(event, true))
            } finally { event.recycle() }
        }
    }

    private fun fillPasswordFields(password: String, count: Int) {
        val deadline = SystemClock.elapsedRealtime() + 6_000
        var editors = listOf<AccessibilityNodeInfo>()
        while (SystemClock.elapsedRealtime() < deadline) {
            editors = ui.rootInActiveWindow.walk().filter { it.isVisibleToUser && it.isEditable && it.isPassword }
                .sortedBy { Rect().also(it::getBoundsInScreen).top }.toList()
            if (editors.size >= count) break
            SystemClock.sleep(60)
        }
        check(editors.size >= count) { "Expected $count password fields, found ${editors.size}." }
        for (editor in editors.take(count)) {
            check(editor.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, Bundle().apply {
                putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, password)
            }))
        }
    }

    private fun waitFor(label: String, documents: Boolean = false, match: (AccessibilityNodeInfo) -> Boolean): AccessibilityNodeInfo {
        val deadline = SystemClock.elapsedRealtime() + 12_000
        while (SystemClock.elapsedRealtime() < deadline) {
            val root = ui.rootInActiveWindow
            if (root?.packageName?.toString()?.endsWith("documentsui") == documents) {
                root.walk().firstOrNull { it.isVisibleToUser && match(it) }?.let { return it }
            }
            SystemClock.sleep(60)
        }
        val visible = ui.rootInActiveWindow.walk().filter { it.isVisibleToUser }.mapNotNull {
            it.contentDescription?.toString() ?: it.text?.toString()
        }.filter { it.isNotBlank() }.take(24).toList()
        error("Could not find $label on the Android display. Visible controls: $visible")
    }

    private fun AccessibilityNodeInfo?.walk(): Sequence<AccessibilityNodeInfo> = sequence {
        val node = this@walk ?: return@sequence
        yield(node)
        for (index in 0 until node.childCount) yieldAll(node.getChild(index).walk())
    }
}
