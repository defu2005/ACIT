package org.acit.cameratest

import android.app.Activity
import android.app.Instrumentation
import android.content.Intent
import android.hardware.camera2.CameraCharacteristics
import android.os.Bundle
import android.util.Size
import org.acit.CameraFixture
import java.util.concurrent.TimeUnit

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
            val api = arguments?.getString("camera_api", "camera2") ?: "camera2"
            val cameraId = arguments?.getString("camera_id")
            check(cameraId == null || api == "camera2") { "camera_id is supported by the Camera2 probe." }
            val foreground = startActivitySync(Intent().apply {
                setClassName(targetContext.packageName, "org.acit.cameratest.CameraTestActivity")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                putExtra("camera_api", api)
            }) as CameraTestActivity
            val evidence = try {
                when (api) {
                    "camera1" -> {
                        val surface = foreground.previewSurface.get(10, TimeUnit.SECONDS)
                        @Suppress("DEPRECATION")
                        val rotation = foreground.windowManager.defaultDisplay.rotation
                        LegacyCameraFixture.verify(surface, facing == CameraCharacteristics.LENS_FACING_FRONT,
                            rotation, expectRed)
                    }
                    "camera1-record" -> LegacyCameraRecording.verify(
                        targetContext, foreground.previewSurface.get(10, TimeUnit.SECONDS),
                        facing == CameraCharacteristics.LENS_FACING_FRONT, expectRed,
                    )
                    "camera2" -> CameraFixture.verify(targetContext, facing, expectRed, cameraId)
                    "camera2-switch" -> CameraFixture.verifySwitching(targetContext, expectRed)
                    "camera2-interrupt" -> CameraFixture.verifyInterruption(targetContext, facing, expectRed)
                    "camera2-record" -> Camera2Recording.verify(targetContext, facing, expectRed)
                    "ndk-record" -> NdkRecording.verify(targetContext, facing, expectRed)
                    "ndk-preview" -> NdkPreview.verify(this, foreground, facing, expectRed)
                    "unavailable" -> {
                        val unavailable = CameraFixture.verifyUnavailable(targetContext, facing)
                        val remaining = if (facing == CameraCharacteristics.LENS_FACING_FRONT)
                            CameraCharacteristics.LENS_FACING_BACK else CameraCharacteristics.LENS_FACING_FRONT
                        val recovered = CameraFixture.verify(targetContext, remaining, expectRed)
                        "$unavailable recovered=[$recovered]"
                    }
                    "camerax" -> CameraXFixture.verify(this, foreground,
                        facing == CameraCharacteristics.LENS_FACING_FRONT, expectRed)
                    "ndk" -> {
                        val still = NativeCamera.verify(facing == CameraCharacteristics.LENS_FACING_FRONT, expectRed)
                        val photo = inspectCameraJpeg(still.jpeg, expectRed, Size(still.width, still.height))
                        "${still.evidence} $photo"
                    }
                    else -> error("Unknown camera_api: $api")
                }
            } finally {
                runOnMainSync { foreground.finish() }
            }
            finish(Activity.RESULT_OK, Bundle().apply {
                putString("stream", "PASS: $api consumer $evidence\n")
            })
        } catch (failure: Throwable) {
            finish(Activity.RESULT_CANCELED, Bundle().apply {
                putString("stream", failure.stackTraceToString())
            })
        }
    }
}
