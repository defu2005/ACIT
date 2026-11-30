package org.acit

import android.app.Service
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Message
import android.os.Messenger
import android.os.Process
import android.os.RemoteException
import android.os.SharedMemory

/** Reads the playback frames independently in the debug APK's consumer process. */
class FrameConsumerService : Service() {
    private val receiver by lazy {
        Messenger(Handler(Looper.getMainLooper()) { message ->
            val reply = Message.obtain().apply { data = inspect(message.data) }
            try {
                message.replyTo?.send(reply)
            } catch (_: RemoteException) {
                // The producer already closed the test session.
            }
            true
        })
    }

    override fun onBind(intent: Intent): IBinder = receiver.binder

    @Suppress("DEPRECATION") // The Typed Parcelable overload requires API 33.
    private fun inspect(request: Bundle): Bundle = Bundle().apply {
        try {
            val shared = checkNotNull(request.getParcelable<SharedMemory>("pixels"))
            shared.use {
                val width = request.getInt("width")
                val height = request.getInt("height")
                val stride = request.getInt("stride")
                val sequence = request.getLong("sequence", -1)
                val timestamp = request.getLong("timestamp_ns", -1)
                check(width in 1..1280 && height in 1..720 && stride == width * 4)
                check(shared.size == stride * height && sequence >= 0 && timestamp >= 0)
                val bytes = shared.mapReadOnly()
                try {
                    val center = height / 2 * stride + width / 2 * 4
                    putIntArray("rgba", IntArray(4) { bytes.get(center + it).toInt() and 0xff })
                } finally {
                    SharedMemory.unmap(bytes)
                }
                putInt("width", width)
                putInt("height", height)
                putLong("sequence", sequence)
                putLong("timestamp_ns", timestamp)
                putInt("pid", Process.myPid())
            }
        } catch (failure: Exception) {
            putString("error", failure.toString())
        }
    }
}
