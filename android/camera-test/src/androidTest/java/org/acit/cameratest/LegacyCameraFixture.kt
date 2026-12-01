package org.acit.cameratest

import android.annotation.SuppressLint
import android.graphics.ImageFormat
import android.hardware.Camera
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import android.view.Surface
import android.view.SurfaceHolder
import java.nio.ByteBuffer
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit

@Suppress("DEPRECATION")
@SuppressLint("MissingPermission") // The owned test app is granted CAMERA before instrumentation.
internal object LegacyCameraFixture {
    fun cameraId(front: Boolean): Int {
        val facing = if (front) Camera.CameraInfo.CAMERA_FACING_FRONT else Camera.CameraInfo.CAMERA_FACING_BACK
        val info = Camera.CameraInfo()
        return (0 until Camera.getNumberOfCameras()).firstOrNull {
            Camera.getCameraInfo(it, info)
            info.facing == facing
        } ?: error("Camera1 does not expose the requested camera.")
    }

    fun verify(surface: SurfaceHolder, front: Boolean, rotation: Int, expectRed: Boolean): String {
        val id = cameraId(front)
        val info = Camera.CameraInfo()
        Camera.getCameraInfo(id, info)
        val degrees = when (rotation) {
            Surface.ROTATION_90 -> 90
            Surface.ROTATION_180 -> 180
            Surface.ROTATION_270 -> 270
            else -> 0
        }
        val displayOrientation = if (front) (720 - info.orientation - degrees) % 360
            else (360 + info.orientation - degrees) % 360

        val worker = HandlerThread("acit-camera1").apply { start() }
        val handler = Handler(worker.looper)
        val capture = CompletableFuture<String>()
        val closed = CompletableFuture<Unit>()
        val native = NativeYuvConsumer()
        var camera: Camera? = null
        handler.post {
            try {
                val device = Camera.open(id)
                camera = device
                val settings = device.parameters
                check(ImageFormat.NV21 in settings.supportedPreviewFormats) { "Camera1 NV21 unavailable" }
                val size = settings.supportedPreviewSizes
                    .filter { it.width % 2 == 0 && it.height % 2 == 0 }
                    .minByOrNull { it.width.toLong() * it.height }
                    ?: error("No even Camera1 preview dimensions.")
                settings.previewFormat = ImageFormat.NV21
                settings.setPreviewSize(size.width, size.height)
                device.parameters = settings
                device.setDisplayOrientation(displayOrientation)
                device.setPreviewDisplay(surface)
                device.setErrorCallback { code, _ ->
                    capture.completeExceptionally(IllegalStateException("Camera1 error $code"))
                }

                val ySize = Math.multiplyExact(size.width, size.height)
                val byteCount = Math.addExact(ySize, ySize / 2)
                val buffer = ByteBuffer.allocateDirect(byteCount)
                val planes = arrayOf(
                    buffer.duplicate().apply { limit(ySize) }.slice(),
                    buffer.duplicate().apply { position(ySize) }.slice(),
                )
                val layout = intArrayOf(size.width, 1, size.width, 2)
                var callbacks = 0
                var still = ""
                val callback = object : Camera.PreviewCallback {
                    override fun onPreviewFrame(pixels: ByteArray?, owner: Camera) {
                        if (!capture.isDone) {
                            try {
                                check(pixels != null && pixels.size == byteCount) { "Invalid NV21 preview buffer" }
                                val now = SystemClock.elapsedRealtimeNanos()
                                buffer.clear()
                                buffer.put(pixels)
                                val (y, u, v, nativeEvidence) =
                                    native.inspect(size.width, size.height, now, planes, layout)
                                owner.addCallbackBuffer(pixels)
                                if (expectRed && !isRedFixtureYuv(y, u, v)) return
                                callbacks++
                                if (callbacks == 3) {
                                    owner.takePicture(null, null) { jpeg, source ->
                                        try {
                                            still = inspectCameraJpeg(jpeg, expectRed)
                                            source.setPreviewCallbackWithBuffer(null)
                                            source.setPreviewCallbackWithBuffer(this)
                                            repeat(3) { source.addCallbackBuffer(ByteArray(byteCount)) }
                                            source.startPreview()
                                        } catch (failure: Exception) {
                                            capture.completeExceptionally(failure)
                                        }
                                    }
                                }
                                if (callbacks > 3 && still.isNotEmpty()) {
                                    capture.complete("camera=$id preview=${size.width}x${size.height} " +
                                        "orientation=$displayOrientation frames=$callbacks arrival_ns=$now " +
                                        "center_YUV=$y,$u,$v$nativeEvidence $still preview_restarted=true")
                                }
                            } catch (failure: Exception) {
                                capture.completeExceptionally(failure)
                            }
                        }
                    }
                }
                device.setPreviewCallbackWithBuffer(callback)
                repeat(3) { device.addCallbackBuffer(ByteArray(byteCount)) }
                device.startPreview()
            } catch (failure: Exception) {
                capture.completeExceptionally(failure)
            }
        }
        try {
            return capture.get(30, TimeUnit.SECONDS)
        } finally {
            capture.cancel(false)
            handler.post {
                try {
                    camera?.let { device ->
                        try {
                            device.setPreviewCallbackWithBuffer(null)
                            device.stopPreview()
                        } finally {
                            device.release()
                        }
                    }
                    closed.complete(Unit)
                } catch (failure: Exception) {
                    closed.completeExceptionally(failure)
                }
            }
            worker.quitSafely()
            worker.join(5000)
            native.close()
            closed.get(1, TimeUnit.SECONDS)
        }
    }
}
