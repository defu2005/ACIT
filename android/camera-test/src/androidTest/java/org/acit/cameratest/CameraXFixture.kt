package org.acit.cameratest

import android.app.Instrumentation
import android.graphics.ImageFormat
import android.view.Surface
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
        val rotatedFrame = CompletableFuture<String>()
        val expectedRotations = CompletableFuture<Pair<Int, Int>>()
        val picture = CompletableFuture<String>()
        val streamObserver = Observer<PreviewView.StreamState> {
            if (it == PreviewView.StreamState.STREAMING) streaming.complete(Unit)
        }
        val preview = Preview.Builder().build()
        val analysis = ImageAnalysis.Builder()
            .setTargetRotation(Surface.ROTATION_0)
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build()
        val photo = ImageCapture.Builder().setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY).build()
        val selector = if (front) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
        var count = 0
        val native = NativeYuvConsumer()
        try {
            analysis.setAnalyzer(executor) { image ->
                image.use { frame ->
                    val afterRotation = frames.isDone
                    val result = if (afterRotation) rotatedFrame else frames
                    val rotations = expectedRotations.getNow(null)
                    val expected = if (afterRotation) rotations?.second else rotations?.first
                    if (!result.isDone && expected != null && frame.imageInfo.rotationDegrees == expected) {
                        try {
                            check(frame.format == ImageFormat.YUV_420_888 && frame.planes.size == 3)
                            check(frame.width > 0 && frame.height > 0)
                            val timestamp = frame.imageInfo.timestamp
                            val (y, u, v, nativeEvidence) = native.inspect(frame)
                            if (!expectRed || isRedFixtureYuv(y, u, v)) {
                                if (afterRotation) {
                                    rotatedFrame.complete("rotation_after=$expected$nativeEvidence " +
                                        "analysis_after=${frame.width}x${frame.height} " +
                                        "timestamp_after_ns=$timestamp center_YUV_after=$y,$u,$v")
                                } else if (++count == 3) {
                                    frames.complete("analysis=${frame.width}x${frame.height} frames=$count " +
                                        "timestamp_ns=$timestamp center_YUV=$y,$u,$v rotation=$expected$nativeEvidence")
                                }
                            }
                        } catch (failure: Exception) {
                            result.completeExceptionally(failure)
                        }
                    }
                }
            }
            instrumentation.runOnMainSync {
                try {
                    view.previewStreamState.observe(activity, streamObserver)
                    preview.setSurfaceProvider(view.surfaceProvider)
                    val camera = provider.bindToLifecycle(activity, selector, preview, analysis, photo)
                    val initial = camera.cameraInfo.getSensorRotationDegrees(Surface.ROTATION_0)
                    val rotated = camera.cameraInfo.getSensorRotationDegrees(Surface.ROTATION_90)
                    check(Math.floorMod(rotated - initial, 180) == 90) {
                        "CameraX did not report a quarter turn for the new target rotation."
                    }
                    expectedRotations.complete(initial to rotated)
                } catch (failure: Exception) {
                    frames.completeExceptionally(failure)
                    streaming.completeExceptionally(failure)
                }
            }
            streaming.get(20, TimeUnit.SECONDS)
            val evidence = frames.get(15, TimeUnit.SECONDS)
            instrumentation.runOnMainSync { analysis.targetRotation = Surface.ROTATION_90 }
            val rotation = rotatedFrame.get(15, TimeUnit.SECONDS)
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
            return "preview=streaming $evidence $rotation $still $recording"
        } finally {
            try {
                instrumentation.runOnMainSync {
                    view.previewStreamState.removeObserver(streamObserver)
                    analysis.clearAnalyzer()
                    provider.unbind(preview, analysis, photo)
                }
            } finally {
                try {
                    executor.shutdown()
                    check(executor.awaitTermination(5, TimeUnit.SECONDS)) { "CameraX callbacks did not drain" }
                } finally {
                    native.close()
                }
            }
        }
    }
}
