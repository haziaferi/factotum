package com.hazia.factotum.data

import androidx.room.RoomDatabase
import com.hazia.factotum.data.item.COMPLETION
import com.hazia.factotum.data.item.HABIT_BLOCK
import com.hazia.factotum.data.item.HABIT_IF
import com.hazia.factotum.data.item.ROUTINE_STEP
import com.hazia.factotum.data.checkin.CHECK_IN
import com.hazia.factotum.data.search.rebuildSearchIfStale
import com.hazia.factotum.data.search.searchTriggers
import com.hazia.factotum.data.item.seedBlocks
import com.hazia.factotum.data.item.ITEM
import com.hazia.factotum.data.item.OCCURRENCE_EDIT
import com.hazia.factotum.data.reminder.REMINDER
import com.hazia.factotum.data.tracker.GOAL
import com.hazia.factotum.data.tracker.TRACKER
import com.hazia.factotum.data.tracker.TRACKER_READING
import com.hazia.factotum.data.tracker.TRACKER_UNITS
import com.hazia.factotum.data.time.DAY_SECONDS
import com.hazia.factotum.data.time.TIME_AMOUNT
import com.hazia.factotum.data.time.TIME_SPAN
import com.hazia.factotum.data.page.BLOCK
import com.hazia.factotum.data.page.PAGE_LABEL
import com.hazia.factotum.data.page.CANVAS_EDGE
import com.hazia.factotum.data.page.CANVAS_NODE
import com.hazia.factotum.data.page.PAGE_CANVAS
import com.hazia.factotum.data.chart.CHART_SOURCE
import com.hazia.factotum.data.chart.SAVED_CHART
import com.hazia.factotum.data.checklist.CHECKLIST_ITEM
import com.hazia.factotum.data.checkin.MASKING_ENTRY
import com.hazia.factotum.data.checkin.REGULATION_EVENT
import com.hazia.factotum.data.checkin.SENSORY_LOG
import com.hazia.factotum.data.page.PAGE_DATABASE
import com.hazia.factotum.data.page.PAGE_RELATION
import com.hazia.factotum.data.page.RELATION_LINK
import com.hazia.factotum.data.page.PAGE_NOTICE
import com.hazia.factotum.data.page.PAGE_VIEW
import com.hazia.factotum.data.page.PROPERTY
import com.hazia.factotum.data.page.PROPERTY_OPTION
import com.hazia.factotum.data.page.PROPERTY_VALUE
import com.hazia.factotum.data.page.VALUE_PICK
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.execSQL

/**
 * The triggers Room's annotations cannot declare, dropped and created again on every open so an
 * upgrade never keeps an old body:
 * - the rules of each table [rules] names, standing in for CHECK constraints (ADR 02, ADR 03);
 * - the sync outbox: every write to a synced table, and every purge, queues the row for export
 *   (ADR 13), so no write path can forget to; a deleted row's base and pending questions go too.
 *
 * A new database also gets the default time blocks, before the triggers exist ([seedBlocks]).
 * The search index is rebuilt when it does not hold what it should ([rebuildSearchIfStale], ADR 10),
 * and its triggers are made again with the rest.
 */
internal object SchemaTriggers : RoomDatabase.Callback() {

