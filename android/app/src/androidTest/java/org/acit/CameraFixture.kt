package org.acit

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.ImageFormat
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.media.Image
import android.media.ImageReader
import android.os.Handler
import android.os.HandlerThread
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit

internal object CameraFixture {
    @SuppressLint("MissingPermission") // The caller grants CAMERA to the debug APK on its dedicated AVD.
    @Suppress("DEPRECATION")
    fun verifyRed(context: Context, facing: Int): String {
        val manager = context.getSystemService(CameraManager::class.java)
        val id = manager.cameraIdList.firstOrNull {
            manager.getCameraCharacteristics(it).get(CameraCharacteristics.LENS_FACING) == facing
        } ?: error("The requested camera facing is unavailable.")
        val configurations = manager.getCameraCharacteristics(id)
            .get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
        val size = configurations?.getOutputSizes(ImageFormat.YUV_420_888)
            ?.minByOrNull { it.width.toLong() * it.height }
            ?: error("Camera $id exposes no YUV capture sizes.")
        val thread = HandlerThread("acit-camera-fixture").apply { start() }
        val handler = Handler(thread.looper)
        val opened = CompletableFuture<CameraDevice>()
        val configured = CompletableFuture<CameraCaptureSession>()
        val observed = CompletableFuture<String>()
        val reader = ImageReader.newInstance(size.width, size.height, ImageFormat.YUV_420_888, 2)
        try {
            reader.setOnImageAvailableListener({ available ->
                try {
                    available.acquireLatestImage()?.use { image ->
                        val y = center(image, 0)
                        val u = center(image, 1)
                        val v = center(image, 2)
                        val evidence = "camera=$id ${size.width}x${size.height} center YUV=$y,$u,$v"
                        if (y in 40..120 && u in 55..130 && v >= 185 && v - u >= 65) {
                            observed.complete(evidence)
                        }
                    }
                } catch (failure: Exception) {
                    observed.completeExceptionally(failure)
                }
            }, handler)
            manager.openCamera(id, object : CameraDevice.StateCallback() {
                override fun onOpened(device: CameraDevice) {
                    if (!opened.complete(device)) device.close()
                }

                override fun onDisconnected(device: CameraDevice) = fail(device, "disconnected")

                override fun onError(device: CameraDevice, code: Int) = fail(device, "error $code")

                private fun fail(device: CameraDevice, message: String) {
                    device.close()
                    val failure = IllegalStateException("Camera $id $message")
                    opened.completeExceptionally(failure)
                    observed.completeExceptionally(failure)
                }
            }, handler)
            opened.get(25, TimeUnit.SECONDS).use { device ->
                device.createCaptureSession(listOf(reader.surface), object : CameraCaptureSession.StateCallback() {
                    override fun onConfigured(session: CameraCaptureSession) {
                        if (!configured.complete(session)) session.close()
                    }

                    override fun onConfigureFailed(session: CameraCaptureSession) {
                        session.close()
                        configured.completeExceptionally(IllegalStateException("YUV stream rejected"))
                    }
                }, handler)
                configured.get(25, TimeUnit.SECONDS).use { stream ->
                    val request = device.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW).apply {
                        addTarget(reader.surface)
                    }.build()
                    stream.setRepeatingRequest(request, null, handler)
                    return observed.get(20, TimeUnit.SECONDS)
                }
            }
        } finally {
            opened.cancel(false)
            configured.cancel(false)
            reader.close()
            thread.quitSafely()
            thread.join(3000)
        }
    }

    private fun center(image: Image, plane: Int): Int {
        val pixels = image.planes[plane]
        val scale = if (plane == 0) 1 else 2
        val x = image.width / (2 * scale)
        val y = image.height / (2 * scale)
        val offset = pixels.buffer.position() + y * pixels.rowStride + x * pixels.pixelStride
        return pixels.buffer.get(offset).toInt() and 0xff
    }
}
