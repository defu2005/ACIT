package org.acit.cameratest

import android.media.Image
import androidx.camera.core.ImageProxy
import org.acit.CameraFixture
import java.nio.ByteBuffer

internal class NativeYuvConsumer : AutoCloseable {
    private var handle = 0L
    private var firstTimestamp = 0L
    private var sequence = 0L
    private var closed = false

    fun inspect(image: Image): CameraFixture.YuvSample {
        val planes = image.planes
        return inspect(image.width, image.height, image.timestamp,
            Array(3) { planes[it].buffer.slice() },
            IntArray(6) { index ->
                val plane = planes[index / 2]
                if (index % 2 == 0) plane.rowStride else plane.pixelStride
            })
    }

    fun inspect(image: ImageProxy): CameraFixture.YuvSample {
        val planes = image.planes
        return inspect(image.width, image.height, image.imageInfo.timestamp,
            Array(3) { planes[it].buffer.slice() },
            IntArray(6) { index ->
                val plane = planes[index / 2]
                if (index % 2 == 0) plane.rowStride else plane.pixelStride
            })
    }

    @Synchronized
    fun inspect(width: Int, height: Int, timestamp: Long, buffers: Array<ByteBuffer>,
        layout: IntArray): CameraFixture.YuvSample {
        check(!closed && timestamp > 0)
        if (handle == 0L) {
            handle = NativeCamera.createYuv(width, height, nv21 = buffers.size == 2)
            check(handle != 0L) { "Could not start the native YUV session." }
            firstTimestamp = timestamp
        }
        val elapsed = timestamp - firstTimestamp
        val pixel = NativeCamera.inspectYuv(handle, buffers, layout, width, height, sequence, elapsed)
        check(pixel >= 0) { "Native YUV consumer rejected frame $sequence with result ${-pixel}." }
        val evidence = " native_sequence=${sequence++} native_presentation_ns=$elapsed"
        return CameraFixture.YuvSample(pixel ushr 16, pixel ushr 8 and 255, pixel and 255, evidence)
    }

    @Synchronized
    override fun close() {
        if (handle != 0L) NativeCamera.closeYuv(handle)
        handle = 0
        closed = true
    }
}
