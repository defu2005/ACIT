import CoreGraphics
import CoreImage
import CoreMedia
import Foundation
import ImageIO
import UniformTypeIdentifiers
import os
import XCTest
@testable import ACIT

final class PlaybackTests: XCTestCase {
    private enum SinkError: Error { case intentionallyRejected, verifiedLoop, capturedFrame }

    func testStillImageFitAndFillReachConsumer() async throws {
        let file = FileManager.default.temporaryDirectory.appendingPathComponent("\(UUID().uuidString).png")
        defer { try? FileManager.default.removeItem(at: file) }
        let color = try XCTUnwrap(CGColorSpace(name: CGColorSpace.sRGB))
        let context = try XCTUnwrap(CGContext(data: nil, width: 16, height: 16, bitsPerComponent: 8,
                                             bytesPerRow: 64, space: color,
                                             bitmapInfo: CGImageAlphaInfo.premultipliedLast.rawValue))
        context.setFillColor(red: 0, green: 1, blue: 0, alpha: 1)
        context.fill(CGRect(x: 0, y: 0, width: 16, height: 16))
        let image = try XCTUnwrap(context.makeImage())
        let destination = try XCTUnwrap(CGImageDestinationCreateWithURL(file as CFURL, UTType.png.identifier as CFString, 1, nil))
        CGImageDestinationAddImage(destination, image, nil)
        XCTAssertTrue(CGImageDestinationFinalize(destination))

        let green: [UInt8] = [0, 255, 0, 255]
        let black: [UInt8] = [0, 0, 0, 255]
        for fill in [false, true] {
            let config = PlaybackConfig(source: .image(file), width: 320, height: 180, fps: 15,
                                        loop: false, quarterTurns: 0, mirror: false, fill: fill)
            let session = Playback.open(config: config, control: PlaybackControl())
            defer { session.producer.cancel() }
            var iterator = session.frames.makeAsyncIterator()
            let first = try await iterator.next()
            let frame = try XCTUnwrap(first)
            let data = try XCTUnwrap(frame.image.dataProvider?.data) as Data
            let center = 90 * frame.image.bytesPerRow + 160 * 4
            let edge = 90 * frame.image.bytesPerRow + 8 * 4
            XCTAssertEqual(Array(data[center..<(center + 4)]), green)
            XCTAssertEqual(Array(data[edge..<(edge + 4)]), fill ? green : black)
            let next = try await iterator.next()
            let repeated = try XCTUnwrap(next)
            let repeatedData = try XCTUnwrap(repeated.image.dataProvider?.data) as Data
            XCTAssertTrue(repeated.image === frame.image)
            XCTAssertEqual(repeatedData, data)
            XCTAssertGreaterThan(repeated.sequence, frame.sequence)
            XCTAssertEqual(repeated.presentationNs, Int64(repeated.sequence) * 1_000_000_000 / 15)
            session.producer.cancel()
            await session.producer.value
        }
    }

    func testRestartAppliesNewResolutionAndRate() async throws {
        for (width, height, fps) in [(640, 360, 30), (320, 180, 15)] {
            let config = PlaybackConfig(source: .synthetic, width: width, height: height, fps: fps,
                                        loop: false, quarterTurns: 0, mirror: false, fill: false)
            let session = Playback.open(config: config, control: PlaybackControl())
            defer { session.producer.cancel() }
            var frames = session.frames.makeAsyncIterator()
            _ = try await frames.next()
            let sample = try await frames.next()
            let frame = try XCTUnwrap(sample)
            XCTAssertEqual(frame.image.width, width)
            XCTAssertEqual(frame.image.height, height)
            XCTAssertGreaterThan(frame.sequence, 0)
            XCTAssertEqual(frame.presentationNs, Int64(frame.sequence) * 1_000_000_000 / Int64(fps))
            session.producer.cancel()
            await session.producer.value
        }
    }

    func testBackendRoutesSourcesAndGatesExternalModes() {
        let file = URL(fileURLWithPath: "/tmp/test.mp4")
        XCTAssertEqual(PlaybackBackend.frames.source(for: .video(file))?.url, file)
        guard case .some(.synthetic) = PlaybackBackend.emulation.source(for: .video(file)) else {
            return XCTFail("The emulation backend must use its own pattern.")
        }
        XCTAssertFalse(PlaybackBackend.api.canStart)
        XCTAssertFalse(PlaybackBackend.hal.canStart)
    }

