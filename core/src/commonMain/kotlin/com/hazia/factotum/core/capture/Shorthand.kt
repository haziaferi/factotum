package com.hazia.factotum.core.capture

/** The kinds a capture line can name by its first token (decision 17, T1.3 v4). */
enum class CaptureKind(val shorthand: String) {
    TASK("td"), EVENT("ev"), REMINDER("rm"), LOG("lg"), JOURNAL("j"), TIMER("t"), CHECK_IN("ck"), LEDGER("ld"),
}

/** A field marker and the value after it, at [range] in the line (the marker included). */
data class Marker(val mark: Char, val value: String, val range: IntRange)

/** What the shorthand rules read from a line: its kind, at [kindRange], and its field markers in line order. */
data class Shorthand(val kind: CaptureKind?, val kindRange: IntRange?, val markers: List<Marker>)

private val KINDS = CaptureKind.entries.associateBy { it.shorthand }

private const val DURATION = """\d+[mhd](?:\d+m)?"""
/** A letter, then letters, their accents, digits, `_` and `-`: named, as `\w` is every letter on Android and ASCII alone on Windows. */
private const val NAME = """\p{L}[\p{L}\p{M}\p{N}_-]*"""

private val VALUES: Map<Char, Regex> = mapOf(
    '#' to NAME,
    '@' to NAME,
    '^' to NAME,
    '~' to "$DURATION\\b",
    '!' to "(?:$DURATION|\\d{1,2}:\\d{2})\\b",
    '*' to "(?:daily|weekly|monthly|yearly|weekdays|every)\\b",
).mapValues { (mark, value) -> Regex("""(?:(?<=\s)|^)${Regex.escape(mark.toString())}($value)""") }

/**
 * Reads [line] by the shorthand rules (SPEC:R247, `tools/screens/shorthand_rules.py`): a kind counts only as
 * the whole first token, in any case, followed by a space and more text; a marker counts only at a token's
 * start, and only when its value parses.
 */
fun readShorthand(line: String): Shorthand {
    val first = Regex("""^(\S+)\s+\S""").find(line)?.groups?.get(1)
    val kind = first?.let { KINDS[it.value.lowercase()] }
    val markers = VALUES.flatMap { (mark, pattern) ->
        pattern.findAll(line).map { Marker(mark, it.groupValues[1], it.range) }
    }.sortedBy { it.range.first }
    return Shorthand(kind, if (kind != null) first.range else null, markers)
}
