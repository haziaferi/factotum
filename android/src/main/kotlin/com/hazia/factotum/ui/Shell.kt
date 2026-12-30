package com.hazia.factotum.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

/**
 * The bar's destinations in SPEC:R191's order: Today · Calendar · Hub · Pages · the fifth slot, which
 * is Check-in until Edit home pins it to another screen. The Hub is a button that opens its sheet,
 * never a tab. Icons are placeholders until R209 is settled.
 */
enum class Destination(val label: String) {
    TODAY("Today"),
    CALENDAR("Calendar"),
    HUB("Hub"),
    PAGES("Pages"),
    CHECK_IN("Check-in"),
}

/** The bar as it reads on a fresh install (SPEC:R191). */
val barOnFreshInstall: List<Destination> = Destination.entries

/** Header and bar B, owner 2026-11-30 (`docs/m1-phone-app.md`, Approved layouts). */
object ShellSizes {
    val header = 64.dp
    val bar = 80.dp
    /** The slot every tab's icon sits in, the Hub's included, so all five labels share one baseline. */
    val slotHeight = 32.dp
    val pillWidth = 64.dp
    /** The Hub's circle, overhanging its 32 dp slot by 6 dp above and below. */
    val hub = 44.dp
    val pillOutline = 1.5.dp

    /** A bar label's size at the system's normal text size. */
    const val LABEL_SP = 12f

    /** The most a bar label grows with the system text size: 1.3 × 12 sp (owner, 2026-11-30). */
    const val LABEL_MAX_SP = 15.6f

    /** The header title's size at the system's normal text size. */
    const val TITLE_SP = 22f

    /** The most the header title grows with the system text size: 1.3 × 22 sp (owner, 2026-11-30, T2). */
    const val TITLE_MAX_SP = 28.6f
}

/**
 * A text size that renders as [base] sp does at the system's text size, but never larger than [max] sp
 * renders at the normal size (1 sp = 1 dp there). Worked in dp through [density], so it holds where
 * Android 14 and later scale sp non-linearly, not only where the scale is `fontScale` times.
 */
fun cappedSize(base: Float, max: Float, density: Density): TextUnit = with(density) {
    minOf(base.sp.toDp(), max.dp).toSp()
}

/** A bar label: `min(12 sp × fontScale, 15.6 sp)`, before the five are fitted to their places ([fittedLabelSize]). */
fun barLabelSize(density: Density): TextUnit = cappedSize(ShellSizes.LABEL_SP, ShellSizes.LABEL_MAX_SP, density)

/**
 * A bar label's line, in the label's own size, so it grows no further than the label and the bar holds its slot, its label
 * and the Hub's circle. A line capped in sp would not: above the normal text size Android 14 draws it as a multiple of the text.
 */
private val BAR_LINE = 2.em

/** The least space on either side of a bar label, so two neighbours never touch. */
private val LABEL_GAP = 2.dp

/** The size all five labels share: [barLabelSize], or on a narrow bar the largest below it at which the longest is whole in its [place]. */
@Composable
private fun fittedLabelSize(bar: List<Destination>, place: Dp): TextUnit {
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    val style = LocalTextStyle.current
    return remember(bar, place, density, style, measurer) {
        val room = with(density) { (place - LABEL_GAP * 2).toPx() }
        val most = with(density) { barLabelSize(density).toDp() }
        // In the current tab's weight, the widest, so choosing a tab changes no label's size.
        fun fits(size: TextUnit) = bar.all {
            measurer.measure(it.label, style.copy(fontSize = size, fontWeight = FontWeight.Medium), softWrap = false, maxLines = 1).size.width <= room
        }
        generateSequence(most) { it - 0.25.dp }.takeWhile { it >= minOf(LABEL_LEAST, most) }.map { with(density) { it.toSp() } }.run { firstOrNull(::fits) ?: last() }
    }
}

/** Below this a label is cut rather than made smaller; no phone's bar is that narrow. */
private val LABEL_LEAST = 8.dp

/** A placeholder for an icon (R209): it grows as a bar label does, inside its slot, and only its button's name is said. */
@Composable
private fun Glyph(text: String, color: Color) {
    val density = LocalDensity.current
    Sign(text, color, MaterialTheme.typography.bodyLarge.copy(fontSize = cappedSize(16f, 20.8f, density), lineHeight = 1.5.em))
}

/** The header title: `min(22 sp × fontScale, 28.6 sp)`, so it stays inside the 64 dp header. */
fun headerTitleSize(density: Density): TextUnit = cappedSize(ShellSizes.TITLE_SP, ShellSizes.TITLE_MAX_SP, density)