    func testVideoReachesHeadlessConsumerAndCanRestartAfterRejection() async throws {
        let url = try XCTUnwrap(Bundle(for: Self.self).url(forResource: "red", withExtension: "mp4"))
        let config = PlaybackConfig(source: .video(url), width: 64, height: 48, fps: 15,
                                    loop: false, quarterTurns: 0, mirror: false, fill: false)
        do {
            try await Playback.deliver(config: config, control: PlaybackControl()) { _ in
                throw SinkError.intentionallyRejected
            }
            XCTFail("The consumer rejected the frame.")
        } catch SinkError.intentionallyRejected {
        }

        let count = OSAllocatedUnfairLock(initialState: UInt64(0))
        try await Playback.deliver(config: config, control: PlaybackControl()) { frame in
            let rgba = try XCTUnwrap(frame.rgba)
            XCTAssertEqual(frame.width, 64)
            XCTAssertEqual(frame.height, 48)
            let center = 24 * frame.row_stride + 32 * 4
            XCTAssertGreaterThan(rgba[center], 190)
            XCTAssertLessThan(rgba[center + 1], 55)
            XCTAssertLessThan(rgba[center + 2], 55)
            count.withLock { expected in
                XCTAssertEqual(frame.sequence, expected)
                XCTAssertEqual(frame.presentation_ns, Int64(expected) * 1_000_000_000 / 15)
                expected += 1
            }
        }
        XCTAssertEqual(count.withLock { $0 }, 15)
    }

    func testOpaqueAVCMatchesCompositedPixels() async throws {
        let url = try XCTUnwrap(Bundle(for: Self.self).url(forResource: "red", withExtension: "mp4"))
        let config = PlaybackConfig(source: .video(url), width: 64, height: 48, fps: 15,
                                    loop: false, quarterTurns: 0, mirror: false, fill: false)
        let source = try await VideoSource(url: url)
        XCTAssertTrue(source.providesOpaqueFramesAtOrigin)
        XCTAssertEqual(try source.frame(at: .zero)?.extent, CGRect(x: 0, y: 0, width: 64, height: 48))
        source.close()

        func firstFrame(omitComposite: Bool) async throws -> [UInt8] {
            let bytes = OSAllocatedUnfairLock(initialState: [UInt8]())
            do {
                try await Playback.deliver(config: config, control: PlaybackControl(),
                                           omitOpaqueVideoComposite: omitComposite,
                                           onFrameTiming: { _, _, renderedOpaqueVideo in
                    XCTAssertEqual(renderedOpaqueVideo, omitComposite)
                }) { frame in
                    let data = try XCTUnwrap(frame.rgba)
                    XCTAssertEqual(frame.sequence, 0)
                    XCTAssertEqual(frame.presentation_ns, 0)
                    bytes.withLock { $0 = Array(UnsafeBufferPointer(start: data, count: frame.byte_count)) }
                    throw SinkError.capturedFrame
                }
            } catch SinkError.capturedFrame {
            }
            let result = bytes.withLock { $0 }
            XCTAssertEqual(result.count, 64 * 48 * 4)
            return result
        }
        let direct = try await firstFrame(omitComposite: true)
        let composite = try await firstFrame(omitComposite: false)
        let maxDelta = zip(direct, composite).map { abs(Int($0.0) - Int($0.1)) }.max()
        XCTAssertLessThanOrEqual(try XCTUnwrap(maxDelta), 1)
        XCTAssertTrue(stride(from: 3, to: direct.count, by: 4).allSatisfy { direct[$0] == 255 })
    }

