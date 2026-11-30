package org.acit.cameratest

import android.annotation.SuppressLint
import android.content.Context
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CaptureFailure
import android.hardware.camera2.CaptureRequest
import android.media.MediaRecorder
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.util.Size
import java.io.File
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit
import org.acit.CameraFixture

internal object Camera2Recording {
    @Suppress("DEPRECATION") // Keep the API 29 constructor and Handler capture API.
    @SuppressLint("MissingPermission") // The dedicated APK is granted CAMERA before instrumentation.
    fun verify(context: Context, facing: Int, expectRed: Boolean): String {
        val manager = context.getSystemService(CameraManager::class.java)
        val id = checkNotNull(CameraFixture.cameraId(manager, facing)) { "Recording camera unavailable" }
        val sizes = manager.getCameraCharacteristics(id).get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
            ?.getOutputSizes(MediaRecorder::class.java).orEmpty()
        val size = sizes.firstOrNull { it == Size(640, 480) }
            ?: sizes.filter { it.width in 320..1280 && it.height in 240..720 }
                .maxByOrNull { it.width * it.height }
            ?: error("Camera $id exposes no supported recording size")
        val file = File.createTempFile("acit-camera2-", ".mp4", context.cacheDir)
        try {
            val recorder = if (Build.VERSION.SDK_INT >= 31) MediaRecorder(context) else MediaRecorder()
            try {
                recorder.setVideoSource(MediaRecorder.VideoSource.SURFACE)
                recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                recorder.setOutputFile(file.absolutePath)
                recorder.setVideoEncoder(MediaRecorder.VideoEncoder.H264)
                recorder.setVideoSize(size.width, size.height)
                recorder.setVideoFrameRate(30)
                recorder.setVideoEncodingBitRate(2_000_000)
                recorder.prepare()
                capture(manager, id, recorder)
            } finally {
                recorder.release()
            }
            return "camera=$id ${inspectRecordedVideo(file, expectRed, size)}"
        } finally {
            file.delete()
        }
    }

    @Suppress("DEPRECATION")
    @SuppressLint("MissingPermission")
    private fun capture(manager: CameraManager, id: String, recorder: MediaRecorder) {
        val worker = HandlerThread("acit-camera2-record").apply { start() }
        val handler = Handler(worker.looper)
        val opened = CompletableFuture<CameraDevice>()
        val configured = CompletableFuture<CameraCaptureSession>()
        val recorded = CompletableFuture<Unit>()
        val drained = CompletableFuture<Unit>()
        val closed = CompletableFuture<Unit>()
        var active = false
        var firstTimestamp: Long? = null
        fun fail(message: String) {
            val failure = IllegalStateException(message)
            opened.completeExceptionally(failure)
            configured.completeExceptionally(failure)
            recorded.completeExceptionally(failure)
            drained.completeExceptionally(failure)
        }
        try {
            recorder.setOnErrorListener { _, what, extra -> fail("MediaRecorder error $what/$extra") }
            manager.openCamera(id, object : CameraDevice.StateCallback() {
                override fun onOpened(device: CameraDevice) {
                    if (!opened.complete(device)) device.close()
                }

                override fun onDisconnected(device: CameraDevice) {
                    device.close()
                    fail("Recording camera $id disconnected")
                }

                override fun onError(device: CameraDevice, error: Int) {
                    device.close()
                    fail("Recording camera $id error $error")
                }

                override fun onClosed(device: CameraDevice) {
                    closed.complete(Unit)
                }
            }, handler)
            opened.get(20, TimeUnit.SECONDS).use { device ->
                val output = recorder.surface
                device.createCaptureSession(listOf(output), object : CameraCaptureSession.StateCallback() {
                    override fun onConfigured(session: CameraCaptureSession) {
                        if (!configured.complete(session)) session.close()
                    }

                    override fun onConfigureFailed(session: CameraCaptureSession) {
                        session.close()
                        fail("Camera $id rejected the recording surface")
                    }

                    override fun onActive(session: CameraCaptureSession) {
                        active = true
                    }

                    override fun onReady(session: CameraCaptureSession) {
                        if (active) drained.complete(Unit)
                    }
                }, handler)
                configured.get(20, TimeUnit.SECONDS).use { session ->
                    val request = device.createCaptureRequest(CameraDevice.TEMPLATE_RECORD).apply {
                        addTarget(output)
                    }.build()
                    recorder.start()
                    session.setRepeatingRequest(request, object : CameraCaptureSession.CaptureCallback() {
                        override fun onCaptureStarted(
                            session: CameraCaptureSession, request: CaptureRequest, timestamp: Long, frameNumber: Long,
                        ) {
                            val first = firstTimestamp
                            if (first == null) firstTimestamp = timestamp
                            else if (timestamp - first >= 900_000_000L) recorded.complete(Unit)
                        }

                        override fun onCaptureFailed(
                            session: CameraCaptureSession, request: CaptureRequest, failure: CaptureFailure,
                        ) {
                            fail("Recording capture failed: ${failure.reason}")
                        }
                    }, handler)
                    recorded.get(20, TimeUnit.SECONDS)
                    session.stopRepeating()
                    drained.get(10, TimeUnit.SECONDS)
                    recorder.stop()
                }
            }
            closed.get(10, TimeUnit.SECONDS)
        } finally {
            // Cancel pending opens on timeout. A late callback closes its device or session.
            configured.cancel(false)
            opened.cancel(false)
            worker.quitSafely()
            worker.join(5000)
        }
    }
}
