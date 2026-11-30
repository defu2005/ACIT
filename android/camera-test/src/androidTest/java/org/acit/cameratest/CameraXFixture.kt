package org.acit.cameratest

import android.app.Instrumentation
import android.graphics.ImageFormat
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.lifecycle.Observer
import java.util.concurrent.CompletableFuture
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

internal object CameraXFixture {
    fun verify(instrumentation: Instrumentation, activity: CameraTestActivity,
        front: Boolean, expectRed: Boolean): String {
        val provider = ProcessCameraProvider.getInstance(activity).get(20, TimeUnit.SECONDS)
        val executor = Executors.newSingleThreadExecutor()
        val view = activity.findViewById<PreviewView>(R.id.camera_preview)
        val streaming = CompletableFuture<Unit>()
        val frames = CompletableFuture<String>()
        val picture = CompletableFuture<String>()
        val streamObserver = Observer<PreviewView.StreamState> {
            if (it == PreviewView.StreamState.STREAMING) streaming.complete(Unit)
        }
        val preview = Preview.Builder().build()
        val analysis = ImageAnalysis.Builder()
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build()
        val photo = ImageCapture.Builder().setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY).build()
        val selector = if (front) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
        var previousTimestamp = 0L
        var count = 0
        try {
            analysis.setAnalyzer(executor) { image ->
                image.use { frame ->
                    if (!frames.isDone) {
                        try {
                            check(frame.format == ImageFormat.YUV_420_888 && frame.planes.size == 3)
                            check(frame.width > 0 && frame.height > 0)
                            val timestamp = frame.imageInfo.timestamp
                            check(timestamp > previousTimestamp) { "CameraX timestamps did not advance" }
                            previousTimestamp = timestamp
                            val y = center(frame, 0)
                            val u = center(frame, 1)
                            val v = center(frame, 2)
                            if ((!expectRed || isRedFixtureYuv(y, u, v)) && ++count == 3) {
                                frames.complete("analysis=${frame.width}x${frame.height} frames=$count " +
                                    "timestamp_ns=$timestamp center_YUV=$y,$u,$v rotation=${frame.imageInfo.rotationDegrees}")
                            }
                        } catch (failure: Exception) {
                            frames.completeExceptionally(failure)
                        }
                    }
                }
            }
            instrumentation.runOnMainSync {
                try {
                    view.previewStreamState.observe(activity, streamObserver)
                    preview.setSurfaceProvider(view.surfaceProvider)
                    provider.bindToLifecycle(activity, selector, preview, analysis, photo)
                } catch (failure: Exception) {
                    streaming.completeExceptionally(failure)
                }
            }
            streaming.get(20, TimeUnit.SECONDS)
            val evidence = frames.get(15, TimeUnit.SECONDS)
            instrumentation.runOnMainSync {
                photo.takePicture(executor, object : ImageCapture.OnImageCapturedCallback() {
                    override fun onCaptureSuccess(image: ImageProxy) {
                        image.use {
                            try {
                                val bytes = it.planes.single().buffer
                                check(it.format == ImageFormat.JPEG && it.width > 0 && it.height > 0)
                                check(bytes.remaining() > 2 && bytes.get(bytes.position()) == 0xff.toByte() &&
                                    bytes.get(bytes.position() + 1) == 0xd8.toByte()) { "Invalid CameraX JPEG" }
                                val jpeg = ByteArray(bytes.remaining()).also { bytes.get(it) }
                                picture.complete(inspectCameraJpeg(jpeg, expectRed))
                            } catch (failure: Exception) {
                                picture.completeExceptionally(failure)
                            }
                        }
                    }

                    override fun onError(exception: ImageCaptureException) {
                        picture.completeExceptionally(exception)
                    }
                })
            }
            val still = picture.get(20, TimeUnit.SECONDS)
            instrumentation.runOnMainSync {
                analysis.clearAnalyzer()
                provider.unbind(preview, analysis, photo)
            }
            val recording = CameraXRecording.verify(instrumentation, activity, provider, selector, view, expectRed)
            return "preview=streaming $evidence $still $recording"
        } finally {
            try {
                instrumentation.runOnMainSync {
                    view.previewStreamState.removeObserver(streamObserver)
                    analysis.clearAnalyzer()
                    provider.unbind(preview, analysis, photo)
                }
            } finally {
                executor.shutdown()
                check(executor.awaitTermination(5, TimeUnit.SECONDS)) { "CameraX callbacks did not drain" }
            }
        }
    }

    private fun center(image: ImageProxy, index: Int): Int {
        val plane = image.planes[index]
        val scale = if (index == 0) 1 else 2
        val offset = plane.buffer.position() + image.height / (2 * scale) * plane.rowStride +
            image.width / (2 * scale) * plane.pixelStride
        return plane.buffer.get(offset).toInt() and 0xff
    }
}
