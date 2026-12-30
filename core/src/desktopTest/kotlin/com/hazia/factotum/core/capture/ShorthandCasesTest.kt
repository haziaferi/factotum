package com.hazia.factotum.core.capture

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals

/** Decision 17's shorthand cases and names with accents (`docs/screens/t1/shorthand-cases.jsonl`), the parser's acceptance test (SPEC:R247). */
class ShorthandCasesTest {

    private val cases = File("../docs/screens/t1/shorthand-cases.jsonl").readLines().filter { it.isNotBlank() }

    private fun field(json: String, name: String): String? =
        Regex(""""$name":\s*(null|"((?:[^"\\]|\\.)*)")""").find(json)!!.groups[2]?.value

    private fun markers(json: String): List<Pair<Char, String>> =
        Regex("""\["(.)",\s*"([^"]*)"]""").findAll(json.substringAfter("\"markers\"")).map { it.groupValues[1][0] to it.groupValues[2] }.toList()

    @Test
    fun everyCaseReadsAsDecision17Says() {
        assertEquals(51, cases.size)
        val wrong = cases.mapNotNull { json ->
            val line = field(json, "line")!!.replace("\\\"", "\"")
            val want = field(json, "kind") to markers(json).sortedWith(compareBy({ it.first }, { it.second }))
            val read = readShorthand(line)
            val got = read.kind?.name?.lowercase()?.replace('_', '-') to read.markers.map { it.mark to it.value }.sortedWith(compareBy({ it.first }, { it.second }))
            if (got != want) "$line: want $want, got $got" else null
        }
        assertEquals(emptyList(), wrong)
    }
}