    func testAVCTrackRotationShapesTheFrameAtTheNativeConsumer() async throws {
        let url = try XCTUnwrap(Bundle(for: Self.self).url(forResource: "split-color-rotated", withExtension: "mp4"))
        typealias Sample = (x: Int, y: Int, channel: Int?)
        let cases: [(width: Int, height: Int, turns: UInt32, samples: [Sample])] = [
            (48, 64, 0, [(24, 16, 0), (24, 48, 2), (3, 3, 0)]),
            (64, 48, 0, [(32, 12, 0), (32, 36, 2), (3, 3, nil)]),
            (64, 48, 1, [(16, 24, 2), (48, 24, 0), (3, 3, 2)]),
        ]
        for (width, height, turns, samples) in cases {
            let config = PlaybackConfig(source: .video(url), width: width, height: height, fps: 15,
                                        loop: false, quarterTurns: turns, mirror: false, fill: false)
            do {
                try await Playback.deliver(config: config, control: PlaybackControl(),
                                           onFrameTiming: { _, _, renderedOpaqueVideo in
                    XCTAssertFalse(renderedOpaqueVideo)
                }) { frame in
                    XCTAssertEqual(frame.width, UInt32(width))
                    XCTAssertEqual(frame.height, UInt32(height))
                    XCTAssertEqual(frame.sequence, 0)
                    XCTAssertEqual(frame.presentation_ns, 0)
                    let rgba = try XCTUnwrap(frame.rgba)
                    for (x, y, channel) in samples {
                        let start = y * frame.row_stride + x * 4
                        let location = "\(width)x\(height), user quarter turns \(turns), pixel (\(x), \(y))"
                        if let channel {
                            XCTAssertGreaterThan(rgba[start + channel], 190, location)
                            XCTAssertLessThan(rgba[start + 1], 55, location)
                            XCTAssertLessThan(rgba[start + (2 - channel)], 55, location)
                        } else {
                            XCTAssertTrue((0..<3).allSatisfy { rgba[start + $0] == 0 }, location)
                        }
                        XCTAssertEqual(rgba[start + 3], 255, location)
                    }
                    throw SinkError.capturedFrame
                }
                XCTFail("The rotated track did not reach the native consumer.")
            } catch SinkError.capturedFrame {
            }
        }
    }

    func testSequentialVideoReachesEOFAndLoopPreservesOutputClock() async throws {
        // This fixture carries 12 video frames and a longer audio track.
        let url = try XCTUnwrap(Bundle(for: Self.self).url(forResource: "red-blue-longer-audio", withExtension: "mp4"))
        for loop in [false, true] {
            let config = PlaybackConfig(source: .video(url), width: 64, height: 48, fps: 15,
                                        loop: loop, quarterTurns: 0, mirror: false, fill: false)
            let count = OSAllocatedUnfairLock(initialState: UInt64(0))
            do {
                try await Playback.deliver(config: config, control: PlaybackControl()) { frame in
                    let bytes = try XCTUnwrap(frame.rgba)
                    XCTAssertEqual(frame.width, 64)
                    XCTAssertEqual(frame.height, 48)
                    let center = 24 * frame.row_stride + 32 * 4
                    try count.withLock { sequence in
                        XCTAssertEqual(frame.sequence, sequence)
                        XCTAssertEqual(frame.presentation_ns, Int64(sequence) * 1_000_000_000 / 15)
                        let red = sequence % 12 < 6
                        XCTAssertGreaterThan(bytes[center + (red ? 0 : 2)], 190, "Frame \(sequence)")
                        XCTAssertLessThan(bytes[center + (red ? 2 : 0)], 55, "Frame \(sequence)")
                        XCTAssertLessThan(bytes[center + 1], 55, "Frame \(sequence)")
                        XCTAssertEqual(bytes[center + 3], 255)
                        sequence += 1
                        if sequence == 25 { throw SinkError.verifiedLoop }
                    }
                }
                XCTAssertFalse(loop, "Playback ended before completing two rewinds.")
            } catch SinkError.verifiedLoop {
                XCTAssertTrue(loop, "The non-looping source continued beyond EOF.")
            }
            XCTAssertEqual(count.withLock { $0 }, loop ? 25 : 12)
        }
    }

    func testVideoReusesTheDecodedSampleBetweenSourceTimestamps() async throws {
        let url = try XCTUnwrap(Bundle(for: Self.self).url(forResource: "red-blue", withExtension: "mp4"))
        let source = try await VideoSource(url: url)
        defer { source.close() }
        let first = try XCTUnwrap(try source.frame(at: .zero))
        let repeatFirst = try XCTUnwrap(try source.frame(at: CMTime(value: 1, timescale: 30)))
        let second = try XCTUnwrap(try source.frame(at: CMTime(value: 2, timescale: 30)))
        XCTAssertTrue(first === repeatFirst)
        XCTAssertFalse(first === second)
        let lastRed = try XCTUnwrap(try source.frame(at: CMTime(value: 5, timescale: 15)))
        let immediatelyBefore = try XCTUnwrap(try source.frame(at: CMTime(value: 399_999, timescale: 1_000_000)))
        let firstBlue = try XCTUnwrap(try source.frame(at: CMTime(value: 6, timescale: 15)))
        XCTAssertTrue(lastRed === immediatelyBefore)
        XCTAssertFalse(lastRed === firstBlue)

        let config = PlaybackConfig(source: .video(url), width: 64, height: 48, fps: 30,
                                    loop: false, quarterTurns: 0, mirror: false, fill: false)
        let count = OSAllocatedUnfairLock(initialState: 0)
        try await Playback.deliver(config: config, control: PlaybackControl()) { frame in
            let rgba = try XCTUnwrap(frame.rgba)
            let center = 24 * frame.row_stride + 32 * 4
            count.withLock { index in
                XCTAssertEqual(frame.sequence, UInt64(index))
                XCTAssertEqual(frame.presentation_ns, Int64(index) * 1_000_000_000 / 30)
                let red = index < 12
                XCTAssertGreaterThan(rgba[center + (red ? 0 : 2)], 190)
                XCTAssertLessThan(rgba[center + (red ? 2 : 0)], 55)
                index += 1
            }
        }
        XCTAssertEqual(count.withLock { $0 }, 24)
    }