    /**
     * ADR 04: each recurrence kind has all of its own columns and none of another's, and repeats
     * from a start date. Wrapped in COALESCE, since a NULL inside would make WHEN NOT(...) let the
     * row through; and a kind is compared with IS, never IN or =, since a row that does not repeat
     * has none, and NULL IN (...) is NULL, which the COALESCE turns into a refusal of every such row.
     */
    private val recurrenceRules = """
        COALESCE(
            (NEW.recurrence_kind IS NULL OR NEW.start_date IS NOT NULL)
            AND (NEW.recurrence_kind IS NULL OR NEW.recurrence_kind IN ('RRULE', 'RULE_SET', 'RANDOM_DAYS', 'RANDOM_WINDOW', 'ROLLING', 'PLANNED', 'RANDOM_TIMES', 'RANDOM_GAPS'))
            AND (NEW.rrule IS NOT NULL) = (NEW.recurrence_kind IS 'RRULE' OR NEW.recurrence_kind IS 'RULE_SET')
            AND (NEW.recurrence_kind IS NOT 'RULE_SET' OR instr(NEW.rrule, char(10)) > 0)
            AND (NEW.rand_min_days IS NOT NULL) = (NEW.recurrence_kind IS 'RANDOM_DAYS' OR NEW.recurrence_kind IS 'RANDOM_GAPS')
            AND (NEW.rand_max_days IS NOT NULL) = (NEW.recurrence_kind IS 'RANDOM_DAYS' OR NEW.recurrence_kind IS 'RANDOM_GAPS')
            AND (NEW.rand_min_days IS NULL OR (NEW.rand_min_days >= 1 AND NEW.rand_max_days >= NEW.rand_min_days))
            AND (NEW.rand_unit IS NOT NULL) = (NEW.recurrence_kind IS 'RANDOM_GAPS')
            AND (NEW.rand_unit IS NULL OR NEW.rand_unit IN ('MINUTE', 'HOUR', 'DAY', 'WEEK', 'MONTH'))
            AND (NEW.window_days IS NOT NULL) = (NEW.recurrence_kind IS 'RANDOM_WINDOW' OR NEW.recurrence_kind IS 'RANDOM_TIMES')
            AND (NEW.window_start IS NOT NULL) = (NEW.window_end IS NOT NULL)
            AND (NEW.window_start IS NULL OR NEW.recurrence_kind IN ('RANDOM_WINDOW', 'RANDOM_TIMES', 'RANDOM_GAPS'))
            AND (NEW.window_start IS NOT NULL OR NOT (NEW.recurrence_kind IS 'RANDOM_WINDOW' OR NEW.recurrence_kind IS 'RANDOM_TIMES'))
            AND (NEW.window_start IS NOT NULL OR NEW.rand_unit IS NULL OR NEW.rand_unit NOT IN ('MINUTE', 'HOUR'))
            AND (NEW.window_start IS NULL OR NEW.window_end != NEW.window_start)
            AND (NEW.window_days IS NULL OR NEW.window_days BETWEEN 1 AND 127)
            AND (NEW.recurrence_kind IS NOT 'RANDOM_WINDOW' OR NEW.window_end > NEW.window_start)
            AND (NEW.window_count IS NOT NULL) = (NEW.recurrence_kind IS 'RANDOM_TIMES')
            AND (NEW.window_count IS NULL OR NEW.window_count BETWEEN 1 AND 48)
            AND (NEW.rec_until IS NULL OR NEW.rec_count IS NULL)
            AND (NEW.rec_count IS NULL OR NEW.rec_count >= 1)
            AND ((NEW.rec_until IS NULL AND NEW.rec_count IS NULL) OR NEW.recurrence_kind IN ('RANDOM_TIMES', 'RANDOM_GAPS'))
            AND (NEW.roll_every IS NOT NULL) = (NEW.recurrence_kind IS 'ROLLING')
            AND (NEW.roll_unit IS NOT NULL) = (NEW.recurrence_kind IS 'ROLLING')
            AND (NEW.roll_every IS NULL OR (NEW.roll_every BETWEEN 1 AND 10000 AND NEW.roll_unit IN ('DAY', 'WEEK', 'MONTH')))
            AND (NEW.plan_n IS NOT NULL) = (NEW.recurrence_kind IS 'PLANNED')
            AND (NEW.plan_per IS NOT NULL) = (NEW.recurrence_kind IS 'PLANNED')
            AND (NEW.plan_days IS NOT NULL) = (NEW.recurrence_kind IS 'PLANNED')
            AND (NEW.plan_blocks IS NULL OR NEW.plan_per IS 'DAY')
            AND (NEW.plan_per IS NULL OR (NEW.plan_days BETWEEN 1 AND 127 AND (
                (NEW.plan_per = 'DAY' AND NEW.plan_n BETWEEN 1 AND 48 AND NEW.start_time IS NULL
                    AND (NEW.plan_blocks IS NULL OR (length(NEW.plan_blocks) - length(replace(NEW.plan_blocks, ',', '')) + 1 = NEW.plan_n
                        AND instr(',' || NEW.plan_blocks || ',', ',,') = 0)))
                OR (NEW.plan_per = 'WEEK' AND NEW.plan_n BETWEEN 1 AND 7)))),
        0)
    """.trimIndent()

