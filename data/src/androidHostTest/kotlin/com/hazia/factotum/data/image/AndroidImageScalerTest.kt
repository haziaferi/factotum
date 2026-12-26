package com.hazia.factotum.data.image

import android.graphics.Bitmap
import android.graphics.Color
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream
import kotlin.test.Test
import kotlin.test.assertEquals

/** SPEC:R169 on the phone, over Android's own graphics code on the host; its device check is still owed. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AndroidImageScalerTest {

    private fun png(paint: Bitmap.() -> Unit): ByteArray = ByteArrayOutputStream().also {
        Bitmap.createBitmap(40, 30, Bitmap.Config.ARGB_8888).apply(paint).compress(Bitmap.CompressFormat.PNG, 100, it)
    }.toByteArray()

    /** An RGBA picture with no transparent pixel, as a screenshot is, is stored as a JPEG; one see-through pixel keeps it a PNG. */
    @Test
    fun aPictureWithAnAlphaChannelAndNoTransparentPixelIsStoredAsAJpeg_SPEC_R169() {
        val scaler = AndroidImageScaler()

        val opaque = scaler.scale(png { eraseColor(Color.GREEN); setHasAlpha(true) })
        val clear = scaler.scale(png { eraseColor(Color.GREEN); setPixel(39, 29, Color.argb(254, 0, 255, 0)) })

        assertEquals(listOf("jpg", 40, 30), listOf(opaque.format, opaque.width, opaque.height))
        assertEquals(listOf("png", 40, 30), listOf(clear.format, clear.width, clear.height))
    }
}
