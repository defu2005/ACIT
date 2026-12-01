package org.acit

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.Paint
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.util.Log
import java.io.IOException
import java.util.concurrent.CancellationException
import kotlin.math.floor
import kotlin.math.roundToInt

internal interface FrameSource : AutoCloseable {
    // An opaque software RGBA8888 bitmap in sRGB can be submitted without compositing.
    val providesOpaqueSrgb: Boolean get() = false
    val trackQuarterTurns: Int get() = 0
    fun frame(positionUs: Long): Bitmap?
    override fun close() {}

    companion object {
        fun open(context: Context, uri: Uri?, width: Int, height: Int,
            requireSequentialVideo: Boolean = false, isCancelled: () -> Boolean = { false }): FrameSource {
            if (uri == null) return ColorBars(width, height)
            return when (context.contentResolver.getType(uri)?.substringBefore('/')) {
                "image" -> try {
                    StillImage(context, uri, width, height)
                } catch (failure: IOException) {
                    throw IllegalStateException("Cannot decode the selected image.", failure)
                }
                "video" -> if (requireSequentialVideo) SequentialVideoFrames.open(context, uri, isCancelled)
                    else CompatibleVideo(context, uri, width, height, isCancelled)
                else -> error("Choose a local image or video with a recognized type.")
            }
        }
    }
}

private class CompatibleVideo(
    private val context: Context,
    private val uri: Uri,
    private val width: Int,
    private val height: Int,
    private val isCancelled: () -> Boolean,
) : FrameSource {
    private var sequential = true
    private var active: FrameSource? = try {
        SequentialVideoFrames.open(context, uri, isCancelled)
    } catch (failure: Exception) {
        compatibilitySource(failure)
    }

    override val providesOpaqueSrgb: Boolean get() = active?.providesOpaqueSrgb == true
    override val trackQuarterTurns: Int get() = active?.trackQuarterTurns ?: 0

    private fun compatibilitySource(failure: Exception): FrameSource {
        if (failure is CancellationException) throw failure
        ensureVideoActive(isCancelled)
        sequential = false
        Log.w("ACIT", "Video decoder is using compatibility playback", failure)
        return try {
            VideoFrames(context, uri, width, height)
        } catch (fallbackFailure: Exception) {
            fallbackFailure.addSuppressed(failure)
            throw IllegalStateException("Cannot open the selected video.", fallbackFailure)
        }
    }

    override fun frame(positionUs: Long): Bitmap? {
        ensureVideoActive(isCancelled)
        val source = checkNotNull(active)
        if (!sequential) return source.frame(positionUs)
        try {
            return source.frame(positionUs)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            active = null
            runCatching { source.close() }.exceptionOrNull()?.let(failure::addSuppressed)
            val replacement = compatibilitySource(failure)
            active = replacement
            return replacement.frame(positionUs)
        }
    }

    override fun close() {
        active?.close()
        active = null
    }
}

internal fun ensureVideoActive(isCancelled: () -> Boolean) {
    if (isCancelled()) throw CancellationException("Video playback stopped.")
}

private class ColorBars(width: Int, height: Int) : FrameSource {
    override val providesOpaqueSrgb = true
    private val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    private val canvas = Canvas(bitmap)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = height * 0.12f }
    private val colors = intArrayOf(Color.WHITE, Color.YELLOW, Color.CYAN, Color.GREEN,
        Color.MAGENTA, Color.RED, Color.BLUE)
    private val baseline = height * 0.92f
    private val bandTop = height * 0.76f
    // Restore whole rows behind both the antialiased band edge and the tallest glyph.
    private val changingTop = floor(minOf(bandTop, baseline + paint.fontMetrics.top)).coerceAtLeast(0f)
    private var sequence = 0L

    init {
        drawBars(0f, changingTop)
    }

    override fun frame(positionUs: Long): Bitmap {
        drawBars(changingTop, bitmap.height.toFloat())
        paint.color = Color.BLACK
        canvas.drawRect(0f, bandTop, bitmap.width.toFloat(), bitmap.height.toFloat(), paint)
        paint.color = Color.WHITE
        canvas.drawText("Frame ${sequence++}", 12f, baseline, paint)
        return bitmap
    }

    private fun drawBars(top: Float, bottom: Float) {
        for ((index, color) in colors.withIndex()) {
            paint.color = color
            val left = (index * bitmap.width / colors.size).toFloat()
            val right = ((index + 1) * bitmap.width / colors.size).toFloat()
            canvas.drawRect(left, top, right, bottom, paint)
        }
    }

    override fun close() = bitmap.recycle()
}

private class StillImage(context: Context, uri: Uri, width: Int, height: Int) : FrameSource {
    private val bitmap = ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) {
        decoder, info, _ ->
        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        val size = info.size
        val limit = maxOf(width, height)
        val longest = maxOf(size.width, size.height)
        if (longest > limit) {
            val scale = limit.toDouble() / longest
            decoder.setTargetSize((size.width * scale).roundToInt().coerceAtLeast(1),
                (size.height * scale).roundToInt().coerceAtLeast(1))
        }
    }

    override fun frame(positionUs: Long): Bitmap = bitmap

    override fun close() = bitmap.recycle()
}

private class VideoFrames(context: Context, uri: Uri, val width: Int, val height: Int) : FrameSource {
    private val retriever = MediaMetadataRetriever()
    private val durationUs: Long
    private val parameters = MediaMetadataRetriever.BitmapParams().apply {
        preferredConfig = Bitmap.Config.ARGB_8888
    }
    private var previous: Bitmap? = null

    init {
        try {
            retriever.setDataSource(context, uri)
            durationUs = 1000 * (retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull()?.takeIf { it in 1..(Long.MAX_VALUE / 1000) }
                ?: error("Video duration is unavailable."))
        } catch (error: Exception) {
            retriever.release()
            throw error
        }
    }

    override fun frame(positionUs: Long): Bitmap? {
        if (positionUs >= durationUs) return null
        previous?.recycle()
        previous = null
        val bitmap = if (Build.VERSION.SDK_INT >= 30) {
            retriever.getScaledFrameAtTime(positionUs, MediaMetadataRetriever.OPTION_CLOSEST,
                width, height, parameters)
        } else {
            retriever.getScaledFrameAtTime(positionUs, MediaMetadataRetriever.OPTION_CLOSEST,
                width, height)
        } ?: error("No decoded video frame.")
        previous = bitmap
        return previous
    }

    override fun close() {
        previous?.recycle()
        retriever.release()
    }
}
