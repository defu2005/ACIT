package org.acit.cameratest

import android.app.Instrumentation
import android.graphics.Color
import android.media.MediaMetadataRetriever
import android.os.SystemClock
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.FileOutputOptions
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
import androidx.camera.view.PreviewView
import java.io.File
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit

internal object CameraXRecording {
    private const val SECTION_DURATION_NS = 400_000_000L

    fun verify(
        instrumentation: Instrumentation,
        activity: CameraTestActivity,
        provider: ProcessCameraProvider,
        selector: CameraSelector,
        view: PreviewView,
        expectRed: Boolean,
    ): String {
        val target = File.createTempFile("acit-capture-", ".mp4", activity.cacheDir)
        val preview = Preview.Builder().build()
        val recorder = Recorder.Builder()
            .setQualitySelector(QualitySelector.from(Quality.LOWEST)).build()
        val video = VideoCapture.withOutput(recorder)
        val beforePause = CompletableFuture<Unit>()
        val paused = CompletableFuture<Long>()
        val resumed = CompletableFuture<Long>()
        val afterResume = CompletableFuture<Unit>()
        val finalized = CompletableFuture<VideoRecordEvent.Finalize>()
        val progress = listOf(beforePause, paused, resumed, afterResume)
        var recording: Recording? = null
        var resumeDuration: Long? = null
        try {
            instrumentation.runOnMainSync {
                try {
                    preview.setSurfaceProvider(view.surfaceProvider)
                    provider.bindToLifecycle(activity, selector, preview, video)
                    recording = recorder.prepareRecording(activity, FileOutputOptions.Builder(target).build())
                        .start(activity.mainExecutor) { event ->
                            when (event) {
                                is VideoRecordEvent.Status -> {
                                    val duration = event.recordingStats.recordedDurationNanos
                                    if (duration >= SECTION_DURATION_NS) beforePause.complete(Unit)
                                    val resume = resumeDuration
                                    if (resume != null && duration - resume >= SECTION_DURATION_NS) {
                                        afterResume.complete(Unit)
                                    }
                                }
                                is VideoRecordEvent.Pause ->
                                    paused.complete(event.recordingStats.recordedDurationNanos)
                                is VideoRecordEvent.Resume -> {
                                    val duration = event.recordingStats.recordedDurationNanos
                                    resumeDuration = duration
                                    resumed.complete(duration)
                                }
                                is VideoRecordEvent.Finalize -> {
                                    finalized.complete(event)
                                    val failure = IllegalStateException("Video stopped early: ${event.error}", event.cause)
                                    progress.forEach { it.completeExceptionally(failure) }
                                }
                                else -> Unit
                            }
                        }
                } catch (failure: Exception) {
                    progress.forEach { it.completeExceptionally(failure) }
                }
            }
            beforePause.get(20, TimeUnit.SECONDS)
            instrumentation.runOnMainSync { checkNotNull(recording).pause() }
            val pauseAt = paused.get(10, TimeUnit.SECONDS)
            SystemClock.sleep(450)
            instrumentation.runOnMainSync { checkNotNull(recording).resume() }
            val resumeAt = resumed.get(10, TimeUnit.SECONDS)
            check(resumeAt >= pauseAt) { "CameraX recording time regressed on resume" }
            afterResume.get(20, TimeUnit.SECONDS)
            instrumentation.runOnMainSync { checkNotNull(recording).stop() }
            val event = finalized.get(20, TimeUnit.SECONDS)
            check(!event.hasError()) { "CameraX recording failed: ${event.error} ${event.cause}" }
            check(event.recordingStats.numBytesRecorded > 0 && target.length() > 0)
            return "${inspectVideo(target, expectRed)} pause_event_ns=$pauseAt resume_event_ns=$resumeAt"
        } finally {
            try {
                instrumentation.runOnMainSync {
                    recording?.close()
                    provider.unbind(preview, video)
                }
                if (recording != null && !finalized.isDone) {
                    runCatching { finalized.get(5, TimeUnit.SECONDS) }
                }
            } finally {
                target.delete()
            }
        }
    }

    private fun inspectVideo(file: File, expectRed: Boolean): String =
        MediaMetadataRetriever().use { reader ->
            reader.setDataSource(file.absolutePath)
            val durationMs = reader.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: error("Recorded video has no duration")
            check(durationMs >= 500) { "Recorded video is only ${durationMs}ms" }
            val frame = checkNotNull(reader.getFrameAtTime(durationMs * 500, MediaMetadataRetriever.OPTION_CLOSEST)) {
                "Recorded video has no decodable frame"
            }
            try {
                val pixel = frame.getPixel(frame.width / 2, frame.height / 2)
                val red = Color.red(pixel)
                val green = Color.green(pixel)
                val blue = Color.blue(pixel)
                check(!expectRed || (red >= 175 && green <= 75 && blue <= 75)) {
                    "Rear fixture is not red in recorded video: $red,$green,$blue"
                }
                "video=${frame.width}x${frame.height} duration_ms=$durationMs center_RGB=$red,$green,$blue"
            } finally {
                frame.recycle()
            }
        }
}
