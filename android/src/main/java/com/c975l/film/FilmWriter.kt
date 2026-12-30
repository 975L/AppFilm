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
import android.media.Image
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.os.SystemClock
import org.json.JSONArray
import java.io.File
import java.nio.ByteBuffer

// How long the phone's encoder is waited for at once, in microseconds, and in all before it is given up, in milliseconds
private const val WAIT = 10_000L
private const val PATIENCE = 60_000L

// The room for one packet of the music
private const val PACKET = 256 * 1024

// Writes a film: its images encoded in H.264, its music copied as it is
class FilmWriter(private val order: FilmOrder, assets: AssetManager?) {
  private val bitmap = Bitmap.createBitmap(order.width, order.height, Bitmap.Config.ARGB_8888)
  private val painter = FramePainter(order.scale, assets)
  private val shades = YuvShades(order.width, order.height)
  private val info = MediaCodec.BufferInfo()
  private val packet = ByteBuffer.allocateDirect(PACKET)

  private var music: MediaExtractor? = null
  private var musicFormat: MediaFormat? = null
  private var encoder: MediaCodec? = null
  private var muxer: MediaMuxer? = null
  private var videoTrack = -1
  private var musicTrack = -1
  private var musicLead = 0L
  private var images = 0L
  private var finished = false

  // Opens the music and the encoder, and answers how long the music lasts, in seconds
  @Synchronized
  fun open(): Double {
    val reader = MediaExtractor().also { music = it }
    reader.setDataSource(order.music)
    val track = (0 until reader.trackCount).firstOrNull { reader.getTrackFormat(it).getString(MediaFormat.KEY_MIME) == MediaFormat.MIMETYPE_AUDIO_AAC }
      ?: throw IllegalArgumentException("The music has no AAC track")
    reader.selectTrack(track)

    // An AAC file often starts before zero, with the silence its encoder needs, a time the muxer refuses
    musicLead = maxOf(0L, -reader.sampleTime)
    val format = reader.getTrackFormat(track).also { musicFormat = it }

    File(order.output).delete()
    muxer = MediaMuxer(order.output, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
    encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC).also {
      it.configure(videoFormat(), null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
      it.start()
    }

    return format.getLong(MediaFormat.KEY_DURATION) / 1e6
  }

  // Draws and encodes the next images
  @Synchronized
  fun append(json: String) {
    val lists = JSONArray(json)
    for (rank in 0 until lists.length()) {
      painter.paint(bitmap, lists.getJSONArray(rank))
      val index = nextInput()

      // Read first: the image makes the buffer unusable, and its rows may be longer than ours
      val room = checkNotNull(codec().getInputBuffer(index)) { "The encoder takes no image" }.capacity()
      shades.fill(checkNotNull(codec().getInputImage(index)) { "The encoder takes no image" }, bitmap)
      codec().queueInputBuffer(index, 0, room, timeOf(images), 0)
      images += 1
      drain(false)
    }
  }

  // Closes the film, the music cut where the images end
  @Synchronized
  fun finish() {
    codec().queueInputBuffer(nextInput(), 0, 0, timeOf(images), MediaCodec.BUFFER_FLAG_END_OF_STREAM)
    drain(true)
    copyMusic(timeOf(images))
    checkNotNull(muxer) { "The film is closed" }.stop()
    finished = true
  }

  // Lets go of everything, the file leaving unless it is finished
  @Synchronized
  fun cancel() {
    runCatching { encoder?.stop() }
    runCatching { encoder?.release() }
    runCatching { muxer?.release() }
    runCatching { music?.release() }
    encoder = null
    muxer = null
    music = null
    if (!finished) {
      File(order.output).delete()
    }
  }

  private fun codec(): MediaCodec = checkNotNull(encoder) { "The film is closed" }

  // When an image is shown, in microseconds
  private fun timeOf(image: Long): Long = image * 1_000_000 / order.rate

  // The colours are told with the film, or a player would guess them
  private fun videoFormat(): MediaFormat = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, order.width, order.height).apply {
    setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible)
    setInteger(MediaFormat.KEY_BIT_RATE, order.bitrate)
    setInteger(MediaFormat.KEY_FRAME_RATE, order.rate)
    setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 2)
    setInteger(MediaFormat.KEY_COLOR_STANDARD, MediaFormat.COLOR_STANDARD_BT709)
    setInteger(MediaFormat.KEY_COLOR_RANGE, MediaFormat.COLOR_RANGE_LIMITED)
    setInteger(MediaFormat.KEY_COLOR_TRANSFER, MediaFormat.COLOR_TRANSFER_SDR_VIDEO)
  }

  // Waits for room in the encoder, taking out what it is done with
  private fun nextInput(): Int {
    val limit = SystemClock.elapsedRealtime() + PATIENCE
    while (true) {
      val index = codec().dequeueInputBuffer(WAIT)
      if (0 <= index) {
        return index
      }
      drain(false)
      check(SystemClock.elapsedRealtime() < limit) { "The encoder takes no more images" }
    }
  }

  // Writes the images already encoded, all of them when the film ends
  private fun drain(ending: Boolean) {
    val limit = SystemClock.elapsedRealtime() + PATIENCE
    while (true) {
      val index = codec().dequeueOutputBuffer(info, if (ending) WAIT else 0)
      if (MediaCodec.INFO_OUTPUT_FORMAT_CHANGED == index) {
        openTracks(codec().outputFormat)
      } else if (0 <= index) {
        writeImage(index)
        if (0 != info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) {
          return
        }
      } else if (!ending) {
        return
      }
      check(SystemClock.elapsedRealtime() < limit) { "The encoder does not end the film" }
    }
  }

  // The muxer wants to know both tracks before the first packet
  private fun openTracks(video: MediaFormat) {
    checkNotNull(muxer) { "The film is closed" }.let {
      videoTrack = it.addTrack(video)
      musicTrack = it.addTrack(checkNotNull(musicFormat))
      it.start()
    }
  }

  // Writes an encoded image after the music heard until then, the settings of the codec being already in its track
  private fun writeImage(index: Int) {
    val data = checkNotNull(codec().getOutputBuffer(index)) { "The encoder gave no image" }
    if (0 < info.size && 0 == info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) {
      copyMusic(info.presentationTimeUs)
      data.position(info.offset)
      data.limit(info.offset + info.size)
      checkNotNull(muxer) { "The film is closed" }.writeSampleData(videoTrack, data, info)
    }
    codec().releaseOutputBuffer(index, false)
  }

  // Copies the packets of the music heard before a time
  private fun copyMusic(end: Long) {
    val reader = checkNotNull(music) { "The film is closed" }
    val about = MediaCodec.BufferInfo()
    while (0 <= reader.sampleTrackIndex && reader.sampleTime < end) {
      val size = reader.readSampleData(packet, 0)
      if (0 > size) {
        return
      }
      about.set(0, size, reader.sampleTime + musicLead, MediaCodec.BUFFER_FLAG_KEY_FRAME)
      checkNotNull(muxer) { "The film is closed" }.writeSampleData(musicTrack, packet, about)
      reader.advance()
    }
  }
}

