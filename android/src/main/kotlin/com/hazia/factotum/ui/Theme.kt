package com.hazia.factotum.ui

import android.content.Context
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.materialkolor.dynamiccolor.DynamicScheme
import com.materialkolor.hct.Hct
import com.materialkolor.scheme.SchemeTonalSpot
import kotlin.math.max
import kotlin.math.min

/** Every text colour reaches this against each background it is drawn on (docs/m1-phone-app.md, "Look"). */
const val TEXT_CONTRAST = 7.0

/** A label's dot and an outline reach this against the surfaces they sit on. */
const val MARK_CONTRAST = 3.0

/**
 * The seed on Android 11, which has no wallpaper colours: Material 3's baseline, as the M1 mockups
 * use. Provisional, as every choice of the layout pass is; the palette is R192's.
 */
const val SEED: Int = 0xFF6750A4.toInt()

/** Primary's tone in light mode is at most this (owner, 2026-11-30: primary text at tone 30 in light). */
private const val LIGHT_PRIMARY_TONE = 30.0

/**
 * Factotum's Material 3 theme: the wallpaper's scheme on Android 12 and later, the [SEED]'s on
 * Android 11, light or dark as the system is, tightened so every text pair reaches [TEXT_CONTRAST].
 * Disabled controls are the exception: Material draws them at 38% on purpose, faint enough to read as
 * unavailable, and WCAG exempts inactive controls from contrast.
 * [oled] makes the dark scheme's background black; R188's setting that chooses it is not built, so
 * nothing passes it yet.
 */
@Composable
fun FactotumTheme(oled: Boolean = false, content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val context = LocalContext.current
    // A new wallpaper changes the configuration, so the scheme is read again with it.
    val configuration = LocalConfiguration.current
    val scheme = remember(dark, oled, configuration) { schemeFor(context, dark, oled) }
    MaterialTheme(colorScheme = scheme, content = content)
}

/** The scheme [FactotumTheme] uses. */
fun schemeFor(context: Context, dark: Boolean, oled: Boolean): ColorScheme {
    val base = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    } else {
        seedScheme(SEED, dark)
    }
    return tightened(if (dark && oled) oledOf(base) else base, dark)
}

/** Material 3's scheme for [seed], in the style [style] makes (tonal spot, Android's default). */
fun seedScheme(seed: Int, dark: Boolean, style: (Hct, Boolean) -> DynamicScheme = { hct, d -> SchemeTonalSpot(hct, d, 0.0) }): ColorScheme =
    schemeOf(style(Hct.fromInt(seed), dark))

/** The dynamic scheme's roles as Compose's, every one, so none keeps Compose's baseline purple. */
fun schemeOf(s: DynamicScheme): ColorScheme = lightColorScheme(
    primary = Color(s.primary), onPrimary = Color(s.onPrimary),
    primaryContainer = Color(s.primaryContainer), onPrimaryContainer = Color(s.onPrimaryContainer),
    inversePrimary = Color(s.inversePrimary),
    secondary = Color(s.secondary), onSecondary = Color(s.onSecondary),
    secondaryContainer = Color(s.secondaryContainer), onSecondaryContainer = Color(s.onSecondaryContainer),
    tertiary = Color(s.tertiary), onTertiary = Color(s.onTertiary),
    tertiaryContainer = Color(s.tertiaryContainer), onTertiaryContainer = Color(s.onTertiaryContainer),
    background = Color(s.background), onBackground = Color(s.onBackground),
    surface = Color(s.surface), onSurface = Color(s.onSurface),
    surfaceVariant = Color(s.surfaceVariant), onSurfaceVariant = Color(s.onSurfaceVariant),
    surfaceTint = Color(s.surfaceTint),
    inverseSurface = Color(s.inverseSurface), inverseOnSurface = Color(s.inverseOnSurface),
    error = Color(s.error), onError = Color(s.onError),
    errorContainer = Color(s.errorContainer), onErrorContainer = Color(s.onErrorContainer),
    outline = Color(s.outline), outlineVariant = Color(s.outlineVariant), scrim = Color(s.scrim),
    surfaceBright = Color(s.surfaceBright), surfaceDim = Color(s.surfaceDim),
    surfaceContainer = Color(s.surfaceContainer), surfaceContainerHigh = Color(s.surfaceContainerHigh),
    surfaceContainerHighest = Color(s.surfaceContainerHighest), surfaceContainerLow = Color(s.surfaceContainerLow),
    surfaceContainerLowest = Color(s.surfaceContainerLowest),
).copy(
    primaryFixed = Color(s.primaryFixed), primaryFixedDim = Color(s.primaryFixedDim),
    onPrimaryFixed = Color(s.onPrimaryFixed), onPrimaryFixedVariant = Color(s.onPrimaryFixedVariant),
    secondaryFixed = Color(s.secondaryFixed), secondaryFixedDim = Color(s.secondaryFixedDim),
    onSecondaryFixed = Color(s.onSecondaryFixed), onSecondaryFixedVariant = Color(s.onSecondaryFixedVariant),
    tertiaryFixed = Color(s.tertiaryFixed), tertiaryFixedDim = Color(s.tertiaryFixedDim),
    onTertiaryFixed = Color(s.onTertiaryFixed), onTertiaryFixedVariant = Color(s.onTertiaryFixedVariant),
)

