import AVFoundation
import CoreMedia
import CoreVideo
import Foundation
import ImageIO
import os
import XCTest
@testable import ACIT

final class HardwareCameraTests: XCTestCase {
    func testBGRAConsumerPreservesSamplePresentationTime() throws {
        let frames = expectation(description: "Three BGRA sample buffers reach the native consumer")
        let consumer = HardwareFrameConsumer(completion: frames)
        var pixelBuffer: CVPixelBuffer?
        XCTAssertEqual(CVPixelBufferCreate(nil, 2, 2, kCVPixelFormatType_32BGRA, nil, &pixelBuffer),
                       kCVReturnSuccess)
        let image = try XCTUnwrap(pixelBuffer)
        try fillOpaque(image)
        var description: CMVideoFormatDescription?
        XCTAssertEqual(CMVideoFormatDescriptionCreateForImageBuffer(
            allocator: nil, imageBuffer: image, formatDescriptionOut: &description), 0)
        let format = try XCTUnwrap(description)
        let origin: Int64 = 9_234_567_000_000
        let offsets: [Int64] = [0, 41_000_117, 94_000_191]
        for offset in offsets {
            var timing = CMSampleTimingInfo(duration: .invalid,
                                           presentationTimeStamp: CMTime(value: origin + offset, timescale: 1_000_000_000),
                                           decodeTimeStamp: .invalid)
            var sample: CMSampleBuffer?
            XCTAssertEqual(CMSampleBufferCreateReadyWithImageBuffer(
                allocator: nil, imageBuffer: image, formatDescription: format,
                sampleTiming: &timing, sampleBufferOut: &sample), 0)
            consumer.receive(try XCTUnwrap(sample))
        }
        wait(for: [frames], timeout: 1)
        let evidence = try XCTUnwrap(consumer.result).get()
        XCTAssertTrue(evidence.contains("native presentation 94000191 ns from first sample"), evidence)
    }

    private func fillOpaque(_ buffer: CVPixelBuffer) throws {
        guard CVPixelBufferLockBaseAddress(buffer, []) == kCVReturnSuccess else { throw HardwareFrameError.format }
        defer { CVPixelBufferUnlockBaseAddress(buffer, []) }
        let data = try XCTUnwrap(CVPixelBufferGetBaseAddress(buffer))
        data.initializeMemory(as: UInt8.self, repeating: 255, count: CVPixelBufferGetDataSize(buffer))
    }

    func testRearCameraFramesReachNativeConsumer() async throws {
        try await verifyCamera(at: .back)
    }

    func testFrontCameraFramesReachNativeConsumer() async throws {
        try await verifyCamera(at: .front)
    }

    private func authorizedCamera(at position: AVCaptureDevice.Position) async throws -> AVCaptureDevice {
        try XCTSkipIf(Self.isSimulator, "Physical camera capture is verified on a provisioned device.")
        guard let device = AVCaptureDevice.default(.builtInWideAngleCamera, for: .video, position: position) else {
            throw XCTSkip("A physical wide-angle camera at this position is required.")
        }
        if AVCaptureDevice.authorizationStatus(for: .video) == .notDetermined {
            _ = await AVCaptureDevice.requestAccess(for: .video)
        }
        try XCTSkipUnless(AVCaptureDevice.authorizationStatus(for: .video) == .authorized,
                          "Camera access must be granted to the test host.")
        return device
    }

    func testRearCameraPhotoAndMovieReachConsumers() async throws {
        let device = try await authorizedCamera(at: .back)
        let photo = try await capturePhoto(device)
        let movie = try await captureMovie(device)
        let attachment = XCTAttachment(string: "JPEG \(photo)\nMovie \(movie)")
        attachment.name = "AVCaptureSession file output evidence"
        attachment.lifetime = .keepAlways
        add(attachment)
    }

    private func capturePhoto(_ device: AVCaptureDevice) async throws -> String {
        let queue = DispatchQueue(label: "org.acit.hardware-photo")
        let completed = expectation(description: "Rear camera saves a JPEG")
        let delegate = HardwarePhotoDelegate(completion: completed)
        let output = AVCapturePhotoOutput()
        let session = try queue.sync { try startCapture(device: device, output: output) }
        defer { queue.sync { session.stopRunning() } }
        try queue.sync {
            guard output.availablePhotoCodecTypes.contains(.jpeg) else { throw HardwareFrameError.format }
            let settings = AVCapturePhotoSettings(format: [AVVideoCodecKey: AVVideoCodecType.jpeg])
            output.capturePhoto(with: settings, delegate: delegate)
        }
        await fulfillment(of: [completed], timeout: 15)
        let result = delegate.result.withLock { $0 }
        let data = try XCTUnwrap(result).get()
        let source = try XCTUnwrap(CGImageSourceCreateWithData(data as CFData, nil))
        let options = [kCGImageSourceShouldCacheImmediately: true] as CFDictionary
        let image = try XCTUnwrap(CGImageSourceCreateImageAtIndex(source, 0, options))
        guard image.width > 0, image.height > 0, CGImageSourceGetType(source) as String? == "public.jpeg"
        else { throw HardwareFrameError.format }
        return "\(image.width)x\(image.height), \(data.count) bytes"
    }