/**
 * The screens M1's Hub sheet lists under its capture line, each under its purpose-map [group] (owner, 2026-12-03;
 * `docs/screens/purpose-map.md`). Settings is behind ⚙ only (T1.4 A0, R191).
 */
enum class HubScreen(val label: String, val group: String) {
    REMINDERS("Reminders", "What's next"),
    HABITS("Habits", "Daily basics"),
}

/** The destinations M1 does not build: each shows an empty state (owner, 2026-11-30). */
val laterInM1: Set<Destination> = setOf(Destination.CALENDAR, Destination.PAGES, Destination.CHECK_IN)

/** The empty state's words, as the owner gave them. */
const val COMING_LATER = "Coming in a later version."

/** What the header's three glyphs, the Hub sheet's screens and capture do; one left out does nothing. */
class ShellActions(
    val search: () -> Unit = {},
    val edit: () -> Unit = {},
    val settings: () -> Unit = {},
    /** Opens one of the Hub sheet's screens. */
    val open: (HubScreen) -> Unit = {},
    /** A long press on the Hub, or the sheet's capture line, goes to capture (SPEC:R191). */
    val capture: () -> Unit = {},
)

/**
 * The app's one scaffold: the 64 dp header with the screen's title and Search, edit and Settings on
 * the right, the chosen destination, the 80 dp bar, and the Hub's sheet. A destination
 * [content] does not draw is a placeholder; the ones M1 does not build say so.
 */
@Composable
fun Shell(
    bar: List<Destination> = barOnFreshInstall,
    actions: ShellActions = ShellActions(),
    /** A Hub sheet's screen open over the destination names the header; a tab on the bar closes it. */
    title: String? = null,
    onDestination: (Destination) -> Unit = {},
    /** A screen behind another (Settings, its Labels, Trash) has ← before its title, going back. */
    onBack: (() -> Unit)? = null,
    /** A header of the screen's own in place of the usual one, as a selection's "✕ n selected" (T1.8). */
    header: (@Composable () -> Unit)? = null,
    content: @Composable (Destination, Modifier) -> Unit = { d, m -> Placeholder(d, m) },
) {
    var current by rememberSaveable { mutableStateOf(Destination.TODAY) }
    var hub by rememberSaveable { mutableStateOf(false) }
    Scaffold(
        topBar = { header?.invoke() ?: Header(title ?: current.label, actions, onBack) },
        bottomBar = { Bar(bar, current, onSelect = { current = it; onDestination(it) }, onHub = { hub = true }, actions) },
    ) { padding ->
        // The window runs under the keyboard: the screen ends above it, so a field low on it can be scrolled into sight.
        content(current, Modifier.padding(padding).consumeWindowInsets(padding).imePadding().fillMaxSize())
    }
    if (hub) HubSheet(onDismiss = { hub = false }, actions)
}