    /**
     * ADR 02's kind rules; ADR 03's (a standalone reminder has a status and always a date and time);
     * ADR 06's (a habit has a tracker, which nothing else has, and only a habit pauses, has a block,
     * rolls, or is planned; it or a task has a length, SPEC:R85); ADR 07's (only an activity has an icon
     * or a colour, and it has no dates; an activity, a habit, or a task in its bundle, SPEC:R263, has a
     * manual order); ADR 08's, amended 2026-10-09 (every kind carries a label: activities and habits, and
     * tasks, events and reminders too). In COALESCE, as a NULL inside would let the row through; the
     * label's kinds are compared with IS, as the recurrence kinds are.
     */
    private val itemRules = """
        COALESCE(
            NEW.kind IN ('TASK', 'EVENT', 'REMINDER', 'HABIT', 'ACTIVITY')
            AND (NEW.kind = 'TASK' OR (NEW.due_date IS NULL AND NEW.capacity_rank IS NULL AND NEW.parent_id IS NULL))
            AND (NEW.kind = 'EVENT' OR (NEW.end_date IS NULL AND NEW.end_time IS NULL))
            AND (NEW.status IS NULL) = (NEW.kind IN ('EVENT', 'HABIT', 'ACTIVITY'))
            AND (NEW.status IS NULL OR NEW.status IN ('PENDING', 'DONE', 'SKIPPED'))
            AND (NEW.kind <> 'REMINDER' OR (NEW.start_date IS NOT NULL AND NEW.start_time IS NOT NULL))
            AND (NEW.tracker_id IS NOT NULL) = (NEW.kind = 'HABIT')
            AND (NEW.kind = 'HABIT' OR (NEW.pause_from IS NULL AND NEW.pause_until IS NULL AND NEW.block_id IS NULL))
            AND (NEW.kind = 'HABIT' OR NEW.recurrence_kind IS NULL OR NEW.recurrence_kind NOT IN ('ROLLING', 'PLANNED'))
            AND (NEW.kind = 'HABIT' OR (NEW.if_id IS NULL AND NEW.energy IS NULL))
            AND (NEW.energy IS NULL OR NEW.energy IN ('LOW', 'MID', 'HIGH'))
            AND (NEW.pause_until IS NULL OR (NEW.pause_from IS NOT NULL AND NEW.pause_until >= NEW.pause_from))
            AND (NEW.duration_min IS NULL OR (NEW.kind IN ('HABIT', 'TASK') AND NEW.duration_min > 0))
            AND (NEW.kind = 'ACTIVITY' OR (NEW.icon IS NULL AND NEW.color IS NULL))
            AND (NEW.sort_order IS NULL OR NEW.kind IN ('ACTIVITY', 'HABIT', 'TASK'))
            AND (NEW.label_id IS NULL OR NEW.kind IS 'ACTIVITY' OR NEW.kind IS 'HABIT' OR NEW.kind IS 'TASK' OR NEW.kind IS 'EVENT' OR NEW.kind IS 'REMINDER')
            AND (NEW.kind <> 'ACTIVITY' OR (NEW.start_date IS NULL AND NEW.start_time IS NULL AND NEW.due_date IS NULL AND NEW.recurrence_kind IS NULL)),
        0)
        AND $recurrenceRules
    """.trimIndent()