    private func captureMovie(_ device: AVCaptureDevice) async throws -> String {
        let queue = DispatchQueue(label: "org.acit.hardware-video")
        let file = FileManager.default.temporaryDirectory.appendingPathComponent("\(UUID().uuidString).mov")
        defer { try? FileManager.default.removeItem(at: file) }
        let started = expectation(description: "Rear camera starts recording")
        let completed = expectation(description: "Rear camera finalizes the movie")
        let delegate = HardwareMovieDelegate(started: started, completed: completed)
        let output = AVCaptureMovieFileOutput()
        let session = try queue.sync { try startCapture(device: device, output: output) }
        defer {
            queue.sync {
                if output.isRecording { output.stopRecording() }
                session.stopRunning()
            }
        }
        queue.sync {
            output.startRecording(to: file, recordingDelegate: delegate)
        }
        await fulfillment(of: [started], timeout: 10)
        try await Task.sleep(for: .seconds(1))
        queue.sync { if output.isRecording { output.stopRecording() } }
        await fulfillment(of: [completed], timeout: 15)
        let result = delegate.result.withLock { $0 }
        XCTAssertEqual(try XCTUnwrap(result).get(), file)
        return try await inspectMovie(file)
    }

    private func inspectMovie(_ file: URL) async throws -> String {
        let asset = AVURLAsset(url: file)
        let track = try await asset.loadTracks(withMediaType: .video).first
        let reader = try AVAssetReader(asset: asset)
        defer { reader.cancelReading() }
        let output = AVAssetReaderTrackOutput(track: try XCTUnwrap(track), outputSettings: [
            kCVPixelBufferPixelFormatTypeKey as String: kCVPixelFormatType_32BGRA,
        ])
        guard reader.canAdd(output) else { throw HardwareFrameError.configuration }
        reader.add(output)
        guard reader.startReading() else { throw reader.error ?? HardwareFrameError.configuration }
        let first = try XCTUnwrap(output.copyNextSampleBuffer())
        let second = try XCTUnwrap(output.copyNextSampleBuffer())
        let firstTime = CMSampleBufferGetPresentationTimeStamp(first)
        let secondTime = CMSampleBufferGetPresentationTimeStamp(second)
        guard firstTime.isNumeric, secondTime.isNumeric, CMTimeCompare(secondTime, firstTime) > 0
        else { throw HardwareFrameError.timestamp }
        let buffer = try XCTUnwrap(CMSampleBufferGetImageBuffer(second))
        guard CVPixelBufferGetWidth(buffer) > 0, CVPixelBufferGetHeight(buffer) > 0,
              CVPixelBufferGetPixelFormatType(buffer) == kCVPixelFormatType_32BGRA
        else { throw HardwareFrameError.format }
        let duration = try await asset.load(.duration).seconds
        guard duration.isFinite, duration > 0 else { throw HardwareFrameError.timestamp }
        guard CVPixelBufferLockBaseAddress(buffer, .readOnly) == kCVReturnSuccess else {
            throw HardwareFrameError.format
        }
        defer { CVPixelBufferUnlockBaseAddress(buffer, .readOnly) }
        let width = CVPixelBufferGetWidth(buffer)
        let height = CVPixelBufferGetHeight(buffer)
        let stride = CVPixelBufferGetBytesPerRow(buffer)
        let center = height / 2 * stride + width / 2 * 4
        guard let address = CVPixelBufferGetBaseAddress(buffer), center + 4 <= CVPixelBufferGetDataSize(buffer)
        else { throw HardwareFrameError.format }
        let pixel = address.assumingMemoryBound(to: UInt8.self).advanced(by: center)
        guard pixel[3] == 255 else { throw HardwareFrameError.format }
        return "\(width)x\(height), \(duration) s, first timestamps \(firstTime.seconds), \(secondTime.seconds) s, " +
            "center BGRA \(pixel[0]),\(pixel[1]),\(pixel[2]),\(pixel[3])"
    }

