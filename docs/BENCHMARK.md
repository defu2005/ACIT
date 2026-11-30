# Benchmark

Linux x86_64, GCC 14.2.0 Release, FFmpeg 7.1.5 Debian package, 300 FFmpeg synthetic RGBA frames through a kernel pipe to the native consumer. Output went to the null device. The run includes FFmpeg startup, pattern generation, conversion and interprocess transfer.

| Resolution | Fixture rate | Elapsed | Throughput | Undelivered |
| --- | ---: | ---: | ---: | ---: |
| 1280×720 | 30 FPS | 1.267 s | 236.74 FPS | 0 |
| 1920×1080 | 30 FPS | 1.821 s | 164.72 FPS | 0 |
| 1920×1080 | 60 FPS | 1.762 s | 170.26 FPS | 0 |

Reproduce with `python3 tools/benchmark.py build/host --size WIDTHxHEIGHT --fps RATE --frames 300`. This unpaced test measures host pipeline throughput. Mobile display latency, GPU/CPU utilization, memory, real-time drops, battery/thermal behavior and the 24-hour soak have no evidence.
