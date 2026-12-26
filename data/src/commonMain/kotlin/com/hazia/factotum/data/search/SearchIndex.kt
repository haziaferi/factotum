package com.hazia.factotum.data.search

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Fts4
import androidx.room.FtsOptions
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.execSQL

/**
 * The search index (ADR 10): one FTS4 table of text, folded by `unicode61` (case and accents),
 * and beside it the key of what each entry came from. Both are this device's alone, kept by
 * triggers on the synced tables and rebuilt from them when their counts disagree or those triggers
 * were not this version's: nothing here syncs.
 */
@Fts4(tokenizer = FtsOptions.TOKENIZER_UNICODE61, tokenizerArgs = ["remove_diacritics=2"])
@Entity(tableName = "search_fts")
internal data class SearchTextEntity(
    @PrimaryKey @ColumnInfo(name = "rowid") val doc: Long,
    val text: String,
)

/**
 * What an index entry stands for: its [kind] and the id of the row ([rowKey]). An entry's FTS
 * document id is this row's [doc], so a trigger removes it by key, not by scanning the index.
 */
@Entity(tableName = "search_key", indices = [Index("kind", "row_key", unique = true)])
internal data class SearchKeyEntity(
    @PrimaryKey(autoGenerate = true) val doc: Long,
    val kind: String,
    @ColumnInfo(name = "row_key") val rowKey: String,
)

/** The kinds the index holds; a page's title is a name, a block's text is found inside a page. */
internal enum class SearchKind(val isName: Boolean) {
    ITEM(true), NOTES(false), TRACKER(true), READING(false), SPAN(false), PAGE(true), BLOCK(false), CARD(false), CELL(false), CHECKLIST(true), CHECKLIST_ITEM(false)
}

/**
 * One text the index reads: its [table], its text, and when a row belongs in the index ([live]), both
 * over a row named `$` (NEW or OLD in a trigger, the table in a rebuild). [watched] are the columns
 * whose change re-indexes a row, and [name] is what its triggers are called by.
 */
private class Source(val kind: SearchKind, val table: String, val text: String, val live: String, val watched: List<String>, val name: String = table)

/** A page's title, and a journal day's date after it, renamed or not (owner, 2026-12-26, SPEC:R125): the date is the day's id past "journal:". */
private const val PAGE_TEXT = "TRIM($.title || CASE WHEN $.id GLOB 'journal:????-??-??' THEN ' ' || substr($.id, 9) ELSE '' END)"

/** How many merges on an option is followed: a trigger takes no recursive query, and three devices that each made one name leave two. */
private const val MERGES = 3

/**
 * A cell's text as the cell shows it: what is typed in it, or, where its column was a Select before,
 * its option's name, for one merged into another that of the one left, and nothing for one in the Trash.
 */
private val CELL_TEXT = "COALESCE((SELECT COALESCE(" + (0..MERGES).joinToString { "CASE WHEN o$it.deleted_at IS NULL THEN o$it.name END" } + ", '') FROM property_option o0 " +
    (1..MERGES).joinToString(" ") { "LEFT JOIN property_option o$it ON o$it.id = o${it - 1}.merged_into" } + " WHERE o0.id = $.value), $.value, '')"

/** The types of column whose cells are text (SPEC:R125). */
private const val TEXT_TYPES = "('TEXT', 'URL', 'EMAIL', 'PHONE')"

/*
 * SPEC:R125's sources. A deleted row and a blank text leave the index (archiving was dropped, owner
 * 2026-10-09). Whether what a hit belongs to is itself deleted is read when searching.
 */
