/*
 * (c) 2026: 975L <contact@975l.com>
 * (c) 2026: Laurent Marquet <laurent.marquet@laposte.net>
 *
 * This source file is subject to the MIT license that is bundled
 * with this source code in the file LICENSE.
 */

import AVFoundation
import UIKit
import XCTest
@testable import C975LFilm

final class FilmWriterTests: XCTestCase {
  private let output = FileManager.default.temporaryDirectory.appendingPathComponent("film test.mp4")

  private func order(music: String? = nil) throws -> FilmOrder {
    let tone = try XCTUnwrap(Bundle.module.url(forResource: "tone", withExtension: "m4a")).absoluteString

    return FilmOrder(width: 540, height: 960, scale: 1, rate: 30, bitrate: 1_000_000, music: music ?? tone, output: output.absoluteString)
  }

  // A film the phone reads again: as long as asked, with its images, its sound and its colours
  func testWritesAFilm() throws {
    let writer = try FilmWriter(order: order())
    XCTAssertEqual(try writer.open(), 2, accuracy: 0.1)
    let red = ##"[{"type":"rect","x":0,"y":0,"width":540,"height":480,"color":"#FF0000"},{"type":"text","x":270,"y":800,"text":"Film","size":40,"color":"#000000","align":"center"}]"##
    for _ in 0..<4 {
      try writer.append("[" + Array(repeating: red, count: 15).joined(separator: ",") + "]")
    }
    try writer.finish()
    writer.cancel()

    let film = AVURLAsset(url: output)
    XCTAssertEqual(film.duration.seconds, 2, accuracy: 0.1)
    XCTAssertEqual(film.tracks(withMediaType: .audio).count, 1)
    let video = try XCTUnwrap(film.tracks(withMediaType: .video).first)
    XCTAssertEqual(video.naturalSize, CGSize(width: 540, height: 960))
    XCTAssertEqual(video.nominalFrameRate, 30, accuracy: 0.5)

    let still = try AVAssetImageGenerator(asset: film).copyCGImage(at: CMTime(value: 1, timescale: 1), actualTime: nil)
    XCTAssertTrue(isNear(try pixel(of: still, x: 270, y: 100), [255, 0, 0]))
    XCTAssertTrue(isNear(try pixel(of: still, x: 20, y: 900), [255, 255, 255]))
  }

  // A film given up leaves no file
  func testLeavesNothingWhenCancelled() throws {
    let writer = try FilmWriter(order: order())
    _ = try writer.open()
    try writer.append(#"[[]]"#)
    writer.cancel()

    XCTAssertFalse(FileManager.default.fileExists(atPath: output.path))
  }

  func testRefusesAMissingMusic() throws {
    let writer = try FilmWriter(order: order(music: "file:///missing.m4a"))

    XCTAssertThrowsError(try writer.open())
  }

  // Encoding shifts the colours a little
  private func isNear(_ shown: [Int], _ wanted: [Int]) -> Bool {
    return zip(shown, wanted).allSatisfy { 30 > abs($0 - $1) }
  }
}

final class FramePainterTests: XCTestCase {
  private func paint(_ json: String, scale: Double = 1) throws -> CGImage {
    let context = try XCTUnwrap(CGContext(
      data: nil, width: 100, height: 100, bitsPerComponent: 8, bytesPerRow: 0,
      space: CGColorSpaceCreateDeviceRGB(), bitmapInfo: CGImageAlphaInfo.premultipliedLast.rawValue
    ))
    try FramePainter(scale: scale).paint(JSONDecoder().decode([Drawing].self, from: Data(json.utf8)), in: context)

    return try XCTUnwrap(context.makeImage())
  }

