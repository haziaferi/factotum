package com.hazia.factotum.data.image

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.ColorSpace
import android.graphics.ImageDecoder
import com.hazia.factotum.core.image.storedSize
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.nio.ByteBuffer

/**
 * Android's [ImageScaler], on [ImageDecoder] (API 28): it reads JPEG, PNG, WebP, HEIF and GIF (an
 * animation's first frame), turns a photo as its EXIF says, and decodes straight to the stored size.
 * [Bitmap.compress] writes no metadata, so camera details and location stay behind (answer 34).
 */
class AndroidImageScaler : ImageScaler {

    override fun scale(bytes: ByteArray): ScaledImage {
        val bitmap = try {
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(ByteBuffer.wrap(bytes))) { decoder, info, _ ->
                val (w, h) = storedSize(info.size.width, info.size.height)
                decoder.setTargetSize(w, h)
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                // sRGB, as the desktop stores: a wide-gamut photo's own profile would not travel with no metadata.
                decoder.setTargetColorSpace(ColorSpace.get(ColorSpace.Named.SRGB))
            }
        } catch (e: IOException) {
            throw IllegalArgumentException("not a picture this device can read", e)
        }
        val alpha = bitmap.hasAlpha() && transparent(bitmap)
        val out = ByteArrayOutputStream()
        bitmap.compress(if (alpha) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG, if (alpha) 100 else JPEG_QUALITY, out)
        return ScaledImage(out.toByteArray(), if (alpha) "png" else "jpg", bitmap.width, bitmap.height).also { bitmap.recycle() }
    }

    /** Whether any pixel lets what is behind it show: an RGBA picture with none, a screenshot most often, is stored as a JPEG, as on the desktop. */
    private fun transparent(bitmap: Bitmap): Boolean {
        val row = IntArray(bitmap.width)
        return (0 until bitmap.height).any { y ->
            bitmap.getPixels(row, 0, bitmap.width, 0, y, bitmap.width, 1)
            row.any { Color.alpha(it) < 255 }
        }
    }

    private companion object {
        const val JPEG_QUALITY = 85
    }
}
