package org.acit

import android.content.Context
import android.os.BatteryManager
import android.os.Debug
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log
import java.util.Locale
import java.util.concurrent.CompletableFuture
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

internal data class PlaybackResourceSample(val cpuMs: Long, val pssKiB: Int) {
    companion object {
        fun read(): PlaybackResourceSample {
            val memory = Debug.MemoryInfo()
            Debug.getMemoryInfo(memory)
            return PlaybackResourceSample(Process.getElapsedCpuTime(), memory.totalPss)
        }
    }
}

internal object PlaybackSoak {
    private const val FPS = 30
    private const val WIDTH = 1280
    private const val HEIGHT = 720
    private const val CHECKPOINT_NS = 60_000_000_000L

    fun run(context: Context, seconds: Long): String {
        require(seconds in 1..86_400) { "soak_seconds must be between 1 and 86400" }
        val power = context.getSystemService(PowerManager::class.java)
        val wakeLock = power.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "ACIT:PlaybackSoak")
        wakeLock.setReferenceCounted(false)
        wakeLock.acquire((seconds + 180) * 1_000)
        try {
            val report = runContinuous(context, seconds, power)
            check(wakeLock.isHeld) { "Soak wake lock expired before the run completed." }
            return report
        } finally {
            if (wakeLock.isHeld) wakeLock.release()
        }
    }

    private fun runContinuous(context: Context, seconds: Long, power: PowerManager): String {
        val battery = context.getSystemService(BatteryManager::class.java)
        val conditionsBefore = conditions(battery, power)
        val before = PlaybackResourceSample.read()
        val continuous = measure(context, durationNs = seconds * 1_000_000_000L)
        val after = PlaybackResourceSample.read()
        val conditionsAfter = conditions(battery, power)
        val restartTimes = List(3) { measure(context, durationNs = 0L).startupMs }
        return String.format(Locale.ROOT,
            "android seconds=%d frames=%d elapsed_ms=%.1f startup_ms=%.1f max_callback_gap_ms=%.1f checkpoints=%d " +
                "restart_startup_ms=%s cpu_ms=%d pss_kib_before=%d pss_kib_after=%d peak_sampled_pss_kib=%d " +
                "model=%s api=%d abi=%s conditions_before=[%s] conditions_after=[%s]",
            seconds, continuous.frameCount, continuous.elapsedNs / 1_000_000.0, continuous.startupMs,
            continuous.maxGapNs / 1_000_000.0, continuous.checkpointCount,
            restartTimes.joinToString(",") { String.format(Locale.ROOT, "%.1f", it) },
            after.cpuMs - before.cpuMs, before.pssKiB, after.pssKiB,
            maxOf(before.pssKiB, after.pssKiB, continuous.peakPssKiB),
            android.os.Build.MODEL.replace(' ', '_'), android.os.Build.VERSION.SDK_INT,
            android.os.Build.SUPPORTED_ABIS.first(), conditionsBefore, conditionsAfter)
    }

    private fun conditions(battery: BatteryManager, power: PowerManager): String {
        val capacity = battery.getLongProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
            .takeIf { it in 0L..100L }
        val charge = battery.getLongProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER)
            .takeIf { it >= 0L }
        return "thermal_status=${power.currentThermalStatus} battery_percent=${capacity ?: "unavailable"} " +
            "battery_charge_uah=${charge ?: "unavailable"} charging=${battery.isCharging}"
    }

    private data class Measurement(
        val frameCount: Long, val elapsedNs: Long, val startupMs: Double, val peakPssKiB: Int,
        val checkpointCount: Int, val maxGapNs: Long,
    )

    private fun measure(context: Context, durationNs: Long): Measurement {
        val power = context.getSystemService(PowerManager::class.java)
        val executor = Executors.newSingleThreadScheduledExecutor()
        val result = CompletableFuture<Measurement>()
        val start = SystemClock.elapsedRealtimeNanos()
        var count = 0L
        var first = 0L
        var last = 0L
        var maxGap = 0L
        var checkpoint = start + CHECKPOINT_NS
        var checkpointCount = 0
        var peakPss = 0
        val playback = Playback(context, PlaybackConfig(null, WIDTH, HEIGHT, FPS, false),
            executor, Handler(Looper.getMainLooper()), null,
            { result.completeExceptionally(IllegalStateException(it)) },
            PlaybackSink { pixels, width, height, stride, sequence, timestamp ->
                if (!result.isDone) {
                    val now = SystemClock.elapsedRealtimeNanos()
                    check(width == WIDTH && height == HEIGHT && stride >= WIDTH * 4)
                    check(pixels.remaining() == stride * HEIGHT)
                    check(sequence == count && timestamp == count * 1_000_000_000L / FPS)
                    check(now > last) { "Callback clock did not advance." }
                    check((0..3).all { channel -> pixels.get(2 * stride + 2 * 4 + channel) == 0xff.toByte() }) {
                        "Synthetic white region changed."
                    }
                    if (count++ == 0L) first = now else maxGap = maxOf(maxGap, now - last)
                    last = now
                    if (now >= checkpoint) {
                        checkpointCount++
                        val state = PlaybackResourceSample.read()
                        peakPss = maxOf(peakPss, state.pssKiB)
                        Log.i("ACITSoak", "frames=$count pss_kib=${state.pssKiB} cpu_ms=${state.cpuMs} " +
                            "thermal_status=${power.currentThermalStatus}")
                        checkpoint = now + CHECKPOINT_NS
                    }
                    if (count >= 3 && now - first >= durationNs) {
                        result.complete(Measurement(count, now - first, (first - start) / 1_000_000.0,
                            peakPss, checkpointCount, maxGap))
                    }
                }
            })
        try {
            playback.start()
            return result.get(durationNs / 1_000_000_000L + 30, TimeUnit.SECONDS)
        } finally {
            playback.stop()
            executor.shutdown()
            check(executor.awaitTermination(5, TimeUnit.SECONDS)) { "Soak playback worker did not terminate." }
        }
    }
}
