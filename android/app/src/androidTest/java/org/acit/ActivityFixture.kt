package org.acit

import android.app.Instrumentation
import android.content.Intent
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.ImageView
import android.widget.Spinner
import android.widget.TextView

internal object ActivityFixture {
    fun verify(instrumentation: Instrumentation): String {
        val intent = Intent(instrumentation.targetContext, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val activity = instrumentation.startActivitySync(intent)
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
            instrumentation.runOnMainSync {
                val root = activity.findViewById<View>(android.R.id.content)
                check(button(root, "Start").performClick())
            }
            val deadline = SystemClock.elapsedRealtime() + 25_000
            var showedFrame = false
            while (!showedFrame && SystemClock.elapsedRealtime() < deadline) {
                instrumentation.runOnMainSync {
                    val root = activity.findViewById<View>(android.R.id.content)
                    val image = checkNotNull(find(root) {
                        it is ImageView && it.contentDescription == "Test frame preview"
                    }) as ImageView
                    showedFrame = image.drawable != null && find(root) {
                        it is TextView && it.text.startsWith("Frame ") &&
                            it.text.contains("delivered FPS") && it.text.contains("ms to callback")
                    } != null
                }
                if (!showedFrame) SystemClock.sleep(100)
            }
            check(showedFrame) { "Start did not produce a displayed frame." }
            instrumentation.runOnMainSync {
                val root = activity.findViewById<View>(android.R.id.content)
                check(button(root, "Stop").performClick())
                check(find(root) { it is TextView && it.text == "Stopped" } != null)
            }
            return "control activity started and stopped a visible synthetic preview"
        } finally {
            instrumentation.runOnMainSync { activity.finish() }
        }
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
