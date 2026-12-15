package com.hazia.factotum.alarm

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.util.Log
import com.hazia.factotum.ui.FactotumTheme
import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.hazia.factotum.FactotumApplication
import com.hazia.factotum.data.Ring
import kotlinx.coroutines.CancellationException

/**
 * The ringing screen an ALARM opens over the lock screen (SPEC:R60, R208): the reminder, its item's
 * picture when it shows one (SPEC:R220), "Snooze n min" (SPEC:R226), and a slide to dismiss (owner, 2026-11-30). A placeholder: its layout (T2, dismiss at most 45 %
 * of the two controls' weight) is track B's.
 */
class RingingActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        val ring = AlarmReceiver.ringOf(intent) ?: return finish()
        val app = application as FactotumApplication
        val appContext = applicationContext
        val edge = resources.displayMetrics.let { maxOf(it.widthPixels, it.heightPixels) }
        setContent {
            FactotumTheme {
                // The screen is already up: it waits for the picture as long as a sync pass holds the data layer.
                val picture by produceState<ImageBitmap?>(null) { value = ReminderPictures.of(app.data, ring.itemId, edge, wait = null)?.asImageBitmap() }
                Ringing(
                    ring,
                    onSnooze = {
                        // As from the notification: not written within the budget, the snooze goes to SnoozeJob (SPEC:R57).
                        val until = AlarmReceiver.snoozeUntil(ring.snoozeMin)
                        Notifier.cancel(appContext, ring.reminderId)
                        finishWithin(app.scope, RECEIVER_BUDGET_MS, finish = {}, late = { AlarmReceiver.handOff(appContext, it, ring, until) }) {
                            try {
                                val data = app.data.await()
                                AlarmReceiver.snoozeShown(appContext, ring) { AlarmReceiver.snooze(data, ring, until) }
                                Alarms.refresh(appContext, data, handled = ring)
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                Log.e("Factotum", "snooze failed", e)
                            }
                        }
                        finish()
                    },
                    onDismiss = {
                        Notifier.cancel(this, ring.reminderId)
                        finish()
                    },
                    picture = picture,
                )
            }
        }
    }

    companion object {
        /**
         * The ringing screen for [ring]. Its data names the firing, so the PendingIntents built from it
         * for one firing (the alarm clock's, the notification's) are never updated with the next
         * firing's extras when the next one is set.
         */
        fun intent(context: Context, ring: Ring): Intent = AlarmReceiver.putRing(
            Intent(context, RingingActivity::class.java)
                .setData(android.net.Uri.parse("factotum://ring/${ring.reminderId}/${ring.at}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_USER_ACTION),
            ring,
        )
    }
}

/** How far the slide must go to dismiss: nearly the whole way, so a pocket or a brush does not. */
const val DISMISS_AT = 0.9f

@Composable
fun Ringing(ring: Ring, onSnooze: () -> Unit, onDismiss: () -> Unit, picture: ImageBitmap? = null) {
    var slide by remember { mutableFloatStateOf(0f) }
    Surface(Modifier.fillMaxSize()) {
        Column(
            Modifier.safeDrawingPadding().padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(ring.at.time.toString(), style = MaterialTheme.typography.displayLarge)
            Text(ring.title.ifEmpty { "Alarm" }, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.testTag("ringing-title"))
            // Provisional size, as the screen's layout is track B's.
            if (picture != null) Image(picture, "The reminder's picture", Modifier.fillMaxWidth().heightIn(max = 360.dp).testTag("ringing-picture"), contentScale = ContentScale.Fit)
            Button(onSnooze, Modifier.testTag("snooze")) { Text("Snooze ${ring.snoozeMin} min") }
            Slider(
                value = slide,
                onValueChange = { slide = it },
                onValueChangeFinished = { if (slide >= DISMISS_AT) onDismiss() else slide = 0f },
                modifier = Modifier.testTag("slide-to-dismiss").semantics { contentDescription = "Slide to dismiss" },
            )
            Text("Slide to dismiss", style = MaterialTheme.typography.labelLarge)
        }
    }
}
