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
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import com.hazia.factotum.FactotumApplication
import com.hazia.factotum.data.Ring
import com.hazia.factotum.data.reminder.AlertKind
import com.hazia.factotum.ui.hhmm
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlin.time.Clock

/**
 * The ringing screen an ALARM opens over the lock screen (SPEC:R60, R208): the reminder, its item's
 * picture when it shows one (SPEC:R220), "Snooze n min" (SPEC:R226), and a slide to dismiss (owner, 2026-11-30). A placeholder: its layout (T2, dismiss at most 45 %
 * of the two controls' weight) is track B's.
 *
 * It is one screen for every alarm (`singleTask`): it shows the one last opened, and, once that is answered here,
 * from its notification or on another device, the next still up; it closes when none is.
 */
class RingingActivity : ComponentActivity() {
    private var ring by mutableStateOf<Ring?>(null)

    /** The alarms already answered here: a notification just taken down can still be listed for a moment. */
    private val answered = mutableSetOf<Ring>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        // Made again (a rotation), it shows the alarm it was showing, which may not be the one it was opened for.
        show(AlarmReceiver.ringOf(savedInstanceState?.getBundle(SHOWN)?.let { Intent().putExtras(it) } ?: intent))
        if (ring == null) return finish()
        lifecycleScope.launch { Notifier.takenDown.collect { if (it == ring?.reminderId) next() } }
        val app = application as FactotumApplication
        val appContext = applicationContext
        val edge = resources.displayMetrics.let { maxOf(it.widthPixels, it.heightPixels) }
        setContent {
            FactotumTheme {
                val ring = ring ?: return@FactotumTheme
                key(ring) {
                    // The screen is already up: it waits for the picture as long as a sync pass holds the data layer.
                    val picture by produceState<ImageBitmap?>(null) { value = ReminderPictures.of(app.data, ring.itemId, edge, wait = null)?.asImageBitmap() }
                    Ringing(
                        ring,
                        // Either takes the notification down, on which the screen turns to the next alarm or closes.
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
                        },
                        onDismiss = { Notifier.cancel(appContext, ring.reminderId) },
                        picture = picture,
                    )
                }
            }
        }
    }

    /** Another alarm's full-screen intent, or "Open" on its notification, while this one is up. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        show(AlarmReceiver.ringOf(intent))
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        ring?.let { outState.putBundle(SHOWN, AlarmReceiver.putRing(Intent(), it).extras) }
    }

    /**
     * Shows [opened]. One still to come that is not up has not rung, and to snooze it here would move it from its
     * time (SPEC:R57): the app opens instead.
     */
    private fun show(opened: Ring?) {
        if (opened == null) return
        if (opened.at.toInstant(TimeZone.currentSystemDefault()) > Clock.System.now() && !Notifier.shows(this, opened)) return startActivity(Notifier.appIntent(this))
        answered -= opened
        ring = opened
    }

    /** The alarm shown has been answered: the next one still up, soonest first, or none. */
    private fun next() {
        ring?.let { answered += it }
        val next = Notifier.showing(this).filter { it.kind == AlertKind.ALARM && it !in answered }.minByOrNull { it.at }
        if (next == null) finish() else ring = next
    }

    companion object {
        private const val SHOWN = "shown"

        /**
         * The ringing screen for [ring]. Its data names the firing, so the PendingIntent built from it for
         * one firing's notification is never updated with the next firing's extras.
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

/** How far along its track a touch may start and still be a slide. */
private const val GRAB = 0.25f

/**
 * Leaves out a touch that starts further along than [GRAB]: a slider goes to where it is touched, so one tap near the
 * end would dismiss (owner, 2026-11-30: no one-tap dismiss in any form).
 */
private fun Modifier.slidFromItsStart(direction: LayoutDirection) = pointerInput(direction) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        val along = down.position.x / size.width
        if ((if (direction == LayoutDirection.Rtl) 1 - along else along) > GRAB) {
            down.consume()
            do {
                val changes = awaitPointerEvent(PointerEventPass.Initial).changes
                changes.forEach { it.consume() }
            } while (changes.any { it.pressed })
        }
    }
}

@Composable
fun Ringing(ring: Ring, onSnooze: () -> Unit, onDismiss: () -> Unit, picture: ImageBitmap? = null) {
    var slide by remember { mutableFloatStateOf(0f) }
    Surface(Modifier.fillMaxSize()) {
        Column(
            Modifier.safeDrawingPadding().padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // What rings gets the height the two controls leave and scrolls in it, so a short window or large text never pushes them off.
            BoxWithConstraints(Modifier.weight(1f, fill = false)) {
                val height = maxHeight
                Column(
                    Modifier.verticalScroll(rememberScrollState()).testTag("ringing-what"),
                    verticalArrangement = Arrangement.spacedBy(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(ring.at.time.hhmm(), style = MaterialTheme.typography.displayLarge)
                    Text(ring.title.ifEmpty { "Alarm" }, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.testTag("ringing-title"))
                    // Provisional size, as the screen's layout is track B's; never taller than what shows at once.
                    if (picture != null) Image(picture, "The reminder's picture", Modifier.fillMaxWidth().heightIn(max = minOf(360.dp, height)).testTag("ringing-picture"), contentScale = ContentScale.Fit)
                }
            }
            Button(onSnooze, Modifier.testTag("snooze")) { Text("Snooze ${ring.snoozeMin} min") }
            Slider(
                value = slide,
                onValueChange = { slide = it },
                onValueChangeFinished = { if (slide >= DISMISS_AT) onDismiss() else slide = 0f },
                modifier = Modifier.testTag("slide-to-dismiss").slidFromItsStart(LocalLayoutDirection.current).semantics {
                    contentDescription = "Slide to dismiss"
                    // A screen reader moves a slider by small steps, each one let go of, so none gets to the end: it dismisses by this action.
                    customActions = listOf(CustomAccessibilityAction("Dismiss") { onDismiss(); true })
                },
            )
            Text("Slide to dismiss", style = MaterialTheme.typography.labelLarge)
        }
    }
}
