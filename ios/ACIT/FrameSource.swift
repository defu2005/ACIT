import AVFoundation
import CoreImage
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
    func frame(at seconds: Double) throws -> CIImage?
    func close()
}

final class ColorBars: FrameSource {
    private let image: CIImage
    private var position = 0

    init(width: Int, height: Int) {
        let colors: [CIColor] = [
            .white, .yellow, .cyan, .green, .magenta, .red, .blue,
        ]
        var result = CIImage(color: .black).cropped(to: CGRect(x: 0, y: 0, width: width, height: height))
        for (index, color) in colors.enumerated() {
            let x = index * width / colors.count
            let end = (index + 1) * width / colors.count
            let bar = CIImage(color: color).cropped(to: CGRect(x: x, y: 0, width: end - x, height: height))
            result = bar.composited(over: result)
        }
        image = result
    }

    func frame(at seconds: Double) -> CIImage? {
        let span = max(1, Int(image.extent.width) - 24)
        let marker = CGRect(x: (position * 3) % span, y: 12, width: 24, height: 12)
        position = (position + 1) % span
        return CIImage(color: .black).cropped(to: marker).composited(over: image)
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

    func frame(at seconds: Double) -> CIImage? { image }
    func close() {}
}

final class VideoSource: FrameSource {
    private let reader: AVAssetReader
    private let output: AVAssetReaderTrackOutput
    private let duration: Double
    private let transform: CGAffineTransform
    private var firstPTS: Double?
    private var current: CMSampleBuffer?
    private var next: CMSampleBuffer?

    init(url: URL) async throws {
        let asset = AVURLAsset(url: url)
        guard let track = try await asset.loadTracks(withMediaType: .video).first else {
            throw PlaybackError.invalidSource
        }
        let duration = try await asset.load(.duration).seconds
        guard duration.isFinite && duration > 0 else { throw PlaybackError.invalidSource }
        self.duration = duration
        self.transform = try await track.load(.preferredTransform)
        reader = try AVAssetReader(asset: asset)
        output = AVAssetReaderTrackOutput(track: track, outputSettings: [
            kCVPixelBufferPixelFormatTypeKey as String: kCVPixelFormatType_32BGRA,
        ])
        output.alwaysCopiesSampleData = false
        guard reader.canAdd(output) else { throw PlaybackError.invalidSource }
        reader.add(output)
        guard reader.startReading() else { throw reader.error ?? PlaybackError.decode }
        current = output.copyNextSampleBuffer()
        next = output.copyNextSampleBuffer()
        firstPTS = current?.presentationTimeStamp.seconds
        guard firstPTS?.isFinite == true else {
            reader.cancelReading()
            throw PlaybackError.decode
        }
    }

    func frame(at seconds: Double) throws -> CIImage? {
        if reader.status == .failed { throw reader.error ?? PlaybackError.decode }
        if seconds >= duration { return nil }
        guard let firstPTS else { throw PlaybackError.decode }
        while let pending = next, pending.presentationTimeStamp.seconds - firstPTS <= seconds {
            try Task.checkCancellation()
            current = pending
            next = output.copyNextSampleBuffer()
        }
        if reader.status == .failed { throw reader.error ?? PlaybackError.decode }
        guard let buffer = current?.imageBuffer else { throw PlaybackError.decode }
        return CIImage(cvPixelBuffer: buffer).transformed(by: transform)
    }

    func close() { reader.cancelReading() }
}
