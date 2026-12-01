import CoreVideo
import Foundation
import os
import XCTest
@testable import ACIT

final class PlaybackBenchmarkTests: XCTestCase {
    private enum BenchmarkEnd: Error { case complete, incomplete }
    private static let sampleCount = 60
    private let profiles = [(1280, 720, 30), (1920, 1080, 30), (1920, 1080, 60)]

    func testSyntheticDeliveryProfiles() async throws {
        for (width, height, fps) in profiles {
            let report = try await measure(width: width, height: height, fps: fps)
            print("BENCHMARK: \(report)")
            attach(report, name: "Synthetic playback \(width)x\(height) at \(fps) FPS")
        }
    }

    func testAVCDeliveryProfiles() async throws {
        let bundle = Bundle(for: Self.self)
        for (width, height, fps) in profiles {
            let name = "avc-\(width)x\(height)-\(fps)"
            guard let url = bundle.url(forResource: name, withExtension: "mp4") else {
                throw XCTSkip("Generate iOS AVC benchmark fixtures before running XcodeGen.")
            }
            let report = try await measure(width: width, height: height, fps: fps, source: .video(url))
            print("AVC_BENCHMARK: \(report)")
            attach(report, name: "AVC playback \(width)x\(height) at \(fps) FPS")
            if width == 1920 && fps == 30 && Self.compareAVCPaths {
                let composited = try await measure(width: width, height: height, fps: fps, source: .video(url),
                                                   omitOpaqueVideoComposite: false)
                print("AVC_COMPOSITED: \(composited)")
                attach(composited, name: "AVC 1080p/30 with black compositing")
                let comparison = try await measure(width: width, height: height, fps: fps,
                                                   source: .video(url),
                                                   videoPixelFormat: kCVPixelFormatType_420YpCbCr8BiPlanarVideoRange)
                print("AVC_YUV_DECODE: \(comparison)")
                attach(comparison, name: "AVC 1080p/30 with bi-planar YUV decode")
            }
        }
    }

    private static var compareAVCPaths: Bool {
        #if targetEnvironment(simulator)
        return true
        #else
        return ProcessInfo.processInfo.environment["ACIT_COMPARE_AVC_PATHS"] == "1"
        #endif
    }

    private func attach(_ report: String, name: String) {
        let attachment = XCTAttachment(string: report)
        attachment.name = name
        attachment.lifetime = .keepAlways
        add(attachment)
    }

    private func measure(width: Int, height: Int, fps: Int,
                         source: PlaybackConfig.Source = .synthetic,
                         videoPixelFormat: OSType = kCVPixelFormatType_32BGRA,
                         omitOpaqueVideoComposite: Bool = true) async throws -> String {
        let config = PlaybackConfig(source: source, width: width, height: height, fps: fps,
                                    loop: false, quarterTurns: 0, mirror: false, fill: false)
        let samples = OSAllocatedUnfairLock(initialState: [UInt64]())
        let stages = OSAllocatedUnfairLock(initialState: [(source: UInt64, render: UInt64, opaqueVideo: Bool)]())
        let before = try PlaybackResourceSample.read()
        let start = DispatchTime.now().uptimeNanoseconds
        do {
            try await Playback.deliver(config: config, control: PlaybackControl(),
                                       videoPixelFormat: videoPixelFormat,
                                       omitOpaqueVideoComposite: omitOpaqueVideoComposite,
                                       onFrameTiming: { source, render, opaqueVideo in
                stages.withLock { $0.append((source, render, opaqueVideo)) }
            }) { frame in
                let arrival = DispatchTime.now().uptimeNanoseconds
                let complete = try samples.withLock { times in
                    XCTAssertEqual(frame.width, UInt32(width))
                    XCTAssertEqual(frame.height, UInt32(height))
                    XCTAssertEqual(frame.sequence, UInt64(times.count))
                    XCTAssertEqual(frame.presentation_ns, Int64(times.count) * 1_000_000_000 / Int64(fps))
                    if source.url != nil && (times.isEmpty || times.count == fps * 3 / 4) {
                        let rgba = try XCTUnwrap(frame.rgba)
                        let center = height / 2 * frame.row_stride + width / 2 * 4
                        let redFrame = times.isEmpty
                        XCTAssertGreaterThan(rgba[center + (redFrame ? 0 : 2)], 190)
                        XCTAssertLessThan(rgba[center + (redFrame ? 2 : 0)], 55)
                        XCTAssertLessThan(rgba[center + 1], 55)
                        XCTAssertEqual(rgba[center + 3], 255)
                    }
                    times.append(arrival)
                    return times.count == Self.sampleCount
                }
                if complete { throw BenchmarkEnd.complete }
            }
            throw BenchmarkEnd.incomplete
        } catch BenchmarkEnd.complete {
        }
        let after = try PlaybackResourceSample.read()
        let arrivals = samples.withLock { $0 }
        guard arrivals.count == Self.sampleCount else { throw BenchmarkEnd.incomplete }
        let first = try XCTUnwrap(arrivals.first)
        let last = try XCTUnwrap(arrivals.last)
        let intervals = try zip(arrivals, arrivals.dropFirst()).map { first, second in
            guard second > first else { throw BenchmarkEnd.incomplete }
            return second - first
        }
        let deliveryNs = last - first
        let deliveredFPS = Double(intervals.count) * 1e9 / Double(deliveryNs)
        let expectedInterval = 1e9 / Double(fps)
        let jitter = intervals.map { abs(Double($0) - expectedInterval) / 1e6 }.sorted()
        let longestGap = try XCTUnwrap(intervals.max())
        let targetIntervals = deliveryNs * UInt64(fps) / 1_000_000_000
        let cadenceDeficit = max(targetIntervals, UInt64(intervals.count)) - UInt64(intervals.count)
        let p95 = (95 * jitter.count + 99) / 100 - 1
        let timings = stages.withLock { $0 }
        guard timings.count == arrivals.count else { throw BenchmarkEnd.incomplete }
        let stageP95 = (95 * timings.count + 99) / 100 - 1
        let opaqueVideoRenders = timings.filter { $0.opaqueVideo }.count
        return String(format: "ios rgba=%dx%d target_fps=%d frames=%d delivered_fps=%.2f startup_ms=%.2f " +
                      "jitter_p95_ms=%.2f source_p95_ms=%.2f render_p95_ms=%.2f max_callback_gap_ms=%.2f " +
                      "cadence_deficit_frames=%llu opaque_video_renders=%d process_cpu_ms=%.2f " +
                      "peak_rss_bytes_before=%lld peak_rss_bytes_after=%lld",
                      width, height, fps, arrivals.count, deliveredFPS, Double(first - start) / 1e6, jitter[p95],
                      Double(timings.map { $0.source }.sorted()[stageP95]) / 1e6,
                      Double(timings.map { $0.render }.sorted()[stageP95]) / 1e6,
                      Double(longestGap) / 1e6, cadenceDeficit, opaqueVideoRenders,
                      after.cpuMilliseconds - before.cpuMilliseconds, before.peakResidentBytes, after.peakResidentBytes)
    }
}
