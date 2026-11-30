package org.acit

import java.nio.ByteBuffer

fun interface FrameConsumer {
    // The direct buffer borrows the producer's storage for this synchronous call.
    fun accept(pixels: ByteBuffer, sequence: Long, presentationNs: Long)
}

internal object NativeSession {
    init {
        System.loadLibrary("acit_android")
    }

    fun ensureLoaded() = Unit

    external fun create(): Long
    external fun destroy(handle: Long)
    external fun start(handle: Long, width: Int, height: Int, fps: Int): Int
    external fun pause(handle: Long): Int
    external fun resume(handle: Long): Int
    external fun frameTransform(sourceWidth: Int, sourceHeight: Int, width: Int, height: Int,
        quarterTurns: Int, mirror: Boolean, fill: Boolean, values: FloatArray): Int
    external fun submit(handle: Long, pixels: ByteBuffer, stride: Int, consumer: FrameConsumer): Int
}
