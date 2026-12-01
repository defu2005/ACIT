package org.acit

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.media.MediaCodec
import android.media.MediaFormat
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.MediaStore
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

    fun measureAvc(context: Context, instrumentation: Context): List<String> {
        val mime = MediaFormat.MIMETYPE_VIDEO_AVC
        val decoder = MediaCodec.createDecoderByType(mime)
        val decoderName: String
        val profiles = listOf(Triple(1280, 720, 30), Triple(1920, 1080, 30), Triple(1920, 1080, 60))
        val supported = try {
            decoderName = decoder.name
            val video = decoder.codecInfo.getCapabilitiesForType(mime).videoCapabilities
            profiles.map { (width, height, fps) -> video.areSizeAndRateSupported(width, height, fps.toDouble()) }
        } finally {
            decoder.release()
        }
        return profiles.zip(supported).map { (profile, advertised) ->
            val (width, height, fps) = profile
            if (!advertised) {
                "android rgba=${width}x$height target_fps=$fps status=unsupported decoder=$decoderName"
            } else {
                val filename = "avc-${width}x$height-$fps.mp4"
                val uri = PlaybackFixture.insert(context, MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                    filename, "video/mp4") { destination ->
                    instrumentation.assets.open(filename).use { it.copyTo(destination) }
                }
                try {
                    "${measure(context, width, height, fps, uri)} decoder=$decoderName"
                } finally {
                    context.contentResolver.delete(uri, null, null)
                }
            }
        }
    }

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

    private fun measure(context: Context, width: Int, height: Int, fps: Int, uri: Uri? = null): String {
        val worker = Executors.newSingleThreadScheduledExecutor()
        val finished = CompletableFuture<Unit>()
        val arrivals = LongArray(SAMPLE_COUNT)
        val sourceTimes = LongArray(SAMPLE_COUNT)
        val renderTimes = LongArray(SAMPLE_COUNT)
        var count = 0
        val config = PlaybackConfig(uri, width, height, fps, false, requireSequentialVideo = uri != null)
        val playback = Playback(context, config, worker,
            Handler(Looper.getMainLooper()), null, { message ->
                finished.completeExceptionally(IllegalStateException(message))
            }, PlaybackSink { pixels, actualWidth, actualHeight, stride, sequence, timestamp ->
                if (count < SAMPLE_COUNT) {
                    check(actualWidth == width && actualHeight == height && stride >= width * 4)
                    check(pixels.remaining() == stride * height)
                    check(sequence == count.toLong() && timestamp == count * 1_000_000_000L / fps)
                    if (uri != null && (count == 0 || count == fps * 3 / 4)) {
                        val center = height / 2 * stride + width / 2 * 4
                        val red = pixels.get(center).toInt() and 0xff
                        val green = pixels.get(center + 1).toInt() and 0xff
                        val blue = pixels.get(center + 2).toInt() and 0xff
                        val expected = if (count == 0) red > 190 && blue < 55 else blue > 190 && red < 55
                        check(expected && green < 55) { "AVC benchmark frame $count has RGB $red,$green,$blue" }
                    }
                    arrivals[count++] = SystemClock.elapsedRealtimeNanos()
                    if (count == SAMPLE_COUNT) finished.complete(Unit)
                }
            }, onFrameTiming = { sourceNs, renderNs ->
                if (count < SAMPLE_COUNT) {
                    sourceTimes[count] = sourceNs
                    renderTimes[count] = renderNs
                }
            })
        val before = PlaybackResourceSample.read()
        val start = SystemClock.elapsedRealtimeNanos()
        try {
            playback.start()
            finished.get(30, TimeUnit.SECONDS)
        } finally {
            playback.stop()
            worker.shutdown()
            check(worker.awaitTermination(5, TimeUnit.SECONDS)) { "Benchmark playback did not release its worker" }
        }
        val after = PlaybackResourceSample.read()
        val expectedInterval = 1_000_000_000.0 / fps
        val intervals = arrivals.toList().zipWithNext { a, b -> b - a }
        check(intervals.all { it > 0 }) { "Benchmark callback clock did not advance." }
        val jitterMs = intervals.map { abs(it - expectedInterval) / 1_000_000 }.sorted()
        val deliveryNs = arrivals.last() - arrivals.first()
        val deliveredFps = (SAMPLE_COUNT - 1) * 1_000_000_000.0 / deliveryNs
        val cadenceDeficit = (deliveryNs * fps / 1_000_000_000L - intervals.size).coerceAtLeast(0)
        return String.format(Locale.ROOT,
            "android rgba=%dx%d target_fps=%d frames=%d delivered_fps=%.2f startup_ms=%.2f jitter_p95_ms=%.2f " +
                "source_p95_ms=%.2f render_p95_ms=%.2f max_callback_gap_ms=%.2f cadence_deficit_frames=%d " +
                "process_cpu_ms=%d pss_kib_before=%d pss_kib_after=%d",
            width, height, fps, SAMPLE_COUNT, deliveredFps, (arrivals.first() - start) / 1_000_000.0,
            jitterMs[(95 * jitterMs.size + 99) / 100 - 1],
            sourceTimes.sorted()[(95 * SAMPLE_COUNT + 99) / 100 - 1] / 1_000_000.0,
            renderTimes.sorted()[(95 * SAMPLE_COUNT + 99) / 100 - 1] / 1_000_000.0,
            intervals.max() / 1_000_000.0, cadenceDeficit,
            after.cpuMs - before.cpuMs, before.pssKiB, after.pssKiB)
    }
}
