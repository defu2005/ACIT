package org.acit

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageFormat
import android.media.Image
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.os.SystemClock
import java.nio.ByteBuffer

internal object NativeYuv {
    init { System.loadLibrary("acit_android") }

    external fun convert(y: ByteBuffer, yRow: Int, u: ByteBuffer, uRow: Int, v: ByteBuffer,
        vRow: Int, uvStep: Int, standard: Int, full: Boolean, target: Bitmap): Boolean
}

internal class SequentialVideoFrames private constructor(
    private val extractor: MediaExtractor,
    private val codec: MediaCodec,
    private val format: MediaFormat,
    private val durationUs: Long,
    override val trackQuarterTurns: Int,
    private val isCancelled: () -> Boolean,
) : FrameSource {
    override val providesOpaqueSrgb = true

    private data class Decoded(val bitmap: Bitmap, val timestampUs: Long)

    private val bufferInfo = MediaCodec.BufferInfo()
    private var inputEnded = false
    private var outputEnded = false
    private var queuedSamples = 0L
    private var firstPts: Long? = null
    private var lastPts = Long.MIN_VALUE
    private var requestedUs = 0L
    private var current: Decoded? = null
    private var next: Decoded? = null
    private var spare: Bitmap? = null

    override fun frame(positionUs: Long): Bitmap? {
        ensureVideoActive(isCancelled)
        if (positionUs >= durationUs) return null
        if (positionUs < requestedUs) {
            codec.flush()
            extractor.seekTo(0, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
            inputEnded = false
            outputEnded = false
            queuedSamples = 0
            firstPts = null
            lastPts = Long.MIN_VALUE
            clearFrames()
        }
        requestedUs = positionUs
        if (current == null) {
            current = checkNotNull(decode()) { "Decoder ${codec.name} did not produce a video frame." }
        }
        if (next == null) next = decode()
        while (true) {
            val pending = next ?: break
            if (pending.timestampUs > positionUs) break
            spare = current?.bitmap
            current = pending
            next = null
            next = decode()
        }
        return checkNotNull(current).bitmap
    }

    private fun decode(): Decoded? {
        val deadline = SystemClock.elapsedRealtime() + 5_000
        var lastOutputStatus = MediaCodec.INFO_TRY_AGAIN_LATER
        while (!outputEnded) {
            ensureVideoActive(isCancelled)
            check(SystemClock.elapsedRealtime() < deadline) {
                "Timed out decoding a video frame (decoder=${codec.name}, positionUs=$requestedUs, " +
                    "queuedSamples=$queuedSamples, inputEnded=$inputEnded, lastPtsUs=${firstPts?.let { lastPts }}, " +
                    "lastOutputStatus=$lastOutputStatus)."
            }
            if (!inputEnded) queueInput()
            val index = codec.dequeueOutputBuffer(bufferInfo, 10_000)
            if (index < 0) {
                lastOutputStatus = index
                continue
            }
            try {
                outputEnded = bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                ensureVideoActive(isCancelled)
                if (bufferInfo.size == 0) continue
                val pts = bufferInfo.presentationTimeUs
                check(pts >= lastPts) { "The decoder returned unordered presentation timestamps." }
                lastPts = pts
                val origin = firstPts ?: pts.also { firstPts = it }
                val relativePts = Math.subtractExact(pts, origin)
                val output = codec.getOutputFormat(index)
                val transfer = output.integerOr(MediaFormat.KEY_COLOR_TRANSFER,
                    format.integerOr(MediaFormat.KEY_COLOR_TRANSFER, 0))
                check(transfer != MediaFormat.COLOR_TRANSFER_HLG && transfer != MediaFormat.COLOR_TRANSFER_ST2084) {
                    "HDR transfer requires the compatibility decoder."
                }
                val image = checkNotNull(codec.getOutputImage(index)) { "The decoder did not expose YUV pixels." }
                return image.use { frame ->
                    val standard = output.integerOr(MediaFormat.KEY_COLOR_STANDARD,
                        format.integerOr(MediaFormat.KEY_COLOR_STANDARD, 0))
                    val range = output.integerOr(MediaFormat.KEY_COLOR_RANGE,
                        format.integerOr(MediaFormat.KEY_COLOR_RANGE, MediaFormat.COLOR_RANGE_LIMITED))
                    Decoded(convert(frame, standard, range == MediaFormat.COLOR_RANGE_FULL), relativePts)
                }
            } finally {
                codec.releaseOutputBuffer(index, false)
            }
        }
        return null
    }

    private fun queueInput() {
        val index = codec.dequeueInputBuffer(0)
        if (index < 0) return
        val buffer = checkNotNull(codec.getInputBuffer(index))
        val size = extractor.readSampleData(buffer, 0)
        if (size < 0) {
            codec.queueInputBuffer(index, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
            inputEnded = true
        } else {
            check(extractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_ENCRYPTED == 0)
            codec.queueInputBuffer(index, 0, size, extractor.sampleTime, 0)
            queuedSamples++
            extractor.advance()
        }
    }

    private fun convert(image: Image, standard: Int, full: Boolean): Bitmap {
        check(image.format == ImageFormat.YUV_420_888 && image.planes.size == 3)
        val crop = image.cropRect
        check(crop.left >= 0 && crop.top >= 0 && crop.right <= image.width && crop.bottom <= image.height &&
            crop.left % 2 == 0 && crop.top % 2 == 0 &&
            crop.width() > 0 && crop.height() > 0 && crop.width().toLong() * crop.height() <= MAX_PIXELS)
        val (y, u, v) = image.planes
        check(y.pixelStride == 1 && u.pixelStride == v.pixelStride)
        val compatible = spare?.takeIf { it.width == crop.width() && it.height == crop.height() }
        if (compatible == null) spare?.recycle()
        val target = compatible ?: Bitmap.createBitmap(crop.width(), crop.height(), Bitmap.Config.ARGB_8888)
        spare = target
        check(NativeYuv.convert(y.crop(crop.left, crop.top), y.rowStride,
            u.crop(crop.left / 2, crop.top / 2), u.rowStride, v.crop(crop.left / 2, crop.top / 2),
            v.rowStride, u.pixelStride, standard, full, target)) { "Unsupported video plane layout." }
        spare = null
        return target
    }

    private fun Image.Plane.crop(x: Int, y: Int): ByteBuffer {
        val view = buffer.duplicate()
        val offset = view.position().toLong() + y.toLong() * rowStride + x.toLong() * pixelStride
        check(offset in 0 until view.limit().toLong())
        view.position(offset.toInt())
        return view.slice()
    }

    private fun clearFrames() {
        current?.bitmap?.recycle()
        next?.bitmap?.recycle()
        spare?.recycle()
        current = null
        next = null
        spare = null
    }

    override fun close() {
        try {
            codec.release()
        } finally {
            try {
                extractor.release()
            } finally {
                clearFrames()
            }
        }
    }

    companion object {
        private const val MAX_PIXELS = 4096L * 2160L

        internal fun decoderNameFor(context: Context, uri: Uri): String? {
            val extractor = MediaExtractor()
            try {
                extractor.setDataSource(context, uri, null)
                return findDecoder(extractor.getTrackFormat(extractor.firstVideoTrack()))
            } finally {
                extractor.release()
            }
        }

        fun open(context: Context, uri: Uri, isCancelled: () -> Boolean): SequentialVideoFrames {
            ensureVideoActive(isCancelled)
            val extractor = MediaExtractor()
            var codec: MediaCodec? = null
            try {
                extractor.setDataSource(context, uri, null)
                val track = extractor.firstVideoTrack()
                extractor.selectTrack(track)
                val format = extractor.getTrackFormat(track)
                val rotation = format.integerOr(MediaFormat.KEY_ROTATION, 0)
                check(rotation in 0..270 && rotation % 90 == 0) { "Video track rotation is not a quarter turn." }
                val width = format.getInteger(MediaFormat.KEY_WIDTH)
                val height = format.getInteger(MediaFormat.KEY_HEIGHT)
                check(width in 1..8192 && height in 1..8192 && width.toLong() * height <= MAX_PIXELS)
                val duration = format.getLong(MediaFormat.KEY_DURATION)
                check(duration > 0)
                ensureVideoActive(isCancelled)
                val decoderName = checkNotNull(findDecoder(format)) {
                    "No sequential decoder supports the video track at ${width}x$height."
                }
                val decoder = MediaCodec.createByCodecName(decoderName)
                codec = decoder
                decoder.configure(format, null, null, 0)
                decoder.start()
                ensureVideoActive(isCancelled)
                return SequentialVideoFrames(extractor, decoder, format, duration, rotation / 90, isCancelled)
            } catch (failure: Exception) {
                runCatching { codec?.release() }.exceptionOrNull()?.let(failure::addSuppressed)
                runCatching { extractor.release() }.exceptionOrNull()?.let(failure::addSuppressed)
                throw failure
            }
        }

        private fun MediaExtractor.firstVideoTrack(): Int =
            (0 until trackCount).firstOrNull {
                getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("video/") == true
            } ?: error("No video track.")

        private fun findDecoder(format: MediaFormat): String? {
            if (format.integerOr(MediaFormat.KEY_ROTATION, 0) != 0) {
                format.setInteger(MediaFormat.KEY_ROTATION, 0)
            }
            format.setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible)
            return MediaCodecList(MediaCodecList.REGULAR_CODECS).findDecoderForFormat(format)
        }

        private fun MediaFormat.integerOr(key: String, fallback: Int): Int =
            if (containsKey(key)) getInteger(key) else fallback
    }
}
