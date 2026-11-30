import CoreGraphics
import CoreImage
import Foundation
import XCTest
@testable import ACIT

final class PlaybackTests: XCTestCase {
    func testSyntheticSourceKeepsItsDimensions() throws {
        let source = ColorBars(width: 64, height: 48)
        defer { source.close() }
        let frame = try XCTUnwrap(source.frame(at: 0))
        XCTAssertEqual(frame.extent, CGRect(x: 0, y: 0, width: 64, height: 48))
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

        let data = try XCTUnwrap(frame.image.dataProvider?.data) as Data
        let redBar = 2 * frame.image.bytesPerRow + 49 * 4
        XCTAssertEqual(Array(data[redBar ..< redBar + 4]), [255, 0, 0, 255])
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