    func testSyntheticSourceKeepsItsDimensions() throws {
        let source = ColorBars(width: 64, height: 48)
        defer { source.close() }
        let frame = try XCTUnwrap(source.frame(at: .zero))
        XCTAssertEqual(frame.extent, CGRect(x: 0, y: 0, width: 64, height: 48))
    }

    func testDirectSyntheticRasterMovesMarkerAndPreservesAlpha() {
        let width = 64
        let height = 48
        let source = ColorBars(width: width, height: height)
        var pixels = [UInt8](repeating: 0, count: width * height * 4)
        pixels.withUnsafeMutableBytes { source.writeRGBA(into: $0) }
        let firstMarker = Array(pixels[(26 * width * 4)..<(26 * width * 4 + 4)])
        XCTAssertEqual(firstMarker, [0, 0, 0, 255])

        pixels.withUnsafeMutableBytes { source.writeRGBA(into: $0) }
        let restored = Array(pixels[(26 * width * 4)..<(26 * width * 4 + 4)])
        let newMarker = (26 * width + 3) * 4
        XCTAssertEqual(restored, [255, 255, 255, 255])
        XCTAssertEqual(Array(pixels[newMarker..<(newMarker + 4)]), [0, 0, 0, 255])
        XCTAssertEqual(Array(pixels[(49 * 4)..<(50 * 4)]), [255, 0, 0, 255])
    }

    func testSyntheticFramesReachConsumerInOrder() async throws {
        let config = PlaybackConfig(source: .synthetic, width: 64, height: 48, fps: 30,
                                    loop: false, quarterTurns: 0, mirror: false, fill: false)
        var frames = Playback.frames(config: config, control: PlaybackControl()).makeAsyncIterator()
        let first = try await frames.next()
        let second = try await frames.next()
        let frame = try XCTUnwrap(first)
        let next = try XCTUnwrap(second)

        XCTAssertEqual(frame.image.width, 64)
        XCTAssertEqual(frame.image.height, 48)
        XCTAssertEqual(frame.presentationNs, Int64(frame.sequence) * 1_000_000_000 / 30)
        XCTAssertGreaterThan(next.sequence, frame.sequence)
        XCTAssertEqual(next.presentationNs, Int64(next.sequence) * 1_000_000_000 / 30)
        let fps = try XCTUnwrap(next.deliveredFPS)
        XCTAssertTrue(fps.isFinite && fps > 0)
        XCTAssertTrue(next.callbackMilliseconds.isFinite && next.callbackMilliseconds >= 0)

        let data = try XCTUnwrap(frame.image.dataProvider?.data) as Data
        let redBar = 2 * frame.image.bytesPerRow + 49 * 4
        XCTAssertEqual(Array(data[redBar ..< redBar + 4]), [255, 0, 0, 255])
    }

    func testClockwiseRotationMovesSyntheticBarsAtConsumer() async throws {
        let config = PlaybackConfig(source: .synthetic, width: 64, height: 48, fps: 30,
                                    loop: false, quarterTurns: 1, mirror: false, fill: false)
        do {
            try await Playback.deliver(config: config, control: PlaybackControl()) { frame in
                let rgba = try XCTUnwrap(frame.rgba)
                XCTAssertEqual(frame.width, 64)
                XCTAssertEqual(frame.height, 48)
                XCTAssertEqual(frame.sequence, 0)
                XCTAssertEqual(frame.presentation_ns, 0)
                let top = 4 * frame.row_stride + 38 * 4
                let bottom = 43 * frame.row_stride + 38 * 4
                XCTAssertEqual((0..<4).map { rgba[top + $0] }, [255, 255, 255, 255])
                XCTAssertEqual((0..<4).map { rgba[bottom + $0] }, [0, 0, 255, 255])
                throw SinkError.intentionallyRejected
            }
            XCTFail("Playback returned without a rotated frame.")
        } catch SinkError.intentionallyRejected {
        }
    }

