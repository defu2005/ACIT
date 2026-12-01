package org.acit.cameratest

import android.app.Activity
import android.app.Instrumentation
import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraCharacteristics
import android.os.Build
import android.os.Bundle
import android.os.Process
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
            when (api) {
                "camera1", "camera1-record", "camerax", "ndk-preview" -> {
                    val keyguard = targetContext.getSystemService(KeyguardManager::class.java)
                    check(!keyguard.isKeyguardLocked) {
                        "Unlock the test device before running the $api foreground preview probe."
                    }
                }
            }
            val cameraId = arguments?.getString("camera_id")
            val virtualDeviceId = arguments?.getString("virtual_device_id")?.let { value ->
                value.toInt().also { check(it > 0) { "virtual_device_id must be positive" } }
            }
            check(cameraId == null || api == "camera2") { "camera_id is supported by the Camera2 probe." }
            val cameraContext = if (virtualDeviceId == null) targetContext else {
                check(api == "camera2" && cameraId != null) { "A virtual device requires an explicit Camera2 ID." }
                check(Build.VERSION.SDK_INT >= 34) { "Virtual device context requires Android 14 or later." }
                targetContext.createDeviceContext(virtualDeviceId).also {
                    check(it.deviceId == virtualDeviceId) { "Could not select virtual device $virtualDeviceId." }
                }
            }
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
                    "camera2" -> NativeYuvConsumer().use { consumer ->
                        CameraFixture.verify(cameraContext, facing, expectRed, cameraId,
                            expectPattern = arguments?.getString("expect_pattern") == "true",
                            inspectYuv = consumer::inspect)
                    }
                    "camera2-orientation" -> verifyNativeCamera2(targetContext, facing, expectRed, rotateJpeg = true)
                    "camera2-switch" -> CameraFixture.verifySwitching(targetContext, expectRed, ::verifyNativeCamera2)
                    "camera2-interrupt" -> CameraFixture.verifyInterruption(targetContext, facing, expectRed,
                        ::verifyNativeCamera2)
                    "camera2-record" -> Camera2Recording.verify(targetContext, facing, expectRed)
                    "ndk-record" -> NdkRecording.verify(targetContext, facing, expectRed)
                    "ndk-preview" -> NdkPreview.verify(this, foreground, facing, expectRed)
                    "unavailable" -> {
                        val unavailable = CameraFixture.verifyUnavailable(targetContext, facing)
                        val remaining = if (facing == CameraCharacteristics.LENS_FACING_FRONT)
                            CameraCharacteristics.LENS_FACING_BACK else CameraCharacteristics.LENS_FACING_FRONT
                        val recovered = verifyNativeCamera2(targetContext, remaining, expectRed)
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
                val device = virtualDeviceId?.let { "\nLAB: device_id=$it consumer_pid=${Process.myPid()}" }.orEmpty()
                putString("stream", "PASS: $api consumer $evidence$device\n")
            })
        } catch (failure: Throwable) {
            finish(Activity.RESULT_CANCELED, Bundle().apply {
                putString("stream", failure.stackTraceToString())
            })
        }
    }
    private fun verifyNativeCamera2(
        context: Context, facing: Int, expectRed: Boolean, cameraId: String? = null, interrupt: Boolean = false,
        rotateJpeg: Boolean = false,
    ): String = NativeYuvConsumer().use { consumer ->
        CameraFixture.verify(context, facing, expectRed, cameraId, interrupt, rotateJpeg, inspectYuv = consumer::inspect)
    }
}
