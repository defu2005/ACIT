# Benchmark

Linux x86_64, GCC 14.2.0 Release, FFmpeg 7.1.5 Debian package, 300 FFmpeg synthetic RGBA frames through a kernel pipe to the native consumer. Output went to the null device. The run includes FFmpeg startup, pattern generation, conversion and interprocess transfer.

| Resolution | Fixture rate | Elapsed | Throughput | Undelivered |
| --- | ---: | ---: | ---: | ---: |
| 1280×720 | 30 FPS | 1.267 s | 236.74 FPS | 0 |
| 1920×1080 | 30 FPS | 1.821 s | 164.72 FPS | 0 |
| 1920×1080 | 60 FPS | 1.762 s | 170.26 FPS | 0 |

Reproduce with `python3 tools/benchmark.py build/host --size WIDTHxHEIGHT --fps RATE --frames 300`. This unpaced test measures host pipeline throughput. Mobile display latency, GPU/CPU utilization, memory, real-time drops, battery/thermal behavior and the 24-hour soak have no evidence.

## Mobile playback diagnostics

Android and iOS report measured delivery FPS from the first and latest callback arrival on a monotonic clock. The estimate restarts after pause or resume. The per-frame time to callback covers source frame acquisition, rendering and delivery to the native callback. The displayed drop count covers the preview queue. These measurements describe the app pipeline. Sensor-to-display latency and device benchmark runs remain separate acceptance items.

## Mobile benchmark harness

The Android instrumentation option `-e benchmark true` and iOS `PlaybackBenchmarkTests` each measure 60 consecutive synthetic RGBA callbacks at 720p/30, 1080p/30 and 1080p/60. Each run checks dimensions, sequence and media timestamps, then reports delivered FPS, elapsed time to first callback and p95 absolute deviation from the nominal callback interval. The measurements use headless playback, including source draw, conversion and the native callback. CI keeps the logs and the XCTest result bundle.

Run the same probes on a provisioned phone or tablet to collect hardware results. The AVD and iOS Simulator measure their own runtime environments. GPU load, battery, thermal behavior, long soak and physical-device performance still need separate collection.
