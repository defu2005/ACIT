package org.acit

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Message
import android.os.Messenger
import android.os.Process
import android.os.SharedMemory
import android.system.OsConstants
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.CompletableFuture
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

internal object ProcessPlaybackFixture {
    data class Consumer(val pid: Int, val uid: Int, val width: Int, val height: Int)

    fun verify(context: Context, redVideo: Uri, consumerPackage: String = context.packageName): Consumer {
        val consumerUid = context.packageManager.getPackageUid(consumerPackage, 0)
        check((consumerUid == Process.myUid()) == (consumerPackage == context.packageName)) {
            "Unexpected UID for consumer package $consumerPackage."
        }
        val bound = CompletableFuture<Messenger>()
        val received = CompletableFuture<Int>()
        val connection = object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName, binder: IBinder) {
                bound.complete(Messenger(binder))
            }

            override fun onServiceDisconnected(name: ComponentName) {
                received.completeExceptionally(IllegalStateException("The consumer process disconnected."))
            }
        }
        val service = Intent().setClassName(consumerPackage, FrameConsumerService::class.java.name)
        check(context.bindService(service, connection, Context.BIND_AUTO_CREATE))
        try {
            return deliver(context, redVideo, bound.get(10, TimeUnit.SECONDS), received, consumerUid,
                independent = consumerPackage != context.packageName)
        } finally {
            context.unbindService(connection)
        }
    }

    private fun deliver(context: Context, video: Uri, remote: Messenger, received: CompletableFuture<Int>,
        consumerUid: Int, independent: Boolean): Consumer {
        val main = Handler(Looper.getMainLooper())
        val replies = ArrayBlockingQueue<Bundle>(1)
        val callback = Messenger(Handler(main.looper) { response ->
            if (response.sendingUid == consumerUid) {
                replies.offer(response.data)
            } else {
                received.completeExceptionally(IllegalStateException("Unexpected IPC reply sender UID."))
            }
            true
        })
        fun exchange(request: Bundle, operation: Int = 0): Bundle {
            remote.send(Message.obtain().apply {
                what = operation
                replyTo = callback
                data = request
            })
            return checkNotNull(replies.poll(5, TimeUnit.SECONDS)) { "Consumer reply timed out." }
        }
        fun negotiate(format: String, width: Int, height: Int): Bundle =
            exchange(Bundle().apply {
                putString("format", format)
                putInt("width", width)
                putInt("height", height)
            }, FrameConsumerService.NEGOTIATE)

        val width = if (independent) 640 else 320
        val height = if (independent) 360 else 180
        val format = FrameConsumerService.RGBA8888
        if (independent) {
            check(negotiate("BGRA8888", width, height).getString("error") == "Unsupported frame format.")
            check(negotiate(format, 1281, height).getString("error") == "Unsupported frame resolution.")
        }
        val accepted = negotiate(format, width, height)
        check(!accepted.containsKey("error")) { accepted.getString("error").orEmpty() }
        check(accepted.getString("format") == format &&
            accepted.getInt("width") == width && accepted.getInt("height") == height)
        val config = PlaybackConfig(video, width, height, 15, false, requireSequentialVideo = true)
        return SharedMemory.create("acit-test-rgba", config.width * config.height * 4).use { shared ->
            val mapped = shared.mapReadWrite()
            val worker = Executors.newSingleThreadScheduledExecutor()
            try {
                check(shared.setProtect(OsConstants.PROT_READ))
                var expected = 0L
                val playback = Playback(context, config, worker, main, null, { message ->
                    received.completeExceptionally(IllegalStateException(message))
                }, PlaybackSink { pixels, width, height, stride, sequence, time ->
                    if (received.isDone) return@PlaybackSink
                    check(stride == width * 4 && pixels.remaining() == mapped.capacity())
                    check(sequence == expected)
                    mapped.clear()
                    mapped.put(pixels)
                    // The producer cannot reuse the shared slot until the consumer returns.
                    val reply = exchange(Bundle().apply {
                        putParcelable("pixels", shared)
                        putString("format", format)
                        putInt("width", width)
                        putInt("height", height)
                        putInt("stride", stride)
                        putLong("sequence", sequence)
                        putLong("timestamp_ns", time)
                    })
                    check(!reply.containsKey("error")) { reply.getString("error").orEmpty() }
                    check(reply.getString("format") == format)
                    check(reply.getInt("width") == config.width && reply.getInt("height") == config.height)
                    check(reply.getLong("sequence", -1) == expected)
                    check(reply.getLong("timestamp_ns", -1) == expected * 1_000_000_000L / config.fps)
                    val pid = reply.getInt("pid")
                    check(pid > 0 && pid != Process.myPid()) { "The consumer must run in a separate process." }
                    check(reply.getInt("uid", -1) == consumerUid) { "Unexpected consumer UID." }
                    val rgba = checkNotNull(reply.getIntArray("rgba"))
                    check(rgba[0] > 190 && rgba[1] < 55 && rgba[2] < 55 && rgba[3] == 255) {
                        "The remote H.264 pixel was ${rgba.joinToString(",")}."
                    }
                    if (++expected == 3L) received.complete(pid)
                })
                try {
                    playback.start()
                    Consumer(received.get(25, TimeUnit.SECONDS), consumerUid, width, height)
                } finally {
                    playback.stop()
                }
            } finally {
                worker.shutdown()
                check(worker.awaitTermination(10, TimeUnit.SECONDS)) { "IPC playback worker did not stop." }
                SharedMemory.unmap(mapped)
            }
        }
    }
}
