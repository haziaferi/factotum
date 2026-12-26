package com.hazia.factotum.core.page

/** A block as the outline reads it: its place among its siblings, by [sortKey] and then [id]. */
data class OutlineBlock(val id: String, val parentId: String?, val sortKey: String)

/** One block in drawing order, with how deep it is indented. */
data class OutlineEntry(val id: String, val depth: Int)

/**
 * A page's blocks in the order they are drawn: each block, then its subtree, depth first, siblings
 * by sort key and then id (so two devices' blocks placed at one key keep one order). Every block
 * comes out (Tendril's `outlineOf`): a child whose parent is not on the page is a root, and a
 * parent cycle, which only a merge can make, is broken where the walk would repeat.
 */
fun outlineOf(blocks: List<OutlineBlock>): List<OutlineEntry> {
    val byId = blocks.associateBy { it.id }
    val sorted = blocks.sortedWith(compareBy({ it.sortKey }, { it.id }))

    // A root has no parent here, or is on a cycle: following its parents comes back to it. A block
    // hanging off a cycle is not on it, and is drawn beneath it. (Tendril's check made it a root too.)
    fun isRoot(block: OutlineBlock): Boolean {
        var current = block.parentId?.let(byId::get) ?: return true
        val seen = mutableSetOf<String>()
        while (true) {
            if (current.id == block.id) return true
            if (!seen.add(current.id)) return false
            current = current.parentId?.let(byId::get) ?: return false
        }
    }

    val children = LinkedHashMap<String, MutableList<OutlineBlock>>()
    val roots = mutableListOf<OutlineBlock>()
    for (block in sorted) {
        if (isRoot(block)) roots += block else children.getOrPut(requireNotNull(block.parentId)) { mutableListOf() } += block
    }
    val out = mutableListOf<OutlineEntry>()
    val emitted = mutableSetOf<String>()
    fun walk(block: OutlineBlock, depth: Int) {
        if (!emitted.add(block.id)) return
        out += OutlineEntry(block.id, depth)
        children[block.id]?.forEach { walk(it, depth + 1) }
    }
    roots.forEach { walk(it, 0) }
    return out
}

private const val DIGITS = "0123456789abcdefghijklmnopqrstuvwxyz"

/**
 * A sort key between two neighbours, [before] and [after] (either null at an end), as text that
 * sorts character by character (ADR 12's fractional order, after Greenspan's fractional indexing).
 * There is always room: a key grows a digit where its neighbours are adjacent, so placing a block
 * never re-keys its siblings, and so never writes over a move or a deletion made on another device.
 * At either end the key steps by one digit, so a list only ever added to grows its keys by a digit
 * in 35, not by one in five. No key ends in `0`, which is what keeps a key between any two.
 */
fun keyBetween(before: String?, after: String?): String {
    require(after == null || (before ?: "") < after) { "keys out of order: $before, $after" }
    return when {
        before.isNullOrEmpty() && after == null -> DIGITS[DIGITS.length / 2].toString()
        after == null -> above(before!!)
        before.isNullOrEmpty() -> below(after)
        else -> midpoint(before, after)
    }
}

/** A key after [key] and any other: its first digit that can go up does, by one; a key all `z` grows a digit. */
private fun above(key: String): String {
    val n = key.indexOfFirst { it != DIGITS.last() }
    return if (n < 0) key + DIGITS[1] else key.substring(0, n) + DIGITS[DIGITS.indexOf(key[n]) + 1]
}

/** A key before [key] and after nothing: the digits past its first that is not `0` go, or that one goes down by one; a `1` becomes `0z`. */
private fun below(key: String): String {
    val n = key.indexOfFirst { it != DIGITS.first() }
    val digit = DIGITS.indexOf(key[n])
    return when {
        key.length > n + 1 -> key.substring(0, n + 1)
        digit > 1 -> key.substring(0, n) + DIGITS[digit - 1]
        else -> key.substring(0, n) + DIGITS.first() + DIGITS.last()
    }
}

private fun midpoint(a: String, b: String?): String {
    if (b != null) {
        // A shared beginning is kept, and the rest is placed between.
        var n = 0
        while ((a.getOrNull(n) ?: '0') == b[n]) n++
        if (n > 0) return b.substring(0, n) + midpoint(a.substring(minOf(n, a.length)), b.substring(n))
    }
    val low = if (a.isEmpty()) 0 else DIGITS.indexOf(a[0])
    val high = if (b == null) DIGITS.length else DIGITS.indexOf(b[0])
    if (high - low > 1) return DIGITS[(low + high + 1) / 2].toString()
    // Adjacent first digits: a longer b leaves its first digit free; otherwise go a digit deeper after a.
    if (b != null && b.length > 1) return b.substring(0, 1)
    return DIGITS[low] + midpoint(if (a.isEmpty()) "" else a.substring(1), null)
}

/**
 * A key after the sibling [after] (first when null, or last when [last]) among (id, key) pairs in
 * their order: a key between it and the next sibling whose key is greater, so siblings two devices
 * placed at one key, read in id order, stay together.
 */
fun keyAfter(siblings: List<Pair<String, String>>, after: String?, last: Boolean = false): String {
    val ordered = siblings.sortedWith(compareBy({ it.second }, { it.first }))
    if (last) return keyBetween(ordered.lastOrNull()?.second, null)
    val before = after?.let { a -> requireNotNull(ordered.firstOrNull { it.first == a }) { "no $a here" }.second }
    return keyBetween(before, ordered.firstOrNull { before == null || it.second > before }?.second)
}
