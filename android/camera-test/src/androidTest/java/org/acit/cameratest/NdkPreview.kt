package org.acit.cameratest

import android.app.Instrumentation
import android.graphics.Bitmap
import android.graphics.Color
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import android.view.Surface
import android.view.SurfaceHolder
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit
import org.acit.CameraFixture

internal object NdkPreview {
    fun verify(test: Instrumentation, activity: CameraTestActivity, facing: Int, expectRed: Boolean): String {
        val manager = activity.getSystemService(CameraManager::class.java)
        val id = checkNotNull(CameraFixture.cameraId(manager, facing)) { "NDK preview camera unavailable" }
        val sizes = manager.getCameraCharacteristics(id).get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
            ?.getOutputSizes(SurfaceHolder::class.java).orEmpty()
        val size = sizes.firstOrNull { it.width == 640 && it.height == 480 }
            ?: sizes.filter { it.width in 1..1280 && it.height in 1..720 }.maxByOrNull { it.width * it.height }
            ?: error("Camera $id exposes no supported preview size")
        val holder = activity.previewSurface.get(10, TimeUnit.SECONDS)
        test.runOnMainSync { holder.setFixedSize(size.width, size.height) }
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10)
        while (true) {
            var ready = false
            test.runOnMainSync {
                val frame = holder.surfaceFrame
                ready = holder.surface.isValid && frame.width() == size.width && frame.height() == size.height
            }
            if (ready) break
            check(System.nanoTime() < deadline) { "NDK preview surface did not resize to $size" }
            Thread.sleep(20)
        }
        var result: String? = null
        NativeCamera.preview(id, holder.surface) { result = inspectSurface(holder.surface, expectRed) }
        return "camera=$id preview=$size ${checkNotNull(result)}"
    }

    private fun inspectSurface(surface: Surface, expectRed: Boolean): String {
        val handler = Handler(Looper.getMainLooper())
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(15)
        while (System.nanoTime() < deadline) {
            val bitmap = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888)
            val copied = CompletableFuture<Int>()
            try {
                PixelCopy.request(surface, bitmap, { copied.complete(it) }, handler)
                val status = copied.get(3, TimeUnit.SECONDS)
                if (status == PixelCopy.SUCCESS) {
                    val pixel = bitmap.getPixel(8, 8)
                    val red = Color.red(pixel)
                    val green = Color.green(pixel)
                    val blue = Color.blue(pixel)
                    if (!expectRed || (red >= 175 && green <= 75 && blue <= 75)) {
                        return "center_RGB=$red,$green,$blue"
                    }
                } else {
                    check(status == PixelCopy.ERROR_SOURCE_NO_DATA || status == PixelCopy.ERROR_TIMEOUT) {
                        "NDK preview PixelCopy failed with status $status"
                    }
                }
            } finally {
                // PixelCopy may still be writing after a timeout.
                if (copied.isDone) bitmap.recycle()
            }
            Thread.sleep(40)
        }
        error("Timed out reading the NDK camera preview fixture")
    }
}
