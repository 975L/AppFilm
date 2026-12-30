/*
 * (c) 2026: 975L <contact@975l.com>
 * (c) 2026: Laurent Marquet <laurent.marquet@laposte.net>
 *
 * This source file is subject to the MIT license that is bundled
 * with this source code in the file LICENSE.
 */

package com.c975l.film

import android.net.Uri
import org.json.JSONObject

// What a film is asked to be, in pixels
data class FilmOrder(
  val width: Int,
  val height: Int,
  val scale: Float,
  val rate: Int,
  val bitrate: Int,
  val music: String,
  val output: String
) {
  companion object {
    // The order as JavaScript wrote it
    fun read(json: String): FilmOrder {
      val order = JSONObject(json)

      return FilmOrder(
        width = order.getInt("width"),
        height = order.getInt("height"),
        scale = order.getDouble("scale").toFloat(),
        rate = order.getInt("rate"),
        bitrate = order.getInt("bitrate"),
        music = pathOf(order.getString("music")),
        output = pathOf(order.getString("output"))
      )
    }

    // The path of a file told by its address or by its path
    fun pathOf(address: String): String =
      if (address.startsWith("file:")) requireNotNull(Uri.parse(address).path) else address
  }
}
