package com.hazia.factotum.alarm

import android.app.Application
import android.app.Notification
import android.content.pm.PackageManager
import org.xmlpull.v1.XmlPullParser
import kotlin.test.assertFalse
import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.core.content.FileProvider
import com.hazia.factotum.data.AndroidDataLayer
import com.hazia.factotum.data.Ring
import com.hazia.factotum.data.reminder.AlertKind
import com.hazia.factotum.ui.AUTHORITY_SUFFIX
import com.hazia.factotum.ui.readAtMost
import com.hazia.factotum.ui.takenFile
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** A reminder's picture on the phone (SPEC:R220): in its notification, on the ringing screen, and taken or picked. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ReminderPicturesTest {

    @get:Rule(order = 0) val compose = createComposeRule()
    @get:Rule(order = 1) val spoken = com.hazia.factotum.ui.Spoken(compose)

    private val context = RuntimeEnvironment.getApplication()

    private fun ring(kind: AlertKind) = Ring("r", "item", LocalDateTime.parse("2026-12-02T18:00"), "Wash the dishes", kind)

    private fun jpeg(width: Int, height: Int): ByteArray = ByteArrayOutputStream().also {
        Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.GRAY) }.compress(Bitmap.CompressFormat.JPEG, 85, it)
    }.toByteArray()

    @Test
    fun aPictureIsDecodedNoLargerThanWhereItIsShown_SPEC_R220() {
        assertEquals(1, ReminderPictures.sampleSize(1024, 768, 1024))
        assertEquals(2, ReminderPictures.sampleSize(2048, 1536, 1024))
        assertEquals(1, ReminderPictures.sampleSize(2047, 100, 1024))
        assertEquals(4, ReminderPictures.sampleSize(100, 4096, 1000))

        val big = assertNotNull(ReminderPictures.decode(jpeg(2048, 1536), ReminderPictures.NOTIFICATION_EDGE))
        assertEquals(1024 to 768, big.width to big.height)
        val odd = assertNotNull(ReminderPictures.decode(jpeg(1500, 900), 1000))
        assertEquals(1000 to 600, odd.width to odd.height)
        val small = assertNotNull(ReminderPictures.decode(jpeg(300, 200), ReminderPictures.NOTIFICATION_EDGE))
        assertEquals(300 to 200, small.width to small.height)
        assertNull(ReminderPictures.decode("not a picture".toByteArray(), 1024))
    }

    @Test
    fun bothKindsOfNotificationShowThePictureAndNoneWithout_SPEC_R220() {
        Notifier.createChannels(context)
        val picture = assertNotNull(ReminderPictures.decode(jpeg(400, 300), ReminderPictures.NOTIFICATION_EDGE))
        for (kind in AlertKind.entries) {
            val n = Notifier.build(context, ring(kind), picture)
            assertEquals(Notification.BigPictureStyle::class.java.name, n.extras.getString(Notification.EXTRA_TEMPLATE), kind.name)
            assertNotNull(n.getLargeIcon(), kind.name)
            val plain = Notifier.build(context, ring(kind))
            assertNull(plain.extras.getString(Notification.EXTRA_TEMPLATE), kind.name)
            assertNull(plain.getLargeIcon(), kind.name)
        }
    }

    /** A firing that started the app waits a moment at most for the data layer: it rings without the picture rather than late. */
    @Test
    fun aFiringRingsWithoutThePictureWhenTheDataLayerIsSlowOrFails_SPEC_R220() = runBlocking {
        val slow = CompletableDeferred<AndroidDataLayer>()
        val started = System.nanoTime()
        assertNull(ReminderPictures.of(slow, "item", 1024))
        assertTrue((System.nanoTime() - started) / 1_000_000 < 3_000, "an alarm held back more than 3 s for its picture")
        val failed = CompletableDeferred<AndroidDataLayer>().apply { completeExceptionally(IllegalStateException("no database")) }
        assertNull(ReminderPictures.of(failed, "item", 1024))

        // The ringing screen, already up, waits as long as it takes.
        val late = CompletableDeferred<AndroidDataLayer>()
        val opener = launch { kotlinx.coroutines.delay(ReminderPictures.WAIT_MS + 500); late.completeExceptionally(IllegalStateException("opened late")) }
        // Timed around the call alone: the opener's own delay must not count as the call's wait.
        val waited = System.nanoTime()
        assertNull(ReminderPictures.of(late, "item", 1024, wait = null))
        val took = (System.nanoTime() - waited) / 1_000_000
        opener.join()
        assertTrue(took >= ReminderPictures.WAIT_MS + 400, "the ringing screen gave up on its picture after $took ms")
    }

    /** The receiver posts a firing's notification within the wait even when the data layer never opens, or fails to. */
    @Test
    fun aFiringIsPostedWhenTheDataLayerNeverOpensOrFails_SPEC_R220() = runBlocking {
        Notifier.createChannels(context)
        val shadow = org.robolectric.Shadows.shadowOf(context.getSystemService(android.app.NotificationManager::class.java))
        val never = CompletableDeferred<AndroidDataLayer>()
        val due = ring(AlertKind.ALARM).at.toInstant(TimeZone.currentSystemDefault())
        val receiving = launch { AlarmReceiver.handle(context, AlarmReceiver.FIRE, ring(AlertKind.ALARM), never, now = due) }
        kotlinx.coroutines.delay(ReminderPictures.WAIT_MS + 1_000)
        assertEquals(1, shadow.allNotifications.size, "a firing waited on a data layer that never opened")
        assertNull(shadow.allNotifications.single().getLargeIcon())
        receiving.cancel()

        context.getSystemService(android.app.NotificationManager::class.java).cancelAll()
        val failed = CompletableDeferred<AndroidDataLayer>().apply { completeExceptionally(IllegalStateException("no database")) }
        kotlin.test.assertFailsWith<IllegalStateException> { AlarmReceiver.handle(context, AlarmReceiver.FIRE, ring(AlertKind.NOTIFICATION).copy(reminderId = "other"), failed, now = due) }
        assertEquals(1, shadow.allNotifications.size, "a firing was lost with the data layer")
    }

    @Test
    fun theRingingScreenShowsThePictureWhenThereIsOne_SPEC_R220() {
        val picture = assertNotNull(ReminderPictures.decode(jpeg(400, 300), 1024)).asImageBitmap()
        compose.setContent { MaterialTheme { Ringing(ring(AlertKind.ALARM), {}, {}, picture) } }
        compose.onNodeWithTag("ringing-picture").assertIsDisplayed()
    }

    @Test
    fun theRingingScreenWithoutAPictureShowsNone_SPEC_R220() {
        compose.setContent { MaterialTheme { Ringing(ring(AlertKind.ALARM), {}, {}) } }
        compose.onNodeWithTag("ringing-picture").assertDoesNotExist()
    }

    /** The camera writes through the app's provider into its cache; what is read is refused whole over the limit, never cut short. */
    @Test
    fun aTakenPhotoGoesThroughTheProviderAndAPictureOverTheLimitIsRefused_SPEC_R220() {
        // FileProvider.getUriForFile matches roots with '/', so it fails on a Windows host whatever the
        // manifest says; the declaration and the path it names are checked instead.
        val provider = assertNotNull(context.packageManager.resolveContentProvider("${context.packageName}$AUTHORITY_SUFFIX", PackageManager.GET_META_DATA))
        assertEquals(FileProvider::class.java.name, provider.name)
        assertFalse(provider.exported)
        assertTrue(provider.grantUriPermissions)
        val paths = context.resources.getXml(provider.metaData.getInt("android.support.FILE_PROVIDER_PATHS"))
        val roots = mutableListOf<Pair<String, String>>()
        while (paths.next() != XmlPullParser.END_DOCUMENT) {
            if (paths.eventType == XmlPullParser.START_TAG && paths.name != "paths") roots += paths.name to paths.getAttributeValue(null, "path")
        }
        assertEquals(listOf("cache-path" to "taken/"), roots, "the provider shares the cache's taken/ folder and nothing else")
        assertEquals(java.io.File(java.io.File(context.cacheDir, "taken"), "photo.jpg"), takenFile(context))

        val bytes = ByteArray(200_000) { it.toByte() }
        assertContentEquals(bytes, readAtMost(ByteArrayInputStream(bytes), 200_000))
        assertNull(readAtMost(ByteArrayInputStream(bytes), 199_999))
        assertContentEquals(ByteArray(0), readAtMost(ByteArrayInputStream(ByteArray(0)), 10))
    }
}
