import Darwin
import Foundation
import os
import UIKit
import XCTest
@testable import ACIT

struct PlaybackResourceSample {
    private enum ReadError: Error { case getrusage(Int32) }

    let cpuMilliseconds: Double
    let peakResidentBytes: Int64

    static func read() throws -> PlaybackResourceSample {
        var usage = rusage()
        guard getrusage(RUSAGE_SELF, &usage) == 0 else { throw ReadError.getrusage(errno) }
        let seconds = Double(usage.ru_utime.tv_sec) + Double(usage.ru_stime.tv_sec)
        let micros = Double(usage.ru_utime.tv_usec) + Double(usage.ru_stime.tv_usec)
        return PlaybackResourceSample(cpuMilliseconds: seconds * 1_000 + micros / 1_000,
                                      peakResidentBytes: Int64(usage.ru_maxrss))
    }
}

final class PlaybackSoakTests: XCTestCase {
    private enum ProbeError: Error { case finished, invalidFrame, prematureEnd }

    private struct Measurement {
        var count: UInt64 = 0
        var first: UInt64 = 0
        var last: UInt64 = 0
        var maxGap: UInt64 = 0
        var checkpoint: UInt64 = 0
        var checkpointCount = 0
    }

    @MainActor
    func testContinuousDeliveryAndRestart() async throws {
        let setting = ProcessInfo.processInfo.environment["ACIT_SOAK_SECONDS"] ?? "8"
        let seconds = try XCTUnwrap(UInt64(setting))
        guard (1...86_400).contains(seconds) else { throw ProbeError.prematureEnd }
        let device = UIDevice.current
        #if !targetEnvironment(simulator)
        let app = UIApplication.shared
        let previousIdleTimer = app.isIdleTimerDisabled
        let previousMonitoring = device.isBatteryMonitoringEnabled
        app.isIdleTimerDisabled = true
        device.isBatteryMonitoringEnabled = true
        defer {
            device.isBatteryMonitoringEnabled = previousMonitoring
            app.isIdleTimerDisabled = previousIdleTimer
        }
        #endif
        let conditionsBefore = conditions(device)
        let before = try PlaybackResourceSample.read()
        let (main, startup) = try await measure(durationNs: seconds * 1_000_000_000)
        let after = try PlaybackResourceSample.read()
        let conditionsAfter = conditions(device)
        var restartTimes: [Double] = []
        for _ in 0..<3 {
            let (_, restart) = try await measure(durationNs: 0)
            restartTimes.append(restart)
        }
        let elapsedMs = Double(main.last - main.first) / 1_000_000
        let restarts = restartTimes.map { String(format: "%.1f", $0) }.joined(separator: ",")
        let cpu = after.cpuMilliseconds - before.cpuMilliseconds
        let timing = String(format: "elapsed_ms=%.1f startup_ms=%.1f cpu_ms=%.1f max_callback_gap_ms=%.1f",
                            elapsedMs, startup, cpu, Double(main.maxGap) / 1_000_000)
        let report = "ios seconds=\(seconds) frames=\(main.count) \(timing) checkpoints=\(main.checkpointCount) " +
            "restart_startup_ms=\(restarts) " +
            "peak_rss_bytes_before=\(before.peakResidentBytes) peak_rss_bytes_after=\(after.peakResidentBytes) " +
            "conditions_before=[\(conditionsBefore)] conditions_after=[\(conditionsAfter)]"
        print("SOAK: \(report)")
        let log = XCTAttachment(string: report)
        log.name = "Continuous playback and restart"
        log.lifetime = .keepAlways
        add(log)
    }

    @MainActor
    private func conditions(_ device: UIDevice) -> String {
        let thermal = ProcessInfo.processInfo.thermalState.rawValue
        #if targetEnvironment(simulator)
        return "thermal_state=\(thermal) battery_percent=unavailable battery_state=unavailable"
        #else
        let level = device.batteryLevel
        let percent = (0...1).contains(level) ? String(format: "%.0f", level * 100) : "unavailable"
        return "thermal_state=\(thermal) battery_percent=\(percent) battery_state=\(device.batteryState.rawValue)"
        #endif
    }

    private func measure(durationNs: UInt64) async throws -> (Measurement, Double) {
        let config = PlaybackConfig(source: .synthetic, width: 1280, height: 720, fps: 30,
                                    loop: false, quarterTurns: 0, mirror: false, fill: false)
        let clock = DispatchTime.now().uptimeNanoseconds
        let result = OSAllocatedUnfairLock(initialState: Measurement())
        do {
            try await Playback.deliver(config: config, control: PlaybackControl()) { frame in
                let time = DispatchTime.now().uptimeNanoseconds
                try result.withLock { state in
                    guard frame.width == 1280, frame.height == 720, frame.row_stride >= 1280 * 4,
                          frame.byte_count == frame.row_stride * 720, frame.sequence == state.count,
                          frame.presentation_ns == Int64(state.count) * 1_000_000_000 / 30,
                          time > state.last, let rgba = frame.rgba else { throw ProbeError.invalidFrame }
                    let offset = 2 * frame.row_stride + 2 * 4
                    guard (0..<4).allSatisfy({ rgba[offset + $0] == 255 }) else {
                        throw ProbeError.invalidFrame
                    }
                    if state.count == 0 {
                        state.first = time
                        state.checkpoint = time + 60_000_000_000
                    } else {
                        state.maxGap = max(state.maxGap, time - state.last)
                    }
                    state.count += 1
                    state.last = time
                    if time >= state.checkpoint {
                        state.checkpointCount += 1
                        let sample = try PlaybackResourceSample.read()
                        let thermal = ProcessInfo.processInfo.thermalState.rawValue
                        let cpu = String(format: "%.1f", sample.cpuMilliseconds)
                        print("SOAK checkpoint: frames=\(state.count) cpu_ms=\(cpu) " +
                              "peak_rss_bytes=\(sample.peakResidentBytes) thermal_state=\(thermal)")
                        state.checkpoint = time + 60_000_000_000
                    }
                    if state.count >= 3 && time - state.first >= durationNs { throw ProbeError.finished }
                }
            }
            throw ProbeError.prematureEnd
        } catch ProbeError.finished {
            let observed = result.withLock { $0 }
            return (observed, Double(observed.first - clock) / 1_000_000)
        }
    }
}