    /**
     * Chronicle's tracker rules, which its domain layer kept and the database here keeps instead. A
     * unit is never time (SPEC:R102); a unit the row already holds passes, so a HOURS tracker made
     * before that rule can still be trashed and restored (owner, 2026-11-29: none is migrated). The
     * row is looked up by id, not through OLD, as an upsert tries an INSERT first.
     */
    private val trackerRules = """
        COALESCE(
            NEW.type IN ('NUMBER', 'BOOLEAN', 'RATING', 'CHOICE')
            AND NEW.polarity IN ('HIGHER_IS_BETTER', 'LOWER_IS_BETTER', 'NEUTRAL')
            AND (NEW.unit IS NULL OR (NEW.type = 'NUMBER' AND (NEW.unit IN (${TRACKER_UNITS.joinToString { "'$it'" }})
                OR NEW.unit IS (SELECT t.unit FROM tracker t WHERE t.id = NEW.id))))
            AND (NEW.unit_label IS NOT NULL) = (NEW.unit IS 'CUSTOM')
            AND (NEW.default_number IS NULL OR NEW.type = 'NUMBER')
            AND (NEW.default_bool IS NULL OR NEW.type = 'BOOLEAN')
            AND (NEW.default_rating IS NULL OR (NEW.type = 'RATING' AND NEW.default_rating BETWEEN 1 AND 5)),
        0)
    """.trimIndent()

    /** A reading holds exactly one value, a rating from 1 to 5 (Chronicle `Entry.kt`). */
    private val readingRules = """
        COALESCE(
            (NEW.number_value IS NOT NULL) + (NEW.bool_value IS NOT NULL) + (NEW.rating_value IS NOT NULL) + (NEW.choice_id IS NOT NULL) = 1
            AND (NEW.rating_value IS NULL OR NEW.rating_value BETWEEN 1 AND 5),
        0)
    """.trimIndent()

    private val goalRules = """
        COALESCE(
            NEW.target_type IN ('ACTIVITY', 'TRACKER') AND NEW.period IN ('DAY', 'WEEK', 'MONTH')
            AND NEW.kind IN ('RECURRING', 'MILESTONE') AND NEW.completion_mode IN ('AUTO', 'MANUAL'),
        0)
    """.trimIndent()

    /**
     * ADR 07: a span is on a task, habit or activity (an owner not yet arrived passes, as foreign
     * keys are deferred, and readers check the kind too). That it ends no earlier than it starts is
     * checked where it is written, not here: its start and end merge apart, and a merged row the
     * database refused would stop every import after it.
     */
    private val spanRules = "COALESCE((SELECT kind FROM item WHERE id = NEW.item_id) IN ('TASK', 'HABIT', 'ACTIVITY'), 1)"

    /**
     * SPEC:R102: an amount is an activity's (an owner not yet arrived passes, as for a span), more than
     * nothing and at most the one day it counts on, on a well-formed day; all in the group written
     * once, so no rule spans two groups.
     */
    private val amountRules = "COALESCE((SELECT kind FROM item WHERE id = NEW.item_id) = 'ACTIVITY', 1) " +
        "AND COALESCE(typeof(NEW.seconds) = 'integer' AND NEW.seconds <= $DAY_SECONDS AND NEW.seconds > 0 AND NEW.day GLOB '[0-9][0-9][0-9][0-9]-[0-9][0-9]-[0-9][0-9]', 0)"

    /**
     * ADR 05: a check-in says something, on its scales: a whole mood 1 to 5, energy and
     * pleasantness 0 to 1, a whole step count of two or more on an axis, a known stability, a
     * well-formed moment, and a day it is about no later than the date it was made (the repository
     * holds it to the personal day). All in the group written once, so no rule spans two groups.
     */
    private val checkInRules = """
        COALESCE(
            (NEW.mood IS NOT NULL OR NEW.energy IS NOT NULL OR NEW.pleasantness IS NOT NULL)
            AND (NEW.mood IS NULL OR (typeof(NEW.mood) = 'integer' AND NEW.mood BETWEEN 1 AND 5))
            AND (NEW.energy IS NULL OR NEW.energy BETWEEN 0 AND 1)
            AND (NEW.pleasantness IS NULL OR NEW.pleasantness BETWEEN 0 AND 1)
            AND (NEW.source_levels IS NULL OR (typeof(NEW.source_levels) = 'integer' AND NEW.source_levels >= 2
                AND (NEW.energy IS NOT NULL OR NEW.pleasantness IS NOT NULL)))
            AND (NEW.stability IS NULL OR NEW.stability IN ('JUMPY', 'STEADY', 'FLAT'))
            AND NEW.at GLOB '[0-9][0-9][0-9][0-9]-[0-9][0-9]-[0-9][0-9]T[0-9][0-9]:[0-9][0-9]*'
            AND (NEW.day IS NULL OR (NEW.day GLOB '[0-9][0-9][0-9][0-9]-[0-9][0-9]-[0-9][0-9]' AND NEW.day <= substr(NEW.at, 1, 10))),
        0)
    """.trimIndent()

