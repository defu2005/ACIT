import AVFoundation
import CoreImage
import CoreMedia
import CoreVideo
import Foundation
import ImageIO

enum PlaybackError: LocalizedError {
    case invalidSource
    case decode
    case session
    case preview

    var errorDescription: String? {
        switch self {
        case .invalidSource: "The selected file has no readable image or video track."
        case .decode: "A frame could not be decoded."
        case .session: "The frame session rejected the operation."
        case .preview: "The preview consumer could not create an image."
        }
    }
}

protocol FrameSource: AnyObject {
    // A previously returned CIImage may be reused only while its pixels are unchanged.
    func frame(at time: CMTime) throws -> CIImage?
    func close()
}

final class ColorBars: FrameSource {
    private let width: Int
    private let height: Int
    private lazy var rgbaRow: [UInt8] = {
        let rgb: [[UInt8]] = [
            [255, 255, 255], [255, 255, 0], [0, 255, 255], [0, 255, 0],
            [255, 0, 255], [255, 0, 0], [0, 0, 255],
        ]
        var row = [UInt8](repeating: 255, count: width * 4)
        for (index, color) in rgb.enumerated() {
            for x in (index * width / rgb.count)..<((index + 1) * width / rgb.count) {
                row[x * 4] = color[0]
                row[x * 4 + 1] = color[1]
                row[x * 4 + 2] = color[2]
            }
        }
        return row
    }()
    private lazy var image: CIImage = {
        let colorSpace = CGColorSpace(name: CGColorSpace.sRGB)
        // A single row is stretched vertically. Each bar already occupies its final x range.
        return CIImage(bitmapData: Data(rgbaRow), bytesPerRow: width * 4,
                       size: CGSize(width: width, height: 1), format: .RGBA8, colorSpace: colorSpace)
            .clampedToExtent()
            .transformed(by: CGAffineTransform(scaleX: 1, y: CGFloat(height)))
            .cropped(to: CGRect(x: 0, y: 0, width: width, height: height))
    }()
    private var position = 0

    init(width: Int, height: Int) {
        self.width = width
        self.height = height
    }

    func frame(at time: CMTime) -> CIImage? {
        let marker = CGRect(x: nextMarkerX(), y: 12, width: 24, height: 12).intersection(image.extent)
        guard !marker.isEmpty else { return image }
        return CIImage(color: .black).cropped(to: marker).composited(over: image).cropped(to: image.extent)
    }

    func writeRGBA(into target: UnsafeMutableRawBufferPointer) {
        let stride = width * 4
        guard let destination = target.baseAddress, target.count == stride * height else { return }
        let marker = nextMarkerX()
        rgbaRow.withUnsafeBytes { row in
            guard let source = row.baseAddress else { return }
            for y in 0..<height {
                destination.advanced(by: y * stride).copyMemory(from: source, byteCount: stride)
            }
        }
        let top = max(0, height - 24)
        let bottom = max(0, height - 12)
        let right = min(width, marker + 24)
        for y in top..<bottom {
            for x in marker..<right {
                let index = y * stride + x * 4
                target[index] = 0
                target[index + 1] = 0
                target[index + 2] = 0
            }
        }
    }

    private func nextMarkerX() -> Int {
        let span = max(1, width - 24)
        let marker = (position * 3) % span
        position = (position + 1) % span
        return marker
    }

    func close() {}
}

final class StillSource: FrameSource {
    private let image: CIImage

    init(url: URL, maxDimension: Int) throws {
        let options: [CFString: Any] = [
            kCGImageSourceCreateThumbnailFromImageAlways: true,
            kCGImageSourceCreateThumbnailWithTransform: true,
            kCGImageSourceThumbnailMaxPixelSize: maxDimension,
        ]
        guard let source = CGImageSourceCreateWithURL(url as CFURL, nil),
              let image = CGImageSourceCreateThumbnailAtIndex(source, 0, options as CFDictionary)
        else { throw PlaybackError.invalidSource }
        self.image = CIImage(cgImage: image)
    }

