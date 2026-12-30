/*
 * (c) 2026: 975L <contact@975l.com>
 * (c) 2026: Laurent Marquet <laurent.marquet@laposte.net>
 *
 * This source file is subject to the MIT license that is bundled
 * with this source code in the file LICENSE.
 */

package com.c975l.film

import android.graphics.Bitmap
import android.graphics.Color
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import kotlin.math.abs

@RunWith(AndroidJUnit4::class)
class FilmWriterTest {
  private val instrumentation = InstrumentationRegistry.getInstrumentation()
  private val folder = instrumentation.targetContext.cacheDir
  private val music = File(folder, "tone.m4a")
  private val output = File(folder, "film.mp4")

  @Before
  fun layMusic() {
    instrumentation.context.assets.open("tone.m4a").use { tone -> music.outputStream().use { tone.copyTo(it) } }
    output.delete()
  }

  private fun writer(sound: String = "file://${music.path}") =
    FilmWriter(FilmOrder(540, 960, 1f, 30, 1_000_000, FilmOrder.pathOf(sound), output.path), null)

  // A film the phone reads again: as long as asked, with its images, its sound and its colours
  @Test
  fun writesAFilm() {
    val writer = writer()
    assertEquals(2.0, writer.open(), 0.1)
    val red = """[{"type":"rect","x":0,"y":0,"width":540,"height":480,"color":"#FF0000"},{"type":"text","x":270,"y":800,"text":"Film","size":40,"color":"#000000","align":"center"}]"""
    repeat(4) { writer.append(List(15) { red }.joinToString(",", "[", "]")) }
    writer.finish()
    writer.cancel()

    val retriever = MediaMetadataRetriever().apply { setDataSource(output.path) }
    val duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)!!.toLong()
    assertEquals(2000.0, duration.toDouble(), 100.0)
    val still = retriever.getFrameAtTime(1_000_000, MediaMetadataRetriever.OPTION_CLOSEST)!!
    assertEquals(540, still.width)
    assertEquals(960, still.height)
    assertNear(Color.RED, still.getPixel(270, 100))
    assertNear(Color.WHITE, still.getPixel(20, 900))
    retriever.release()
    assertEquals(mapOf("video/avc" to 60, "audio/mp4a-latm" to packets(music)), packetsByTrack(output))
  }

  // A film given up leaves no file
  @Test
  fun leavesNothingWhenCancelled() {
    val writer = writer()
    writer.open()
    writer.append("[[]]")
    writer.cancel()

    assertFalse(output.exists())
  }

  @Test
  fun refusesAMissingMusic() {
    val writer = writer("file:///missing.m4a")

    assertThrows(Exception::class.java) { writer.open() }
    writer.cancel()
  }

  // Encoding shifts the colours a little
  private fun assertNear(wanted: Int, shown: Int) {
    val shifts = listOf(Color.red(wanted) - Color.red(shown), Color.green(wanted) - Color.green(shown), Color.blue(wanted) - Color.blue(shown))
    assertTrue("Shown: ${Integer.toHexString(shown)}", shifts.all { 30 > abs(it) })
  }

  private fun packets(file: File): Int = packetsByTrack(file).values.single()

  private fun packetsByTrack(file: File): Map<String, Int> {
    val reader = MediaExtractor().apply { setDataSource(file.path) }
    val kinds = (0 until reader.trackCount).map { reader.getTrackFormat(it).getString(MediaFormat.KEY_MIME)!! }
    val counts = kinds.associateWith { 0 }.toMutableMap()
    kinds.indices.forEach { reader.selectTrack(it) }
    while (0 <= reader.sampleTrackIndex) {
      val kind = kinds[reader.sampleTrackIndex]
      counts[kind] = counts.getValue(kind) + 1
      reader.advance()
    }
    reader.release()

    return counts
  }
}

@RunWith(AndroidJUnit4::class)
class FramePainterTest {
  private fun paint(json: String, scale: Float = 1f): Bitmap {
    val bitmap = Bitmap.createBitmap(100, 100, Bitmap.Config.ARGB_8888)
    FramePainter(scale, null).paint(bitmap, JSONArray(json))

    return bitmap
  }

  @Test
  fun drawsAtTheScaleOfTheFilm() {
    val image = paint("""[{"type":"rect","x":0,"y":0,"width":50,"height":10,"color":"#0000FF"}]""", 2f)

    assertEquals(Color.BLUE, image.getPixel(99, 5))
    assertEquals(Color.WHITE, image.getPixel(50, 25))
  }

  @Test
  fun drawsACircleACurveAndTheirTransparency() {
    val image = paint("""[{"type":"circle","x":30,"y":30,"radius":10,"color":"#000000","alpha":0.5,"stroke":{"color":"#00FF00","width":2}},{"type":"curve","from":{"x":0,"y":80},"control":{"x":50,"y":80},"to":{"x":100,"y":80},"stroke":{"color":"#FF0000","width":6}}]""")

    assertEquals(128f, Color.red(image.getPixel(30, 30)).toFloat(), 3f)
    assertEquals(Color.RED, image.getPixel(50, 80))
  }

  @Test
  fun drawsAPicture() {
    val file = File(InstrumentationRegistry.getInstrumentation().targetContext.cacheDir, "picture.png")
    val picture = Bitmap.createBitmap(10, 10, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.RED) }
    file.outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }

    assertEquals(Color.RED, paint("""[{"type":"image","uri":"file://${file.path}","x":0,"y":0,"width":100,"height":100}]""").getPixel(50, 50))
  }

  // The text stands on its line, narrowed into the width it is given
  @Test
  fun writesAText() {
    val image = paint("""[{"type":"text","x":50,"y":60,"text":"HHHHHHHHHHHHHHHH","size":40,"weight":700,"color":"#000000","align":"center","maxWidth":60}]""")
    val row = (0 until 100).map { Color.red(image.getPixel(it, 45)) }

    assertTrue(row.subList(20, 81).any { 100 > it })
    assertTrue((row.subList(0, 18) + row.subList(82, 100)).all { 200 < it })
    assertEquals(Color.WHITE, image.getPixel(50, 70))
  }

  @Test
  fun outlinesAText() {
    val image = paint("""[{"type":"rect","x":0,"y":0,"width":100,"height":100,"color":"#0000FF"},{"type":"text","x":50,"y":60,"text":"I","size":40,"color":"#000000","align":"center","stroke":{"color":"#FF0000","width":8}}]""")

    assertTrue((0 until 100).map { image.getPixel(it, 45) }.any { 200 < Color.red(it) && 60 > Color.blue(it) })
  }

  @Test
  fun measuresAText() {
    val one = TextStyle(20f, 400, null).width("a", null)

    assertTrue(5 < one)
    assertEquals(4 * one, TextStyle(20f, 400, null).width("aaaa", null), 1f)
  }

  @Test
  fun refusesWhatItCannotDraw() {
    listOf("""[{"type":"star"}]""", """[{"type":"rect","x":0}]""", """[{"type":"rect","x":0,"y":0,"width":1,"height":1,"color":"red-ish"}]""").forEach {
      assertThrows(Exception::class.java) { paint(it) }
    }
  }
}
