package org.acit.cameratest

import android.content.Context
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.MediaCodec
import android.media.MediaRecorder
import android.os.Build
import java.io.File
import java.util.concurrent.atomic.AtomicReference
import org.acit.CameraFixture

internal object NdkRecording {
    @Suppress("DEPRECATION") // The instrumentation APK also supports API 29.
    fun verify(context: Context, facing: Int, expectRed: Boolean): String {
        val manager = context.getSystemService(CameraManager::class.java)
        val id = checkNotNull(CameraFixture.cameraId(manager, facing)) { "NDK recording camera unavailable" }
        val size = recordingSize(manager, id)
        val target = File.createTempFile("acit-ndk-", ".mp4", context.cacheDir)
        try {
            val input = MediaCodec.createPersistentInputSurface()
            try {
                val recorder = if (Build.VERSION.SDK_INT >= 31) MediaRecorder(context) else MediaRecorder()
                val capturedNs = try {
                    val error = AtomicReference<IllegalStateException>()
                    recorder.setOnErrorListener { _, what, extra ->
                        error.compareAndSet(null, IllegalStateException("NDK MediaRecorder error $what/$extra"))
                    }
                    recorder.setVideoSource(MediaRecorder.VideoSource.SURFACE)
                    recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                    recorder.setOutputFile(target.absolutePath)
                    recorder.setVideoEncoder(MediaRecorder.VideoEncoder.H264)
                    recorder.setVideoSize(size.width, size.height)
                    recorder.setVideoFrameRate(30)
                    recorder.setVideoEncodingBitRate(2_000_000)
                    recorder.setInputSurface(input)
                    recorder.prepare()
                    recorder.start()
                    val time = NativeCamera.record(id, facing == CameraCharacteristics.LENS_FACING_FRONT, input)
                    recorder.stop()
                    error.get()?.let { throw it }
                    time
                } finally {
                    recorder.release()
                }
                return "camera=$id sensor_span_ns=$capturedNs ${inspectRecordedVideo(target, expectRed, size)}"
            } finally {
                input.release()
            }
        } finally {
            target.delete()
        }
    }
}
