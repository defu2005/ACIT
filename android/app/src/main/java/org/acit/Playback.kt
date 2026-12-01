package org.acit

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Matrix
import android.net.Uri
import android.os.Handler
import android.os.SystemClock
import java.nio.ByteBuffer
import java.util.Locale
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

internal data class PlaybackConfig(
    val uri: Uri?,
    val width: Int,
    val height: Int,
    val fps: Int,
    val loop: Boolean,
    val quarterTurns: Int = 0,
    val mirror: Boolean = false,
    val fill: Boolean = false,
    val requireSequentialVideo: Boolean = false,
)

internal fun interface PlaybackSink {
    // Read-only view valid only until accept returns.
    fun accept(pixels: ByteBuffer, width: Int, height: Int, stride: Int,
        sequence: Long, presentationNs: Long)
}

internal class Playback(
    private val context: Context,
    private val config: PlaybackConfig,
    private val worker: ScheduledExecutorService,
    private val main: Handler,
    private val onFrame: ((Bitmap, String) -> Unit)?,
    private val onEnd: (String) -> Unit,
    private val sink: PlaybackSink? = null,
    private val onFrameTiming: ((sourceNs: Long, renderNs: Long) -> Unit)? = null,
) {
    private val stopped = AtomicBoolean()
    private val pendingPreview = AtomicBoolean()
    private var source: FrameSource? = null
    private var renderTarget: Buffers? = null
    // NativeBitmap.submit invokes consumer synchronously on the playback worker.
    private var submittedStride = 0
    private var handle = 0L
    private var paused = false
    private var position = 0L
    private var previewDrops = 0L
    private var tickStartedNs = 0L
    private var firstDeliveryNs: Long? = null
    private var firstSequence = 0L
    private var tickDeadlineNs: Long? = null

    fun start() = worker.execute {
        guarded {
            if (handle != 0L) return@guarded
            require(onFrame != null || sink != null) { "Select an output for playback." }
            require(config.quarterTurns in 0..3) { "Invalid frame transform." }
            source = FrameSource.open(context, config.uri, config.width, config.height,
                config.requireSequentialVideo, stopped::get)
            if (stopped.get()) return@guarded
            handle = NativeSession.create()
            check(NativeSession.start(handle, config.width, config.height, config.fps) == 0) {
                "Cannot start the frame session."
            }
            tick()
        }
    }

    fun setPaused(value: Boolean) = worker.execute {
        guarded {
            if (value == paused) return@guarded
            val status = if (value) NativeSession.pause(handle) else NativeSession.resume(handle)
            check(status == 0) { "Cannot change playback state." }
            paused = value
            firstDeliveryNs = null
            tickDeadlineNs = null
        }
    }

    fun stop() {
        if (stopped.compareAndSet(false, true)) worker.execute(::release)
    }

    private fun tick() {
        guarded {
            val startNs = SystemClock.elapsedRealtimeNanos()
            if (!paused) {
                tickStartedNs = startNs
                val currentSource = checkNotNull(source)
                var frame = currentSource.frame(position * 1_000_000L / config.fps)
                if (frame == null && config.loop && !stopped.get()) {
                    position = 0
                    frame = currentSource.frame(0)
                }
                if (stopped.get()) return@guarded
                if (frame == null) {
                    finish("End of source")
                    return@guarded
                }
                val sourceEndedNs = if (onFrameTiming != null) SystemClock.elapsedRealtimeNanos() else 0L
                val quarterTurns = (currentSource.trackQuarterTurns + config.quarterTurns) % 4
                val direct = quarterTurns == 0 && !config.mirror && currentSource.providesOpaqueSrgb &&
                    frame.width == config.width && frame.height == config.height
                val output = if (direct) frame else {
                    val buffers = renderTarget ?: Buffers(
                        Bitmap.createBitmap(config.width, config.height, Bitmap.Config.ARGB_8888),
                    ).also { renderTarget = it }
                    buffers.draw(frame, config, quarterTurns)
                    buffers.bitmap
                }
                submittedStride = output.rowBytes
                onFrameTiming?.invoke(sourceEndedNs - startNs, SystemClock.elapsedRealtimeNanos() - sourceEndedNs)
                check(NativeBitmap.submit(handle, output, consumer) == 0) {
                    "Frame was rejected by the session."
                }
                position++
            }
            if (stopped.get()) return@guarded
            val now = SystemClock.elapsedRealtimeNanos()
            val nominal = (tickDeadlineNs ?: startNs) + 1_000_000_000L / config.fps
            val next = nominal.coerceAtLeast(now)
            tickDeadlineNs = next
            val delay = next - now
            worker.schedule({ tick() }, delay, TimeUnit.NANOSECONDS)
        }
    }

    private val consumer = FrameConsumer { bytes, sequence, timestampNs ->
        if (!stopped.get()) {
            val arrivalNs = SystemClock.elapsedRealtimeNanos()
            sink?.accept(bytes.asReadOnlyBuffer(), config.width, config.height, submittedStride, sequence, timestampNs)
            if (onFrame == null || stopped.get()) return@FrameConsumer
            val first = firstDeliveryNs
            val fps = if (first == null) {
                firstDeliveryNs = arrivalNs
                firstSequence = sequence
                null
            } else if (arrivalNs > first) {
                (sequence - firstSequence) * 1_000_000_000.0 / (arrivalNs - first)
            } else {
                null
            }
            if (!pendingPreview.compareAndSet(false, true)) {
                previewDrops++
            } else {
                val bitmap = Bitmap.createBitmap(config.width, config.height, Bitmap.Config.ARGB_8888)
                bitmap.copyPixelsFromBuffer(bytes)
                val latency = (arrivalNs - tickStartedNs) / 1_000_000.0
                val rate = fps?.let { String.format(Locale.ROOT, " · %.1f delivered FPS", it) }.orEmpty()
                val timing = String.format(Locale.ROOT, "%.1f ms to callback", latency)
                val message = "Frame $sequence · RGBA ${config.width}×${config.height} · " +
                    "${timestampNs / 1_000_000} ms media time$rate · $timing · $previewDrops preview drops"
                val posted = main.post {
                    try {
                        if (!stopped.get()) onFrame(bitmap, message) else bitmap.recycle()
                    } finally {
                        pendingPreview.set(false)
                    }
                }
                if (!posted) {
                    bitmap.recycle()
                    pendingPreview.set(false)
                }
            }
        }
    }

    private fun guarded(action: () -> Unit) {
        if (stopped.get()) return
        try {
            action()
        } catch (error: Exception) {
            finish(error.localizedMessage ?: "Playback failed.", error)
        }
    }

    private fun finish(message: String, failure: Exception? = null) {
        if (!stopped.compareAndSet(false, true)) return
        val cleanup = release()
        val report = if (failure == null && cleanup != null) {
            "$message. Cleanup failed: ${cleanup.localizedMessage}"
        } else {
            message
        }
        main.post { onEnd(report) }
    }

    private fun release(): Exception? {
        val currentSource = source
        source = null
        val error = try {
            currentSource?.close()
            null
        } catch (failure: Exception) {
            android.util.Log.w("ACIT", "Failed to close the media source", failure)
            failure
        } finally {
            renderTarget?.bitmap?.recycle()
            renderTarget = null
            NativeSession.destroy(handle)
            handle = 0
        }
        return error
    }

    private class Buffers(val bitmap: Bitmap) {
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.FILTER_BITMAP_FLAG)
        private val destination = Matrix()
        private val transform = FloatArray(9)
        private var sourceWidth = 0
        private var sourceHeight = 0
        private var lastQuarterTurns = -1

        fun draw(frame: Bitmap, config: PlaybackConfig, quarterTurns: Int) {
            if (sourceWidth != frame.width || sourceHeight != frame.height || lastQuarterTurns != quarterTurns) {
                check(NativeSession.frameTransform(frame.width, frame.height, config.width,
                    config.height, quarterTurns, config.mirror, config.fill, transform) == 0) {
                    "Invalid frame transform."
                }
                destination.setValues(transform)
                sourceWidth = frame.width
                sourceHeight = frame.height
                lastQuarterTurns = quarterTurns
            }
            canvas.drawColor(Color.BLACK)
            canvas.drawBitmap(frame, destination, paint)
        }
    }
}
