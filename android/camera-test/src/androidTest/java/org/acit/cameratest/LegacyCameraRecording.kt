package org.acit.cameratest

import android.annotation.SuppressLint
import android.content.Context
import android.hardware.Camera
import android.media.MediaRecorder
import android.os.Build
import android.util.Size
import android.view.SurfaceHolder
import java.io.File
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

@Suppress("DEPRECATION")
@SuppressLint("MissingPermission") // The dedicated test app is granted CAMERA.
internal object LegacyCameraRecording {
    fun verify(context: Context, preview: SurfaceHolder, front: Boolean, expectRed: Boolean): String {
        val id = LegacyCameraFixture.cameraId(front)
        val file = File.createTempFile("acit-camera1-", ".mp4", context.cacheDir)
        try {
            val camera = Camera.open(id)
            val size = try {
                val parameters = camera.parameters
                val available = parameters.supportedVideoSizes ?: parameters.supportedPreviewSizes
                val mode = available.firstOrNull { it.width == 640 && it.height == 480 }
                    ?: available.filter { it.width in 320..1280 && it.height in 240..720 }
                        .maxByOrNull { it.width * it.height }
                    ?: error("Camera1 $id exposes no supported recording size")
                val size = Size(mode.width, mode.height)
                camera.setPreviewDisplay(preview)
                camera.startPreview()
                val failure = CompletableFuture<Unit>()
                camera.setErrorCallback { error, _ ->
                    failure.completeExceptionally(IllegalStateException("Camera1 recording error $error"))
                }
                camera.unlock()
                val recorder = if (Build.VERSION.SDK_INT >= 31) MediaRecorder(context) else MediaRecorder()
                try {
                    recorder.setOnErrorListener { _, what, extra ->
                        failure.completeExceptionally(IllegalStateException("MediaRecorder error $what/$extra"))
                    }
                    recorder.setCamera(camera)
                    recorder.setVideoSource(MediaRecorder.VideoSource.CAMERA)
                    recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                    recorder.setOutputFile(file.absolutePath)
                    recorder.setVideoEncoder(MediaRecorder.VideoEncoder.H264)
                    recorder.setVideoSize(size.width, size.height)
                    recorder.setVideoFrameRate(30)
                    recorder.setVideoEncodingBitRate(2_000_000)
                    recorder.setPreviewDisplay(preview.surface)
                    recorder.prepare()
                    recorder.start()
                    try {
                        failure.get(1_500, TimeUnit.MILLISECONDS)
                    } catch (_: TimeoutException) {
                        // The recorder reported no error during the capture window.
                    }
                    recorder.stop()
                    if (failure.isDone) failure.get()
                } finally {
                    recorder.release()
                }
                size
            } finally {
                camera.release()
            }
            return "camera=$id ${inspectRecordedVideo(file, expectRed, size)}"
        } finally {
            file.delete()
        }
    }
}
