package org.acit

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import java.util.Locale
import java.util.concurrent.CompletableFuture
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.math.abs

internal object PlaybackBenchmark {
    private const val SAMPLE_COUNT = 60

    fun measure(context: Context): List<String> = listOf(
        measure(context, 1280, 720, 30),
        measure(context, 1920, 1080, 30),
        measure(context, 1920, 1080, 60),
    )

    private fun measure(context: Context, width: Int, height: Int, fps: Int): String {
        val worker = Executors.newSingleThreadScheduledExecutor()
        val finished = CompletableFuture<Unit>()
        val arrivals = LongArray(SAMPLE_COUNT)
        var count = 0
        val playback = Playback(context, PlaybackConfig(null, width, height, fps, false), worker,
            Handler(Looper.getMainLooper()), null, { message ->
                finished.completeExceptionally(IllegalStateException(message))
            }, PlaybackSink { pixels, actualWidth, actualHeight, stride, sequence, timestamp ->
                if (count < SAMPLE_COUNT) {
                    check(actualWidth == width && actualHeight == height && stride >= width * 4)
                    check(pixels.remaining() == stride * height)
                    check(sequence == count.toLong() && timestamp == count * 1_000_000_000L / fps)
                    arrivals[count++] = SystemClock.elapsedRealtimeNanos()
                    if (count == SAMPLE_COUNT) finished.complete(Unit)
                }
            })
        val start = SystemClock.elapsedRealtimeNanos()
        try {
            playback.start()
            finished.get(30, TimeUnit.SECONDS)
        } finally {
            playback.stop()
            worker.shutdown()
            check(worker.awaitTermination(5, TimeUnit.SECONDS)) { "Benchmark playback did not release its worker" }
        }
        val expectedInterval = 1_000_000_000.0 / fps
        val jitterMs = arrivals.toList().zipWithNext { a, b -> abs((b - a) - expectedInterval) / 1_000_000 }
            .sorted()
        val deliveredFps = (SAMPLE_COUNT - 1) * 1_000_000_000.0 / (arrivals.last() - arrivals.first())
        return String.format(Locale.ROOT,
            "android rgba=%dx%d target_fps=%d frames=%d delivered_fps=%.2f startup_ms=%.2f jitter_p95_ms=%.2f",
            width, height, fps, SAMPLE_COUNT, deliveredFps, (arrivals.first() - start) / 1_000_000.0,
            jitterMs[(95 * jitterMs.size + 99) / 100 - 1])
    }
}
