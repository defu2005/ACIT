package org.acit

import android.content.Context
import android.graphics.Bitmap
import android.os.Handler
import android.util.Log
import java.util.concurrent.ScheduledExecutorService

internal enum class PlaybackBackend(private val label: String) {
    CAMERA_API("Camera API test adapters"),
    FRAMES("Frame delivery"),
    HAL("Camera HAL"),
    EMULATION("Camera emulation");

    override fun toString() = label
}

internal class PlaybackBackends(
    private val context: Context,
    private val worker: ScheduledExecutorService,
    private val main: Handler,
) {
    data class Availability(val canStart: Boolean, val detail: String)

    private val bridgeAvailable = try {
        NativeSession.ensureLoaded()
        true
    } catch (failure: LinkageError) {
        Log.e("ACIT", "Could not load the playback bridge", failure)
        false
    }

    fun availability(backend: PlaybackBackend): Availability = when (backend) {
        PlaybackBackend.CAMERA_API -> Availability(false,
            "External test backend. Requires the ACIT camera-test APK, camera access and a test target.")
        PlaybackBackend.HAL -> Availability(false,
            "External lab backend. Requires a registered provider on a verified AOSP test target.")
        PlaybackBackend.FRAMES, PlaybackBackend.EMULATION -> if (bridgeAvailable) {
            val source = if (backend == PlaybackBackend.FRAMES) "Local media or test pattern" else "Test pattern"
            Availability(true, "Available · $source · RGBA8888 · up to 1280 × 720 at 30 FPS target")
        } else {
            Availability(false, "Unavailable. The native playback library failed to load.")
        }
    }

    fun start(
        backend: PlaybackBackend, config: PlaybackConfig,
        onFrame: (Bitmap, String) -> Unit, onEnd: (String) -> Unit,
    ): Playback {
        val status = availability(backend)
        check(status.canStart) { status.detail }
        val source = if (backend == PlaybackBackend.EMULATION) config.copy(uri = null, loop = false) else config
        return Playback(context, source, worker, main, onFrame, onEnd).also { it.start() }
    }
}
