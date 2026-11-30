package org.acit.cameratest

import android.app.Activity
import android.app.Instrumentation
import android.content.Intent
import android.hardware.camera2.CameraCharacteristics
import android.os.Bundle
import org.acit.CameraFixture

class CameraInstrumentation : Instrumentation() {
    private var arguments: Bundle? = null

    override fun onCreate(arguments: Bundle?) {
        super.onCreate(arguments)
        this.arguments = arguments
        start()
    }

    override fun onStart() {
        try {
            val facing = when (arguments?.getString("facing", "back") ?: "back") {
                "back" -> CameraCharacteristics.LENS_FACING_BACK
                "front" -> CameraCharacteristics.LENS_FACING_FRONT
                else -> error("facing must be front or back")
            }
            val expectRed = arguments?.getString("expect_red") == "true"
            val foreground = startActivitySync(Intent().apply {
                setClassName(targetContext.packageName, "org.acit.cameratest.CameraTestActivity")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            })
            val evidence = try {
                CameraFixture.verify(targetContext, facing, expectRed)
            } finally {
                runOnMainSync { foreground.finish() }
            }
            finish(Activity.RESULT_OK, Bundle().apply {
                putString("stream", "PASS: Camera2 consumer $evidence\n")
            })
        } catch (failure: Throwable) {
            finish(Activity.RESULT_CANCELED, Bundle().apply {
                putString("stream", failure.stackTraceToString())
            })
        }
    }
}