    /** A block is a stretch of one day (Tendril's planner); its weekday times are checked where they are read. */
    private val blockRules = "COALESCE(NEW.start_minute >= 0 AND NEW.end_minute > NEW.start_minute AND NEW.end_minute <= 1440 AND NEW.position >= 0, 0)"

    /**
     * SPEC:R221: an if opens with a known connective and has words of its own; a routine's window is
     * none, or days on one weekday at least and a start and end in whole minutes that differ.
     */
    private val ifRules = """
        COALESCE(
            NEW.connective IN ('IF', 'AFTER', 'BEFORE', 'WHEN', 'DURING') AND length(trim(NEW.premise)) > 0
            AND ((NEW.days IS NULL AND NEW.window_start IS NULL AND NEW.window_end IS NULL)
                OR (NEW.days BETWEEN 1 AND 127 AND NEW.window_start IS NULL AND NEW.window_end IS NULL)
                OR (NEW.days BETWEEN 1 AND 127 AND NEW.window_start GLOB '[0-2][0-9]:[0-5][0-9]' AND NEW.window_end GLOB '[0-2][0-9]:[0-5][0-9]'
                    AND NEW.window_start < '24' AND NEW.window_end < '24' AND NEW.window_start <> NEW.window_end)),
        0)
    """.trimIndent()

    /** ADR 11: each scope names what it covers, a date-time or a date, and nothing else. */
    private val editRules = """
        COALESCE(
            NEW.scope IN ('OCCURRENCE', 'DAY', 'WEEK', 'FROM', 'EXTRA')
            AND (NEW.at IS NOT NULL) = (NEW.scope IN ('OCCURRENCE', 'EXTRA'))
            AND (NEW.date IS NOT NULL) = (NEW.scope IN ('DAY', 'WEEK', 'FROM'))
            AND NEW.days BETWEEN 0 AND 127 AND (NEW.days = 0 OR NEW.scope IN ('WEEK', 'FROM')),
        0)
    """.trimIndent()

    /** ADR 03's alert settings: unknown values are refused. */
    private val reminderRules = """
        NEW.alert_kind IN ('NOTIFICATION', 'ALARM') AND NEW.mode IN ('EASE', 'SCHEDULE', 'ALERT')
        AND NEW.nag_repeats >= 0 AND (NEW.nag_minutes IS NULL OR NEW.nag_minutes > 0)
        AND (NEW.snooze_min IS NULL OR NEW.snooze_min BETWEEN 1 AND 120)
        AND (NEW.upcoming_lead_min IS NULL OR NEW.upcoming_lead_min BETWEEN 5 AND 1440)
        AND (NEW.upcoming_loudness IS NULL OR NEW.upcoming_loudness IN ('QUIET', 'SOUND', 'POP_UP'))
    """.trimIndent()