/** The OLED option (R188): the dark scheme with a black background; raised containers keep their tones. */
fun oledOf(s: ColorScheme): ColorScheme =
    s.copy(background = Color.Black, surface = Color.Black, surfaceDim = Color.Black, surfaceContainerLowest = Color.Black)

/** The surfaces text and marks are drawn on. */
fun surfacesOf(s: ColorScheme): List<Color> = listOf(
    s.background, s.surface, s.surfaceDim, s.surfaceBright, s.surfaceVariant, s.surfaceContainerLowest,
    s.surfaceContainerLow, s.surfaceContainer, s.surfaceContainerHigh, s.surfaceContainerHighest,
)

/** A text colour, the background it is drawn on, and the pair's name, for the checks. */
data class TextPair(val name: String, val text: Color, val on: Color)

/** Every text-on-background pair of [s]. */
fun textPairs(s: ColorScheme): List<TextPair> {
    val surfaces = listOf(
        "background" to s.background, "surface" to s.surface, "surfaceDim" to s.surfaceDim, "surfaceBright" to s.surfaceBright,
        "surfaceVariant" to s.surfaceVariant, "surfaceContainerLowest" to s.surfaceContainerLowest,
        "surfaceContainerLow" to s.surfaceContainerLow, "surfaceContainer" to s.surfaceContainer,
        "surfaceContainerHigh" to s.surfaceContainerHigh, "surfaceContainerHighest" to s.surfaceContainerHighest,
    )
    val onSurfaces = listOf(
        "onBackground" to s.onBackground, "onSurface" to s.onSurface, "onSurfaceVariant" to s.onSurfaceVariant,
        "primary" to s.primary, "secondary" to s.secondary, "tertiary" to s.tertiary, "error" to s.error,
    )
    return onSurfaces.flatMap { (t, text) -> surfaces.map { (b, on) -> TextPair("$t on $b", text, on) } } + listOf(
        TextPair("onPrimary on primary", s.onPrimary, s.primary),
        TextPair("onPrimaryContainer on primaryContainer", s.onPrimaryContainer, s.primaryContainer),
        TextPair("onSecondary on secondary", s.onSecondary, s.secondary),
        TextPair("onSecondaryContainer on secondaryContainer", s.onSecondaryContainer, s.secondaryContainer),
        TextPair("onTertiary on tertiary", s.onTertiary, s.tertiary),
        TextPair("onTertiaryContainer on tertiaryContainer", s.onTertiaryContainer, s.tertiaryContainer),
        TextPair("onError on error", s.onError, s.error),
        TextPair("onErrorContainer on errorContainer", s.onErrorContainer, s.errorContainer),
        TextPair("inverseOnSurface on inverseSurface", s.inverseOnSurface, s.inverseSurface),
        TextPair("inversePrimary on inverseSurface", s.inversePrimary, s.inverseSurface),
    ) + listOf(
        Triple("Primary", s.primaryFixed, s.primaryFixedDim) to listOf("" to s.onPrimaryFixed, "Variant" to s.onPrimaryFixedVariant),
        Triple("Secondary", s.secondaryFixed, s.secondaryFixedDim) to listOf("" to s.onSecondaryFixed, "Variant" to s.onSecondaryFixedVariant),
        Triple("Tertiary", s.tertiaryFixed, s.tertiaryFixedDim) to listOf("" to s.onTertiaryFixed, "Variant" to s.onTertiaryFixedVariant),
    ).flatMap { (bgs, texts) ->
        val (role, fixed, dim) = bgs
        texts.flatMap { (variant, text) ->
            listOf(
                TextPair("on${role}Fixed$variant on ${role.lowercase()}Fixed", text, fixed),
                TextPair("on${role}Fixed$variant on ${role.lowercase()}FixedDim", text, dim),
            )
        }
    }
}

/** WCAG 2's contrast ratio. */
fun contrast(a: Color, b: Color): Double {
    val la = a.luminance().toDouble()
    val lb = b.luminance().toDouble()
    return (max(la, lb) + 0.05) / (min(la, lb) + 0.05)
}

