package org.acit

import android.app.Activity
import android.app.Instrumentation
import android.graphics.Bitmap
import android.graphics.Color
import android.hardware.camera2.CameraCharacteristics
import android.os.Bundle
import java.nio.ByteBuffer

class FrameDeliveryInstrumentation : Instrumentation() {
    private var cameraFixture: String? = null
    private var playbackFixtures = false
    private var independentConsumer = false
    private var activityFixture = false
    private var benchmark = false
    private var benchmarkAvc = false
    private var soakSeconds: String? = null

    override fun onCreate(arguments: Bundle?) {
        super.onCreate(arguments)
        cameraFixture = arguments?.getString("red_fixture_camera")
        playbackFixtures = arguments?.getString("playback_fixtures") == "true"
        independentConsumer = arguments?.getString("independent_consumer") == "true"
        activityFixture = arguments?.getString("activity_fixture") == "true"
        benchmark = arguments?.getString("benchmark") == "true"
        benchmarkAvc = arguments?.getString("benchmark_avc") == "true"
        soakSeconds = arguments?.getString("soak_seconds")
        start()
    }

    override fun onStart() {
        try {
            verifyDelivery()
            val evidence = cameraFixture?.let { side ->
                val facing = when (side) {
                    "back" -> CameraCharacteristics.LENS_FACING_BACK
                    "front" -> CameraCharacteristics.LENS_FACING_FRONT
                    else -> error("red_fixture_camera must be back or front")
                }
                CameraFixture.verify(targetContext, facing, expectRed = true)
            }
            val playback = if (playbackFixtures) PlaybackFixture.verify(targetContext, context, independentConsumer) else null
            val activity = if (activityFixture) ActivityFixture.verify(this) else null
            val measurements = if (benchmark) PlaybackBenchmark.measure(targetContext) else emptyList()
            val avc = if (benchmarkAvc) PlaybackBenchmark.measureAvc(targetContext, context) else emptyList()
            val transfers = if (benchmark) listOf(
                PlaybackBenchmark.measureTransfer(1280, 720),
                PlaybackBenchmark.measureTransfer(1920, 1080),
            ) else emptyList()
            val soak = soakSeconds?.let { PlaybackSoak.run(targetContext, it.toLong()) }
            finish(Activity.RESULT_OK, Bundle().apply {
                val results = listOfNotNull("RGBA pixels, timestamps, pause/resume, restart and locked Bitmap delivery",
                    evidence, playback, activity)
                putString("stream", results.joinToString("") { "PASS: $it\n" } +
                    measurements.joinToString("") { "BENCHMARK: $it\n" } +
                    avc.joinToString("") { "AVC_BENCHMARK: $it\n" } +
                    transfers.joinToString("") { "TRANSFER: $it\n" } +
                    (soak?.let { "SOAK: $it\n" } ?: ""))
            })
        } catch (failure: Throwable) {
            finish(Activity.RESULT_CANCELED, Bundle().apply {
                putString("stream", failure.stackTraceToString())
            })
        }
    }

    private fun verifyDelivery() {
        val input = Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888)
        val output = Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888)
        val handle = NativeSession.create()
        check(handle != 0L)
        try {
            input.eraseColor(Color.RED)
            input.setPixel(1, 0, Color.GREEN)
            input.setPixel(0, 1, Color.BLUE)
            val bytes = ByteBuffer.allocateDirect(input.byteCount)
            input.copyPixelsToBuffer(bytes)
            var received = 0L
            val consumer = FrameConsumer { pixels, sequence, presentationNs ->
                check(sequence == received)
                check(presentationNs == received * 1_000_000_000 / 30)
                output.copyPixelsFromBuffer(pixels)
                for (x in 0..1) for (y in 0..1) check(output.getPixel(x, y) == input.getPixel(x, y))
                received++
            }
            check(NativeSession.start(handle, 2, 2, 30) == 0)
            check(NativeSession.submit(handle, bytes, input.rowBytes, consumer) == 0)
            check(NativeSession.pause(handle) == 0)
            check(NativeSession.submit(handle, bytes, input.rowBytes, consumer) != 0)
            check(NativeSession.resume(handle) == 0)
            check(NativeSession.submit(handle, bytes, input.rowBytes, consumer) == 0)
            check(NativeBitmap.submit(handle, input, consumer) == 0)
            check(received == 3L)
            val rejected = runCatching {
                NativeBitmap.submit(handle, input, FrameConsumer { _, _, _ -> error("fixture rejected bitmap") })
            }.exceptionOrNull()
            check(rejected is IllegalStateException && rejected.message == "fixture rejected bitmap")
            check(NativeBitmap.submit(handle, input, consumer) != 0)
            check(input.getPixel(0, 0) == Color.RED)
        } finally {
            NativeSession.destroy(handle)
            input.recycle()
            output.recycle()
        }
        val restarted = NativeSession.create()
        try {
            check(NativeSession.start(restarted, 2, 2, 30) == 0)
        } finally {
            NativeSession.destroy(restarted)
        }
    }
}
