/*
 * (c) 2026: 975L <contact@975l.com>
 * (c) 2026: Laurent Marquet <laurent.marquet@laposte.net>
 *
 * This source file is subject to the MIT license that is bundled
 * with this source code in the file LICENSE.
 */

import CoreText
import UIKit

// Draws the images of a film from the lists JavaScript sends
final class FramePainter {
  private let scale: CGFloat

  // The pictures last read, the same one being drawn on image after image
  private let pictures = NSCache<NSString, UIImage>()

  init(scale: Double) {
    self.scale = CGFloat(scale)
    pictures.countLimit = 2
  }

  // Draws a whole image over the one before, its top at the top
  func paint(_ drawings: [Drawing], in context: CGContext) throws {
    let size = CGSize(width: context.width, height: context.height)
    context.saveGState()
    defer {
      context.restoreGState()
    }
    context.setFillColor(UIColor.white.cgColor)
    context.fill(CGRect(origin: .zero, size: size))
    context.translateBy(x: 0, y: size.height)
    context.scaleBy(x: scale, y: -scale)
    UIGraphicsPushContext(context)
    defer {
      UIGraphicsPopContext()
    }
    for drawing in drawings {
      context.saveGState()
      defer {
        context.restoreGState()
      }
      context.setAlpha(CGFloat(drawing.alpha ?? 1))
      try draw(drawing, in: context)
    }
  }

  // How wide a text is
  static func width(of text: String, size: Double, weight: Int, font: String?) -> Double {
    return CTLineGetTypographicBounds(line(text, [fontKey: face(size: size, weight: weight, name: font)]), nil, nil, nil)
  }

  private func draw(_ drawing: Drawing, in context: CGContext) throws {
    switch drawing.type {
    case "image":
      try picture(need(drawing.uri)).draw(in: box(drawing))
    case "rect":
      context.setFillColor(try Self.color(drawing.color))
      context.fill(try box(drawing))
    case "circle":
      try drawCircle(drawing, in: context)
    case "curve":
      try dress(context, with: need(drawing.stroke))
      context.move(to: try point(drawing.from))
      context.addQuadCurve(to: try point(drawing.to), control: try point(drawing.control))
      context.strokePath()
    case "text":
      try drawText(drawing, in: context)
    default:
      throw FilmError(reason: "Unknown drawing: \(drawing.type)")
    }
  }

  private func drawCircle(_ drawing: Drawing, in context: CGContext) throws {
    let centre = CGPoint(x: try need(drawing.x), y: try need(drawing.y))
    let radius = CGFloat(try need(drawing.radius))
    let circle = CGRect(x: centre.x - radius, y: centre.y - radius, width: 2 * radius, height: 2 * radius)
    context.setFillColor(try Self.color(drawing.color))
    context.fillEllipse(in: circle)
    if let stroke = drawing.stroke {
      try dress(context, with: stroke)
      context.strokeEllipse(in: circle)
    }
  }

  // Writes a line over its outline, narrowed rather than cut when it is too long
  private func drawText(_ drawing: Drawing, in context: CGContext) throws {
    let text = try need(drawing.text)
    let size = try need(drawing.size)
    let font = Self.face(size: size, weight: drawing.weight ?? 400, name: drawing.font)
    let filled = Self.line(text, [Self.fontKey: font, Self.colorKey: try Self.color(drawing.color)])
    let width = CTLineGetTypographicBounds(filled, nil, nil, nil)
    let shown = min(width, drawing.maxWidth ?? width)
    let left = try need(drawing.x) - ("center" == drawing.align ? shown / 2 : 0)

    // Core Text writes upwards
    context.translateBy(x: CGFloat(left), y: CGFloat(try need(drawing.y)))
    context.scaleBy(x: 0 < width ? CGFloat(shown / width) : 1, y: -1)
    context.textMatrix = .identity
    context.setLineJoin(.round)
    if let stroke = drawing.stroke {
      // A stroke is told in hundredths of the size of the font
      let outline = Self.line(text, [
        Self.fontKey: font,
        Self.strokeColorKey: try Self.color(stroke.color),
        Self.strokeWidthKey: 100 * stroke.width / size
      ])
      context.textPosition = .zero
      CTLineDraw(outline, context)
    }
    context.textPosition = .zero
    CTLineDraw(filled, context)
  }

  private func dress(_ context: CGContext, with stroke: Drawing.Stroke) throws {
    context.setStrokeColor(try Self.color(stroke.color))
    context.setLineWidth(CGFloat(stroke.width))
  }

  private func point(_ at: Drawing.Point?) throws -> CGPoint {
    let known = try need(at)

    return CGPoint(x: known.x, y: known.y)
  }

  private func box(_ drawing: Drawing) throws -> CGRect {
    return CGRect(x: try need(drawing.x), y: try need(drawing.y), width: try need(drawing.width), height: try need(drawing.height))
  }

  private func picture(_ uri: String) throws -> UIImage {
    if let known = pictures.object(forKey: uri as NSString) {
      return known
    }
    guard let read = UIImage(contentsOfFile: FilmOrder.file(uri).path) else {
      throw FilmError(reason: "This picture cannot be read")
    }
    pictures.setObject(read, forKey: uri as NSString)

    return read
  }

  private static let fontKey = NSAttributedString.Key(kCTFontAttributeName as String)
  private static let colorKey = NSAttributedString.Key(kCTForegroundColorAttributeName as String)
  private static let strokeColorKey = NSAttributedString.Key(kCTStrokeColorAttributeName as String)
  private static let strokeWidthKey = NSAttributedString.Key(kCTStrokeWidthAttributeName as String)

  private static func line(_ text: String, _ style: [NSAttributedString.Key: Any]) -> CTLine {
    return CTLineCreateWithAttributedString(NSAttributedString(string: text, attributes: style))
  }

  // A font of the app or, without a name, the phone's own
  private static func face(size: Double, weight: Int, name: String?) -> UIFont {
    if let name, let font = UIFont(name: name, size: CGFloat(size)) {
      return font
    }
    let weights: [Int: UIFont.Weight] = [500: .medium, 600: .semibold, 700: .bold]

    return UIFont.systemFont(ofSize: CGFloat(size), weight: weights[weight] ?? .regular)
  }

  // A colour written #RRGGBB
  private static func color(_ hex: String?) throws -> CGColor {
    guard let hex, hex.hasPrefix("#"), 7 == hex.count, let value = Int(hex.dropFirst(), radix: 16) else {
      throw FilmError(reason: "This is not a colour: \(hex ?? "none")")
    }
    let parts = [16, 8, 0].map { CGFloat((value >> $0) & 255) / 255 }

    return UIColor(red: parts[0], green: parts[1], blue: parts[2], alpha: 1).cgColor
  }
}

// What a drawing of this type cannot do without
private func need<T>(_ value: T?) throws -> T {
  guard let value else {
    throw FilmError(reason: "A drawing lacks one of its values")
  }

  return value
}
