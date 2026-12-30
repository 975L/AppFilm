/*
 * (c) 2026: 975L <contact@975l.com>
 * (c) 2026: Laurent Marquet <laurent.marquet@laposte.net>
 *
 * This source file is subject to the MIT license that is bundled
 * with this source code in the file LICENSE.
 */

package com.c975l.film

import android.view.WindowManager
import expo.modules.kotlin.functions.Coroutine
import expo.modules.kotlin.modules.Module
import expo.modules.kotlin.modules.ModuleDefinition
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// The bridge to JavaScript, one film at a time
class FilmModule : Module() {
  private var writer: FilmWriter? = null

  override fun definition() = ModuleDefinition {
    Name("C975LFilm")

    Function("textWidth") { text: String, size: Double, weight: Int, font: String? ->
      TextStyle(size.toFloat(), weight, font).width(text, appContext.reactContext?.assets).toDouble()
    }

    AsyncFunction("start") Coroutine { order: String ->
      withContext(Dispatchers.Default) { start(order) }
    }

    AsyncFunction("append") Coroutine { images: String ->
      withContext(Dispatchers.Default) { current().append(images) }
    }

    AsyncFunction("finish") Coroutine { ->
      withContext(Dispatchers.Default) {
        current().finish()
        close()
      }
    }

    AsyncFunction("cancel") Coroutine { ->
      withContext(Dispatchers.Default) { close() }
    }

    OnDestroy {
      close()
    }
  }

  // Opens a film, the one an app reloaded left open being dropped, and answers how long its music lasts
  private fun start(order: String): Double {
    close()
    val next = FilmWriter(FilmOrder.read(order), appContext.reactContext?.assets)
    writer = next
    keepAwake(true)

    return next.open()
  }

  private fun current(): FilmWriter = writer ?: throw IllegalStateException("No film is being made")

  // Lets go of the film, its file leaving unless it is finished
  private fun close() {
    writer?.let {
      it.cancel()
      keepAwake(false)
    }
    writer = null
  }

  // Keeps the screen on while a film is made: the phone would fall asleep before its end
  private fun keepAwake(awake: Boolean) {
    val activity = appContext.currentActivity ?: return
    activity.runOnUiThread {
      if (awake) {
        activity.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
      } else {
        activity.window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
      }
    }
  }
}
