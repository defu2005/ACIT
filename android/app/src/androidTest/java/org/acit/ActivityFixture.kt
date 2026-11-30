package org.acit

import android.app.Instrumentation
import android.app.Activity
import android.content.Intent
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.CheckBox
import android.widget.ImageView
import android.widget.Spinner
import android.widget.TextView

internal object ActivityFixture {
    fun verify(instrumentation: Instrumentation): String {
        val intent = Intent(instrumentation.targetContext, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        var activity = instrumentation.startActivitySync(intent)
        try {
            for (backend in listOf(PlaybackBackend.CAMERA_API, PlaybackBackend.HAL, PlaybackBackend.FRAMES)) {
                instrumentation.runOnMainSync {
                    val root = activity.findViewById<View>(android.R.id.content)
                    val selector = checkNotNull(find(root) {
                        it is Spinner && it.contentDescription == "Backend"
                    }) as Spinner
                    selector.setSelection(backend.ordinal)
                }
                instrumentation.waitForIdleSync()
                instrumentation.runOnMainSync {
                    val root = activity.findViewById<View>(android.R.id.content)
                    check(button(root, "Start").isEnabled == (backend == PlaybackBackend.FRAMES))
                }
            }
            val toggles = listOf("Loop video", "Mirror horizontally", "Crop to fill")
            instrumentation.runOnMainSync {
                val root = activity.findViewById<View>(android.R.id.content)
                for (label in toggles) {
                    val option = checkNotNull(find(root) { it is CheckBox && it.text == label }) as CheckBox
                    option.isChecked = true
                }
                val rotation = checkNotNull(find(root) { it is Spinner && it.contentDescription == "Rotation" }) as Spinner
                rotation.setSelection(3)
                check(button(root, "Start").performClick())
            }
            awaitOutput(instrumentation, activity, 640, 360, 30)
            instrumentation.runOnMainSync {
                val root = activity.findViewById<View>(android.R.id.content)
                for (label in listOf("Resolution", "Target frame rate")) {
                    val picker = checkNotNull(find(root) { it is Spinner && it.contentDescription == label }) as Spinner
                    check(picker.isEnabled)
                    picker.setSelection(0)
                }
            }
            instrumentation.waitForIdleSync()
            instrumentation.runOnMainSync {
                val root = activity.findViewById<View>(android.R.id.content)
                val restart = button(root, "Restart with output settings")
                check(restart.isEnabled && restart.performClick())
            }
            awaitOutput(instrumentation, activity, 320, 180, 15)
            val monitor = instrumentation.addMonitor(MainActivity::class.java.name, null, false)
            try {
                val previous = activity
                instrumentation.runOnMainSync { previous.recreate() }
                activity = checkNotNull(instrumentation.waitForMonitorWithTimeout(monitor, 10_000)) {
                    "The recreated activity did not start."
                }
                check(activity !== previous)
                instrumentation.waitForIdleSync()
            } finally {
                instrumentation.removeMonitor(monitor)
            }
            instrumentation.runOnMainSync {
                val root = activity.findViewById<View>(android.R.id.content)
                check(find(root) { it is TextView && it.text == "Idle" } != null)
                for (label in toggles) {
                    val option = checkNotNull(find(root) { it is CheckBox && it.text == label }) as CheckBox
                    check(option.isChecked) { "$label was lost on recreation." }
                }
                val rotation = checkNotNull(find(root) { it is Spinner && it.contentDescription == "Rotation" }) as Spinner
                check(rotation.selectedItemPosition == 3)
                check(button(root, "Start").isEnabled)
                check(!button(root, "Stop").isEnabled)
                check(button(root, "Start").performClick())
            }
            awaitOutput(instrumentation, activity, 320, 180, 15)
            instrumentation.runOnMainSync {
                val root = activity.findViewById<View>(android.R.id.content)
                check(button(root, "Stop").performClick())
                check(find(root) { it is TextView && it.text == "Stopped" } != null)
            }
            return "control activity changed from 640x360/30 to 320x180/15, preserved settings on recreation, " +
                "and started and stopped a visible synthetic preview"
        } finally {
            instrumentation.runOnMainSync { activity.finish() }
        }
    }

    private fun awaitOutput(instrumentation: Instrumentation, activity: Activity, width: Int, height: Int, fps: Int) {
        val deadline = SystemClock.elapsedRealtime() + 25_000
        val frameInfo = Regex("""Frame (\d+) · RGBA ${width}×${height} · (\d+) ms media time.*""")
        while (SystemClock.elapsedRealtime() < deadline) {
            var matched = false
            instrumentation.runOnMainSync {
                val root = activity.findViewById<View>(android.R.id.content)
                val image = find(root) { it is ImageView && it.contentDescription == "Test frame preview" } as? ImageView
                matched = image?.drawable != null && find(root) {
                    if (it !is TextView || !it.text.contains("delivered FPS") || !it.text.contains("ms to callback")) {
                        false
                    } else {
                        val frame = frameInfo.matchEntire(it.text)
                        frame != null && frame.groupValues[1].toLong().let { frameNumber ->
                            frameNumber > 0 && frame.groupValues[2].toLong() == frameNumber * 1000 / fps
                        }
                    }
                } != null
            }
            if (matched) return
            SystemClock.sleep(100)
        }
        error("Preview did not report ${width}x${height} at $fps FPS.")
    }

    private fun button(root: View, label: String): Button =
        checkNotNull(find(root) { it is Button && it.text == label }) as Button

    private fun find(view: View, predicate: (View) -> Boolean): View? {
        if (predicate(view)) return view
        if (view is ViewGroup) {
            for (index in 0 until view.childCount) {
                val found = find(view.getChildAt(index), predicate)
                if (found != null) return found
            }
        }
        return null
    }
}
