package org.acit

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.provider.MediaStore
import java.util.UUID
import java.util.concurrent.CompletableFuture
import java.util.concurrent.CancellationException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

internal object PlaybackFixture {
    fun insertGreenImage(context: Context): Uri =
        insert(context, MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            "acit-test-${UUID.randomUUID()}.png", "image/png") { output ->
            val bitmap = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888)
            try {
                bitmap.eraseColor(Color.GREEN)
                check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, output))
            } finally {
                bitmap.recycle()
            }
        }

    fun verify(context: Context, assets: Context, independentConsumer: Boolean): String {
        val image = insertGreenImage(context)
        try {
            val video = insert(context, MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                "acit-test.mp4", "video/mp4") { output ->
                assets.assets.open("red.mp4").use { it.copyTo(output) }
            }
            try {
                val bars = capture(context, null, 2, 2)
                val mirroredBars = capture(context, null, 2, 2, mirror = true)
                val rotatedTop = capture(context, null, 160, 10, quarterTurns = 1)
                val rotatedBottom = capture(context, null, 160, 170, quarterTurns = 1)
                val imagePixel = capture(context, image, 160, 90)
                val fitEdge = capture(context, image, 8, 90)
                val fillEdge = capture(context, image, 8, 90, fill = true)
                val videoPixel = capture(context, video, 160, 90, requireSequential = true)
                val exactVideoPixel = capture(context, video, 32, 24, requireSequential = true,
                    outputWidth = 64, outputHeight = 48)
                check(bars == Color.WHITE) { "Synthetic bars delivered 0x${bars.toUInt().toString(16)}" }
                check(mirroredBars == Color.BLUE) { "Mirrored synthetic bars did not begin with blue" }
                check(rotatedTop == Color.WHITE && rotatedBottom == Color.BLUE) {
                    "Clockwise rotation did not move the first and last bars to the top and bottom."
                }
                check(imagePixel == Color.GREEN) { "Still image was not green at center" }
                check(fitEdge == Color.BLACK && fillEdge == Color.GREEN) {
                    "Still image aspect fit or fill produced incorrect edge pixels."
                }
                check(Color.red(videoPixel) > 190 && Color.green(videoPixel) < 55 &&
                    Color.blue(videoPixel) < 55) { "Video was not red at center" }
                check(exactVideoPixel == videoPixel && Color.alpha(exactVideoPixel) == 255) {
                    "Native-size AVC delivery did not preserve the decoded center pixel."
                }
                verifySequentialTimeline(context, assets)
                verifyRotatedVideo(context, assets)
                verifyInvalidMediaRecovery(context, image, video)
                val previewDrops = verifyPreviewBackpressure(context)
                val consumer = ProcessPlaybackFixture.verify(context, video)
                val external = if (independentConsumer) {
                    val independent = ProcessPlaybackFixture.verify(context, video, FrameConsumerService.CAMERA_TEST_PACKAGE)
                    " Separate camera-test APK process ${independent.pid} verified three shared-memory H.264 frames. " +
                        "producer_uid=${Process.myUid()} consumer_uid=${independent.uid}. " +
                        "ipc_layouts=RGBA8888:${consumer.width}x${consumer.height},${independent.width}x${independent.height} " +
                        "ipc_rejected=BGRA8888,1281x360."
                } else ""
                return "synthetic, mirrored and rotated bars, PNG fit/fill and sequential H.264 pixels reached the headless consumer with frame metadata. " +
                    "The red/blue fixture advanced by PTS, reached EOF and rewound to red. " +
                    "Sequential playback applied H.264 track rotation and a user rotation. Damaged PNG and MP4 reported errors and recovered. " +
                    "The headless sink continued while preview dropped $previewDrops frames and recovered. " +
                    "Repeated start, pause and resume preserved playback sequence. " +
                    "Consumer process ${consumer.pid} verified three shared-memory H.264 frames.$external"
            } finally {
                context.contentResolver.delete(video, null, null)
            }
        } finally {
            context.contentResolver.delete(image, null, null)
        }
    }

    private fun verifyInvalidMediaRecovery(context: Context, validImage: Uri, validVideo: Uri) {
        val fixtures = listOf(
            Triple(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, "image/png", "Cannot decode the selected image."),
            Triple(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, "video/mp4", "Cannot open the selected video."),
        )
        for ((collection, mime, message) in fixtures) {
            val bad = insert(context, collection, "acit-invalid.${mime.substringAfter('/')}", mime) {
                it.write(byteArrayOf(0, 1, 2, 3))
            }
            try {
                val result = runCatching { capture(context, bad, 160, 90) }
                val error = result.exceptionOrNull()?.cause
                check(error is IllegalStateException && error.message == message) {
                    "Expected $message Received ${result.exceptionOrNull()}."
                }
            } finally {
                context.contentResolver.delete(bad, null, null)
            }
        }
        check(capture(context, validImage, 160, 90) == Color.GREEN)
        val pixel = capture(context, validVideo, 160, 90, requireSequential = true)
        check(Color.red(pixel) > 190 && Color.green(pixel) < 55 && Color.blue(pixel) < 55)
    }

    private fun verifyPreviewBackpressure(context: Context): Long {
        val main = Handler(Looper.getMainLooper())
        val worker = Executors.newSingleThreadScheduledExecutor()
        val previewEntered = CountDownLatch(1)
        val releasePreview = CountDownLatch(1)
        val headlessProgress = CompletableFuture<Unit>()
        val headlessResumed = CompletableFuture<Unit>()
        val previewRecovered = CompletableFuture<Long>()
        val config = PlaybackConfig(null, 320, 180, 30, false)
        var firstPreview = true
        var nextSequence = 0L
        var resumeSequence = Long.MAX_VALUE
        val playback = Playback(context, config, worker, main, { bitmap, message ->
            try {
                check(bitmap.getPixel(2, 2) == Color.WHITE)
                if (firstPreview) {
                    firstPreview = false
                    previewEntered.countDown()
                    check(releasePreview.await(15, TimeUnit.SECONDS)) { "Preview was not released." }
                } else {
                    val drops = message.substringBefore(" preview drops").substringAfterLast(' ').toLong()
                    check(drops > 0) { "Preview reported no drops during a blocked UI callback." }
                    previewRecovered.complete(drops)
                }
            } catch (failure: Exception) {
                previewRecovered.completeExceptionally(failure)
            } finally {
                bitmap.recycle()
            }
        }, { message ->
            val failure = IllegalStateException(message)
            headlessProgress.completeExceptionally(failure)
            headlessResumed.completeExceptionally(failure)
            previewRecovered.completeExceptionally(failure)
        }, PlaybackSink { pixels, width, height, stride, sequence, timestamp ->
            check(pixels.isReadOnly && width == 320 && height == 180 && stride >= width * 4)
            check(sequence == nextSequence++ && timestamp == sequence * 1_000_000_000L / 30)
            if (previewEntered.count == 0L && sequence >= 4L) headlessProgress.complete(Unit)
            if (sequence > resumeSequence) headlessResumed.complete(Unit)
        })
        try {
            playback.start()
            playback.start()
            headlessProgress.get(10, TimeUnit.SECONDS)
            playback.setPaused(true)
            playback.setPaused(true)
            val pausedAt = worker.submit<Long> { nextSequence }.get(5, TimeUnit.SECONDS)
            worker.schedule({
                check(nextSequence == pausedAt) { "The paused session delivered another frame." }
                resumeSequence = pausedAt
            }, 125, TimeUnit.MILLISECONDS).get(5, TimeUnit.SECONDS)
            playback.setPaused(false)
            playback.setPaused(false)
            releasePreview.countDown()
            headlessResumed.get(10, TimeUnit.SECONDS)
            return previewRecovered.get(10, TimeUnit.SECONDS)
        } finally {
            releasePreview.countDown()
            playback.stop()
            worker.shutdown()
            check(worker.awaitTermination(10, TimeUnit.SECONDS)) { "Playback worker did not stop." }
        }
    }

    private fun verifySequentialTimeline(context: Context, assets: Context) {
        val uri = insert(context, MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
            "acit-timeline.mp4", "video/mp4") { output ->
            assets.assets.open("red-blue.mp4").use { it.copyTo(output) }
        }
        try {
            var remainingChecks = Int.MAX_VALUE
            FrameSource.open(context, uri, 64, 48, requireSequentialVideo = true,
                isCancelled = { --remainingChecks == 0 }).use { source ->
                remainingChecks = 2
                val failure = runCatching { source.frame(0) }.exceptionOrNull()
                check(failure is CancellationException) { "Decoder ignored cancellation during frame acquisition." }
            }
            FrameSource.open(context, uri, 64, 48, requireSequentialVideo = true).use { source ->
                fun center(timestampUs: Long): Int {
                    val bitmap = checkNotNull(source.frame(timestampUs))
                    check(bitmap.width == 64 && bitmap.height == 48)
                    return bitmap.getPixel(32, 24)
                }
                fun checkRed(pixel: Int) {
                    check(Color.red(pixel) > 190 && Color.green(pixel) < 55 && Color.blue(pixel) < 55) {
                        "Expected red at the start of the sequential fixture."
                    }
                }
                checkRed(center(0))
                checkRed(center(200_000))
                checkRed(center(399_999))
                val blue = center(400_000)
                check(Color.blue(blue) > 190 && Color.green(blue) < 55 && Color.red(blue) < 55) {
                    "Expected blue after advancing the sequential fixture."
                }
                check(source.frame(1_000_000) == null) { "The video source should reach EOF." }
                checkRed(center(0))
            }
        } finally {
            context.contentResolver.delete(uri, null, null)
        }
    }

    private fun verifyRotatedVideo(context: Context, assets: Context) {
        val uri = insert(context, MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
            "acit-rotated.mp4", "video/mp4") { output ->
            assets.assets.open("split-color-rotated.mp4").use { it.copyTo(output) }
        }
        try {
            FrameSource.open(context, uri, 48, 64, requireSequentialVideo = true).use { source ->
                check(source.trackQuarterTurns % 2 == 1) { "The fixture track did not report a 90° orientation." }
            }
            val top = capture(context, uri, 3, 3, requireSequential = true, outputWidth = 48, outputHeight = 64)
            val bottom = capture(context, uri, 24, 52, requireSequential = true, outputWidth = 48, outputHeight = 64)
            val letterbox = capture(context, uri, 3, 3, requireSequential = true, outputWidth = 64, outputHeight = 48)
            val userRotation = capture(context, uri, 3, 3, requireSequential = true, quarterTurns = 1,
                outputWidth = 64, outputHeight = 48)
            check(letterbox == Color.BLACK) { "Track rotation did not letterbox the landscape output." }
            check(Color.red(top) > 190 && Color.green(top) < 55 && Color.blue(top) < 55) {
                "The rotated portrait frame did not place red at the top."
            }
            for (pixel in listOf(bottom, userRotation)) {
                check(Color.blue(pixel) > 190 && Color.green(pixel) < 55 && Color.red(pixel) < 55) {
                    "The track and user rotations did not place blue in the expected region."
                }
            }
        } finally {
            context.contentResolver.delete(uri, null, null)
        }
    }

    fun insert(
        context: Context,
        collection: Uri,
        name: String,
        mime: String,
        write: (java.io.OutputStream) -> Unit,
    ): Uri {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, mime)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri = checkNotNull(resolver.insert(collection, values)) {
            "MediaStore refused to create $name in $collection."
        }
        try {
            checkNotNull(resolver.openOutputStream(uri)).use(write)
            check(resolver.update(uri, ContentValues().apply {
                put(MediaStore.MediaColumns.IS_PENDING, 0)
            }, null, null) == 1)
            return uri
        } catch (failure: Throwable) {
            resolver.delete(uri, null, null)
            throw failure
        }
    }

    private fun capture(
        context: Context, uri: Uri?, x: Int, y: Int, requireSequential: Boolean = false, fill: Boolean = false,
        mirror: Boolean = false, outputWidth: Int = 320, outputHeight: Int = 180, quarterTurns: Int = 0,
    ): Int {
        val worker = Executors.newSingleThreadScheduledExecutor()
        val received = CompletableFuture<Int>()
        val bitmap = Bitmap.createBitmap(outputWidth, outputHeight, Bitmap.Config.ARGB_8888)
        val labelRows = bitmap.height / 5
        val label = if (uri == null && quarterTurns == 0) IntArray(bitmap.width * labelRows) else null
        var previousLabel: Int? = null
        var next = 0L
        val config = PlaybackConfig(uri, outputWidth, outputHeight, 15, false,
            quarterTurns = quarterTurns, mirror = mirror, fill = fill,
            requireSequentialVideo = requireSequential)
        val playback = Playback(context, config, worker,
            Handler(Looper.getMainLooper()), null, { message ->
                received.completeExceptionally(IllegalStateException(message))
            }, PlaybackSink { pixels, width, height, stride, sequence, presentationNs ->
                check(width == outputWidth && height == outputHeight && stride == bitmap.rowBytes)
                check(pixels.isReadOnly && pixels.remaining() == stride * height)
                check(sequence == next && presentationNs == next * 1_000_000_000 / 15)
                bitmap.copyPixelsFromBuffer(pixels)
                if (label != null) {
                    bitmap.getPixels(label, 0, width, 0, height - labelRows, width, labelRows)
                    val hash = label.contentHashCode()
                    check(hash != previousLabel) { "The synthetic frame label did not advance." }
                    previousLabel = hash
                }
                if (++next == 3L) received.complete(bitmap.getPixel(x, y))
            })
        try {
            playback.start()
            return received.get(35, TimeUnit.SECONDS)
        } finally {
            playback.stop()
            worker.shutdown()
            if (worker.awaitTermination(10, TimeUnit.SECONDS)) bitmap.recycle()
        }
    }
}
