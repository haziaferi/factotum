package com.hazia.factotum.core.page

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class OutlineTest {

    @Test
    fun blocksComeOutDepthFirstInKeyOrderAndTiesGoById() {
        val blocks = listOf(OutlineBlock("b", null, "k"), OutlineBlock("a", null, "h"), OutlineBlock("a1", "a", "h"), OutlineBlock("c2", null, "k"))

        assertEquals(listOf("a" to 0, "a1" to 1, "b" to 0, "c2" to 0), outlineOf(blocks).map { it.id to it.depth })
    }

    @Test
    fun anOrphanIsARootAndACycleIsBrokenWithNothingLost() {
        val blocks = listOf(OutlineBlock("x", "y", "1"), OutlineBlock("y", "x", "2"), OutlineBlock("z", "gone", "3"), OutlineBlock("x1", "x", "1"))

        assertEquals(listOf("x" to 0, "x1" to 1, "y" to 0, "z" to 0), outlineOf(blocks).map { it.id to it.depth })
    }

    @Test
    fun thereIsAlwaysAKeyBetweenTwoNeighboursAndItSortsBetweenThem() {
        assertEquals("i", keyBetween(null, null))
        val random = Random(7)
        val keys = mutableListOf(keyBetween(null, null))
        repeat(2_000) {
            // Mostly at one spot, the case that ran a Double out of room after about fifty.
            val i = if (random.nextInt(4) == 0) random.nextInt(keys.size + 1) else minOf(1, keys.size)
            val key = keyBetween(keys.getOrNull(i - 1), keys.getOrNull(i))
            assertTrue(!key.endsWith('0'), key)
            keys.add(i, key)
        }
        assertEquals(keys.sorted(), keys)
        assertEquals(keys.size, keys.toSet().size)
        assertTrue(keys.maxOf { it.length } < 400, "a key grows about a digit per halving")
    }

    /** SPEC:R142: a page typed or pasted from top to bottom, and a list each new entry goes on top of, keep short keys. */
    @Test
    fun aThousandKeysAddedAtOneEndStayShortAndInOrder_SPEC_R142() {
        val last = generateSequence(keyBetween(null, null)) { keyBetween(it, null) }.take(1_000).toList()
        val first = generateSequence(keyBetween(null, null)) { keyBetween(null, it) }.take(1_000).toList()
        assertEquals(last.sorted(), last)
        assertEquals(first.sortedDescending(), first)
        for (keys in listOf(last, first)) {
            assertEquals(keys.size, keys.toSet().size)
            assertTrue(keys.none { it.endsWith('0') })
            assertTrue(keys.maxOf { it.length } <= 32, "${keys.maxOf { it.length }} digits")
        }
        // Between any two of them, and after or before a key made by halving, there is still room.
        for ((a, b) in last.zipWithNext()) assertTrue(keyBetween(a, b).let { a < it && it < b && !it.endsWith('0') }, "$a, $b")
        for (old in listOf("zzzzi", "zzzzzr", "a05", "00i", "0000001", "0z1")) {
            assertTrue(keyBetween(old, null) > old, old)
            assertTrue(keyBetween(null, old).let { it < old && !it.endsWith('0') }, old)
        }
    }
}
