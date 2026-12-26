package com.hazia.factotum.core.label

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

class LabelsTest {

    @Test
    fun namesCompareIgnoringCaseAndOuterSpaces() {
        assertEquals(nameKey("Health"), nameKey("  HEALTH "))
        assertEquals(nameKey("Ärger"), nameKey("ärger"))
        assertNotEquals(nameKey("Health"), nameKey("Healthy"))
    }

    @Test
    fun aNewLabelTakesTheFirstOfTheEightNoneWearsOrTheOneWornLeast_SPEC_R109() {
        val eight = GUIDED_SWATCHES.map { it.argb }
        assertEquals(eight[0], nextColour(emptyList()))
        assertEquals(eight[1], nextColour(listOf(eight[0], eight[2], eight[2])), "a gap in their order is filled first")
        assertEquals(eight[0], nextColour(listOf(0xFF123456)), "a custom colour is none of the eight")
        assertEquals(eight[0], nextColour(eight))
        assertEquals(eight[3], nextColour(eight + eight - eight[3] - eight[5]), "of two worn least, the first in their order")
    }
}
