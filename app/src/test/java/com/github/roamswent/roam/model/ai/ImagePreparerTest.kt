// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.github.roamswent.roam.model.ai

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import androidx.exifinterface.media.ExifInterface
import io.mockk.every
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import java.io.ByteArrayOutputStream
import java.io.OutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Ignore
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadows.ShadowLegacyBitmap

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ImagePreparerTest {

  private val preparer = ImagePreparer()

  @Test
  fun profilePictureIsSquareAt512AndBelow200Kb() {
    val bytes = preparer.prepareProfilePicture(encode(640, 480, Bitmap.CompressFormat.PNG))

    assertEquals(512 to 512, dimensionsOf(bytes))
    assertTrue(bytes.size <= 200 * 1024)
  }

  @Test
  fun profilePictureAccepts1000By667Image() {
    val bytes = preparer.prepareProfilePicture(encode(1000, 667, Bitmap.CompressFormat.JPEG))

    assertEquals(512 to 512, dimensionsOf(bytes))
    assertTrue(bytes.size <= 200 * 1024)
  }

  @Test
  fun profilePictureRejectsCorruptImage() {
    assertRejected(RejectionReason.Undecodable) {
      preparer.prepareProfilePicture(bytes(0xFF, 0xD8, 0xFF, 0xE0) + ByteArray(64) { 0x13 })
    }
  }

  @Test
  fun profilePictureRejectsImageWithTinyDimension() {
    assertRejected(RejectionReason.DimensionsOutOfRange) {
      preparer.prepareProfilePicture(encode(8, 8, Bitmap.CompressFormat.PNG))
    }
  }

  @Test
  fun preparesJpegAsJpegPayload() {
    val payload = preparer.prepare(encode(640, 480, Bitmap.CompressFormat.JPEG), "image/jpeg")
    assertEquals("image/jpeg", payload.mimeType)
    assertEquals(640 to 480, dimensionsOf(payload.bytes))
  }

  @Test
  fun preparesPngAsJpegPayload() {
    val payload = preparer.prepare(encode(640, 480, Bitmap.CompressFormat.PNG))
    assertEquals("image/jpeg", payload.mimeType)
    assertEquals(640 to 480, dimensionsOf(payload.bytes))
  }

  @Test
  fun downscalesLongSideToMaxSide() {
    val payload = preparer.prepare(encode(2048, 1024, Bitmap.CompressFormat.PNG))
    assertEquals(1024 to 512, dimensionsOf(payload.bytes))
  }

  @Test
  fun keepsSmallImagesAtTheirSize() {
    val payload = preparer.prepare(encode(300, 200, Bitmap.CompressFormat.PNG))
    assertEquals(300 to 200, dimensionsOf(payload.bytes))
  }

  @Test
  fun dropsBytesAppendedAfterTheImage() {
    val appended = encode(640, 480, Bitmap.CompressFormat.JPEG) + "PAYLOAD".toByteArray()
    val payload = preparer.prepare(appended, "image/jpeg")
    assertTrue(!String(payload.bytes, Charsets.ISO_8859_1).contains("PAYLOAD"))
  }

  @Test
  fun rejectsCorruptPixelData() {
    val corrupt = bytes(0xFF, 0xD8, 0xFF, 0xE0) + ByteArray(64) { 0x13 }
    assertRejected(RejectionReason.Undecodable) { preparer.prepare(corrupt) }
  }

  @Test
  fun rejectsImagesBelowMinimumSide() {
    assertRejected(RejectionReason.DimensionsOutOfRange) {
      preparer.prepare(encode(32, 32, Bitmap.CompressFormat.PNG))
    }
  }

  @Test
  fun rejectsBadMimeBeforeDecoding() {
    assertRejected(RejectionReason.MimeMismatch) {
      preparer.prepare(encode(640, 480, Bitmap.CompressFormat.PNG), "image/jpeg")
    }
  }

  @Test
  fun downscalesLandscapePhotoFromFixture() {
    val payload = preparer.prepare(fixture("eiffel_landscape_2000x1333.jpg"))
    assertEquals(1024 to 682, dimensionsOf(payload.bytes))
  }

  @Test
  fun downscalesPortraitPhotoFromFixture() {
    val payload = preparer.prepare(fixture("eiffel_portrait_1493x2000.jpg"))
    val (width, height) = dimensionsOf(payload.bytes)
    assertEquals(1024, height)
    assertTrue(width < height)
  }

  @Test
  fun downscalesVeryWideFixtureWithinMemoryLimits() {
    val raw = fixture("eiffel_wide_6000px.jpg")
    // Robolectric decodes at full size whatever the options say, so heap use proves nothing here.
    // Record what the decoder is asked for instead.
    val pixelDecodeSampleSizes = mutableListOf<Int>()
    mockkStatic(BitmapFactory::class)
    val payload =
        try {
          every { BitmapFactory.decodeByteArray(any(), any(), any(), any()) } answers
              {
                val options = arg<BitmapFactory.Options>(3)
                if (!options.inJustDecodeBounds) pixelDecodeSampleSizes += options.inSampleSize
                callOriginal()
              }
          preparer.prepare(raw)
        } finally {
          unmockkStatic(BitmapFactory::class)
        }

    assertEquals(listOf(4), pixelDecodeSampleSizes)
    assertEquals(1024 to 683, dimensionsOf(payload.bytes))
  }

  @Test
  fun stripsExifFromPhotoFixture() {
    val payload = preparer.prepare(fixture("eiffel_exif_960x1434.jpg"))
    assertFalse(String(payload.bytes, Charsets.ISO_8859_1).contains("Exif"))
  }

  @Test
  fun appliesExifOrientationBeforeStrippingMetadata() {
    val payload = preparer.prepare(fixture("eiffel_exif_960x1434.jpg"))

    assertEquals(686 to 1024, dimensionsOf(payload.bytes))
  }

  @Test
  fun handlesEveryExifOrientation() {
    val orientations =
        listOf(
            ExifInterface.ORIENTATION_NORMAL,
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL,
            ExifInterface.ORIENTATION_ROTATE_180,
            ExifInterface.ORIENTATION_FLIP_VERTICAL,
            ExifInterface.ORIENTATION_TRANSPOSE,
            ExifInterface.ORIENTATION_ROTATE_90,
            ExifInterface.ORIENTATION_TRANSVERSE,
            ExifInterface.ORIENTATION_ROTATE_270,
        )

    orientations.forEach { orientation ->
      val payload =
          preparer.prepare(
              withExifOrientation(encode(100, 80, Bitmap.CompressFormat.JPEG), orientation)
          )
      val expectedDimensions =
          if (orientation >= ExifInterface.ORIENTATION_TRANSPOSE) 80 to 100 else 100 to 80

      assertEquals(expectedDimensions, dimensionsOf(payload.bytes))
    }
  }

  @Test
  fun rejectsTinyFixtureBelowMinimumSide() {
    assertRejected(RejectionReason.DimensionsOutOfRange) {
      preparer.prepare(fixture("eiffel_tiny_32px.jpg"))
    }
  }

  @Test
  fun rejectsAnimatedGifFixtureAsUnsupported() {
    assertRejected(RejectionReason.UnsupportedFormat) {
      preparer.prepare(fixture("eiffel_animated_unsupported.gif"))
    }
  }

  @Ignore("Robolectric cannot decode WebP. Verify on an emulator (instrumented test).")
  @Test
  fun preparesLossyWebpFixture() {
    val payload = preparer.prepare(fixture("eiffel_lossy_330x611.webp"), "image/webp")
    assertEquals("image/jpeg", payload.mimeType)
    assertEquals(330 to 611, dimensionsOf(payload.bytes))
  }

  @Ignore("Robolectric cannot decode WebP. Verify on an emulator (instrumented test).")
  @Test
  fun flattensTransparentWebpFixtureOntoWhite() {
    val payload = preparer.prepare(fixture("eiffel_alpha_1000x1200.webp"))
    val decoded = BitmapFactory.decodeByteArray(payload.bytes, 0, payload.bytes.size)
    val corner = decoded.getPixel(0, 0)
    assertTrue(Color.red(corner) > 240 && Color.green(corner) > 240 && Color.blue(corner) > 240)
  }

  @Test
  fun rejectsTruncatedJpegFixture() {
    assertRejected(RejectionReason.Undecodable) {
      preparer.prepare(fixture("eiffel_truncated.jpg"))
    }
  }

  @Test
  fun profilePicture_retriesCompressionWhenJpegIsTooLarge() {
    val bitmap =
        Bitmap.createBitmap(
            512,
            512,
            Bitmap.Config.ARGB_8888,
        )

    val random = java.util.Random(42L)
    val pixels =
        IntArray(512 * 512) {
          Color.rgb(
              random.nextInt(256),
              random.nextInt(256),
              random.nextInt(256),
          )
        }

    bitmap.setPixels(pixels, 0, 512, 0, 0, 512, 512)

    val input = ByteArrayOutputStream()
    bitmap.compress(Bitmap.CompressFormat.PNG, 100, input)

    val highQuality = ByteArrayOutputStream()
    bitmap.compress(Bitmap.CompressFormat.JPEG, 90, highQuality)

    bitmap.recycle()

    assertTrue(highQuality.size() > ImagePreparer.PROFILE_PICTURE_MAX_BYTES)

    val result = preparer.prepareProfilePicture(input.toByteArray())

    assertTrue(result.size <= ImagePreparer.PROFILE_PICTURE_MAX_BYTES)
    assertEquals(512 to 512, dimensionsOf(result))
  }

  @Test
  @Config(shadows = [ProfileCompressionShadow::class])
  fun profilePictureRejectsFailedJpegCompression() {
    val input = encode(512, 512, Bitmap.CompressFormat.PNG)
    ProfileCompressionShadow.failCompression = true

    try {
      assertRejected(RejectionReason.Undecodable) { preparer.prepareProfilePicture(input) }
    } finally {
      ProfileCompressionShadow.failCompression = false
    }
  }

  @Test
  @Config(shadows = [ProfileCompressionShadow::class])
  fun profilePictureRejectsWhenAllQualityStepsExceedLimit() {
    val input = encode(512, 512, Bitmap.CompressFormat.PNG)
    ProfileCompressionShadow.forceOversized = true

    try {
      assertRejected(RejectionReason.Oversized) { preparer.prepareProfilePicture(input) }
    } finally {
      ProfileCompressionShadow.forceOversized = false
    }
  }

  private fun fixture(name: String): ByteArray =
      javaClass.getResourceAsStream("/fixtures/$name")!!.use { it.readBytes() }

  private fun assertRejected(reason: RejectionReason, block: () -> Unit) {
    val error = assertThrows(RejectedImageException::class.java) { block() }
    assertEquals(reason, error.reason)
  }

  private fun encode(width: Int, height: Int, format: Bitmap.CompressFormat): ByteArray {
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    bitmap.eraseColor(Color.rgb(200, 120, 40))
    val out = ByteArrayOutputStream()
    bitmap.compress(format, 90, out)
    bitmap.recycle()
    return out.toByteArray()
  }

  private fun dimensionsOf(bytes: ByteArray): Pair<Int, Int> {
    val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
    return options.outWidth to options.outHeight
  }

  private fun bytes(vararg values: Int): ByteArray = ByteArray(values.size) { values[it].toByte() }

  private fun withExifOrientation(jpeg: ByteArray, orientation: Int): ByteArray {
    val exif =
        byteArrayOf(
            0x45,
            0x78,
            0x69,
            0x66,
            0,
            0,
            0x4D,
            0x4D,
            0,
            0x2A,
            0,
            0,
            0,
            8,
            0,
            1,
            1,
            0x12,
            0,
            3,
            0,
            0,
            0,
            1,
            0,
            orientation.toByte(),
            0,
            0,
            0,
            0,
            0,
            0,
        )
    val app1Length = exif.size + 2
    return byteArrayOf(
        0xFF.toByte(),
        0xD8.toByte(),
        0xFF.toByte(),
        0xE1.toByte(),
        (app1Length shr 8).toByte(),
        app1Length.toByte(),
    ) + exif + jpeg.copyOfRange(2, jpeg.size)
  }
}

@Implements(Bitmap::class)
class ProfileCompressionShadow : ShadowLegacyBitmap() {

  companion object {
    var failCompression = false
    var forceOversized = false
  }

  @Implementation
  override fun compress(
      format: Bitmap.CompressFormat,
      quality: Int,
      stream: OutputStream,
  ): Boolean {
    if (format == Bitmap.CompressFormat.JPEG) {
      if (failCompression) {
        return false
      }

      if (forceOversized) {
        stream.write(ByteArray(ImagePreparer.PROFILE_PICTURE_MAX_BYTES + 1))
        return true
      }
    }

    return super.compress(format, quality, stream)
  }
}