private val SOURCES = listOf(
    Source(SearchKind.ITEM, "item", "$.title", "$.deleted_at IS NULL AND TRIM($.title) <> ''", listOf("title", "deleted_at")),
    Source(SearchKind.NOTES, "item", "$.notes", "$.deleted_at IS NULL AND TRIM(COALESCE($.notes, '')) <> ''", listOf("notes", "deleted_at"), name = "item_notes"),
    Source(SearchKind.TRACKER, "tracker", "$.name", "$.deleted_at IS NULL AND TRIM($.name) <> ''", listOf("name", "deleted_at")),
    Source(
        SearchKind.READING, "tracker_reading", "TRIM(COALESCE($.label, '') || ' ' || COALESCE($.note, ''))",
        "$.deleted_at IS NULL AND TRIM(COALESCE($.label, '') || ' ' || COALESCE($.note, '')) <> ''", listOf("label", "note", "deleted_at"),
    ),
    Source(SearchKind.SPAN, "time_span", "$.comment", "$.deleted_at IS NULL AND TRIM(COALESCE($.comment, '')) <> ''", listOf("comment", "deleted_at")),
    Source(SearchKind.PAGE, "page", PAGE_TEXT, "$.deleted_at IS NULL AND $.is_template IS NOT 1 AND $PAGE_TEXT <> ''", listOf("title", "deleted_at")),
    Source(SearchKind.BLOCK, "block", "$.content", "$.deleted_at IS NULL AND TRIM($.content) <> ''", listOf("content", "deleted_at")),
    Source(SearchKind.CARD, "canvas_node", "$.text", "$.deleted_at IS NULL AND TRIM($.text) <> ''", listOf("text", "deleted_at")),
    // Whether a cell is a text one is its column's to say, which [COLUMN_TRIGGERS] follow.
    Source(
        SearchKind.CELL, "property_value", CELL_TEXT,
        "TRIM($CELL_TEXT) <> '' AND (SELECT p.type FROM property p WHERE p.id = $.property_id) IN $TEXT_TYPES", listOf("value"),
    ),
    // Checklists: names first, then the items' text (owner, 2026-10-03, decision 14).
    Source(SearchKind.CHECKLIST, "checklist", "$.name", "$.deleted_at IS NULL AND TRIM($.name) <> ''", listOf("name", "deleted_at")),
    Source(SearchKind.CHECKLIST_ITEM, "checklist_item", "$.text", "$.deleted_at IS NULL AND TRIM($.text) <> ''", listOf("text", "deleted_at")),
)

private fun Source.over(row: String, sql: String) = sql.replace("$", row)

private fun Source.remove(row: String) =
    "DELETE FROM search_fts WHERE docid = (SELECT doc FROM search_key WHERE kind = '${kind.name}' AND row_key = $row.id); " +
        "DELETE FROM search_key WHERE kind = '${kind.name}' AND row_key = $row.id;"

private fun Source.add() =
    "INSERT INTO search_key(kind, row_key) SELECT '${kind.name}', NEW.id WHERE ${over("NEW", live)}; " +
        "INSERT INTO search_fts(docid, text) SELECT last_insert_rowid(), ${over("NEW", text)} WHERE ${over("NEW", live)};"

/** Indexes every cell of the column whose id is [column] again. */
private fun cellsAgain(column: String): String = SOURCES.single { it.kind == SearchKind.CELL }.let { s ->
    val cells = "SELECT id FROM ${s.table} WHERE property_id = $column"
    "DELETE FROM search_fts WHERE docid IN (SELECT doc FROM search_key WHERE kind = '${s.kind.name}' AND row_key IN ($cells)); " +
        "DELETE FROM search_key WHERE kind = '${s.kind.name}' AND row_key IN ($cells); " +
        "INSERT INTO search_key(kind, row_key) SELECT '${s.kind.name}', c.id FROM ${s.table} c WHERE c.property_id = $column AND ${s.over("c", s.live)}; " +
        "INSERT INTO search_fts(docid, text) SELECT k.doc, ${s.over("c", s.text)} FROM ${s.table} c JOIN search_key k ON k.kind = '${s.kind.name}' AND k.row_key = c.id " +
        "WHERE c.property_id = $column;"
}

