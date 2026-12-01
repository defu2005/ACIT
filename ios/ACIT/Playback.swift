import CoreFoundation
import CoreGraphics
import CoreImage
import CoreMedia
import CoreVideo
import Foundation

enum PlaybackBackend: String, CaseIterable, Identifiable {
    case api = "Camera API test adapters"
    case frames = "Frame delivery"
    case hal = "Camera HAL"
    case emulation = "Camera emulation"

    var id: Self { self }
    var canStart: Bool { source(for: .synthetic) != nil }

    var detail: String {
        switch self {
        case .api: "External test backend. Requires the signed XCTest host, camera access and a physical device."
        case .frames: "Available · Local media or test pattern · RGBA8888 · up to 1280 × 720 at 30 FPS target"
        case .hal: "Unavailable. iOS provides no public camera HAL provider interface."
        case .emulation: "Available · Test pattern · RGBA8888 · up to 1280 × 720 at 30 FPS target"
        }
    }

    func source(for selected: PlaybackConfig.Source) -> PlaybackConfig.Source? {
        switch self {
        case .frames: selected
        case .emulation: .synthetic
        case .api, .hal: nil
        }
    }
}

struct PlaybackConfig: Sendable {
    enum Source: Sendable {
        case synthetic
        case image(URL)
        case video(URL)

        var url: URL? {
            switch self {
            case .synthetic: nil
            case .image(let url), .video(let url): url
            }
        }

        func open(width: Int, height: Int, videoPixelFormat: OSType) async throws -> any FrameSource {
            switch self {
            case .synthetic: ColorBars(width: width, height: height)
            case .image(let url): try StillSource(url: url, maxDimension: max(width, height))
            case .video(let url): try await VideoSource(url: url, pixelFormat: videoPixelFormat)
            }
        }
    }

    let source: Source
    let width: Int
    let height: Int
    let fps: Int
    let loop: Bool
    let quarterTurns: UInt32
    let mirror: Bool
    let fill: Bool
}

struct Preview: @unchecked Sendable {
    // CGImage and its privately owned backing bytes are immutable.
    let image: CGImage
    let sequence: UInt64
    let presentationNs: Int64
    let dropped: Int
    let deliveredFPS: Double?
    let callbackMilliseconds: Double
}

actor PlaybackControl {
    private(set) var paused = false
    private var pauseRevision: UInt64 = 0

    func setPaused(_ paused: Bool, revision: UInt64) {
        guard revision > pauseRevision else { return }
        pauseRevision = revision
        self.paused = paused
    }
}

// The view and its pointers are valid only for the duration of the callback.
typealias FrameSink = @Sendable (acit_frame) throws -> Void

private final class FrameDelivery {
    let continuation: AsyncThrowingStream<Preview, Error>.Continuation?
    let colorSpace: CGColorSpace
    let sink: FrameSink?
    var dropped = 0
    private let clock = ContinuousClock()
    private var tickStart: ContinuousClock.Instant?
    private var firstDelivery: (time: ContinuousClock.Instant, sequence: UInt64)?
    var previewImage: CGImage?
    private(set) var failure: Error?

    init(_ continuation: AsyncThrowingStream<Preview, Error>.Continuation?,
         colorSpace: CGColorSpace, sink: FrameSink?) {
        self.continuation = continuation
        self.colorSpace = colorSpace
        self.sink = sink
    }

    func beginFrame(at time: ContinuousClock.Instant) { tickStart = time }

    func resetRate() { firstDelivery = nil }

    private func seconds(_ duration: Duration) -> Double {
        let parts = duration.components
        return Double(parts.seconds) + Double(parts.attoseconds) / 1e18
    }