    private val rules = mapOf(
        ITEM to itemRules,
        COMPLETION to "NEW.status IN ('DONE', 'SKIPPED')",
        REMINDER to reminderRules,
        OCCURRENCE_EDIT to editRules,
        TRACKER to trackerRules,
        TRACKER_READING to readingRules,
        GOAL to goalRules,
        HABIT_BLOCK to blockRules,
        HABIT_IF to ifRules,
        ROUTINE_STEP to "NEW.member IN (0, 1) AND (NEW.timing IS NULL OR NEW.timing IN ('AT_TIME', 'IN_ORDER'))",
        TIME_SPAN to spanRules,
        TIME_AMOUNT to amountRules,
        CHECK_IN to checkInRules,
        SAVED_CHART to "NEW.chart_type IN ('LINE', 'BAR', 'PIE') AND NEW.range_days > 0",
        CHART_SOURCE to "NEW.source_kind IN ('ACTIVITY', 'TRACKER')",
        SENSORY_LOG to "COALESCE(NEW.sound BETWEEN 0 AND 1 AND NEW.light BETWEEN 0 AND 1 AND NEW.crowd BETWEEN 0 AND 1 AND NEW.temperature BETWEEN 0 AND 1 AND NEW.touch BETWEEN 0 AND 1 " +
            "AND NEW.at GLOB '[0-9][0-9][0-9][0-9]-[0-9][0-9]-[0-9][0-9]T[0-9][0-9]:[0-9][0-9]*', 0)",
        MASKING_ENTRY to "NEW.day GLOB '[0-9][0-9][0-9][0-9]-[0-9][0-9]-[0-9][0-9]' AND (NEW.masked IS NULL OR NEW.masked IN ('NONE', 'SOME', 'MOST', 'ALL_DAY')) " +
            "AND (NEW.demand IS NULL OR NEW.demand IN ('LIGHT', 'SOME', 'A_LOT', 'RELENTLESS')) AND (NEW.recovery IS NULL OR NEW.recovery IN ('NONE', 'A_LITTLE', 'ENOUGH'))",
        PROPERTY to "NEW.task_role IS NULL OR NEW.task_role IN ('DONE', 'DATE', 'DUE', 'RECURRENCE')",
        REGULATION_EVENT to "NEW.direction IN ('UP', 'DOWN') AND NEW.outcome IN ('HELPED', 'NO_CHANGE', 'NOT_NOW')",
    )

