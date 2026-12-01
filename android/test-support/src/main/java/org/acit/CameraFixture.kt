package org.acit

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.ImageFormat
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CaptureFailure
import android.hardware.camera2.CaptureRequest
import android.media.ExifInterface
import android.media.Image
import android.media.ImageReader
import android.os.Handler
import android.os.HandlerThread
import java.io.ByteArrayInputStream
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit

internal object CameraFixture {
    data class YuvSample(val y: Int, val u: Int, val v: Int, val nativeEvidence: String = "")

    fun cameraId(manager: CameraManager, facing: Int): String? =
        manager.cameraIdList.firstOrNull {
            manager.getCameraCharacteristics(it).get(CameraCharacteristics.LENS_FACING) == facing
        }

    fun verifyUnavailable(context: Context, facing: Int): String {
        val manager = context.getSystemService(CameraManager::class.java)
        val selected = cameraId(manager, facing)
        check(selected == null) { "Camera $selected was visible for a disabled facing" }
        return "facing unavailable, visible camera IDs=${manager.cameraIdList.joinToString(",")}"
    }

    fun verifySwitching(context: Context, expectRed: Boolean,
        capture: (Context, Int, Boolean, String?, Boolean) -> String): String {
        val manager = context.getSystemService(CameraManager::class.java)
        val back = CameraCharacteristics.LENS_FACING_BACK
        val front = CameraCharacteristics.LENS_FACING_FRONT
        val backId = checkNotNull(cameraId(manager, back)) { "Rear camera unavailable" }
        val frontId = checkNotNull(cameraId(manager, front)) { "Front camera unavailable" }
        check(backId != frontId)
        val first = capture(context, back, expectRed, backId, false)
        val switched = capture(context, front, false, frontId, false)
        val reopened = capture(context, back, expectRed, backId, false)
        return "back=$backId front=$frontId reopened=$backId first=[$first] switched=[$switched] reopened_capture=[$reopened]"
    }

    fun verifyInterruption(context: Context, facing: Int, expectRed: Boolean,
        capture: (Context, Int, Boolean, String?, Boolean) -> String): String {
        val manager = context.getSystemService(CameraManager::class.java)
        val id = checkNotNull(cameraId(manager, facing)) { "The requested camera facing is unavailable." }
        val interrupted = capture(context, facing, expectRed, id, true)
        val recovered = capture(context, facing, expectRed, id, false)
        return "camera=$id onDisconnected=true interrupted=[$interrupted] recovered=[$recovered]"
    }