/**
 * [c] with its tone moved toward white ([lighter]) or black, keeping its hue and as much of its
 * chroma as the gamut allows, by as little as reaches [ratio] against every one of [on]; null when
 * even the end of the scale does not.
 */
fun moved(c: Color, on: List<Color>, ratio: Double, lighter: Boolean): Color? {
    if (on.all { contrast(c, it) >= ratio }) return c
    val hct = Hct.fromInt(c.toArgb())
    var tone = hct.tone
    while (true) {
        tone = if (lighter) min(100.0, tone + 0.5) else max(0.0, tone - 0.5)
        val m = Color(Hct.from(hct.hue, hct.chroma, tone).toInt())
        if (on.all { contrast(m, it) >= ratio }) return m
        if (tone == 0.0 || tone == 100.0) return null
    }
}

private fun tone(c: Color) = Hct.fromInt(c.toArgb()).tone

/**
 * [text] and [on] moved apart until they reach [TEXT_CONTRAST]: the text first, toward the end it
 * already leans to; when even that end falls short, the background as well, the other way.
 */
private fun apart(text: Color, on: Color): Pair<Color, Color> {
    val up = tone(text) >= tone(on)
    moved(text, listOf(on), TEXT_CONTRAST, up)?.let { return it to on }
    val end = if (up) Color.White else Color.Black
    return end to moved(on, listOf(end), TEXT_CONTRAST, !up)!!
}

/**
 * [s] with every text pair of [textPairs] at [TEXT_CONTRAST] and the outline at [MARK_CONTRAST],
 * each colour moved in tone only and only as far as it must. Text on the surfaces moves away from
 * them first (lighter in [dark], darker in light); then each on-colour moves away from its
 * container, which moves too only when the text alone cannot get there, always away from the
 * surfaces, so the first step holds.
 */
fun tightened(s: ColorScheme, dark: Boolean): ColorScheme {
    val surfaces = surfacesOf(s)
    val end = if (dark) Color.White else Color.Black
    fun onSurfaces(c: Color) = moved(c, surfaces, TEXT_CONTRAST, dark) ?: end
    var primary = onSurfaces(s.primary)
    if (!dark && tone(primary) > LIGHT_PRIMARY_TONE) primary = Color(Hct.fromInt(primary.toArgb()).withTone(LIGHT_PRIMARY_TONE).toInt())
    val (onPrimary, primaryOk) = apart(s.onPrimary, primary)
    val (onSecondary, secondary) = apart(s.onSecondary, onSurfaces(s.secondary))
    val (onTertiary, tertiary) = apart(s.onTertiary, onSurfaces(s.tertiary))
    val (onError, error) = apart(s.onError, onSurfaces(s.error))
    val (onPrimaryContainer, primaryContainer) = apart(s.onPrimaryContainer, s.primaryContainer)
    val (onSecondaryContainer, secondaryContainer) = apart(s.onSecondaryContainer, s.secondaryContainer)
    val (onTertiaryContainer, tertiaryContainer) = apart(s.onTertiaryContainer, s.tertiaryContainer)
    val (onErrorContainer, errorContainer) = apart(s.onErrorContainer, s.errorContainer)
    val (inversePrimary, inverseSurface) = apart(s.inversePrimary, s.inverseSurface)
    val (inverseOnSurface, inverseSurfaceOk) = apart(s.inverseOnSurface, inverseSurface)
    // The inverse surface moved for its own text would only go further from the inverse primary.
    return s.copy(
        onBackground = moved(s.onBackground, surfaces, TEXT_CONTRAST, dark) ?: end,
        onSurface = onSurfaces(s.onSurface),
        onSurfaceVariant = onSurfaces(s.onSurfaceVariant),
        primary = primaryOk, onPrimary = onPrimary,
        secondary = secondary, onSecondary = onSecondary,
        tertiary = tertiary, onTertiary = onTertiary,
        error = error, onError = onError,
        primaryContainer = primaryContainer, onPrimaryContainer = onPrimaryContainer,
        secondaryContainer = secondaryContainer, onSecondaryContainer = onSecondaryContainer,
        tertiaryContainer = tertiaryContainer, onTertiaryContainer = onTertiaryContainer,
        errorContainer = errorContainer, onErrorContainer = onErrorContainer,
        inversePrimary = inversePrimary, inverseSurface = inverseSurfaceOk, inverseOnSurface = inverseOnSurface,
        // Both outlines are marks: outlineVariant is the boundary of an unselected chip, an assist
        // or suggestion chip and an outlined card, so it reaches 3:1 too, dividers with it.
        outline = moved(s.outline, surfaces, MARK_CONTRAST, dark) ?: end,
        outlineVariant = moved(s.outlineVariant, surfaces, MARK_CONTRAST, dark) ?: end,
        surfaceTint = primaryOk,
    ).let { t ->
        val p = fixedGroup(s.onPrimaryFixed, s.onPrimaryFixedVariant, s.primaryFixed, s.primaryFixedDim)
        val q = fixedGroup(s.onSecondaryFixed, s.onSecondaryFixedVariant, s.secondaryFixed, s.secondaryFixedDim)
        val r = fixedGroup(s.onTertiaryFixed, s.onTertiaryFixedVariant, s.tertiaryFixed, s.tertiaryFixedDim)
        t.copy(
            onPrimaryFixed = p.on, onPrimaryFixedVariant = p.onVariant, primaryFixed = p.fixed, primaryFixedDim = p.dim,
            onSecondaryFixed = q.on, onSecondaryFixedVariant = q.onVariant, secondaryFixed = q.fixed, secondaryFixedDim = q.dim,
            onTertiaryFixed = r.on, onTertiaryFixedVariant = r.onVariant, tertiaryFixed = r.fixed, tertiaryFixedDim = r.dim,
        )
    }
}

