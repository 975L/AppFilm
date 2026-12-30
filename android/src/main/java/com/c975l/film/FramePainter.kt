/*
 * (c) 2026: 975L <contact@975l.com>
 * (c) 2026: Laurent Marquet <laurent.marquet@laposte.net>
 *
 * This source file is subject to the MIT license that is bundled
 * with this source code in the file LICENSE.
 */

package com.c975l.film

import android.content.res.AssetManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Build
import android.util.LruCache
import com.facebook.react.common.assets.ReactFontManager
import org.json.JSONArray
import org.json.JSONObject

// How a text is written, the font being one of the app or, without a name, the phone's own
class TextStyle(private val size: Float, private val weight: Int, private val font: String?) {
  // Gives a paint this style
  fun dress(paint: Paint, assets: AssetManager?) {
    paint.textSize = size
    paint.textScaleX = 1f
    paint.typeface = when {
      null != font -> ReactFontManager.getInstance().getTypeface(font, weight, false, assets)
      Build.VERSION_CODES.P <= Build.VERSION.SDK_INT -> Typeface.create(Typeface.DEFAULT, weight, false)
      600 <= weight -> Typeface.DEFAULT_BOLD
      else -> Typeface.DEFAULT
    }
  }

  // How wide a text is
  fun width(text: String, assets: AssetManager?): Float {
    val paint = Paint(Paint.SUBPIXEL_TEXT_FLAG or Paint.LINEAR_TEXT_FLAG)
    dress(paint, assets)

    return paint.measureText(text)
  }
}

// Draws the images of a film from the lists JavaScript sends
class FramePainter(private val scale: Float, private val assets: AssetManager?) {
  private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG or Paint.SUBPIXEL_TEXT_FLAG or Paint.LINEAR_TEXT_FLAG)

  // The pictures last read, the same one being drawn on image after image
  private val pictures = LruCache<String, Bitmap>(2)

  // Draws a whole image over the one before
  fun paint(target: Bitmap, drawings: JSONArray) {
    target.eraseColor(Color.WHITE)
    val canvas = Canvas(target)
    canvas.scale(scale, scale)
    for (rank in 0 until drawings.length()) {
      draw(canvas, drawings.getJSONObject(rank))
    }
  }

  private fun draw(canvas: Canvas, drawing: JSONObject) {
    val alpha = drawing.optDouble("alpha", 1.0)
    when (val type = drawing.getString("type")) {
      "image" -> {
        fill("#000000", alpha)
        canvas.drawBitmap(picture(drawing.getString("uri")), null, box(drawing), paint)
      }
      "rect" -> {
        fill(drawing.getString("color"), alpha)
        canvas.drawRect(box(drawing), paint)
      }
      "circle" -> drawCircle(canvas, drawing, alpha)
      "curve" -> {
        stroke(drawing.getJSONObject("stroke"), alpha)
        canvas.drawPath(curve(drawing), paint)
      }
      "text" -> drawText(canvas, drawing, alpha)
      else -> throw IllegalArgumentException("Unknown drawing: $type")
    }
  }

  private fun drawCircle(canvas: Canvas, drawing: JSONObject, alpha: Double) {
    val (x, y) = point(drawing)
    val radius = drawing.getDouble("radius").toFloat()
    fill(drawing.getString("color"), alpha)
    canvas.drawCircle(x, y, radius, paint)
    drawing.optJSONObject("stroke")?.let {
      stroke(it, alpha)
      canvas.drawCircle(x, y, radius, paint)
    }
  }

  // Writes a line over its outline, narrowed rather than cut when it is too long
  private fun drawText(canvas: Canvas, drawing: JSONObject, alpha: Double) {
    val text = drawing.getString("text")
    val font = if (drawing.isNull("font")) null else drawing.getString("font")
    TextStyle(drawing.getDouble("size").toFloat(), drawing.optInt("weight", 400), font).dress(paint, assets)
    val width = paint.measureText(text)
    val widest = drawing.optDouble("maxWidth", Double.MAX_VALUE).toFloat()
    if (width > widest) {
      paint.textScaleX = widest / width
    }
    val (x, y) = point(drawing)
    val left = if ("center" == drawing.optString("align")) x - minOf(width, widest) / 2 else x
    drawing.optJSONObject("stroke")?.let {
      stroke(it, alpha)
      canvas.drawText(text, left, y, paint)
    }
    fill(drawing.getString("color"), alpha)
    canvas.drawText(text, left, y, paint)
  }

  private fun fill(color: String, alpha: Double) {
    paint.style = Paint.Style.FILL
    paint.color = Color.parseColor(color)
    paint.alpha = (alpha * 255).toInt()
  }

  private fun stroke(stroke: JSONObject, alpha: Double) {
    fill(stroke.getString("color"), alpha)
    paint.style = Paint.Style.STROKE
    paint.strokeJoin = Paint.Join.ROUND
    paint.strokeWidth = stroke.getDouble("width").toFloat()
  }

  private fun curve(drawing: JSONObject): Path {
    val (startX, startY) = point(drawing.getJSONObject("from"))
    val (controlX, controlY) = point(drawing.getJSONObject("control"))
    val (endX, endY) = point(drawing.getJSONObject("to"))

    return Path().apply {
      moveTo(startX, startY)
      quadTo(controlX, controlY, endX, endY)
    }
  }

  private fun point(at: JSONObject): Pair<Float, Float> = Pair(at.getDouble("x").toFloat(), at.getDouble("y").toFloat())

  private fun box(drawing: JSONObject): RectF {
    val (x, y) = point(drawing)

    return RectF(x, y, x + drawing.getDouble("width").toFloat(), y + drawing.getDouble("height").toFloat())
  }

  private fun picture(uri: String): Bitmap = pictures.get(uri)
    ?: requireNotNull(BitmapFactory.decodeFile(FilmOrder.pathOf(uri))) { "This picture cannot be read" }.also { pictures.put(uri, it) }
}
