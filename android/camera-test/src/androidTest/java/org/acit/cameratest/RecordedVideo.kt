package org.acit.cameratest

import android.graphics.Color
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.MediaMetadataRetriever
import android.media.MediaRecorder
import android.util.Size
import java.io.File

internal fun recordingSize(manager: CameraManager, id: String): Size {
    val sizes = manager.getCameraCharacteristics(id).get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
        ?.getOutputSizes(MediaRecorder::class.java).orEmpty()
    return sizes.firstOrNull { it.width == 640 && it.height == 480 }
        ?: sizes.filter { it.width in 320..1280 && it.height in 240..720 }
            .maxByOrNull { it.width * it.height }
        ?: error("Camera $id exposes no supported recording size")
}

internal fun inspectRecordedVideo(file: File, expectRed: Boolean, expectedSize: Size? = null): String =
    MediaMetadataRetriever().use { reader ->
        reader.setDataSource(file.absolutePath)
        val durationMs = reader.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
            ?.toLongOrNull() ?: error("Recorded video has no duration")
        check(durationMs >= 500) { "Recorded video is only ${durationMs}ms" }
        val frame = checkNotNull(reader.getFrameAtTime(durationMs * 500, MediaMetadataRetriever.OPTION_CLOSEST)) {
            "Recorded video has no decodable frame"
        }
        try {
            if (expectedSize != null) check(frame.width == expectedSize.width && frame.height == expectedSize.height)
            val pixel = frame.getPixel(frame.width / 2, frame.height / 2)
            val red = Color.red(pixel)
            val green = Color.green(pixel)
            val blue = Color.blue(pixel)
            check(!expectRed || (red >= 175 && green <= 75 && blue <= 75)) {
                "Rear fixture is not red in recorded video: $red,$green,$blue"
            }
            "video=${frame.width}x${frame.height} duration_ms=$durationMs center_RGB=$red,$green,$blue"
        } finally {
            frame.recycle()
        }
    }