private data class FixedGroup(val on: Color, val onVariant: Color, val fixed: Color, val dim: Color)

/**
 * A fixed colour, its dim one and the two texts drawn on both, at [TEXT_CONTRAST]: the texts moved
 * away from the two first; when one cannot get there, the two move away from the end it leans to.
 */
private fun fixedGroup(on: Color, onVariant: Color, fixed: Color, dim: Color): FixedGroup {
    val lighter = tone(on) >= tone(fixed)
    val end = if (lighter) Color.White else Color.Black
    var f = fixed
    var d = dim
    fun text(c: Color) = moved(c, listOf(f, d), TEXT_CONTRAST, lighter)
    if (text(on) == null || text(onVariant) == null) {
        f = moved(f, listOf(end), TEXT_CONTRAST, !lighter)!!
        d = moved(d, listOf(end), TEXT_CONTRAST, !lighter)!!
    }
    return FixedGroup(text(on) ?: end, text(onVariant) ?: end, f, d)
}

/**
 * A label's dot in [s]: the label's one stored colour (R109) with its lightness moved, its hue kept,
 * until it reaches [MARK_CONTRAST] against everything a dot sits on (docs/m1-phone-app.md, labels),
 * so a colour picked in one mode never disappears in the other.
 */
fun labelDot(argb: Int, s: ColorScheme, dark: Boolean): Color =
    moved(Color(argb), dotBackgrounds(s), MARK_CONTRAST, dark) ?: if (dark) Color.White else Color.Black

/** What a label's dot sits on: the surfaces, and the selected chip's and the picker's current cell's fill. */
fun dotBackgrounds(s: ColorScheme): List<Color> = surfacesOf(s) + s.primaryContainer

/**
 * A chip that can be selected. A selected one carries a tick and weight 500 as well as the
 * primary-container fill, so it is never told apart by hue alone (owner, 2026-11-30); every chip
 * (the When sheet's choosers, the label picker, the filter bar) is this one. [dot] is the colour of the label it names.
 */
@Composable
fun SelectableChip(selected: Boolean, onClick: () -> Unit, label: String, modifier: Modifier = Modifier, dot: Long? = null) {
    val colors = MaterialTheme.colorScheme
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label, fontWeight = chipWeight(selected)) },
        leadingIcon = if (selected || dot != null) ({
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (selected) Sign(TICK)
                dot?.let { LabelDot(it, 8) }
            }
        }) else null,
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = colors.primaryContainer,
            selectedLabelColor = colors.onPrimaryContainer,
            selectedLeadingIconColor = colors.onPrimaryContainer,
        ),
        modifier = modifier,
    )
}

/** A chip label's weight: 500 when selected. */
fun chipWeight(selected: Boolean): FontWeight = if (selected) FontWeight.Medium else FontWeight.Normal

/** The tick a selected chip carries. */
const val TICK = "✓"

/** A sign only the eye reads, such as [TICK] or "▾": what it stands for is said by the control it is on, so a screen reader passes it over. */
@Composable
internal fun Sign(text: String, color: Color = Color.Unspecified, style: TextStyle = LocalTextStyle.current, modifier: Modifier = Modifier) =
    Text(text, modifier.clearAndSetSemantics { testTag = "sign:$text" }, color = color, style = style)

/**
 * The name of a field that is typed in, read with what it holds. Drawn last inside the field's own box, where it shows
 * nothing: a field's `contentDescription` would be read in place of the typed text
 * (support.google.com/accessibility/android/answer/6378120).
 */
@Composable
internal fun FieldName(name: String) = Box(Modifier.size(1.dp).semantics { text = AnnotatedString(name) })