/**
 * What a text cell holds in the index follows its column's type and, where the column was a Select
 * before, its options too. An import can write either after the cells.
 */
private val COLUMN_TRIGGERS: List<Pair<String, String>> = listOf(
    "property_search_insert" to "AFTER INSERT ON property BEGIN ${cellsAgain("NEW.id")} END",
    "property_search_update" to "AFTER UPDATE OF type ON property WHEN NEW.type IS NOT OLD.type BEGIN ${cellsAgain("NEW.id")} END",
) + listOf("INSERT" to "NEW", "UPDATE" to "NEW", "DELETE" to "OLD").map { (event, row) ->
    "property_option_search_${event.lowercase()}" to "AFTER $event ON property_option WHEN (SELECT type FROM property WHERE id = $row.property_id) IN $TEXT_TYPES " +
        "BEGIN ${cellsAgain("$row.property_id")} END"
}

/** The search triggers, made again on every open like every other trigger (ADR 10, `SchemaTriggers`). */
internal val searchTriggers: List<String> = SOURCES.flatMap { s ->
    listOf(
        "DROP TRIGGER IF EXISTS ${s.name}_search_insert",
        "CREATE TRIGGER ${s.name}_search_insert AFTER INSERT ON ${s.table} BEGIN ${s.add()} END",
        "DROP TRIGGER IF EXISTS ${s.name}_search_update",
        "CREATE TRIGGER ${s.name}_search_update AFTER UPDATE OF ${s.watched.joinToString(", ")} ON ${s.table} BEGIN ${s.remove("OLD")} ${s.add()} END",
        "DROP TRIGGER IF EXISTS ${s.name}_search_delete",
        "CREATE TRIGGER ${s.name}_search_delete AFTER DELETE ON ${s.table} BEGIN ${s.remove("OLD")} END",
    )
} + COLUMN_TRIGGERS.flatMap { (name, body) -> listOf("DROP TRIGGER IF EXISTS $name", "CREATE TRIGGER $name $body") }

/**
 * Rebuilds the index from its sources when it does not hold as many entries as rows belong in it
 * (a restore, a recovery), or when the triggers that kept it until now are not the ones this
 * version makes (ADR 10): an upgrade drops them, and its migration may have changed the text, and
 * another version may have indexed other text of the same rows. Within that, the triggers keep the
 * text current. So it runs before [searchTriggers] are made again: an open cut short in the rebuild
 * still finds the old ones, or counts that differ, and the next one rebuilds again.
 */
internal fun rebuildSearchIfStale(connection: SQLiteConnection) {
    val standing = connection.prepare("SELECT sql FROM sqlite_master WHERE type = 'trigger'").use { s -> buildSet { while (s.step()) add(s.getText(0)) } }
    val asMade = searchTriggers.filter { it.startsWith("CREATE") }.all(standing::contains)
    val wanted = SOURCES.sumOf { s -> connection.count("SELECT count(*) FROM ${s.table} WHERE ${s.over(s.table, s.live)}") }
    val held = connection.count("SELECT count(*) FROM search_key")
    if (asMade && wanted == held && held == connection.count("SELECT count(*) FROM search_fts")) return
    connection.execSQL("DELETE FROM search_fts")
    connection.execSQL("DELETE FROM search_key")
    for (s in SOURCES) {
        connection.execSQL("INSERT INTO search_key(kind, row_key) SELECT '${s.kind.name}', id FROM ${s.table} WHERE ${s.over(s.table, s.live)}")
        connection.execSQL(
            "INSERT INTO search_fts(docid, text) SELECT k.doc, ${s.over("t", s.text)} FROM ${s.table} t JOIN search_key k ON k.row_key = t.id " +
                "WHERE k.kind = '${s.kind.name}'",
        )
    }
}

private fun SQLiteConnection.count(sql: String): Long = prepare(sql).use { it.step(); it.getLong(0) }