    @SuppressLint("MissingPermission") // The lab grants CAMERA before invoking instrumentation.
    @Suppress("DEPRECATION")
    fun verify(
        context: Context, facing: Int, expectRed: Boolean, requestedId: String? = null, interrupt: Boolean = false,
        rotateJpeg: Boolean = false,
        expectPattern: Boolean = false,
        inspectYuv: ((Image) -> YuvSample)? = null,
    ): String {
        val manager = context.getSystemService(CameraManager::class.java)
        val id = if (requestedId != null) {
            check(requestedId in manager.cameraIdList) { "Camera $requestedId is unavailable." }
            requestedId
        } else {
            cameraId(manager, facing) ?: error("The requested camera facing is unavailable.")
        }
        val configurations = manager.getCameraCharacteristics(id)
            .get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
            ?: error("Camera $id exposes no stream configurations.")
        val size = configurations.getOutputSizes(ImageFormat.YUV_420_888)
            ?.minByOrNull { it.width.toLong() * it.height }
            ?: error("Camera $id exposes no YUV capture sizes.")
        val stillSize = configurations.getOutputSizes(ImageFormat.JPEG)
            ?.filter { !rotateJpeg || it.width != it.height }
            ?.minByOrNull { it.width.toLong() * it.height }
            ?: error("Camera $id exposes no JPEG capture size for this probe.")
        val reader = ImageReader.newInstance(size.width, size.height, ImageFormat.YUV_420_888, 2)
        val stillReader = try {
            ImageReader.newInstance(stillSize.width, stillSize.height, ImageFormat.JPEG, 2)
        } catch (failure: Exception) {
            reader.close()
            throw failure
        }
        val thread = HandlerThread("acit-camera-fixture").apply { start() }
        val handler = Handler(thread.looper)
        val opened = CompletableFuture<CameraDevice>()
        val closed = CompletableFuture<Unit>()
        val disconnected = CompletableFuture<Unit>()
        val configured = CompletableFuture<CameraCaptureSession>()
        val observed = CompletableFuture<String>()
        val drained = CompletableFuture<Unit>()
        val resumed = CompletableFuture<Long>()
        val captured = CompletableFuture<String>()
        var sessionActive = false
        var resumedStart = Long.MAX_VALUE
        var previousTimestamp = 0L
        var received = 0
        try {
            reader.setOnImageAvailableListener({ available ->
                try {
                    available.acquireLatestImage()?.use { image ->
                        check(image.width == size.width && image.height == size.height)
                        check(image.format == ImageFormat.YUV_420_888 && image.planes.size == 3)
                        check(image.timestamp > previousTimestamp) { "Camera timestamp did not advance" }
                        previousTimestamp = image.timestamp
                        val (y, u, v, nativeEvidence) = inspectYuv?.invoke(image)
                            ?: YuvSample(center(image, 0), center(image, 1), center(image, 2))
                        val isRed = y in 40..120 && u in 55..130 && v >= 185 && v - u >= 65
                        if (!expectRed || isRed) {
                            if (image.timestamp >= resumedStart) resumed.complete(image.timestamp)
                            received++
                            if (received == 3) {
                                val pattern = if (expectPattern) {
                                    val distinct = patternSamples(image.width, image.height) { x, y -> pixel(image, 0, x, y) }
                                    check(distinct >= 3) { "Camera2 fixture Y plane is spatially uniform." }
                                    " pattern_luma_samples=$distinct"
                                } else ""
                                observed.complete("camera=$id ${size.width}x${size.height} " +
                                    "frames=$received timestamp_ns=${image.timestamp} center YUV=$y,$u,$v$nativeEvidence$pattern")
                            }
                        }
                    }
                } catch (failure: Exception) {
                    observed.completeExceptionally(failure)
                    resumed.completeExceptionally(failure)
                }
            }, handler)
            stillReader.setOnImageAvailableListener({ available ->
                try {
                    available.acquireNextImage()?.use { image ->
                        check(image.format == ImageFormat.JPEG &&
                            image.width == stillSize.width && image.height == stillSize.height)
                        captured.complete(inspectJpeg(image, expectRed, rotateJpeg, expectPattern))
                    }
                } catch (failure: Exception) {
                    captured.completeExceptionally(failure)
                }
            }, handler)
            manager.openCamera(id, object : CameraDevice.StateCallback() {
                override fun onOpened(device: CameraDevice) {
                    if (!opened.complete(device)) device.close()
                }

                override fun onDisconnected(device: CameraDevice) {
                    fail(device, "disconnected")
                    disconnected.complete(Unit)
                }

                override fun onError(device: CameraDevice, code: Int) {
                    fail(device, "error $code")
                    disconnected.completeExceptionally(IllegalStateException("Camera $id error $code"))
                }

                override fun onClosed(device: CameraDevice) {
                    closed.complete(Unit)
                }

                private fun fail(device: CameraDevice, message: String) {
                    device.close()
                    val failure = IllegalStateException("Camera $id $message")
                    opened.completeExceptionally(failure)
                    configured.completeExceptionally(failure)
                    observed.completeExceptionally(failure)
                    drained.completeExceptionally(failure)
                    resumed.completeExceptionally(failure)
                    captured.completeExceptionally(failure)
                }
            }, handler)
            val evidence = awaitCameraResource(opened, 25).use { device ->
                device.createCaptureSession(listOf(reader.surface, stillReader.surface),
                    object : CameraCaptureSession.StateCallback() {
                        override fun onConfigured(session: CameraCaptureSession) {
                            if (!configured.complete(session)) session.close()
                        }

                        override fun onConfigureFailed(session: CameraCaptureSession) {
                            session.close()
                            configured.completeExceptionally(IllegalStateException("YUV/JPEG streams rejected"))
                        }

                        override fun onActive(session: CameraCaptureSession) {
                            sessionActive = true
                        }

                        override fun onReady(session: CameraCaptureSession) {
                            if (sessionActive) drained.complete(Unit)
                        }
                    }, handler)
                awaitCameraResource(configured, 25).use { stream ->
                    val request = device.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW).apply {
                        addTarget(reader.surface)
                    }.build()
                    stream.setRepeatingRequest(request, null, handler)
                    val preview = observed.get(20, TimeUnit.SECONDS)
                    stream.stopRepeating()
                    drained.get(10, TimeUnit.SECONDS)
                    stream.setRepeatingRequest(request, object : CameraCaptureSession.CaptureCallback() {
                        override fun onCaptureStarted(
                            session: CameraCaptureSession, request: CaptureRequest, timestamp: Long, frameNumber: Long,
                        ) {
                            if (resumedStart == Long.MAX_VALUE) resumedStart = timestamp
                        }
                    }, handler)
                    val resumedTimestamp = resumed.get(20, TimeUnit.SECONDS)
                    val still = device.createCaptureRequest(CameraDevice.TEMPLATE_STILL_CAPTURE).apply {
                        addTarget(stillReader.surface)
                        if (rotateJpeg) set(CaptureRequest.JPEG_ORIENTATION, 90)
                    }.build()
                    stream.capture(still, object : CameraCaptureSession.CaptureCallback() {
                        override fun onCaptureFailed(
                            session: CameraCaptureSession, request: CaptureRequest, failure: CaptureFailure,
                        ) {
                            captured.completeExceptionally(IllegalStateException("JPEG capture failed: ${failure.reason}"))
                        }
                    }, handler)
                    val jpeg = captured.get(20, TimeUnit.SECONDS)
                    if (interrupt) interruptOwnedStream(manager, id, handler, disconnected)
                    "$preview preview_resumed_ns=$resumedTimestamp $jpeg"
                }
            }
            closed.get(10, TimeUnit.SECONDS)
            return evidence
        } finally {
            opened.cancel(false)
            configured.cancel(false)
            reader.setOnImageAvailableListener(null, null)
            stillReader.setOnImageAvailableListener(null, null)
            thread.quitSafely()
            thread.join(3000)
            stillReader.close()
            reader.close()
        }
    }

    @SuppressLint("MissingPermission") // Uses the same granted permission and owned camera ID as the first client.
    private fun interruptOwnedStream(
        manager: CameraManager, id: String, handler: Handler, disconnected: CompletableFuture<Unit>,
    ) {
        val replacement = CompletableFuture<CameraDevice>()
        val closed = CompletableFuture<Unit>()
        try {
            manager.openCamera(id, object : CameraDevice.StateCallback() {
                override fun onOpened(device: CameraDevice) {
                    if (!replacement.complete(device)) device.close()
                }

                override fun onDisconnected(device: CameraDevice) = fail(device, "disconnected")
                override fun onError(device: CameraDevice, code: Int) = fail(device, "error $code")

                override fun onClosed(device: CameraDevice) {
                    closed.complete(Unit)
                }

                private fun fail(device: CameraDevice, message: String) {
                    device.close()
                    replacement.completeExceptionally(IllegalStateException("Replacement camera $id $message"))
                }
            }, handler)
            replacement.get(15, TimeUnit.SECONDS)
            disconnected.get(10, TimeUnit.SECONDS)
        } finally {
            if (!replacement.cancel(false) && !replacement.isCompletedExceptionally) {
                replacement.getNow(null)?.close()
            }
        }
        closed.get(10, TimeUnit.SECONDS)
    }

    private fun inspectJpeg(image: Image, expectRed: Boolean, rotateJpeg: Boolean, expectPattern: Boolean): String {
        check(image.timestamp > 0)
        val compressed = image.planes.single().buffer
        val data = ByteArray(compressed.remaining()).also { compressed.get(it) }
        val bitmap = checkNotNull(BitmapFactory.decodeByteArray(data, 0, data.size)) {
            "Could not decode Camera2 JPEG"
        }
        try {
            val originalSize = bitmap.width == image.width && bitmap.height == image.height
            val orientationEvidence = if (rotateJpeg) {
                val orientation = ByteArrayInputStream(data).use {
                    ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_UNDEFINED)
                }
                val swappedSize = bitmap.width == image.height && bitmap.height == image.width
                val mode = when {
                    originalSize && orientation == ExifInterface.ORIENTATION_ROTATE_90 -> "exif"
                    swappedSize && (orientation == ExifInterface.ORIENTATION_NORMAL ||
                        orientation == ExifInterface.ORIENTATION_UNDEFINED) -> "pixels"
                    else -> error("Unexpected JPEG orientation $orientation at ${bitmap.width}x${bitmap.height} " +
                        "for a 90-degree request at ${image.width}x${image.height}.")
                }
                " requested_orientation=90 orientation_mode=$mode"
            } else {
                check(originalSize)
                ""
            }
            val pixel = bitmap.getPixel(bitmap.width / 2, bitmap.height / 2)
            val red = Color.red(pixel)
            val green = Color.green(pixel)
            val blue = Color.blue(pixel)
            check(!expectRed || (red >= 175 && green <= 75 && blue <= 75)) {
                "Fixture is not red in Camera2 JPEG: $red,$green,$blue"
            }
            val pattern = if (expectPattern) {
                val distinct = patternSamples(bitmap.width, bitmap.height, bitmap::getPixel)
                check(distinct >= 3) { "Camera2 fixture JPEG is spatially uniform." }
                " pattern_jpeg_samples=$distinct"
            } else ""
            return "jpeg=${bitmap.width}x${bitmap.height} jpeg_timestamp_ns=${image.timestamp} " +
                "jpeg_RGB=$red,$green,$blue$orientationEvidence$pattern"
        } finally {
            bitmap.recycle()
        }
    }

    private fun center(image: Image, plane: Int): Int {
        val scale = if (plane == 0) 1 else 2
        return pixel(image, plane, image.width / (2 * scale), image.height / (2 * scale))
    }

    private fun pixel(image: Image, plane: Int, x: Int, y: Int): Int {
        val pixels = image.planes[plane]
        val offset = pixels.buffer.position() + y * pixels.rowStride + x * pixels.pixelStride
        return pixels.buffer.get(offset).toInt() and 0xff
    }

    private fun patternSamples(width: Int, height: Int, sample: (Int, Int) -> Int): Int {
        val values = mutableSetOf<Int>()
        for (row in 1..3) {
            for (column in 1..3) values.add(sample(width * column / 4, height * row / 4))
        }
        return values.size
    }
}

internal fun <T : AutoCloseable> awaitCameraResource(completion: CompletableFuture<T>, seconds: Long): T {
    try {
        return completion.get(seconds, TimeUnit.SECONDS)
    } catch (failure: Exception) {
        // Cancel before a late callback can hand off its resource. If the callback
        // already completed after get failed, take ownership here and close it.
        if (!completion.cancel(false) && !completion.isCompletedExceptionally) {
            runCatching { completion.getNow(null)?.close() }.exceptionOrNull()?.let(failure::addSuppressed)
        }
        throw failure
    }
}