    private func startCapture(device: AVCaptureDevice, output: AVCaptureOutput) throws -> AVCaptureSession {
        let session = AVCaptureSession()
        let input = try AVCaptureDeviceInput(device: device)
        guard session.canAddInput(input) else { throw HardwareFrameError.configuration }
        session.addInput(input)
        guard session.canAddOutput(output) else { throw HardwareFrameError.configuration }
        session.addOutput(output)
        session.startRunning()
        guard session.isRunning else { throw HardwareFrameError.configuration }
        return session
    }

    private func verifyCamera(at position: AVCaptureDevice.Position) async throws {
        let device = try await authorizedCamera(at: position)
        let queue = DispatchQueue(label: "org.acit.hardware-camera")
        let session = AVCaptureSession()
        let output = AVCaptureVideoDataOutput()
        defer {
            queue.sync {
                output.setSampleBufferDelegate(nil, queue: nil)
                if session.isRunning { session.stopRunning() }
            }
        }
        try queue.sync {
            let input = try AVCaptureDeviceInput(device: device)
            session.beginConfiguration()
            defer { session.commitConfiguration() }
            if session.canSetSessionPreset(.vga640x480) { session.sessionPreset = .vga640x480 }
            guard session.canAddInput(input) else { throw HardwareFrameError.configuration }
            session.addInput(input)
            guard session.canAddOutput(output) else { throw HardwareFrameError.configuration }
            session.addOutput(output)
            guard output.availableVideoPixelFormatTypes.contains(kCVPixelFormatType_32BGRA) else {
                throw HardwareFrameError.format
            }
            output.videoSettings = [kCVPixelBufferPixelFormatTypeKey as String: kCVPixelFormatType_32BGRA]
            output.alwaysDiscardsLateVideoFrames = true
        }
        var evidence: [String] = []
        for phase in ["initial capture", "after restart"] {
            let frames = expectation(description: "Three BGRA buffers reach ACIT during \(phase)")
            let consumer = HardwareFrameConsumer(completion: frames)
            let running = await withCheckedContinuation { (started: CheckedContinuation<Bool, Never>) in
                queue.async {
                    output.setSampleBufferDelegate(consumer, queue: queue)
                    session.startRunning()
                    started.resume(returning: session.isRunning)
                }
            }
            guard running else { throw HardwareFrameError.configuration }
            await fulfillment(of: [frames], timeout: 15)
            let sequenceEvidence = try queue.sync {
                output.setSampleBufferDelegate(nil, queue: nil)
                session.stopRunning()
                guard !session.isRunning else { throw HardwareFrameError.configuration }
                return try XCTUnwrap(consumer.result).get()
            }
            evidence.append("\(phase): \(sequenceEvidence)")
        }
        let attachment = XCTAttachment(string: evidence.joined(separator: "\n"))
        attachment.name = "AVCaptureSession frame and restart evidence"
        attachment.lifetime = .keepAlways
        add(attachment)
    }

    private static var isSimulator: Bool {
        #if targetEnvironment(simulator)
        return true
        #else
        return false
        #endif
    }
}

private enum HardwareFrameError: Error {
    case configuration, format, timestamp, nativeDelivery
}

private final class HardwarePhotoDelegate: NSObject, AVCapturePhotoCaptureDelegate {
    let result = OSAllocatedUnfairLock(initialState: nil as Result<Data, Error>?)
    let completion: XCTestExpectation

    init(completion: XCTestExpectation) { self.completion = completion }

    func photoOutput(_ output: AVCapturePhotoOutput, didFinishProcessingPhoto photo: AVCapturePhoto, error: Error?) {
        result.withLock { state in
            if let error { state = .failure(error) }
            else if let bytes = photo.fileDataRepresentation() { state = .success(bytes) }
            else { state = .failure(HardwareFrameError.format) }
        }
    }

    func photoOutput(_ output: AVCapturePhotoOutput, didFinishCaptureFor settings: AVCaptureResolvedPhotoSettings,
                     error: Error?) {
        if let error { result.withLock { $0 = .failure(error) } }
        completion.fulfill()
    }
}

private final class HardwareMovieDelegate: NSObject, AVCaptureFileOutputRecordingDelegate {
    let result = OSAllocatedUnfairLock(initialState: nil as Result<URL, Error>?)
    let started: XCTestExpectation
    let completed: XCTestExpectation

    init(started: XCTestExpectation, completed: XCTestExpectation) {
        self.started = started
        self.completed = completed
    }

    func fileOutput(_ output: AVCaptureFileOutput, didStartRecordingTo fileURL: URL,
                    from connections: [AVCaptureConnection]) {
        started.fulfill()
    }

