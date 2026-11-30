package org.acit

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import java.util.concurrent.CompletableFuture
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

internal object PlaybackFixture {
    fun verify(context: Context, assets: Context): String {
        val image = insert(context, MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            "acit-test.png", "image/png") { output ->
            val bitmap = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888)
            try {
                bitmap.eraseColor(Color.GREEN)
                check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, output))
            } finally {
                bitmap.recycle()
            }
        }
        try {
            val video = insert(context, MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                "acit-test.mp4", "video/mp4") { output ->
                assets.assets.open("red.mp4").use { it.copyTo(output) }
            }
            try {
                val bars = capture(context, null, 2, 2)
                val imagePixel = capture(context, image, 160, 90)
                val videoPixel = capture(context, video, 160, 90, requireSequential = true)
                check(bars == Color.WHITE) { "Synthetic bars delivered 0x${bars.toUInt().toString(16)}" }
                check(imagePixel == Color.GREEN) { "Still image was not green at center" }
                check(Color.red(videoPixel) > 190 && Color.green(videoPixel) < 55 &&
                    Color.blue(videoPixel) < 55) { "Video was not red at center" }
                return "synthetic, PNG and sequential H.264 pixels reached the headless consumer with frame metadata"
            } finally {
                context.contentResolver.delete(video, null, null)
            }
        } finally {
            context.contentResolver.delete(image, null, null)
        }
    }

    private fun insert(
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
        val uri = checkNotNull(resolver.insert(collection, values))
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

    private fun capture(context: Context, uri: Uri?, x: Int, y: Int, requireSequential: Boolean = false): Int {
        val worker = Executors.newSingleThreadScheduledExecutor()
        val received = CompletableFuture<Int>()
        val bitmap = Bitmap.createBitmap(320, 180, Bitmap.Config.ARGB_8888)
        var next = 0L
        val config = PlaybackConfig(uri, 320, 180, 15, false, requireSequentialVideo = requireSequential)
        val playback = Playback(context, config, worker,
            Handler(Looper.getMainLooper()), null, { message ->
                received.completeExceptionally(IllegalStateException(message))
            }, PlaybackSink { pixels, width, height, stride, sequence, presentationNs ->
                check(width == 320 && height == 180 && stride == bitmap.rowBytes)
                check(pixels.isReadOnly && pixels.remaining() == stride * height)
                check(sequence == next && presentationNs == next * 1_000_000_000 / 15)
                bitmap.copyPixelsFromBuffer(pixels)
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