    func accept(_ frame: acit_frame) -> Int32 {
        let arrival = clock.now
        do {
            try sink?(frame)
        } catch {
            failure = error
            return 1
        }
        guard let continuation else { return 0 }
        guard let tickStart else { return 1 }
        var deliveredFPS: Double? = nil
        if let firstDelivery {
            let elapsed = seconds(firstDelivery.time.duration(to: arrival))
            if elapsed > 0 { deliveredFPS = Double(frame.sequence - firstDelivery.sequence) / elapsed }
        } else {
            firstDelivery = (arrival, frame.sequence)
        }
        if previewImage == nil {
            guard let rgba = frame.rgba,
                  let data = CFDataCreate(nil, rgba, frame.byte_count),
                  let provider = CGDataProvider(data: data),
                  let image = CGImage(width: Int(frame.width), height: Int(frame.height),
                                      bitsPerComponent: 8, bitsPerPixel: 32, bytesPerRow: frame.row_stride,
                                      space: colorSpace,
                                      bitmapInfo: .init(rawValue: CGImageAlphaInfo.premultipliedLast.rawValue),
                                      provider: provider, decode: nil, shouldInterpolate: true,
                                      intent: .defaultIntent) else { return 1 }
            previewImage = image
        }
        guard let image = previewImage else { return 1 }
        let result = continuation.yield(Preview(image: image, sequence: frame.sequence,
                                                presentationNs: frame.presentation_ns, dropped: dropped,
                                                deliveredFPS: deliveredFPS,
                                                callbackMilliseconds: seconds(tickStart.duration(to: arrival)) * 1_000))
        if case .dropped = result { dropped += 1 }
        return 0
    }
}

enum Playback {
    struct Session {
        let frames: AsyncThrowingStream<Preview, Error>
        let producer: Task<Void, Never>
    }

    static func frames(
        config: PlaybackConfig, control: PlaybackControl, sink: FrameSink? = nil
    ) -> AsyncThrowingStream<Preview, Error> {
        open(config: config, control: control, sink: sink).frames
    }

    static func open(config: PlaybackConfig, control: PlaybackControl, sink: FrameSink? = nil) -> Session {
        let (stream, continuation) = AsyncThrowingStream<Preview, Error>.makeStream(bufferingPolicy: .bufferingNewest(1))
        let producer = Task.detached(priority: .userInitiated) {
            do {
                try await run(config, control, continuation, sink)
                continuation.finish()
            } catch is CancellationError {
                continuation.finish()
            } catch {
                continuation.finish(throwing: error)
            }
        }
        continuation.onTermination = { _ in producer.cancel() }
        return Session(frames: stream, producer: producer)
    }

    static func deliver(
        config: PlaybackConfig, control: PlaybackControl,
        videoPixelFormat: OSType = kCVPixelFormatType_32BGRA,
        omitOpaqueVideoComposite: Bool = true,
        onFrameTiming: (@Sendable (_ sourceNs: UInt64, _ renderNs: UInt64, _ renderedOpaqueVideo: Bool) -> Void)? = nil,
        sink: @escaping FrameSink
    ) async throws {
        try await run(config, control, nil, sink, videoPixelFormat, omitOpaqueVideoComposite, onFrameTiming)
    }

