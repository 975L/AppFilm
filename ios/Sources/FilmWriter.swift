/*
 * (c) 2026: 975L <contact@975l.com>
 * (c) 2026: Laurent Marquet <laurent.marquet@laposte.net>
 *
 * This source file is subject to the MIT license that is bundled
 * with this source code in the file LICENSE.
 */

import AVFoundation
import CoreVideo
import UIKit

// Writes a film: its images encoded in H.264, its music copied as it is
final class FilmWriter {
  // How long a silent encoder is waited for, in seconds: one that fails says so at once, a busy one can take long
  private static let patience = 60.0

  private let order: FilmOrder
  private let painter: FramePainter
  private let output: URL
  private let writer: AVAssetWriter
  private let video: AVAssetWriterInput
  private let adaptor: AVAssetWriterInputPixelBufferAdaptor
  private var reader: AVAssetReader?
  private var music: AVAssetReaderTrackOutput?
  private var audio: AVAssetWriterInput?
  private var musicOver = false
  private var images: Int64 = 0
  private var finished = false

  init(order: FilmOrder) throws {
    self.order = order
    painter = FramePainter(scale: order.scale)
    output = FilmOrder.file(order.output)
    try? FileManager.default.removeItem(at: output)
    writer = try AVAssetWriter(outputURL: output, fileType: .mp4)
    writer.shouldOptimizeForNetworkUse = true

    // The colours are told with the film, or a player would guess them
    video = AVAssetWriterInput(mediaType: .video, outputSettings: [
      AVVideoCodecKey: AVVideoCodecType.h264,
      AVVideoWidthKey: order.width,
      AVVideoHeightKey: order.height,
      AVVideoColorPropertiesKey: [
        AVVideoColorPrimariesKey: AVVideoColorPrimaries_ITU_R_709_2,
        AVVideoTransferFunctionKey: AVVideoTransferFunction_ITU_R_709_2,
        AVVideoYCbCrMatrixKey: AVVideoYCbCrMatrix_ITU_R_709_2
      ],
      AVVideoCompressionPropertiesKey: [AVVideoAverageBitRateKey: order.bitrate]
    ])
    video.expectsMediaDataInRealTime = false
    adaptor = AVAssetWriterInputPixelBufferAdaptor(assetWriterInput: video, sourcePixelBufferAttributes: [
      kCVPixelBufferPixelFormatTypeKey as String: kCVPixelFormatType_32BGRA,
      kCVPixelBufferWidthKey as String: order.width,
      kCVPixelBufferHeightKey as String: order.height,
      kCVPixelBufferCGImageCompatibilityKey as String: true,
      kCVPixelBufferCGBitmapContextCompatibilityKey as String: true
    ])
  }

  // Opens the music and the encoder, and answers how long the music lasts, in seconds
  func open() throws -> Double {
    let asset = AVURLAsset(url: FilmOrder.file(order.music))
    guard let track = asset.tracks(withMediaType: .audio).first else {
      throw FilmError(reason: "The music has no sound")
    }
    let music = AVAssetReaderTrackOutput(track: track, outputSettings: nil)
    let reader = try AVAssetReader(asset: asset)
    reader.add(music)

    // A sound copied as it is needs its format beforehand in an MP4
    let format = (track.formatDescriptions as? [CMFormatDescription])?.first
    let audio = AVAssetWriterInput(mediaType: .audio, outputSettings: nil, sourceFormatHint: format)
    audio.expectsMediaDataInRealTime = false
    guard writer.canAdd(video), writer.canAdd(audio) else {
      throw FilmError(reason: "This phone cannot write this film")
    }
    writer.add(video)
    writer.add(audio)
    guard reader.startReading() else {
      throw reader.error ?? FilmError(reason: "The music cannot be read")
    }
    guard writer.startWriting() else {
      throw failure()
    }
    writer.startSession(atSourceTime: .zero)
    self.reader = reader
    self.music = music
    self.audio = audio

    return track.timeRange.duration.seconds
  }

  // Draws and encodes the next images
  func append(_ json: String) throws {
    for drawings in try JSONDecoder().decode([[Drawing]].self, from: Data(json.utf8)) {
      try autoreleasepool {
        try wait { video.isReadyForMoreMediaData }
        guard adaptor.append(try draw(drawings), withPresentationTime: CMTime(value: images, timescale: order.rate)) else {
          throw failure()
        }
        images += 1
      }
    }
  }

  // Closes the film, the music cut where the images end
  func finish() throws {
    video.markAsFinished()
    try wait { musicOver }
    writer.endSession(atSourceTime: CMTime(value: images, timescale: order.rate))
    let closed = DispatchSemaphore(value: 0)
    writer.finishWriting {
      closed.signal()
    }
    closed.wait()
    guard .completed == writer.status else {
      throw failure()
    }
    finished = true
  }

  // Lets go of everything, the file leaving unless it is finished
  func cancel() {
    reader?.cancelReading()
    if .writing == writer.status {
      writer.cancelWriting()
    }
    if !finished {
      try? FileManager.default.removeItem(at: output)
    }
  }

  // Draws an image in the encoder's own memory
  private func draw(_ drawings: [Drawing]) throws -> CVPixelBuffer {
    var made: CVPixelBuffer?
    guard let pool = adaptor.pixelBufferPool, kCVReturnSuccess == CVPixelBufferPoolCreatePixelBuffer(nil, pool, &made), let buffer = made else {
      throw FilmError(reason: "The encoder takes no image")
    }
    CVPixelBufferLockBaseAddress(buffer, [])
    defer {
      CVPixelBufferUnlockBaseAddress(buffer, [])
    }
    guard let space = CGColorSpace(name: CGColorSpace.sRGB), let context = CGContext(
      data: CVPixelBufferGetBaseAddress(buffer),
      width: order.width,
      height: order.height,
      bitsPerComponent: 8,
      bytesPerRow: CVPixelBufferGetBytesPerRow(buffer),
      space: space,
      bitmapInfo: CGImageAlphaInfo.premultipliedFirst.rawValue | CGBitmapInfo.byteOrder32Little.rawValue
    ) else {
      throw FilmError(reason: "No room for an image")
    }
    try painter.paint(drawings, in: context)

    return buffer
  }

  // Waits for the encoder, giving it the music meanwhile: it asks for both side by side
  private func wait(until ready: () -> Bool) throws {
    let limit = Date().addingTimeInterval(Self.patience)
    while !ready() {
      guard .writing == writer.status else {
        throw failure()
      }
      guard limit > Date() else {
        throw FilmError(reason: "The encoder takes too long")
      }
      if try !copyMusic() {
        Thread.sleep(forTimeInterval: 0.005)
      }
    }
  }

  // Copies a packet of the music, false when the encoder wants none or none is left
  private func copyMusic() throws -> Bool {
    guard let audio, let music, !musicOver, audio.isReadyForMoreMediaData else {
      return false
    }
    guard let packet = music.copyNextSampleBuffer() else {
      if .failed == reader?.status {
        throw reader?.error ?? FilmError(reason: "The music cannot be read")
      }
      audio.markAsFinished()
      musicOver = true

      return false
    }
    if 0 < CMSampleBufferGetNumSamples(packet), !audio.append(packet) {
      throw failure()
    }

    return true
  }

  private func failure() -> Error {
    return writer.error ?? FilmError(reason: "The encoder stopped")
  }
}
