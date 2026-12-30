/*
 * (c) 2026: 975L <contact@975l.com>
 * (c) 2026: Laurent Marquet <laurent.marquet@laposte.net>
 *
 * This source file is subject to the MIT license that is bundled
 * with this source code in the file LICENSE.
 */

import Foundation

// Why a film cannot be made
struct FilmError: LocalizedError {
  let reason: String

  var errorDescription: String? {
    return reason
  }
}

// What a film is asked to be, in pixels
struct FilmOrder: Decodable {
  let width: Int
  let height: Int
  let scale: Double
  let rate: Int32
  let bitrate: Int
  let music: String
  let output: String

  // The order as JavaScript wrote it
  static func read(_ json: String) throws -> FilmOrder {
    return try JSONDecoder().decode(FilmOrder.self, from: Data(json.utf8))
  }

  // The file told by its address or by its path
  static func file(_ address: String) -> URL {
    if address.hasPrefix("file:"), let url = URL(string: address) {
      return url
    }

    return URL(fileURLWithPath: address)
  }
}

// One thing drawn on an image, each type having some of these
struct Drawing: Decodable {
  struct Point: Decodable {
    let x: Double
    let y: Double
  }

  struct Stroke: Decodable {
    let color: String
    let width: Double
  }

  let type: String
  let alpha: Double?
  let x: Double?
  let y: Double?
  let width: Double?
  let height: Double?
  let radius: Double?
  let color: String?
  let stroke: Stroke?
  let uri: String?
  let from: Point?
  let control: Point?
  let to: Point?
  let text: String?
  let size: Double?
  let weight: Int?
  let font: String?
  let align: String?
  let maxWidth: Double?
}
