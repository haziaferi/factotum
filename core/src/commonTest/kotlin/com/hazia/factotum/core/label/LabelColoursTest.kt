package com.hazia.factotum.core.label

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** SPEC:R252: the guided colours and the "close to" line, as `docs/screens/m1/colour_cvd.py` measures them. */
class LabelColoursTest {

    private fun near(expected: Double, actual: Double, by: Double) = assertTrue(abs(expected - actual) <= by, "expected $expected, was $actual")

    @Test
    fun ciede2000MatchesSharmasReferencePairs() {
        // Sharma, Wu and Dalal (2005), pairs 1, 7 and 17.
        near(2.0425, deltaE2000(doubleArrayOf(50.0, 2.6772, -79.7751), doubleArrayOf(50.0, 0.0, -82.7485)), 1e-4)
        near(2.3669, deltaE2000(doubleArrayOf(50.0, 0.0, 0.0), doubleArrayOf(50.0, -1.0, 2.0)), 1e-4)
        near(27.1492, deltaE2000(doubleArrayOf(50.0, 2.5, 0.0), doubleArrayOf(73.0, 25.0, -18.0)), 1e-4)
    }

    @Test
    fun theColourBlindViewsMatchThePalettesScript() {
        assertEquals("#C1AE51", seen(Vision.PROTAN, 0xFFFFA659))
        assertEquals("#D6C25A", seen(Vision.DEUTAN, 0xFFFFA659))
        assertEquals("#FF9395", seen(Vision.TRITAN, 0xFFFFA659))
        assertEquals("#FFA659", seen(Vision.NORMAL, 0xFFFFA659))
    }

    private fun seen(v: Vision, argb: Long): String {
        val c = v.seen(argb.toInt())
        return hex(c.fold(0xFF) { acc, x -> (acc shl 8) or kotlin.math.round(x.coerceIn(0.0, 1.0) * 255).toInt() })
    }

    @Test
    fun theEightGuidedColoursAreTheOwners() {
        assertEquals(
            listOf("Navy", "Orange", "Sky", "Brown", "Lilac", "Grey", "Sage", "Rust"),
            GUIDED_SWATCHES.map { it.name },
        )
        assertEquals(8, GUIDED_SWATCHES.map { it.argb }.distinct().size)
    }

    private val asStored: (Int) -> Int = { it }

    @Test
    fun aColourCloseOnlyForColourBlindEyesNamesTheLabelAndTheVision() {
        // The draft's Red and Orange: 13.7 apart for normal vision, 7.7 for protan, 2.7 for deutan.
        val close = closeLabels(0xFFC62828.toInt(), listOf("Home" to 0xFFB34700.toInt()), listOf(asStored))
        assertEquals(listOf("Home" to Vision.PROTAN), close)
    }

    @Test
    fun aColourCloseForEveryoneSaysSoFirst() {
        val close = closeLabels(0xFF2E7D32.toInt(), listOf("Health" to 0xFF2F7E33.toInt()), listOf(asStored))
        assertEquals(listOf("Health" to Vision.NORMAL), close)
    }

    @Test
    fun coloursApartInEveryVisionAreCloseToNothing() {
        assertTrue(closeLabels(0xFF212F82.toInt(), listOf("Home" to 0xFF54301F.toInt(), "Work" to 0xFFFFA659.toInt()), listOf(asStored)).isEmpty())
    }

    @Test
    fun aColourCloseOnlyAsOneModeDrawsItIsStillNamed() {
        // Apart as stored; the other mode draws both lighter, onto the same grey.
        val grey = 0xFF808080.toInt()
        val otherMode: (Int) -> Int = { grey }
        val close = closeLabels(0xFF212F82.toInt(), listOf("Home" to 0xFFFFA659.toInt()), listOf(asStored, otherMode))
        assertEquals(listOf("Home" to Vision.NORMAL), close)
    }
}
