/*
 * (c) 2026: 975L <contact@975l.com>
 * (c) 2026: Laurent Marquet <laurent.marquet@laposte.net>
 *
 * This source file is subject to the MIT license that is bundled
 * with this source code in the file LICENSE.
 */

import ExpoModulesCore
import UIKit

// The bridge to JavaScript, one film at a time, all its steps on one queue
public final class C975LFilmModule: Module {
  private let queue = DispatchQueue(label: "com.c975l.film", qos: .userInitiated)
  private var writer: FilmWriter?

  public func definition() -> ModuleDefinition {
    Name("C975LFilm")

    Function("textWidth") { (text: String, size: Double, weight: Int, font: String?) -> Double in
      return FramePainter.width(of: text, size: size, weight: weight, font: font)
    }

    AsyncFunction("start") { (order: String) -> Double in
      self.close()
      let next = try FilmWriter(order: FilmOrder.read(order))
      self.writer = next
      self.keepAwake(true)

      return try next.open()
    }.runOnQueue(queue)

    AsyncFunction("append") { (images: String) in
      try self.current().append(images)
    }.runOnQueue(queue)

    AsyncFunction("finish") {
      try self.current().finish()
      self.close()
    }.runOnQueue(queue)

    AsyncFunction("cancel") {
      self.close()
    }.runOnQueue(queue)

    OnDestroy {
      self.queue.async {
        self.close()
      }
    }
  }

  private func current() throws -> FilmWriter {
    guard let writer else {
      throw FilmError(reason: "No film is being made")
    }

    return writer
  }

  // Lets go of the film, its file leaving unless it is finished
  private func close() {
    guard let writer else {
      return
    }
    writer.cancel()
    self.writer = nil
    keepAwake(false)
  }

  // Keeps the screen on while a film is made: the phone would fall asleep before its end
  private func keepAwake(_ awake: Bool) {
    DispatchQueue.main.async {
      UIApplication.shared.isIdleTimerDisabled = awake
    }
  }
}
