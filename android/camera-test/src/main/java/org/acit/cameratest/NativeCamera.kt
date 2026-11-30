package org.acit.cameratest

internal object NativeCamera {
    init {
        System.loadLibrary("acit_camera_test")
    }

    external fun verify(front: Boolean, expectRed: Boolean): String
}