    func testHeadlessSinkContinuesWhenPreviewIsNotRead() async throws {
        let config = PlaybackConfig(source: .synthetic, width: 64, height: 48, fps: 30,
                                    loop: false, quarterTurns: 0, mirror: false, fill: false)
        let count = OSAllocatedUnfairLock(initialState: UInt64(0))
        let session = Playback.open(config: config, control: PlaybackControl()) { frame in
            let bytes = try XCTUnwrap(frame.rgba)
            XCTAssertEqual(frame.width, 64)
            XCTAssertEqual(frame.height, 48)
            XCTAssertEqual(bytes[3], 255)
            count.withLock { expected in
                XCTAssertEqual(frame.sequence, expected)
                XCTAssertEqual(frame.presentation_ns, Int64(expected) * 1_000_000_000 / 30)
                expected += 1
            }
        }
        defer { session.producer.cancel() }
        let clock = ContinuousClock()
        let deadline = clock.now.advanced(by: .seconds(5))
        while count.withLock({ $0 }) < 5 && clock.now < deadline {
            try await clock.sleep(for: .milliseconds(20))
        }
        guard count.withLock({ $0 }) >= 5 else {
            return XCTFail("The headless sink stalled while preview was unread.")
        }

        var iterator = session.frames.makeAsyncIterator()
        let sample = try await iterator.next()
        let preview = try XCTUnwrap(sample)
        XCTAssertGreaterThanOrEqual(preview.sequence, 3)
        XCTAssertGreaterThan(preview.dropped, 0)
        XCTAssertEqual(preview.image.width, 64)
        XCTAssertEqual(preview.presentationNs, Int64(preview.sequence) * 1_000_000_000 / 30)
        session.producer.cancel()
        await session.producer.value
    }

    func testPauseSuspendsDeliveryAndResumePreservesMediaClock() async throws {
        let fps = 30
        let config = PlaybackConfig(source: .synthetic, width: 64, height: 48, fps: fps,
                                    loop: false, quarterTurns: 0, mirror: false, fill: false)
        let control = PlaybackControl()
        let delivered = OSAllocatedUnfairLock(initialState: UInt64(0))
        let session = Playback.open(config: config, control: control) { frame in
            let rgba = try XCTUnwrap(frame.rgba)
            XCTAssertEqual(rgba[49 * 4], 255)
            XCTAssertEqual(rgba[49 * 4 + 1], 0)
            delivered.withLock { count in
                XCTAssertEqual(frame.sequence, count)
                XCTAssertEqual(frame.presentation_ns, Int64(count) * 1_000_000_000 / Int64(fps))
                count += 1
            }
        }
        defer { session.producer.cancel() }

        let clock = ContinuousClock()
        func waitForDelivery(_ minimum: UInt64) async throws -> Bool {
            let deadline = clock.now.advanced(by: .seconds(5))
            while delivered.withLock({ $0 }) < minimum && clock.now < deadline {
                try await clock.sleep(for: .milliseconds(20))
            }
            return delivered.withLock { $0 } >= minimum
        }

        guard try await waitForDelivery(3) else { return XCTFail("Playback never started.") }
        await control.setPaused(true, revision: 2)
        await control.setPaused(false, revision: 1)
        let stillPaused = await control.paused
        XCTAssertTrue(stillPaused)
        // An in-flight frame may complete before the producer observes the new state.
        try await clock.sleep(for: .milliseconds(150))
        let pausedCount = delivered.withLock { $0 }
        try await clock.sleep(for: .milliseconds(180))
        XCTAssertEqual(delivered.withLock { $0 }, pausedCount)

        await control.setPaused(false, revision: 4)
        await control.setPaused(true, revision: 3)
        let pausedAfterResume = await control.paused
        XCTAssertFalse(pausedAfterResume)
        let resumed = try await waitForDelivery(pausedCount + 3)
        XCTAssertTrue(resumed, "Playback did not resume.")
        session.producer.cancel()
        await session.producer.value
    }

    func testInvalidImageFinishesWithError() async {
        let url = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString)
        let config = PlaybackConfig(source: .image(url), width: 64, height: 48, fps: 30,
                                    loop: false, quarterTurns: 0, mirror: false, fill: false)
        var frames = Playback.frames(config: config, control: PlaybackControl()).makeAsyncIterator()
        do {
            _ = try await frames.next()
            XCTFail("A missing image should fail delivery.")
        } catch PlaybackError.invalidSource {
        } catch {
            XCTFail("Unexpected error: \(error)")
        }
    }
}
