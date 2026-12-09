// Co-authored-by: Codex <codex@openai.com>
package com.github.roamswent.roam.model.ai

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.Matrix
import androidx.exifinterface.media.ExifInterface
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Turns a photo into the clean JPEG sent to Gemini. Runs the checks that need a decoder:
 * dimensions, animation, and the full pixel decode, which is the real validity check. The result is
 * re-encoded at most [maxSide] px on the long side. Re-encoding drops all metadata and any bytes
 * appended after the image.
 */
class ImagePreparer(
    private val maxSide: Int = DEFAULT_MAX_SIDE,
    private val jpegQuality: Int = 85,
) {

  companion object {
    const val MIN_SIDE = 64
    const val MAX_SIDE = 8000
    const val DEFAULT_MAX_SIDE = 1024
    const val PROFILE_PICTURE_SIZE = 512
    const val PROFILE_PICTURE_MAX_BYTES = 200 * 1024
    val PROFILE_PICTURE_QUALITY_STEPS = listOf(90, 82, 74, 66, 58, 50, 42, 34)
  }

  /** @throws RejectedImageException when the image fails any check, including the validator's. */
  fun prepare(raw: ByteArray, declaredMimeType: String? = null): ImagePayload {
    ImageValidator.validate(raw, declaredMimeType)
    val (width, height) = readDimensions(raw)
    if (min(width, height) < MIN_SIDE || max(width, height) > MAX_SIDE) {
      throw RejectedImageException(RejectionReason.DimensionsOutOfRange)
    }
    if (isAnimated(raw)) throw RejectedImageException(RejectionReason.Animated)

    val bitmap = applyExifOrientation(raw, decodeScaled(raw, width, height))
    return ImagePayload(encodeJpeg(bitmap), "image/jpeg")
  }

  /**
   * Applies EXIF orientation, then crops the center of [raw] to a square and encodes a 512 x 512
   * JPEG. Tries lower JPEG quality settings to fit [PROFILE_PICTURE_MAX_BYTES].
   *
   * @throws RejectedImageException If the input is invalid or the output exceeds the byte limit.
   */
  fun prepareProfilePicture(raw: ByteArray): ByteArray {
    ImageValidator.validate(raw)
    val (width, height) = readDimensions(raw)
    if (min(width, height) < 16 || max(width, height) > MAX_SIDE) {
      throw RejectedImageException(RejectionReason.DimensionsOutOfRange)
    }
    if (isAnimated(raw)) throw RejectedImageException(RejectionReason.Animated)

    val bitmap = applyExifOrientation(raw, decodeProfilePicture(raw, width, height))
    val side = min(bitmap.width, bitmap.height)
    val left = (bitmap.width - side) / 2
    val top = (bitmap.height - side) / 2
    val square = Bitmap.createBitmap(bitmap, left, top, side, side)
    if (square !== bitmap) bitmap.recycle()
    val resized =
        if (square.width == PROFILE_PICTURE_SIZE && square.height == PROFILE_PICTURE_SIZE) {
          square
        } else {
          Bitmap.createScaledBitmap(
                  square,
                  PROFILE_PICTURE_SIZE,
                  PROFILE_PICTURE_SIZE,
                  true,
              )
              .also { square.recycle() }
        }
    try {
      return encodeProfilePictureJpeg(resized)
    } finally {
      resized.recycle()
    }
  }

  private fun decodeProfilePicture(raw: ByteArray, width: Int, height: Int): Bitmap {
    val sample = Integer.highestOneBit(max(1, max(width, height) / PROFILE_PICTURE_SIZE))
    val options = BitmapFactory.Options().apply { inSampleSize = sample }
    val decoded =
        decodeBytes(raw, options) ?: throw RejectedImageException(RejectionReason.Undecodable)
    val longSide = max(decoded.width, decoded.height)
    if (longSide <= PROFILE_PICTURE_SIZE) return decoded
    val scale = PROFILE_PICTURE_SIZE.toFloat() / longSide
    val scaled =
        Bitmap.createScaledBitmap(
            decoded,
            max(1, (decoded.width * scale).roundToInt()),
            max(1, (decoded.height * scale).roundToInt()),
            true,
        )
    decoded.recycle()
    return scaled
  }

  private fun encodeProfilePictureJpeg(bitmap: Bitmap): ByteArray {
    val flattened = Bitmap.createBitmap(bitmap.width, bitmap.height, Bitmap.Config.ARGB_8888)
    Canvas(flattened).apply {
      drawColor(Color.WHITE)
      drawBitmap(bitmap, 0f, 0f, null)
    }
    try {
      for (quality in PROFILE_PICTURE_QUALITY_STEPS) {
        val out = ByteArrayOutputStream()
        if (!flattened.compress(Bitmap.CompressFormat.JPEG, quality, out)) {
          throw RejectedImageException(RejectionReason.Undecodable)
        }
        val bytes = out.toByteArray()
        if (bytes.size <= PROFILE_PICTURE_MAX_BYTES) return bytes
      }
      throw RejectedImageException(RejectionReason.Oversized)
    } finally {
      flattened.recycle()
    }
  }

  /** Reads the size from the header only. Nothing is allocated for the pixels. */
  private fun readDimensions(raw: ByteArray): Pair<Int, Int> {
    val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    decodeBytes(raw, options)
    if (options.outWidth <= 0 || options.outHeight <= 0) {
      throw RejectedImageException(RejectionReason.Undecodable)
    }
    return options.outWidth to options.outHeight
  }

  /**
   * Platform decoders report malformed data as null, and some implementations throw instead. Both
   * mean the image cannot be decoded, so both become null here.
   */
  private fun decodeBytes(raw: ByteArray, options: BitmapFactory.Options): Bitmap? =
      try {
        BitmapFactory.decodeByteArray(raw, 0, raw.size, options)
      } catch (e: RuntimeException) {
        null
      }

  /** Asks ImageDecoder for the animation flag, decoding only a 1x1 frame. */
  private fun isAnimated(raw: ByteArray): Boolean {
    var animated = false
    try {
      val source = ImageDecoder.createSource(ByteBuffer.wrap(raw))
      ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
        animated = info.isAnimated
        decoder.setTargetSize(1, 1)
      }
    } catch (e: ImageDecoder.DecodeException) {
      throw RejectedImageException(RejectionReason.Undecodable)
    }
    return animated
  }

  /**
   * Uses power-of-two subsampling to reduce the decode allocation for large photos, then scales
   * down any decoded bitmap whose longest side still exceeds [maxSide].
   */
  private fun decodeScaled(raw: ByteArray, width: Int, height: Int): Bitmap {
    val sample = Integer.highestOneBit(max(1, max(width, height) / maxSide))
    val options = BitmapFactory.Options().apply { inSampleSize = sample }
    val decoded =
        decodeBytes(raw, options) ?: throw RejectedImageException(RejectionReason.Undecodable)
    val longSide = max(decoded.width, decoded.height)
    if (longSide <= maxSide) return decoded

    val scale = maxSide.toFloat() / longSide
    val scaled =
        Bitmap.createScaledBitmap(
            decoded,
            max(1, (decoded.width * scale).roundToInt()),
            max(1, (decoded.height * scale).roundToInt()),
            true,
        )
    decoded.recycle()
    return scaled
  }

  /** Applies camera orientation before re-encoding, since the output intentionally drops EXIF. */
  private fun applyExifOrientation(raw: ByteArray, bitmap: Bitmap): Bitmap {
    val orientation =
        ExifInterface(ByteArrayInputStream(raw))
            .getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL,
            )
    val matrix = Matrix()
    when (orientation) {
      ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.setScale(-1f, 1f)
      ExifInterface.ORIENTATION_ROTATE_180 -> matrix.setRotate(180f)
      ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.setScale(1f, -1f)
      ExifInterface.ORIENTATION_TRANSPOSE -> {
        matrix.setRotate(90f)
        matrix.postScale(-1f, 1f)
      }
      ExifInterface.ORIENTATION_ROTATE_90 -> matrix.setRotate(90f)
      ExifInterface.ORIENTATION_TRANSVERSE -> {
        matrix.setRotate(-90f)
        matrix.postScale(-1f, 1f)
      }
      ExifInterface.ORIENTATION_ROTATE_270 -> matrix.setRotate(-90f)
      else -> return bitmap
    }
    val oriented = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    if (oriented !== bitmap) bitmap.recycle()
    return oriented
  }

  /** JPEG has no alpha channel, so the image is flattened onto white first. */
  private fun encodeJpeg(bitmap: Bitmap): ByteArray {
    val flattened = Bitmap.createBitmap(bitmap.width, bitmap.height, Bitmap.Config.ARGB_8888)
    Canvas(flattened).apply {
      drawColor(Color.WHITE)
      drawBitmap(bitmap, 0f, 0f, null)
    }
    val out = ByteArrayOutputStream()
    val written = flattened.compress(Bitmap.CompressFormat.JPEG, jpegQuality, out)
    bitmap.recycle()
    flattened.recycle()
    if (!written) throw RejectedImageException(RejectionReason.Undecodable)
    return out.toByteArray()
  }
}
