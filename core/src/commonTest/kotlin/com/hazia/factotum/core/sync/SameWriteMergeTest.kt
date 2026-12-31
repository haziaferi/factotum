package com.hazia.factotum.core.sync

import kotlin.test.Test
import kotlin.test.assertEquals

/** SPEC:R41: one write, read whole and read as a device of an older version passed it on, without the fields it does not know. */
class SameWriteMergeTest {

    private fun line(stamp: Stamp, vararg values: Pair<String, Any?>) = Row("log", "x", mapOf("whole" to Group(stamp, mapOf(*values))))

    private fun merged(held: Row?, vararg lines: Row): Map<String, Any?> {
        val store = MemoryStore()
        if (held != null) store.put(held)
        Merger(HybridClock("C", { 0 }), emptySet()).import(store, lines.toList(), emptyMap())
        return store.rows.getValue("x").groups.getValue("whole").values
    }

    @Test
    fun aFieldDroppedOnTheWayIsFilledInFromTheSameWrite_SPEC_R41() {
        val s = Stamp(5, "A")
        val whole = line(s, "at" to "08:00", "habit" to "pill")
        val filled = mapOf("at" to "08:00", "habit" to "pill")
        // The table gives every field it has, an empty one as null.
        assertEquals(filled, merged(line(s, "at" to "08:00", "habit" to null), whole))
        assertEquals(filled, merged(whole, line(s, "at" to "08:00")), "the short line took a field away")
        // Both in one read, whichever comes first.
        assertEquals(filled, merged(null, line(s, "at" to "08:00"), whole))
        assertEquals(filled, merged(null, whole, line(s, "at" to "08:00")))
        // Another write fills nothing in, a field this device does not know is left, and one it holds stays.
        assertEquals(mapOf("at" to "09:00", "habit" to null), merged(line(Stamp(6, "B"), "at" to "09:00", "habit" to null), whole))
        assertEquals(mapOf<String, Any?>("at" to "08:00"), merged(line(s, "at" to "08:00"), whole))
        assertEquals(mapOf<String, Any?>("at" to "08:00"), merged(line(s, "at" to "08:00"), line(s, "at" to "09:00")))
        // The app's own stamp is one that two devices can each write.
        val own = Stamp(5, "A~")
        assertEquals(mapOf("at" to "08:00", "habit" to null), merged(line(own, "at" to "08:00", "habit" to null), line(own, "at" to "08:00", "habit" to "pill")))
    }
}