/**
 * SPEC:R191, R255: the Hub's sheet: the capture line, then M1's screens in the purpose map's groups, each group a card
 * (owner, 2026-12-03).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HubSheet(onDismiss: () -> Unit, actions: ShellActions) {
    val colors = MaterialTheme.colorScheme
    ModalBottomSheet(onDismissRequest = onDismiss, modifier = Modifier.testTag("hub-sheet")) {
        Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Box(
                Modifier.fillMaxWidth().heightIn(min = 48.dp).background(colors.surfaceContainerHighest, RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                    .clickable(role = Role.Button) { onDismiss(); actions.capture() }.padding(horizontal = 12.dp).testTag("hub:capture"),
                contentAlignment = Alignment.CenterStart,
            ) {
                Text(TodayWords.PLACEHOLDER, style = MaterialTheme.typography.bodyLarge, color = colors.onSurfaceVariant)
            }
            HubScreen.entries.groupBy { it.group }.forEach { (group, screens) ->
                OutlinedCard(Modifier.fillMaxWidth().testTag("hub-group:$group")) {
                    Text(group, style = MaterialTheme.typography.titleSmall, color = colors.onSurfaceVariant, modifier = Modifier.padding(start = 16.dp, top = 16.dp))
                    screens.forEach { s ->
                        SheetRow(s.label, "hub:${s.name}") {
                            onDismiss()
                            actions.open(s)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SheetRow(text: String, tag: String, onClick: () -> Unit) {
    Box(
        Modifier.fillMaxWidth().height(56.dp).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 16.dp).testTag(tag),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(text, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
private fun Header(title: String, actions: ShellActions, onBack: (() -> Unit)?) {
    Surface(color = MaterialTheme.colorScheme.surface) {
        Row(
            Modifier.statusBarsPadding().fillMaxWidth().height(ShellSizes.header).padding(start = if (onBack == null) 16.dp else 4.dp, end = 4.dp).testTag("header"),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            onBack?.let { HeaderButton("Back", "←", it) }
            Text(
                title,
                style = MaterialTheme.typography.titleLarge,
                fontSize = headerTitleSize(LocalDensity.current),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).testTag("header-title"),
            )
            // Placeholder glyphs until R209, named for the screen reader.
            HeaderButton("Search", "S", actions.search)
            HeaderButton("Edit", "E", actions.edit)
            HeaderButton("Settings", "⚙", actions.settings)
        }
    }
}

@Composable
private fun HeaderButton(name: String, glyph: String, onClick: () -> Unit) {
    IconButton(onClick, Modifier.semantics { contentDescription = name }.testTag("header:$name")) {
        Glyph(glyph, MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun Bar(bar: List<Destination>, current: Destination, onSelect: (Destination) -> Unit, onHub: () -> Unit, actions: ShellActions) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
        BoxWithConstraints(Modifier.navigationBarsPadding()) {
            val label = fittedLabelSize(bar, maxWidth / bar.size)
            Row(
                Modifier.fillMaxWidth().height(ShellSizes.bar).selectableGroup().testTag("bar"),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                bar.forEach { d ->
                    if (d == Destination.HUB) HubButton(label, onHub, actions) else Tab(d, d == current, label) { onSelect(d) }
                }
            }
        }
    }
}

/** One of the bar's five equal places: the 32 dp slot, then the label, the same for every tab and the Hub. */
@Composable
private fun RowScope.Place(d: Destination, modifier: Modifier, label: TextUnit, labelColor: Color, labelWeight: FontWeight?, slot: @Composable () -> Unit) {
    Column(
        // The five share the bar's width equally (owner, 2026-11-30).
        modifier.weight(1f).height(ShellSizes.bar).testTag("bar:${d.name}"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(Modifier.height(ShellSizes.slotHeight), contentAlignment = Alignment.Center) { slot() }
        Spacer(Modifier.height(4.dp))
        Text(
            d.label,
            fontSize = label,
            lineHeight = BAR_LINE,
            fontWeight = labelWeight,
            color = labelColor,
            maxLines = 1,
            overflow = TextOverflow.Clip,
            modifier = Modifier.testTag("label:${d.name}"),
        )
    }
}

/** A tab: the current one has the secondary-container pill with its outline, and its label in on-surface at weight 500. */
@Composable
private fun RowScope.Tab(d: Destination, selected: Boolean, label: TextUnit, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Place(
        d,
        Modifier.selectable(selected = selected, onClick = onClick, role = Role.Tab),
        label,
        labelColor = if (selected) colors.onSurface else colors.onSurfaceVariant,
        labelWeight = if (selected) FontWeight.Medium else null,
    ) {
        val pill = Modifier.width(ShellSizes.pillWidth).height(ShellSizes.slotHeight)
        Box(
            if (selected) {
                pill.background(colors.secondaryContainer, PILL).border(ShellSizes.pillOutline, colors.onSecondaryContainer, PILL)
            } else {
                pill
            },
            contentAlignment = Alignment.Center,
        ) {
            Glyph(d.label.take(1), if (selected) colors.onSecondaryContainer else colors.onSurfaceVariant)
        }
    }
}

/** The Hub: a filled 44 dp circle in primary over its slot, a button that opens the Hub, never the current tab. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RowScope.HubButton(label: TextUnit, onHub: () -> Unit, actions: ShellActions) {
    val colors = MaterialTheme.colorScheme
    Place(
        Destination.HUB,
        Modifier
            .combinedClickable(onClickLabel = "Open the Hub", role = Role.Button, onLongClickLabel = "Capture", onLongClick = actions.capture, onClick = onHub),
        label,
        labelColor = colors.onSurfaceVariant,
        labelWeight = null,
    ) {
        // requiredSize lets the circle overhang the 32 dp slot, centred, by 6 dp above and below.
        Box(Modifier.requiredSize(ShellSizes.hub).background(colors.primary, CircleShape).testTag("hub-circle"), contentAlignment = Alignment.Center) {
            Glyph("H", colors.onPrimary)
        }
    }
}

private val PILL = RoundedCornerShape(16.dp)

@Composable
fun Placeholder(destination: Destination, modifier: Modifier) {
    Box(modifier.testTag("screen:${destination.name}"), contentAlignment = Alignment.Center) {
        if (destination in laterInM1) {
            Text(COMING_LATER, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            Text(destination.label, style = MaterialTheme.typography.headlineSmall)
        }
    }
}