    func fileOutput(_ output: AVCaptureFileOutput, didFinishRecordingTo fileURL: URL,
                    from connections: [AVCaptureConnection], error: Error?) {
        result.withLock { $0 = error.map { .failure($0) } ?? .success(fileURL) }
        completed.fulfill()
    }
}

private final class HardwareFrameConsumer: NSObject, AVCaptureVideoDataOutputSampleBufferDelegate {
    private let completion: XCTestExpectation
    private let native = acit_create()
    private var sequence = 0 as UInt64
    private var firstTimestamp: CMTime?
    private var previousTimestamp: CMTime?
    private var expectedPresentationNS: Int64 = 0
    private(set) var result: Result<String, Error>?

    init(completion: XCTestExpectation) {
        self.completion = completion
    }

    deinit { acit_destroy(native) }

    func captureOutput(_ output: AVCaptureOutput, didOutput sampleBuffer: CMSampleBuffer,
                       from connection: AVCaptureConnection) {
        receive(sampleBuffer)
    }

    func receive(_ sampleBuffer: CMSampleBuffer) {
        guard result == nil else { return }
        do {
            if let evidence = try inspect(sampleBuffer) {
                result = .success(evidence)
                completion.fulfill()
            }
        } catch {
            result = .failure(error)
            completion.fulfill()
        }
    }

    private func inspect(_ sampleBuffer: CMSampleBuffer) throws -> String? {
        let timestamp = CMSampleBufferGetPresentationTimeStamp(sampleBuffer)
        guard timestamp.isNumeric,
              previousTimestamp.map({ CMTimeCompare(timestamp, $0) > 0 }) ?? true else {
            throw HardwareFrameError.timestamp
        }
        let origin = firstTimestamp ?? timestamp
        firstTimestamp = origin
        let elapsed = CMTimeSubtract(timestamp, origin)
        let elapsedNS = elapsed.convertScale(1_000_000_000, method: .roundTowardZero)
        guard elapsedNS.isNumeric, elapsedNS.value >= 0 else { throw HardwareFrameError.timestamp }
        expectedPresentationNS = elapsedNS.value
        guard let buffer = CMSampleBufferGetImageBuffer(sampleBuffer),
              CVPixelBufferGetPixelFormatType(buffer) == kCVPixelFormatType_32BGRA,
              CVPixelBufferLockBaseAddress(buffer, .readOnly) == kCVReturnSuccess else {
            throw HardwareFrameError.format
        }
        defer { CVPixelBufferUnlockBaseAddress(buffer, .readOnly) }
        let width = CVPixelBufferGetWidth(buffer)
        let height = CVPixelBufferGetHeight(buffer)
        let stride = CVPixelBufferGetBytesPerRow(buffer)
        guard let address = CVPixelBufferGetBaseAddress(buffer) else { throw HardwareFrameError.format }
        if sequence == 0 {
            guard acit_start_format(native, UInt32(width), UInt32(height), 30, UInt32(ACIT_BGRA8888.rawValue))
                    == ACIT_OK else { throw HardwareFrameError.nativeDelivery }
        }
        var plane = acit_plane(data: UnsafeRawPointer(address).assumingMemoryBound(to: UInt8.self),
                               byte_count: CVPixelBufferGetDataSize(buffer), row_stride: stride, pixel_stride: 4)
        let context = Unmanaged.passUnretained(self).toOpaque()
        let result = acit_deliver_planes_at(native, &plane, 1, expectedPresentationNS, { context, frame in
            guard let context, let frame else { return 1 }
            let receiver = Unmanaged<HardwareFrameConsumer>.fromOpaque(context).takeUnretainedValue()
            let value = frame.pointee
            let plane = value.planes.0
            let offset = Int(value.height / 2) * plane.row_stride + Int(value.width / 2) * plane.pixel_stride
            guard value.format == ACIT_BGRA8888, value.plane_count == 1,
                  value.sequence == receiver.sequence, let bytes = plane.data,
                  value.presentation_ns == receiver.expectedPresentationNS,
                  offset <= plane.byte_count - 4, bytes[offset + 3] == 255 else { return 1 }
            return 0
        }, context)
        guard result == ACIT_OK else { throw HardwareFrameError.nativeDelivery }
        previousTimestamp = timestamp
        sequence += 1
        guard sequence == 3 else { return nil }
        return "BGRA \(width)x\(height), stride \(stride), frames \(sequence), " +
            "last source time \(timestamp.seconds) s, native presentation \(expectedPresentationNS) ns from first sample"
    }
}
