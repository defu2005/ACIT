package org.acit.cameratest

internal class NativeStill(val evidence: String, val jpeg: ByteArray, val width: Int, val height: Int)

internal object NativeCamera {
    init {
        System.loadLibrary("acit_camera_test")
    }

    external fun verify(front: Boolean, expectRed: Boolean): NativeStill
}