// Turns the colours of the screen into those of a film: BT.709, limited range, one tint for four pixels
class YuvShades(private val width: Int, private val height: Int) {
  private val pixels = IntArray(width * height)
  private val line = ByteArray(width)

  // Fills an image of the encoder, whose planes lay their pixels as each phone likes
  fun fill(image: Image, bitmap: Bitmap) {
    bitmap.getPixels(pixels, 0, width, 0, 0, width, height)
    val (light, blue, red) = image.planes
    for (y in 0 until height) {
      fillLight(light.buffer, y, y * light.rowStride)
    }
    for (y in 0 until height / 2) {
      fillTints(blue, red, y)
    }
  }

  private fun fillLight(buffer: ByteBuffer, y: Int, start: Int) {
    val row = y * width
    for (x in 0 until width) {
      val pixel = pixels[row + x]
      line[x] = (16 + ((47 * (pixel shr 16 and 255) + 157 * (pixel shr 8 and 255) + 16 * (pixel and 255) + 128) shr 8)).toByte()
    }
    buffer.position(start)
    buffer.put(line, 0, width)
  }

  // Red and blue are summed at once, 16 bits apart
  private fun fillTints(blue: Image.Plane, red: Image.Plane, y: Int) {
    val row = 2 * y * width
    val (blues, reds) = Pair(blue.buffer, red.buffer)
    val (blueStart, redStart) = Pair(y * blue.rowStride, y * red.rowStride)
    val (blueStep, redStep) = Pair(blue.pixelStride, red.pixelStride)
    for (x in 0 until width / 2) {
      val at = row + 2 * x
      val a = pixels[at]
      val b = pixels[at + 1]
      val c = pixels[at + width]
      val d = pixels[at + width + 1]
      val sides = (a and 0xFF00FF) + (b and 0xFF00FF) + (c and 0xFF00FF) + (d and 0xFF00FF)
      val r = sides ushr 16
      val g = ((a and 0xFF00) + (b and 0xFF00) + (c and 0xFF00) + (d and 0xFF00)) shr 8
      val u = sides and 0xFFFF
      blues.put(blueStart + x * blueStep, (128 + ((-26 * r - 86 * g + 112 * u + 512) shr 10)).toByte())
      reds.put(redStart + x * redStep, (128 + ((112 * r - 102 * g - 10 * u + 512) shr 10)).toByte())
    }
  }
}
