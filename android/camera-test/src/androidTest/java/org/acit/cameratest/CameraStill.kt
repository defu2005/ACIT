package org.acit.cameratest

import android.graphics.BitmapFactory
import android.graphics.Color
import android.util.Size

internal fun inspectCameraJpeg(bytes: ByteArray, expectRed: Boolean, expectedSize: Size? = null): String {
    val options = BitmapFactory.Options()
    val bitmap = checkNotNull(BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)) {
        "Could not decode camera JPEG."
    }
    try {
        check(options.outMimeType == "image/jpeg") { "Unexpected still format: ${options.outMimeType}" }
        if (expectedSize != null) check(bitmap.width == expectedSize.width && bitmap.height == expectedSize.height)
        val pixel = bitmap.getPixel(bitmap.width / 2, bitmap.height / 2)
        val red = Color.red(pixel)
        val green = Color.green(pixel)
        val blue = Color.blue(pixel)
        check(!expectRed || (red >= 175 && green <= 75 && blue <= 75)) {
            "Rear fixture is not red in camera JPEG: $red,$green,$blue"
        }
        return "jpeg=${bitmap.width}x${bitmap.height} jpeg_RGB=$red,$green,$blue"
    } finally {
        bitmap.recycle()
    }
}

internal fun isRedFixtureYuv(y: Int, u: Int, v: Int): Boolean =
    y in 40..120 && u in 55..130 && v >= 185 && v - u >= 65
