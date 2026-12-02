package com.hazia.factotum.alarm

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Log
import com.hazia.factotum.data.AndroidDataLayer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * A reminder's picture (SPEC:R220), decoded for where it is shown: a notification's big picture, and
 * the ringing screen. A picture that cannot be had (none, hidden as done, its bytes not yet synced, or
 * the data layer slow or failing) is null, and the reminder rings without it.
 */
object ReminderPictures {
    /**
     * A notification's picture is at most this many pixels on its longest edge: Android draws a big
     * picture at most about 450 dp tall, and the bitmap is copied to the system with the notification.
     */
    const val NOTIFICATION_EDGE = 1024

    /** How long a firing waits for the data layer before it rings without the picture: an alarm is not held back for it. */
    const val WAIT_MS = 2_000L

    /** The largest power of two to sample [width] by [height] at that keeps its longest edge at least [edge]. */
    fun sampleSize(width: Int, height: Int, edge: Int): Int {
        var size = 1
        while (max(width, height) / (size * 2) >= edge) size *= 2
        return size
    }

    /** [bytes] decoded with its longest edge at most [edge] pixels, or null when they do not decode. */
    fun decode(bytes: ByteArray, edge: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        val options = BitmapFactory.Options().apply { inSampleSize = sampleSize(bounds.outWidth, bounds.outHeight, edge) }
        val sampled = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options) ?: return null
        val longest = max(sampled.width, sampled.height)
        if (longest <= edge) return sampled
        val scale = edge.toFloat() / longest
        val scaled = Bitmap.createScaledBitmap(sampled, max(1, (sampled.width * scale).roundToInt()), max(1, (sampled.height * scale).roundToInt()), true)
        if (scaled !== sampled) sampled.recycle()
        return scaled
    }

    /** [itemId]'s picture from [data], decoded to [edge]; null when there is none or reading it fails. */
    suspend fun of(data: AndroidDataLayer, itemId: String, edge: Int): Bitmap? = withContext(Dispatchers.Default) {
        try {
            data.reminderPicture(itemId)?.let { decode(it, edge) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("Factotum", "a reminder's picture could not be read", e)
            null
        }
    }

    /**
     * As [of], once the data layer has opened. A firing waits at most [wait] (a firing that started the
     * app rings without the picture rather than late); the ringing screen, already up, passes null and
     * waits as long as a sync pass holds the data layer.
     */
    suspend fun of(data: Deferred<AndroidDataLayer>, itemId: String, edge: Int, wait: Long? = WAIT_MS): Bitmap? {
        suspend fun read(): Bitmap? {
            val layer = try {
                data.await()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                return null
            }
            return of(layer, itemId, edge)
        }
        return if (wait == null) read() else withTimeoutOrNull(wait) { read() }
    }

    /**
     * The pictures of [rings] rung late together (SPEC:R60), read one after another within [WAIT_MS] in
     * all: those not read by then ring without theirs, so many missed firings never hold the refresh
     * past a receiver's time.
     */
    suspend fun ofAll(data: AndroidDataLayer, rings: List<com.hazia.factotum.data.Ring>, edge: Int = NOTIFICATION_EDGE, wait: Long = WAIT_MS): Map<com.hazia.factotum.data.Ring, Bitmap?> {
        val read = mutableMapOf<com.hazia.factotum.data.Ring, Bitmap?>()
        withTimeoutOrNull(wait) { for (ring in rings) read[ring] = of(data, ring.itemId, edge) }
        return read
    }
}
