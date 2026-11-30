package org.acit

import android.graphics.Bitmap

internal object NativeBitmap {
    init {
        NativeSession.ensureLoaded()
    }

    // The bitmap storage is locked only for the synchronous callback.
    external fun submit(handle: Long, bitmap: Bitmap, consumer: FrameConsumer): Int
}
