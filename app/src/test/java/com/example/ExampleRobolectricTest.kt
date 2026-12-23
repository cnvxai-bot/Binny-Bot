package com.example

import android.content.Context
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.test.core.app.ApplicationProvider
import com.example.domain.model.BOT_COLOR_PALETTE
import com.example.domain.model.BotAvatarShape
import com.example.domain.model.BotAvatarStyle
import com.example.domain.model.BotThread
import com.example.domain.model.SELECTABLE_BOT_SHAPES
import com.example.ui.components.PlushAvatarCache
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ExampleRobolectricTest {

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("BinnyLab", appName)
  }

  @Test
  fun `plush avatar renderer produces non empty bitmap and caches by bucket`() {
    val redBitmap = PlushAvatarCache.getOrCreatePlushBody(
      shape = BotAvatarShape.CIRCLE,
      accentHex = 0xFFFF3E30,
      targetBodyPx = 150f
    )
    val cachedSameBucket = PlushAvatarCache.getOrCreatePlushBody(
      shape = BotAvatarShape.CIRCLE,
      accentHex = 0xFFFF3E30,
      targetBodyPx = 180f
    )
    val tealBitmap = PlushAvatarCache.getOrCreatePlushBody(
      shape = BotAvatarShape.TRIANGLE,
      accentHex = 0xFF1CC8A4,
      targetBodyPx = 150f
    )

    assertSame(redBitmap, cachedSameBucket)
    assertNotSame(redBitmap, tealBitmap)

    val androidBmp = redBitmap.asAndroidBitmap()
    assertTrue(androidBmp.width >= 112)
    assertTrue(androidBmp.height >= 112)
    val centerPixel = androidBmp.getPixel(androidBmp.width / 2, androidBmp.height / 2)
    assertTrue("Center pixel of plush body must be opaque", (centerPixel ushr 24) > 200)
  }

  @Test
  fun `plush avatar renderer handles every shape including group cluster and edge sizes`() {
    val edgeSizes = listOf(0f, -10f, Float.NaN, 1f, 24f, 150f, 400f)
    for (shape in BotAvatarShape.entries) {
      for (targetPx in edgeSizes) {
        val image = PlushAvatarCache.getOrCreatePlushBody(
          shape = shape,
          accentHex = 0xFFFF3E30,
          targetBodyPx = targetPx
        )
        val bmp = image.asAndroidBitmap()
        assertTrue("Expected positive bitmap dimensions for $shape @ $targetPx", bmp.width >= 48 && bmp.height >= 48)
        val centerPixel = bmp.getPixel(bmp.width / 2, bmp.height / 2)
        assertTrue("Center pixel must be opaque for $shape @ $targetPx", (centerPixel ushr 24) > 200)
      }
    }
  }

  @Test
  fun `bot defaults to plush style and first picker row matches reference shapes`() {
    val defaultBot = BotThread(
      id = "test-bot",
      title = "Test",
      roleLabel = "Reverse Engineer",
      avatarShape = BotAvatarShape.CIRCLE,
      accentHex = BOT_COLOR_PALETTE[3],
      isFeatured = false,
      isGroup = false,
      systemInstruction = "Test",
      timestampLabel = "Today",
      lastPreview = "",
      sortOrder = 0
    )

    assertEquals(BotAvatarStyle.PLUSH, defaultBot.avatarStyle)
    assertEquals(
      listOf(
        BotAvatarShape.CIRCLE,
        BotAvatarShape.BEAN,
        BotAvatarShape.ROUNDED_SQUARE,
        BotAvatarShape.CAPSULE,
        BotAvatarShape.TRIANGLE
      ),
      SELECTABLE_BOT_SHAPES.take(5)
    )
  }
}

