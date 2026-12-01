package com.hazia.factotum.ui

import android.app.Application
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import com.materialkolor.dynamiccolor.DynamicScheme
import com.materialkolor.hct.Hct
import com.materialkolor.scheme.SchemeContent
import com.materialkolor.scheme.SchemeExpressive
import com.materialkolor.scheme.SchemeFidelity
import com.materialkolor.scheme.SchemeFruitSalad
import com.materialkolor.scheme.SchemeMonochrome
import com.materialkolor.scheme.SchemeNeutral
import com.materialkolor.scheme.SchemeRainbow
import com.materialkolor.scheme.SchemeTonalSpot
import com.materialkolor.scheme.SchemeVibrant
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The theme's contrast, measured with a WCAG formula of the test's own over every text pair, for
 * wallpapers the test stands in for: many seeds, every Material scheme style Android offers, each
 * contrast level, light, dark and OLED.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class ThemeTest {
    @get:Rule val compose = createComposeRule()

    private val seeds = listOf(
        SEED, 0xFFFF0000, 0xFFFFFF00, 0xFF00FF00, 0xFF00FFFF, 0xFF0000FF, 0xFFFF00FF, 0xFFFFA500,
        0xFF8B4513, 0xFF808080, 0xFF000000, 0xFFFFFFFF, 0xFF2E7D32, 0xFFB0BEC5, 0xFFF8BBD0,
    ).map { it.toInt() }

    private val styles: List<Pair<String, (Hct, Boolean) -> DynamicScheme>> = listOf(
        "tonal spot" to { h, d -> SchemeTonalSpot(h, d, 0.0) },
        "tonal spot, low contrast" to { h, d -> SchemeTonalSpot(h, d, -1.0) },
        "tonal spot, medium contrast" to { h, d -> SchemeTonalSpot(h, d, 0.5) },
        "tonal spot, high contrast" to { h, d -> SchemeTonalSpot(h, d, 1.0) },
        "vibrant" to { h, d -> SchemeVibrant(h, d, 0.0) },
        "expressive" to { h, d -> SchemeExpressive(h, d, 0.0) },
        "fidelity" to { h, d -> SchemeFidelity(h, d, 0.0) },
        "content" to { h, d -> SchemeContent(h, d, 0.0) },
        "neutral" to { h, d -> SchemeNeutral(h, d, 0.0) },
        "monochrome" to { h, d -> SchemeMonochrome(h, d, 0.0) },
        "rainbow" to { h, d -> SchemeRainbow(h, d, 0.0) },
        "fruit salad" to { h, d -> SchemeFruitSalad(h, d, 0.0) },
    )

    /** Every input scheme: (name, scheme as given, dark). */
    private fun inputs(): List<Triple<String, ColorScheme, Boolean>> =
        seeds.flatMap { seed ->
            styles.flatMap { (style, make) ->
                listOf(false, true).flatMap { dark ->
                    val s = seedScheme(seed, dark, make)
                    val name = "%08X %s %s".format(seed, style, if (dark) "dark" else "light")
                    if (dark) listOf(Triple(name, s, true), Triple("$name OLED", oledOf(s), true)) else listOf(Triple(name, s, false))
                }
            }
        } + listOf(
            Triple("Compose baseline light", lightColorScheme(), false),
            Triple("Compose baseline dark", darkColorScheme(), true),
            Triple("Compose baseline OLED", oledOf(darkColorScheme()), true),
        )

    /** WCAG 2.x relative luminance, written apart from the theme's own. */
    private fun luminance(c: Color): Double {
        val argb = c.toArgb()
        fun channel(shift: Int): Double {
            val v = ((argb shr shift) and 0xFF) / 255.0
            return if (v <= 0.04045) v / 12.92 else ((v + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * channel(16) + 0.7152 * channel(8) + 0.0722 * channel(0)
    }

    private fun ratio(a: Color, b: Color): Double {
        val la = luminance(a)
        val lb = luminance(b)
        return (max(la, lb) + 0.05) / (min(la, lb) + 0.05)
    }

    private fun hct(c: Color) = Hct.fromInt(c.toArgb())

    private fun hueDistance(a: Double, b: Double) = abs(a - b).let { min(it, 360 - it) }

    /** Every text pair of every tightened scheme reaches 7:1. */
    @Test
    fun everyTextPairReachesSevenToOne() {
        val untightened = inputs().count { (_, s, _) -> textPairs(s).any { ratio(it.text, it.on) < 7.0 } }
        assertTrue(untightened > inputs().size / 2, "the schemes as given should mostly fall short, or this checks nothing: $untightened")
        val failures = inputs().flatMap { (name, s, dark) ->
            textPairs(tightened(s, dark)).filter { ratio(it.text, it.on) < 7.0 }
                .map { "$name: ${it.name} %.2f".format(ratio(it.text, it.on)) }
        }
        assertTrue(failures.isEmpty(), "${failures.size} pairs below 7:1, e.g.\n" + failures.take(20).joinToString("\n"))
    }

    /** [ColorScheme]'s roles as Compose has them, read from the class, so a role added later shows up here. */
    private val roles: List<String> = ColorScheme::class.java.methods.map { it.name }
        .filter { it.startsWith("get") && it.contains("-") }.map { it.removePrefix("get").substringBefore('-').replaceFirstChar(Char::lowercase) }

    /**
     * Every text role Compose's scheme has is checked: each on-colour against its own colour (a fixed
     * one against the fixed and the dim), text against every surface role, and the inverse pairs.
     * The roles come from ColorScheme itself, not from the theme's list.
     */
    @Test
    fun theCheckedPairsCoverEveryTextRole() {
        val names = textPairs(lightColorScheme()).map { it.name }.toSet()
        assertTrue(roles.size >= 45, "roles read: $roles")
        val surfaces = roles.filter { (it.startsWith("surface") && it != "surfaceTint") || it == "background" }
        assertEquals(surfacesOf(lightColorScheme()).size, surfaces.size, "a surface role the theme does not know: $surfaces")
        for (text in listOf("onBackground", "onSurface", "onSurfaceVariant", "primary", "secondary", "tertiary", "error")) {
            for (on in surfaces) assertTrue("$text on $on" in names, "$text on $on")
        }
        for (on in roles.filter { it.startsWith("on") && it !in setOf("onBackground", "onSurface", "onSurfaceVariant") }) {
            // onPrimary on primary, onPrimaryContainer on primaryContainer, onPrimaryFixedVariant on primaryFixed.
            val base = on.removePrefix("on").removeSuffix("Variant").replaceFirstChar(Char::lowercase)
            assertTrue("$on on $base" in names, "$on on $base")
        }
        assertTrue("inverseOnSurface on inverseSurface" in names)
        assertTrue("inversePrimary on inverseSurface" in names)
    }

    /** Both outlines, drawn as marks and as chips' and cards' boundaries, reach 3:1 against every surface. */
    @Test
    fun bothOutlinesReachThreeToOne() {
        val failures = inputs().flatMap { (name, s, dark) ->
            val t = tightened(s, dark)
            listOf("outline" to t.outline, "outlineVariant" to t.outlineVariant).flatMap { (role, c) ->
                surfacesOf(t).filter { ratio(c, it) < 3.0 }.map { "$name: $role %.2f".format(ratio(c, it)) }
            }
        }
        assertTrue(failures.isEmpty(), failures.take(20).joinToString("\n"))
    }

    /** On Android 11 the scheme is the seed's, tightened. */
    @Test
    @Config(sdk = [30])
    fun onAndroid11TheSchemeIsTheSeeds() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        for (dark in listOf(false, true)) {
            assertEquals(tightened(seedScheme(SEED, dark), dark).toString(), schemeFor(context, dark, oled = false).toString(), "dark=$dark")
        }
    }

    /** A selected chip's label is weight 500, an unselected one's normal. */
    @Test
    fun aSelectedChipsLabelIsWeight500() {
        assertEquals(500, chipWeight(true).weight)
        assertEquals(400, chipWeight(false).weight)
    }

    /**
     * Only tone moves: the surfaces stay as given, a colour already far enough stays as it is, and a
     * moved colour keeps its hue, so the wallpaper's scheme still reads as the wallpaper's.
     */
    @Test
    fun onlyToneMovesAndOnlyAsFarAsItMust() {
        for ((name, s, dark) in inputs()) {
            val t = tightened(s, dark)
            assertEquals(surfacesOf(s), surfacesOf(t), name)
            // ColorScheme has no equals of its own, so it is compared by its roles' listing.
            assertEquals(t.toString(), tightened(t, dark).toString(), "$name: tightening twice changes it again")
            for ((role, before, after) in listOf(
                Triple("onSurface", s.onSurface, t.onSurface),
                Triple("primary", s.primary, t.primary),
                Triple("onPrimaryContainer", s.onPrimaryContainer, t.onPrimaryContainer),
                Triple("error", s.error, t.error),
            )) {
                val b = hct(before)
                val a = hct(after)
                // Hue is only defined with some chroma, and near black or white the gamut takes it away.
                if (b.chroma >= 16 && a.chroma >= 8 && a.tone in 5.0..95.0) {
                    assertTrue(hueDistance(b.hue, a.hue) < 8, "$name: $role hue %.1f -> %.1f".format(b.hue, a.hue))
                }
            }
        }
    }

    /** Light primary sits at tone 30 at most (owner, 2026-11-30), so the baseline's primary reads as the mockups'. */
    @Test
    fun lightPrimaryIsAtMostToneThirty() {
        for ((name, s, dark) in inputs().filter { !it.third }) {
            assertTrue(hct(tightened(s, dark).primary).tone <= 30.5, name)
        }
        // The mockups' primary, #4F378B, is the baseline's tone 30; the seed's is that hue, and darker
        // only where the darkest container asks it to be for 7:1.
        val primary = hct(tightened(seedScheme(SEED, false), false).primary)
        val mockup = hct(Color(0xFF4F378B))
        assertTrue(primary.tone in 25.0..30.5 && hueDistance(primary.hue, mockup.hue) < 5, "%.1f %.1f".format(primary.tone, primary.hue))
    }

    /** OLED's background and surface are black, and its text still reaches 7:1 on them. */
    @Test
    fun oledIsBlack() {
        val t = tightened(oledOf(seedScheme(SEED, true)), true)
        assertEquals(Color.Black, t.background)
        assertEquals(Color.Black, t.surface)
        assertTrue(ratio(t.onSurfaceVariant, Color.Black) >= 7.0)
    }

    /** A label's one colour, shown in either mode, reaches 3:1 against every surface there and keeps its hue. */
    @Test
    fun aLabelDotReachesThreeToOneInBothModes() {
        val labels = listOf(0xFFFFEB3B, 0xFFFFF59D, 0xFF212121, 0xFF0D47A1, 0xFFE0E0E0, 0xFF4CAF50, 0xFFFF80AB, 0xFF795548, 0xFFFFFFFF, 0xFF000000).map { it.toInt() }
        for (dark in listOf(false, true)) {
            for (seed in seeds) {
                val s = tightened(seedScheme(seed, dark), dark)
                for (label in labels) {
                    val dot = labelDot(label, s, dark)
                    for (surface in surfacesOf(s) + s.primaryContainer) { // the selected chip's and the picker's fill too
                        assertTrue(ratio(dot, surface) >= 3.0, "%08X on %08X, dark=$dark: %.2f".format(label, surface.toArgb(), ratio(dot, surface)))
                    }
                    val b = hct(Color(label))
                    val a = hct(dot)
                    if (b.chroma >= 16 && a.chroma >= 8) assertTrue(hueDistance(b.hue, a.hue) < 8, "%08X hue".format(label))
                }
            }
        }
        // A colour already clear of the surfaces is shown as stored.
        val light = tightened(seedScheme(SEED, false), false)
        assertEquals(Color(0xFF0D47A1), labelDot(0xFF0D47A1.toInt(), light, false))
    }

    /** On Android 12 and later the scheme is the wallpaper's, tightened. */
    @Test
    fun theAppSchemeIsTightened() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        for (dark in listOf(false, true)) {
            for (oled in listOf(false, true)) {
                val s = schemeFor(context, dark, oled)
                assertTrue(textPairs(s).all { ratio(it.text, it.on) >= 7.0 }, "dark=$dark oled=$oled")
                assertEquals(dark && oled, s.background == Color.Black)
            }
        }
    }

    /** A selected chip carries a tick, never colour alone; an unselected one does not. */
    @Test
    fun aSelectedChipCarriesATick() {
        compose.setContent {
            FactotumTheme {
                androidx.compose.foundation.layout.Column {
                    SelectableChip(selected = true, onClick = {}, label = "Daily")
                    SelectableChip(selected = false, onClick = {}, label = "Weekly")
                }
            }
        }
        compose.onNodeWithText(TICK, useUnmergedTree = true).assertExists()
        assertEquals(1, compose.onAllNodesWithTextCount(TICK))
    }

    private fun androidx.compose.ui.test.junit4.ComposeContentTestRule.onAllNodesWithTextCount(text: String) =
        onAllNodes(androidx.compose.ui.test.hasText(text), useUnmergedTree = true).fetchSemanticsNodes().size
}
