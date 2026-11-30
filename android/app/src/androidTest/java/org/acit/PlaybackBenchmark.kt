package org.acit

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import java.nio.ByteBuffer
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

    fun measureTransfer(width: Int, height: Int): String {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val session = NativeSession.create()
        try {
            check(NativeSession.start(session, width, height, 30) == 0)
            bitmap.eraseColor(Color.RED)
            val stride = bitmap.rowBytes
            val copied = ByteBuffer.allocateDirect(bitmap.byteCount)
            val center = height / 2 * stride + width / 2 * 4
            var expected = 0L
            val consumer = FrameConsumer { pixels, sequence, time ->
                check(sequence == expected++ && time == sequence * 1_000_000_000L / 30)
                check(pixels.capacity() == stride * height)
                check(pixels.get(center) == 0xff.toByte() && pixels.get(center + 1) == 0.toByte() &&
                    pixels.get(center + 2) == 0.toByte() && pixels.get(center + 3) == 0xff.toByte())
            }
            fun copyAndDeliver(): Long {
                val start = SystemClock.elapsedRealtimeNanos()
                copied.clear()
                bitmap.copyPixelsToBuffer(copied)
                check(NativeSession.submit(session, copied, stride, consumer) == 0)
                return SystemClock.elapsedRealtimeNanos() - start
            }
            fun borrowAndDeliver(): Long {
                val start = SystemClock.elapsedRealtimeNanos()
                check(NativeBitmap.submit(session, bitmap, consumer) == 0)
                return SystemClock.elapsedRealtimeNanos() - start
            }
            repeat(6) {
                copyAndDeliver()
                borrowAndDeliver()
            }
            val copySamples = LongArray(SAMPLE_COUNT)
            val borrowSamples = LongArray(SAMPLE_COUNT)
            for (index in copySamples.indices) {
                if (index % 2 == 0) {
                    copySamples[index] = copyAndDeliver()
                    borrowSamples[index] = borrowAndDeliver()
                } else {
                    borrowSamples[index] = borrowAndDeliver()
                    copySamples[index] = copyAndDeliver()
                }
            }
            copySamples.sort()
            borrowSamples.sort()
            val p95 = (95 * SAMPLE_COUNT + 99) / 100 - 1
            return "android rgba=${width}x$height pairs=$SAMPLE_COUNT copy_bytes=${bitmap.byteCount} " +
                "copy_p50_ns=${copySamples[(SAMPLE_COUNT - 1) / 2]} copy_p95_ns=${copySamples[p95]} " +
                "borrow_p50_ns=${borrowSamples[(SAMPLE_COUNT - 1) / 2]} borrow_p95_ns=${borrowSamples[p95]}"
        } finally {
            NativeSession.destroy(session)
            bitmap.recycle()
        }
    }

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