    func frame(at time: CMTime) -> CIImage? { image }
    func close() {}
}

final class VideoSource: FrameSource {
    private let reader: AVAssetReader
    private let output: AVAssetReaderTrackOutput
    private let duration: CMTime
    private let transform: CGAffineTransform
    private let pixelFormat: OSType
    let providesOpaqueFramesAtOrigin: Bool
    private var firstPTS = CMTime.invalid
    private var current: CMSampleBuffer?
    private var next: CMSampleBuffer?
    private var currentImage: CIImage?

    init(url: URL, pixelFormat: OSType = kCVPixelFormatType_32BGRA) async throws {
        let asset = AVURLAsset(url: url)
        guard let track = try await asset.loadTracks(withMediaType: .video).first else {
            throw PlaybackError.invalidSource
        }
        let duration = (try await track.load(.timeRange)).duration
        guard duration.isNumeric, CMTimeCompare(duration, .zero) > 0 else { throw PlaybackError.invalidSource }
        self.duration = duration
        let trackTransform = try await track.load(.preferredTransform)
        // Convert the track's top-left video coordinates to Core Image's bottom-left coordinates.
        // Playback normalizes the transformed extent before laying it out in the output.
        self.transform = CGAffineTransform(a: trackTransform.a, b: -trackTransform.b,
                                           c: -trackTransform.c, d: trackTransform.d,
                                           tx: trackTransform.tx, ty: -trackTransform.ty)
        let formats = (try? await track.load(.formatDescriptions)) ?? []
        try Task.checkCancellation()
        providesOpaqueFramesAtOrigin = trackTransform.isIdentity && !formats.isEmpty &&
            formats.allSatisfy { CMFormatDescriptionGetMediaSubType($0) == kCMVideoCodecType_H264 }
        self.pixelFormat = pixelFormat
        reader = try AVAssetReader(asset: asset)
        output = AVAssetReaderTrackOutput(track: track, outputSettings: [
            kCVPixelBufferPixelFormatTypeKey as String: pixelFormat,
        ])
        output.alwaysCopiesSampleData = false
        guard reader.canAdd(output) else { throw PlaybackError.invalidSource }
        reader.add(output)
        guard reader.startReading() else { throw reader.error ?? PlaybackError.decode }
        current = output.copyNextSampleBuffer()
        next = output.copyNextSampleBuffer()
        firstPTS = current?.presentationTimeStamp ?? .invalid
        guard firstPTS.isNumeric else {
            reader.cancelReading()
            throw PlaybackError.decode
        }
    }

    func frame(at time: CMTime) throws -> CIImage? {
        if reader.status == .failed { throw reader.error ?? PlaybackError.decode }
        guard time.isNumeric, CMTimeCompare(time, .zero) >= 0 else { throw PlaybackError.decode }
        if CMTimeCompare(time, duration) >= 0 { return nil }
        while let pending = next {
            let pts = pending.presentationTimeStamp
            let relativePTS = CMTimeSubtract(pts, firstPTS)
            guard let currentPTS = current?.presentationTimeStamp, relativePTS.isNumeric,
                  CMTimeCompare(pts, currentPTS) >= 0 else {
                throw PlaybackError.decode
            }
            if CMTimeCompare(relativePTS, time) > 0 { break }
            try Task.checkCancellation()
            current = pending
            currentImage = nil
            next = output.copyNextSampleBuffer()
        }
        if reader.status == .failed { throw reader.error ?? PlaybackError.decode }
        if let currentImage { return currentImage }
        guard let buffer = current?.imageBuffer, CVPixelBufferGetPixelFormatType(buffer) == pixelFormat else {
            throw PlaybackError.decode
        }
        let image = CIImage(cvPixelBuffer: buffer).transformed(by: transform)
        currentImage = image
        return image
    }

    func close() { reader.cancelReading() }
}
