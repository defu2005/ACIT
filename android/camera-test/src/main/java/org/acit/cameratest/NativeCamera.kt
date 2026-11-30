package org.acit.cameratest

import android.view.Surface

internal class NativeStill(val evidence: String, val jpeg: ByteArray, val width: Int, val height: Int)

internal object NativeCamera {
    init {
        System.loadLibrary("acit_camera_test")
    }

    external fun verify(front: Boolean, expectRed: Boolean): NativeStill
    external fun record(cameraId: String, front: Boolean, input: Surface): Long
    external fun preview(cameraId: String, input: Surface, inspect: Runnable)
}
