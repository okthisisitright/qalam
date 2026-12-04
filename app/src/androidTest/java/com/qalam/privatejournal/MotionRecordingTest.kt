package com.qalam.privatejournal

import android.graphics.Rect
import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import android.view.WindowManager
import android.view.accessibility.AccessibilityNodeInfo
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.UUID
import kotlinx.coroutines.runBlocking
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
        val password = "synthetic performance password"
        seedVault(password)
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity {
                it.window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                val model = ViewModelProvider(it)[JournalModel::class.java]
                repeat(8) { model.activate() }
                model.authenticate(password.toCharArray(), null, false)
            }
            try {
                mark("unlock")
                await("Continue writing")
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
                click("Continue writing")
                await("Focus")
                pause()

                mark("entry preview")
                click("‹ Back")
                click("‹ Calendar")
                touch(requireNotNull(locations["Memories"]))
                await("Search your journal")
                pause()
                click("A small gratitude")
                await("Focus")
                pause()

                mark("photo expansion")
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

    private fun seedVault(password: String) = runBlocking {
        val context = instrumentation.targetContext
        val vault = Vault(context)
        val now = System.currentTimeMillis()
        val entry = Entry(UUID.randomUUID().toString(), "A small gratitude", "The afternoon light on the water.",
            LocalDate.now().toString(), now, now, kind = GRATITUDE)
        vault.create(password.toCharArray()).useDatabase { database ->
            database.entries().put(entry)
            context.resources.openRawResource(R.drawable.reverie_art).use {
                MediaStore.import(database, MediaKind.PHOTO, entry.id, it)
            }
        }
    }

    private fun waitFor(label: String, match: (AccessibilityNodeInfo) -> Boolean): AccessibilityNodeInfo {
        val deadline = SystemClock.elapsedRealtime() + 12_000
        while (SystemClock.elapsedRealtime() < deadline) {
            val root = ui.rootInActiveWindow
            root.walk().firstOrNull { it.isVisibleToUser && match(it) }?.let { return it }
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