    private static func run(
        _ config: PlaybackConfig, _ control: PlaybackControl,
        _ continuation: AsyncThrowingStream<Preview, Error>.Continuation?,
        _ sink: FrameSink?,
        _ videoPixelFormat: OSType = kCVPixelFormatType_32BGRA,
        _ omitOpaqueVideoComposite: Bool = true,
        _ onFrameTiming: (@Sendable (UInt64, UInt64, Bool) -> Void)? = nil
    ) async throws {
        guard (1...8192).contains(config.width), (1...8192).contains(config.height),
              (1...240).contains(config.fps) else { throw PlaybackError.session }
        guard let session = acit_create() else { throw PlaybackError.session }
        defer { acit_destroy(session) }
        guard acit_start(session, UInt32(config.width), UInt32(config.height), UInt32(config.fps)) == ACIT_OK
        else { throw PlaybackError.session }

        let scoped = config.source.url?.startAccessingSecurityScopedResource() ?? false
        defer { if scoped { config.source.url?.stopAccessingSecurityScopedResource() } }
        var source: (any FrameSource)? = try await config.source.open(
            width: config.width, height: config.height, videoPixelFormat: videoPixelFormat)
        defer { source?.close() }

        let clock = ContinuousClock()
        let period = Duration.nanoseconds(1_000_000_000 / config.fps)
        let stride = config.width * 4
        var pixels = [UInt8](repeating: 0, count: stride * config.height)
        let bounds = CGRect(x: 0, y: 0, width: config.width, height: config.height)
        let directBars = config.quarterTurns == 0 && !config.mirror ? source as? ColorBars : nil
        let pipeline = directBars == nil ? CIContext(options: [.cacheIntermediates: false]) : nil
        guard let color = CGColorSpace(name: CGColorSpace.sRGB) else { throw PlaybackError.preview }
        let consumer = FrameDelivery(continuation, colorSpace: color, sink: sink)
        let consumerContext = Unmanaged.passRetained(consumer)
        defer { consumerContext.release() }
        var position = 0
        var paused = false
        // The source owns the image for the current sample.
        weak var renderedFrame: CIImage?
        var tickDeadline = clock.now

        while !Task.isCancelled {
            let requested = await control.paused
            if requested != paused {
                let result = requested ? acit_pause(session) : acit_resume(session)
                guard result == ACIT_OK else { throw PlaybackError.session }
                paused = requested
                consumer.resetRate()
                tickDeadline = clock.now
            }
            if !paused {
                consumer.beginFrame(at: clock.now)
                let sourceStart = onFrameTiming == nil ? 0 : DispatchTime.now().uptimeNanoseconds
                var sourceEnd = sourceStart
                var output: CIImage? = nil
                var reuseBitmap = false
                var renderedOpaqueVideo = false
                if directBars == nil {
                    var frame = try source?.frame(at: CMTime(value: Int64(position), timescale: Int32(config.fps)))
                    if frame == nil && config.loop {
                        source?.close()
                        source = nil
                        source = try await config.source.open(width: config.width, height: config.height,
                                                              videoPixelFormat: videoPixelFormat)
                        try Task.checkCancellation()
                        position = 0
                        frame = try source?.frame(at: .zero)
                    }
                    guard let frame else { return }
                    if onFrameTiming != nil { sourceEnd = DispatchTime.now().uptimeNanoseconds }
                    reuseBitmap = renderedFrame === frame
                    if !reuseBitmap {
                        if omitOpaqueVideoComposite, (source as? VideoSource)?.providesOpaqueFramesAtOrigin == true,
                           config.quarterTurns == 0, !config.mirror, frame.extent == bounds {
                            output = frame
                            renderedOpaqueVideo = true
                        } else {
                            output = try renderInput(frame, bounds: bounds, config: config)
                        }
                        renderedFrame = frame
                    }
                }
                if !reuseBitmap { consumer.previewImage = nil }
                let result = pixels.withUnsafeMutableBytes { bytes in
                    guard let base = bytes.baseAddress else { return ACIT_INVALID }
                    if let directBars {
                        directBars.writeRGBA(into: bytes)
                    } else if let pipeline, let output {
                        pipeline.render(output, toBitmap: base, rowBytes: stride,
                                        bounds: bounds, format: .RGBA8, colorSpace: color)
                    } else if !reuseBitmap {
                        return ACIT_INVALID
                    }
                    if let onFrameTiming {
                        onFrameTiming(sourceEnd - sourceStart, DispatchTime.now().uptimeNanoseconds - sourceEnd,
                                      renderedOpaqueVideo)
                    }
                    return acit_deliver(session, bytes.baseAddress?.assumingMemoryBound(to: UInt8.self),
                                        bytes.count, stride, { context, frame in
                        guard let context, let frame else { return 1 }
                        return Unmanaged<FrameDelivery>.fromOpaque(context).takeUnretainedValue()
                            .accept(frame.pointee)
                    }, consumerContext.toOpaque())
                }
                guard result == ACIT_OK else { throw consumer.failure ?? PlaybackError.preview }
                position += 1
            }
            tickDeadline = max(tickDeadline.advanced(by: period), clock.now)
            try await clock.sleep(until: tickDeadline, tolerance: .zero)
        }
    }

    private static func renderInput(_ frame: CIImage, bounds: CGRect, config: PlaybackConfig) throws -> CIImage {
        let extent = frame.extent
        var transform = acit_transform()
        guard acit_frame_transform(Double(extent.width), Double(extent.height),
                                    Double(bounds.width), Double(bounds.height),
                                    config.quarterTurns, config.mirror ? 1 : 0,
                                    config.fill ? 1 : 0, &transform) == ACIT_OK
        else { throw PlaybackError.decode }
        // Convert the shared top-left coordinates to Core Image's bottom-left origin.
        let height = Double(extent.height)
        let affine = CGAffineTransform(
            a: CGFloat(transform.a), b: CGFloat(-transform.b),
            c: CGFloat(-transform.c), d: CGFloat(transform.d),
            tx: CGFloat(transform.tx + transform.c * height),
            ty: CGFloat(Double(bounds.height) - transform.ty - transform.d * height))
        let sourceAtOrigin = frame.transformed(by: CGAffineTransform(
            translationX: -extent.minX, y: -extent.minY))
        return sourceAtOrigin.transformed(by: affine).composited(over: CIImage(color: .black))
    }
}
