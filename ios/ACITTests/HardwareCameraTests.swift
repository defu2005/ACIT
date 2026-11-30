import AVFoundation
import CoreVideo
import Foundation
import XCTest
@testable import ACIT

final class HardwareCameraTests: XCTestCase {
    func testRearCameraFramesReachNativeConsumer() async throws {
        try await verifyCamera(at: .back)
    }

    func testFrontCameraFramesReachNativeConsumer() async throws {
        try await verifyCamera(at: .front)
    }

    private func verifyCamera(at position: AVCaptureDevice.Position) async throws {
        try XCTSkipIf(Self.isSimulator, "Physical camera capture is verified on a provisioned device.")
        guard let device = AVCaptureDevice.default(.builtInWideAngleCamera, for: .video, position: position) else {
            throw XCTSkip("A physical wide-angle camera at this position is required.")
        }
        if AVCaptureDevice.authorizationStatus(for: .video) == .notDetermined {
            _ = await AVCaptureDevice.requestAccess(for: .video)
        }
        try XCTSkipUnless(AVCaptureDevice.authorizationStatus(for: .video) == .authorized,
                          "Camera access must be granted to the test host.")

        let queue = DispatchQueue(label: "org.acit.hardware-camera")
        let frames = expectation(description: "Camera delivers three BGRA buffers through ACIT")
        let consumer = HardwareFrameConsumer(completion: frames)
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
            output.setSampleBufferDelegate(consumer, queue: queue)
        }
        await withCheckedContinuation { (started: CheckedContinuation<Void, Never>) in
            queue.async {
                session.startRunning()
                started.resume()
            }
        }
        guard queue.sync(execute: { session.isRunning }) else { throw HardwareFrameError.configuration }
        await fulfillment(of: [frames], timeout: 15)
        let completion = queue.sync { consumer.result }
        let evidence = try XCTUnwrap(completion).get()
        let attachment = XCTAttachment(string: evidence)
        attachment.name = "AVCaptureSession frame evidence"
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

private final class HardwareFrameConsumer: NSObject, AVCaptureVideoDataOutputSampleBufferDelegate {
    private let completion: XCTestExpectation
    private let native = acit_create()
    private var sequence = 0 as UInt64
    private var previousTimestamp: CMTime?
    private(set) var result: Result<String, Error>?

    init(completion: XCTestExpectation) {
        self.completion = completion
    }

    deinit { acit_destroy(native) }

    func captureOutput(_ output: AVCaptureOutput, didOutput sampleBuffer: CMSampleBuffer,
                       from connection: AVCaptureConnection) {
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
        previousTimestamp = timestamp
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
        let result = acit_deliver_planes(native, &plane, 1, { context, frame in
            guard let context, let frame else { return 1 }
            let receiver = Unmanaged<HardwareFrameConsumer>.fromOpaque(context).takeUnretainedValue()
            let value = frame.pointee
            let plane = value.planes.0
            let offset = Int(value.height / 2) * plane.row_stride + Int(value.width / 2) * plane.pixel_stride
            guard value.format == ACIT_BGRA8888, value.plane_count == 1,
                  value.sequence == receiver.sequence, let bytes = plane.data,
                  value.presentation_ns == Int64(receiver.sequence) * 1_000_000_000 / 30,
                  offset <= plane.byte_count - 4, bytes[offset + 3] == 255 else { return 1 }
            return 0
        }, context)
        guard result == ACIT_OK else { throw HardwareFrameError.nativeDelivery }
        sequence += 1
        guard sequence == 3 else { return nil }
        return "BGRA \(width)x\(height), stride \(stride), frames \(sequence), last source time \(timestamp.seconds) s"
    }
}
