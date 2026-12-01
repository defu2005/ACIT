package org.acit.cameratest

import android.view.Surface
import java.nio.ByteBuffer

internal class NativeStill(val evidence: String, val jpeg: ByteArray, val width: Int, val height: Int)

internal object NativeCamera {
    init {
        System.loadLibrary("acit_camera_test")
    }

    external fun verify(front: Boolean, expectRed: Boolean): NativeStill
    external fun record(cameraId: String, front: Boolean, input: Surface): Long
    external fun preview(cameraId: String, input: Surface, inspect: Runnable)
    external fun createYuv(width: Int, height: Int, nv21: Boolean): Long
    external fun inspectYuv(handle: Long, buffers: Array<ByteBuffer>, layout: IntArray,
        width: Int, height: Int, sequence: Long, presentationNs: Long): Int
    external fun closeYuv(handle: Long)
}
