/*
 * Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
 * Co-authored-by: Mistral Vibe <vibe@mistral.ai>
 */

package com.github.roamswent.roam.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.github.roamswent.roam.ui.theme.SampleAppTheme
import io.mockk.every
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import java.io.ByteArrayOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

/** Encodes a 16x16 PNG filled with [color] into distinct, decodable avatar bytes. */
private fun encodedSolidPng(color: Int): ByteArray {
  val bitmap = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888)
  bitmap.eraseColor(color)
  val out = ByteArrayOutputStream()
  bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
  bitmap.recycle()
  return out.toByteArray()
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ProfilePictureTest {
  @get:Rule val composeTestRule = createComposeRule()

  @Test
  fun profilePictureInitial_trimsNameAndUppercasesFirstCharacter() {
    assertEquals("A", profilePictureInitial("  alice  "))
  }

  @Test
  fun profilePictureInitial_returnsQuestionMarkForBlankName() {
    assertEquals("?", profilePictureInitial("   "))
  }

  @Test
  fun decodeProfileBitmap_returnsNullForNullBytes() {
    assertNull(decodeProfileBitmap(null))
  }

  @Test
  fun decodeProfileBitmap_returnsNullForEmptyBytes() {
    assertNull(decodeProfileBitmap(ByteArray(0)))
  }

  @Test
  fun decodeProfileBitmap_returnsNullForCorruptBytes() {
    assertNull(decodeProfileBitmap(byteArrayOf(1, 2, 3)))
  }

  @Test
  fun decodeProfileBitmap_decodesValidPngBytes() {
    val avatarBytes = encodedSolidPng(Color.RED)

    val decoded = decodeProfileBitmap(avatarBytes)

    assertNotNull(decoded)
    assertEquals(16, decoded!!.width)
    assertEquals(16, decoded.height)
  }

  @Test
  fun decodeProfileBitmap_returnsNullWhenDecodingThrows() {
    mockkStatic(BitmapFactory::class)
    try {
      every { BitmapFactory.decodeByteArray(any(), any(), any()) } throws
          IllegalArgumentException("unsupported image")
      assertNull(decodeProfileBitmap(byteArrayOf(1)))

      every { BitmapFactory.decodeByteArray(any(), any(), any()) } throws OutOfMemoryError()
      assertNull(decodeProfileBitmap(byteArrayOf(1)))
    } finally {
      unmockkStatic(BitmapFactory::class)
    }
  }

  @Test
  fun avatarBytesKeyComparesContentAndHashesConsistently() {
    val keyClass = Class.forName("com.github.roamswent.roam.ui.components.AvatarBytesKey")
    val constructor = keyClass.getDeclaredConstructor(ByteArray::class.java)
    constructor.isAccessible = true

    val red = constructor.newInstance(byteArrayOf(1, 2))
    val sameRed = constructor.newInstance(byteArrayOf(1, 2))
    val blue = constructor.newInstance(byteArrayOf(2, 1))
    val noAvatar = constructor.newInstance(*arrayOfNulls<Any?>(1))

    assertEquals(red, sameRed)
    assertEquals(red.hashCode(), sameRed.hashCode())
    assertNotEquals(red, blue)
    assertNotEquals(red, noAvatar)
    assertNotEquals(noAvatar, red)
    assertEquals(noAvatar, noAvatar)
    assertEquals(0, noAvatar.hashCode())
    assertNotEquals(red, null as Any?)
  }

  @Test
  fun profilePicture_withoutAvatarUrl_showsInitial() {
    composeTestRule.setContent { SampleAppTheme { ProfilePicture(name = "Alice") } }

    composeTestRule.onNodeWithText("A").assertIsDisplayed()
  }

  @Test
  fun profilePicture_withEmptyAvatarBytes_showsInitial() {
    composeTestRule.setContent {
      SampleAppTheme { ProfilePicture(name = "Alice", avatarBytes = ByteArray(0)) }
    }

    composeTestRule.onNodeWithText("A").assertIsDisplayed()
  }

  @Test
  fun profilePicture_withCorruptAvatarBytes_showsInitial() {
    composeTestRule.setContent {
      SampleAppTheme { ProfilePicture(name = "Alice", avatarBytes = byteArrayOf(1, 2, 3)) }
    }

    composeTestRule.onNodeWithText("A").assertIsDisplayed()
  }

  @Test
  fun profilePicture_withValidAvatarBytes_showsDecodedImageInsteadOfInitial() {
    composeTestRule.setContent {
      SampleAppTheme {
        ProfilePicture(
            name = "Alice",
            avatarBytes = encodedSolidPng(Color.RED),
            modifier = Modifier.size(64.dp).testTag("avatar"),
        )
      }
    }

    composeTestRule.onNodeWithText("A").assertDoesNotExist()
    assertCenterPixel(Color.RED)
  }

  @Test
  fun profilePicture_updatesWhenAvatarBytesChangeAndRevertsToInitialWhenRemoved() {
    var avatarBytes by mutableStateOf<ByteArray?>(encodedSolidPng(Color.RED))

    composeTestRule.setContent {
      SampleAppTheme {
        ProfilePicture(
            name = "Alice",
            avatarBytes = avatarBytes,
            modifier = Modifier.size(64.dp).testTag("avatar"),
        )
      }
    }

    composeTestRule.onNodeWithText("A").assertDoesNotExist()
    assertCenterPixel(Color.RED)

    avatarBytes = encodedSolidPng(Color.BLUE)
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithText("A").assertDoesNotExist()
    assertCenterPixel(Color.BLUE)

    avatarBytes = null
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithText("A").assertIsDisplayed()
  }

  @Test
  fun profilePicture_withAvatarBytes_isClickable() {
    var clicked = false
    val avatarBytes = encodedSolidPng(Color.RED)

    composeTestRule.setContent {
      SampleAppTheme {
        ProfilePicture(
            name = "Alice",
            avatarBytes = avatarBytes,
            modifier = Modifier.testTag("profile-picture"),
            onClick = { clicked = true },
        )
      }
    }

    composeTestRule.onNodeWithTag("profile-picture").performClick()

    assertTrue(clicked)
  }

  private fun assertCenterPixel(expected: Int) {
    val image = composeTestRule.onNodeWithTag("avatar").captureToImage().asAndroidBitmap()
    assertEquals(expected, image.getPixel(image.width / 2, image.height / 2))
  }

  @Test
  fun profilePictureBitmap_create_returnsCircularBitmap() {
    val context = ApplicationProvider.getApplicationContext<Context>()

    val bitmap = ProfilePictureBitmap.create(context, "Alice")

    assertEquals(Bitmap.Config.ARGB_8888, bitmap.config)
    assertTrue(bitmap.width > 0)
    assertEquals(bitmap.width, bitmap.height)
  }
}
