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
    data class Consumer(val pid: Int, val uid: Int)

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
            val pid = deliver(context, redVideo, bound.get(10, TimeUnit.SECONDS), received, consumerUid)
            return Consumer(pid, consumerUid)
        } finally {
            context.unbindService(connection)
        }
    }

    private fun deliver(context: Context, video: Uri, remote: Messenger, received: CompletableFuture<Int>,
        consumerUid: Int): Int {
        val config = PlaybackConfig(video, 320, 180, 15, false, requireSequentialVideo = true)
        return SharedMemory.create("acit-test-rgba", config.width * config.height * 4).use { shared ->
            val mapped = shared.mapReadWrite()
            val worker = Executors.newSingleThreadScheduledExecutor()
            try {
                check(shared.setProtect(OsConstants.PROT_READ))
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
                var expected = 0L
                val playback = Playback(context, config, worker, main, null, { message ->
                    received.completeExceptionally(IllegalStateException(message))
                }, PlaybackSink { pixels, width, height, stride, sequence, time ->
                    if (received.isDone) return@PlaybackSink
                    check(stride == width * 4 && pixels.remaining() == mapped.capacity())
                    check(sequence == expected)
                    mapped.clear()
                    mapped.put(pixels)
                    remote.send(Message.obtain().apply {
                        replyTo = callback
                        data = Bundle().apply {
                            putParcelable("pixels", shared)
                            putInt("width", width)
                            putInt("height", height)
                            putInt("stride", stride)
                            putLong("sequence", sequence)
                            putLong("timestamp_ns", time)
                        }
                    })
                    // The producer cannot reuse the shared slot until the consumer returns.
                    val reply = checkNotNull(replies.poll(5, TimeUnit.SECONDS)) { "Consumer reply timed out." }
                    check(!reply.containsKey("error")) { reply.getString("error").orEmpty() }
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
                    received.get(25, TimeUnit.SECONDS)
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