    private val statements: List<String> = buildList {
        for ((table, rule) in rules) for (event in listOf("INSERT", "UPDATE")) {
            val name = "${table}_rules_${event.lowercase()}"
            add("DROP TRIGGER IF EXISTS $name")
            add("CREATE TRIGGER $name BEFORE $event ON $table WHEN NOT ($rule) BEGIN SELECT RAISE(ABORT, '$table: a row breaks its rules'); END")
        }
        // ADR 11: an edit is written once and undone once; nothing else about it changes.
        add("DROP TRIGGER IF EXISTS occurrence_edit_once")
        add(
            "CREATE TRIGGER occurrence_edit_once BEFORE UPDATE ON occurrence_edit WHEN " +
                "NEW.item_id IS NOT OLD.item_id OR NEW.scope IS NOT OLD.scope OR NEW.at IS NOT OLD.at OR NEW.date IS NOT OLD.date " +
                "OR NEW.days IS NOT OLD.days OR NEW.changes IS NOT OLD.changes OR NEW.created_hlc IS NOT OLD.created_hlc " +
                "OR NEW.created_device IS NOT OLD.created_device OR NEW.seen IS NOT OLD.seen " +
                "OR (OLD.deleted_at IS NOT NULL AND NEW.deleted_at IS NOT OLD.deleted_at) " +
                "BEGIN SELECT RAISE(ABORT, 'occurrence_edit: an edit is written once and undone once'); END",
        )
        // ADR 07: a span stays on its owner.
        add("DROP TRIGGER IF EXISTS time_span_owner_fixed")
        add(
            "CREATE TRIGGER time_span_owner_fixed BEFORE UPDATE ON time_span WHEN NEW.item_id IS NOT OLD.item_id " +
                "BEGIN SELECT RAISE(ABORT, 'time_span: a span stays on its owner'); END",
        )
        // SPEC:R102: an amount is written once, on its activity.
        add("DROP TRIGGER IF EXISTS time_amount_written_once")
        add(
            "CREATE TRIGGER time_amount_written_once BEFORE UPDATE ON time_amount WHEN NEW.item_id IS NOT OLD.item_id " +
                "OR NEW.day IS NOT OLD.day OR NEW.seconds IS NOT OLD.seconds " +
                "BEGIN SELECT RAISE(ABORT, 'time_amount: an amount is written once'); END",
        )
        // ADR 12: a block stays on its page, and a page label, a notice, a database's parts and a cell on what they were made for.
        for ((table, columns) in listOf(BLOCK to listOf("page_id"), PAGE_LABEL to listOf("page_id", "label_id"), PAGE_NOTICE to listOf("page_id", "row_id"),
            PAGE_DATABASE to listOf("page_id"), PROPERTY to listOf("database_id", "target_database_id", "pair_property_id"),
            PAGE_RELATION to listOf("page_a", "page_b"), RELATION_LINK to listOf("property_id", "page_id", "target_id"),
            CHECKLIST_ITEM to listOf("checklist_id"), SAVED_CHART to listOf("chart_type"), CHART_SOURCE to listOf("chart_id", "source_kind", "source_id"),
            MASKING_ENTRY to listOf("day"), PROPERTY_OPTION to listOf("property_id"), PROPERTY_VALUE to listOf("page_id", "property_id"),
            VALUE_PICK to listOf("page_id", "property_id", "option_id"), PAGE_VIEW to listOf("database_id"),
            PAGE_CANVAS to listOf("page_id"), CANVAS_NODE to listOf("page_id", "type", "page_ref"), CANVAS_EDGE to listOf("page_id", "from_node_id", "to_node_id"),
        )) {
            add("DROP TRIGGER IF EXISTS ${table}_made_fixed")
            add(
                "CREATE TRIGGER ${table}_made_fixed BEFORE UPDATE ON $table WHEN " + columns.joinToString(" OR ") { "NEW.$it IS NOT OLD.$it" } +
                    " BEGIN SELECT RAISE(ABORT, '$table: what it was made for does not change'); END",
            )
        }
        // A label has no scope since schema 25 (owner, 2026-10-10): its rule goes from databases made before.
        add("DROP TRIGGER IF EXISTS label_rules_insert")
        add("DROP TRIGGER IF EXISTS label_rules_update")
        // An activity is deleted forever from the Trash now (owner, 2026-10-09, reversing 2026-10-02):
        // the trigger that kept it goes from databases made before.
        add("DROP TRIGGER IF EXISTS item_activity_keep")
        for (table in SYNCED_TABLES) for (event in listOf("INSERT", "UPDATE", "DELETE")) {
            val name = "${table}_outbox_${event.lowercase()}"
            val row = if (event == "DELETE") "OLD" else "NEW"
            // A deleted row, by any path including a foreign key's cascade, takes its local merge state with it.
            val cleanup = if (event == "DELETE") "DELETE FROM sync_base WHERE id = OLD.id; DELETE FROM sync_ask WHERE id = OLD.id;" else ""
            add("DROP TRIGGER IF EXISTS $name")
            add("CREATE TRIGGER $name AFTER $event ON $table BEGIN INSERT INTO sync_outbox(id, tbl) VALUES ($row.id, '$table'); $cleanup END")
        }
        for (event in listOf("INSERT", "UPDATE")) {
            val name = "purge_outbox_${event.lowercase()}"
            add("DROP TRIGGER IF EXISTS $name")
            add("CREATE TRIGGER $name AFTER $event ON purge_registry BEGIN INSERT INTO sync_outbox(id, tbl) VALUES (NEW.id, NULL); END")
        }
    }

    override fun onCreate(connection: SQLiteConnection) = seedBlocks(connection)

    override fun onOpen(connection: SQLiteConnection) {
        statements.forEach(connection::execSQL)
        rebuildSearchIfStale(connection)
        searchTriggers.forEach(connection::execSQL)
    }

    /** Every trigger [onOpen] makes, by name; the device tests hold the Android driver to it (SPEC:R196). */
    val names: Set<String>
        get() = (statements + searchTriggers).mapNotNull { Regex("^CREATE TRIGGER (\\w+)").find(it)?.groupValues?.get(1) }.toSet()
}