  func testDrawsFromTheTop() throws {
    let image = try paint(##"[{"type":"rect","x":0,"y":0,"width":50,"height":10,"color":"#0000FF"}]"##, scale: 2)

    XCTAssertEqual(try pixel(of: image, x: 99, y: 5), [0, 0, 255])
    XCTAssertEqual(try pixel(of: image, x: 50, y: 25), [255, 255, 255])
  }

  func testDrawsACircleACurveAndTheirTransparency() throws {
    let image = try paint(##"[{"type":"circle","x":30,"y":30,"radius":10,"color":"#000000","alpha":0.5,"stroke":{"color":"#00FF00","width":2}},{"type":"curve","from":{"x":0,"y":80},"control":{"x":50,"y":80},"to":{"x":100,"y":80},"stroke":{"color":"#FF0000","width":6}}]"##)

    XCTAssertEqual(try pixel(of: image, x: 30, y: 30)[0], 128, accuracy: 3)
    XCTAssertEqual(try pixel(of: image, x: 50, y: 80), [255, 0, 0])
  }

  func testDrawsAPictureUpright() throws {
    let file = FileManager.default.temporaryDirectory.appendingPathComponent("picture.png")
    let picture = UIGraphicsImageRenderer(size: CGSize(width: 10, height: 10)).image { renderer in
      UIColor.red.setFill()
      renderer.fill(CGRect(x: 0, y: 0, width: 10, height: 5))
      UIColor.blue.setFill()
      renderer.fill(CGRect(x: 0, y: 5, width: 10, height: 5))
    }
    try XCTUnwrap(picture.pngData()).write(to: file)
    let image = try paint(#"[{"type":"image","uri":"\#(file.absoluteString)","x":0,"y":0,"width":100,"height":100}]"#)

    XCTAssertTrue(200 < (try pixel(of: image, x: 50, y: 20))[0])
    XCTAssertTrue(200 < (try pixel(of: image, x: 50, y: 80))[2])
  }

  // The text stands on its line, narrowed into the width it is given
  func testWritesAText() throws {
    let image = try paint(##"[{"type":"text","x":50,"y":60,"text":"HHHHHHHHHHHHHHHH","size":40,"weight":700,"color":"#000000","align":"center","maxWidth":60}]"##)
    let row = try (0..<100).map { try pixel(of: image, x: $0, y: 45)[0] }

    XCTAssertTrue(row[20...80].contains { 100 > $0 })
    XCTAssertTrue((row[0..<18] + row[82..<100]).allSatisfy { 200 < $0 })
    XCTAssertEqual(try pixel(of: image, x: 50, y: 70), [255, 255, 255])
  }

  func testOutlinesAText() throws {
    let image = try paint(##"[{"type":"rect","x":0,"y":0,"width":100,"height":100,"color":"#0000FF"},{"type":"text","x":50,"y":60,"text":"I","size":40,"color":"#000000","align":"center","stroke":{"color":"#FF0000","width":8}}]"##)
    let row = try (0..<100).map { try pixel(of: image, x: $0, y: 45) }

    XCTAssertTrue(row.contains { 200 < $0[0] && 60 > $0[2] })
  }

  func testMeasuresAText() {
    let one = FramePainter.width(of: "a", size: 20, weight: 400, font: nil)

    XCTAssertGreaterThan(one, 5)
    XCTAssertEqual(FramePainter.width(of: "aaaa", size: 20, weight: 400, font: nil), 4 * one, accuracy: 1)
    XCTAssertGreaterThan(FramePainter.width(of: "a", size: 40, weight: 400, font: "Unknown"), one)
  }

  func testRefusesWhatItCannotDraw() {
    XCTAssertThrowsError(try paint(#"[{"type":"star"}]"#))
    XCTAssertThrowsError(try paint(#"[{"type":"rect","x":0}]"#))
    XCTAssertThrowsError(try paint(#"[{"type":"rect","x":0,"y":0,"width":1,"height":1,"color":"red"}]"#))
  }
}

// The red, green and blue of a pixel, counted from the top
private func pixel(of image: CGImage, x: Int, y: Int) throws -> [Int] {
  let context = try XCTUnwrap(CGContext(
    data: nil, width: 1, height: 1, bitsPerComponent: 8, bytesPerRow: 4,
    space: CGColorSpaceCreateDeviceRGB(), bitmapInfo: CGImageAlphaInfo.premultipliedLast.rawValue
  ))
  context.draw(image, in: CGRect(x: -x, y: y + 1 - image.height, width: image.width, height: image.height))
  let shades = try XCTUnwrap(context.data).assumingMemoryBound(to: UInt8.self)

  return (0..<3).map { Int(shades[$0]) }
}
