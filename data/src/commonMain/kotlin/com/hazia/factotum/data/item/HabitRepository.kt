package com.hazia.factotum.data.item

import com.hazia.factotum.core.habit.Connective
import com.hazia.factotum.core.habit.Energy
import com.hazia.factotum.core.habit.HabitPresence
import com.hazia.factotum.core.habit.HabitTimes
import com.hazia.factotum.core.habit.RoutineWindow
import com.hazia.factotum.core.habit.StepTiming
import com.hazia.factotum.core.habit.Log
import com.hazia.factotum.core.habit.dayOf
import com.hazia.factotum.core.habit.presenceOf
import com.hazia.factotum.core.plan.BlockOverride
import com.hazia.factotum.core.plan.Overrides
import com.hazia.factotum.core.plan.PlanHabit
import com.hazia.factotum.core.plan.PlanWeek
import com.hazia.factotum.core.plan.TimeBlock
import com.hazia.factotum.core.plan.mondayOf
import com.hazia.factotum.core.plan.planWeek
import com.hazia.factotum.core.recurrence.EditScope
import com.hazia.factotum.core.recurrence.Occurrence
import com.hazia.factotum.core.recurrence.Recurrence
import com.hazia.factotum.core.recurrence.inForceOn
import com.hazia.factotum.core.recurrence.OccurrenceName
import com.hazia.factotum.core.recurrence.OccurrenceRecords
import com.hazia.factotum.core.recurrence.Series
import com.hazia.factotum.core.recurrence.occurrencesWithEdits
import com.hazia.factotum.core.recurrence.timed
import com.hazia.factotum.core.sync.Group
import com.hazia.factotum.core.sync.Row
import com.hazia.factotum.core.sync.Stamp
import com.hazia.factotum.data.FactotumDatabase
import com.hazia.factotum.data.LocalWrites
import com.hazia.factotum.data.settings.PersonalSettings
import com.hazia.factotum.data.tracker.TRACKER
import com.hazia.factotum.data.tracker.TRACKER_READING
import com.hazia.factotum.data.tracker.TrackerReadingEntity
import com.hazia.factotum.data.tracker.TrackerRepository
import com.hazia.factotum.data.tracker.toLog
import com.hazia.factotum.data.tracker.TrackerType
import com.hazia.factotum.data.sync.StagedStore
import com.hazia.factotum.data.sync.readChunked
import com.hazia.factotum.data.tracker.TrackerDao
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.plus

/** The start of a day, as local times are kept. */
internal val MIDNIGHT = LocalTime(0, 0)

private const val MINUTES_A_DAY = 24 * 60

/** An occurrence a routine's run holds (SPEC:R223), and whether it is at a time. */
private class Held(val habitId: String, val occurrence: Occurrence, val timed: Boolean)

/**
 * Habits (ADR 06): items of kind HABIT, yes/no only (SPEC:R82), each Logged as readings on its tracker.
 * A habit and its tracker are made together (owner, 2026-10-02); deleting the habit leaves the tracker and
 * its Logs. A habit that uses an existing tracker shares its Logs: they belong to the tracker, which the
 * habit is a face of. A number or rating habit an older version made is still read, done by any Log of its
 * day. [personal] gives the personal day boundary (owner, 2026-10-02), a PERSONAL setting (ADR 09).
 */
internal class HabitRepository(
    db: FactotumDatabase,
    private val writes: LocalWrites,
    private val newId: () -> String,
    private val personal: PersonalSettings,
    private val trackers: TrackerRepository = TrackerRepository(db, writes, newId),
) {
    private val items = db.itemDao()
    private val readings = db.trackerDao()
    private val clock = writes.clock

    /** A habit and, unless it shares the live yes/no tracker [trackerId], its own, made in one write (SPEC:R80, R83). */
    suspend fun create(
        title: String,
        start: LocalDate,
        at: LocalTime? = null,
        recurrence: Recurrence? = null,
        blockId: String? = null,
        durationMin: Long? = null,
        trackerId: String? = null,
        energy: Energy = Energy.DEFAULT,
        takes: IfChoice? = null,
        consent: LeaveConsent? = null,
    ): String {
        if (trackerId != null) {
            val given = readings.trackers(listOf(trackerId)).singleOrNull()?.takeIf { it.deletedAt == null }
            require(given != null && given.type == TrackerType.BOOLEAN.name) { "a habit uses a live yes/no tracker: $trackerId" }
        }
        val habit = newId()
        val tracker = trackerId ?: newId()
        val made = if (trackerId == null) listOf(tracker) else emptyList()
        val newIf = (takes as? IfChoice.New)?.let { newId() }
        writes.write({ ifTargets(takes, newIf) + stepTargets(takes, newIf, habit) + mapOf(ITEM to listOf(habit), TRACKER to made) }) { store, targets ->
            if (trackerId == null) writes.merger.created(store, trackers.trackerRow(tracker, title, TrackerType.BOOLEAN, null, null, null))
            val schedule = schedule(start, at, null, null, null) + recurrenceValues(recurrence) + ("duration_min" to durationMin)
            val s = clock.tick()
            val row = itemRow(habit, s, ItemKind.HABIT, title, null, schedule, null, 0, null, trackerId = tracker, blockId = blockId)
            writes.merger.created(store, row.copy(groups = row.groups + (ENERGY to Group(s, mapOf("energy" to energy.name)))))
            if (takes != null) addStep(store, habit, takes, newIf, targets.getValue(ROUTINE_STEP), consent, asked = NEW_HABIT)
        }
        return habit
    }

    /**
     * The ifs offered and shown (SPEC:R221): each one live habits are steps of, those steps in their
     * manual order, then the empty ones, which every habit has left. One step and no window is a lone
     * habit's if; two or more, or a window, make a routine. An if whose only steps are in the Trash is
     * left out, and kept. Each routine with a window and a step carries the steps it misses (SPEC:R246),
     * the routines it shares time with (SPEC:R243), and, given [on], the steps its run that day holds (SPEC:R223).
     */
    suspend fun ifs(on: LocalDate? = null): List<HabitIf> {
        val live = items.liveHabits().associateBy { it.id }
        val members = items.memberSteps()
        val steps = members.filter { it.habitId in live }
        val stepsOf = steps.groupBy { it.ifId }
        val stepped = stepped(members)
        val rows = items.allIfs().filter { it.id in stepsOf || it.id !in stepped }
        val windows = rows.filter { it.id in stepsOf }.mapNotNull { r -> r.window?.let { r.id to it } }.toMap()
        val held = on?.let { heldOn(it, live, steps, windows).mapValues { (_, run) -> run.map { h -> h.habitId }.toSet() } }
        return rows.map { row ->
            val id = row.id
            val ordered = stepsOf[id].orEmpty().sortedWith(STEP_ORDER).map { st ->
                val h = live.getValue(st.habitId)
                Step(h.id, h.energyLevel(), st.stepTiming ?: if (h.startTime != null) StepTiming.AT_TIME else StepTiming.IN_ORDER)
            }
            val w = row.window
            HabitIf(
                id, Connective.valueOf(row.connective), row.premise, row.name, ordered, w,
                outside = w?.let { ww -> ordered.filter { live.getValue(it.habitId).missedBy(ww) }.map { it.habitId } }.orEmpty(),
                today = if (w == null) null else held?.let { h -> ordered.filter { it.habitId in h[id].orEmpty() } },
                overlaps = windows[id]?.let { ww -> windows.filter { (other, ow) -> other != id && ow.overlaps(ww) }.keys.sorted() }.orEmpty(),
            )
        }.sortedWith(compareBy({ it.isEmpty }, { it.id }))
    }

    /**
     * The ifs among [steps] that a habit on this device is a step of (SPEC:R221), live or in the Trash. A step row naming
     * a habit that is not here is no step, as when the habit went with its tracker while a device apart joined it.
     */
    private suspend fun stepped(steps: List<RoutineStepEntity>): Set<String> {
        val members = steps.filter { it.isMember }
        val here = readChunked(members.map { it.habitId }.distinct()) { items.items(it) }.map { it.id }.toSet()
        return members.filter { it.habitId in here }.map { it.ifId }.toSet()
    }

    /**
     * Deletes the empty if [ifId] forever with its step rows (SPEC:R221), once the person has said yes to the question the
     * screen asks. False, and nothing deleted, when it is gone already or a habit is its step, one in the Trash included.
     * A habit that joined it on a device apart stands alone there.
     */
    suspend fun deleteIf(ifId: String): Boolean {
        var empty = false
        writes.write({
            val steps = items.stepsIn(listOf(ifId))
            empty = items.ifs(listOf(ifId)).isNotEmpty() && ifId !in stepped(steps)
            if (empty) mapOf(HABIT_IF to listOf(ifId), ROUTINE_STEP to steps.map { it.id }) else emptyMap()
        }) { store, targets ->
            targets.values.flatten().forEach { writes.merger.purge(store, it) }
        }
        return empty
    }

    /**
     * [habitId] becomes a step of the if [takes] gives (SPEC:R221), keeping its own days and times;
     * a habit can be a step of several routines. Joining a routine whose window misses every occurrence
     * of the habit throws [StepsWouldLeave] (SPEC:R242) unless [consent] is the person's yes to exactly that.
     */
    suspend fun join(habitId: String, takes: IfChoice, consent: LeaveConsent? = null) {
        val newIf = (takes as? IfChoice.New)?.let { newId() }
        writes.write({ liveHabit(habitId); ifTargets(takes, newIf) + stepTargets(takes, newIf, habitId) + mapOf(ITEM to listOf(habitId)) }) { store, targets ->
            addStep(store, habitId, takes, newIf, targets.getValue(ROUTINE_STEP), consent)
        }
    }

    /** [habitId] stops being a step of [ifId] (SPEC:R221), its other routines kept; it can join again. */
    suspend fun leave(habitId: String, ifId: String) = writes.edit(ROUTINE_STEP, stepId(ifId, habitId), MEMBER) { mapOf("member" to 0L) }

    /** The steps of [ifId], live habits that are its members, in their order (SPEC:R95). */
    private suspend fun stepsIn(ifId: String): List<RoutineStepEntity> {
        val live = items.liveHabits().map { it.id }.toSet()
        return items.stepsIn(listOf(ifId)).filter { it.isMember && it.habitId in live }.sortedWith(STEP_ORDER)
    }

    /** Moves [habitId] in [ifId]'s order to just before the step [before], or last with none (SPEC:R95). */
    suspend fun moveStep(ifId: String, habitId: String, before: String?) = writes.write({
        mapOf(ROUTINE_STEP to stepsIn(ifId).map { it.id }.also { ids -> require(stepId(ifId, habitId) in ids) { "$habitId is not a step of $ifId" } })
    }) { store, targets ->
        val others = targets.getValue(ROUTINE_STEP).map { requireNotNull(store.row(it)).toStepEntity() }.sortedWith(STEP_ORDER).filter { it.habitId != habitId }
        val at = before?.let { b -> others.indexOfFirst { it.habitId == b }.also { require(it >= 0) { "$b is not a step of $ifId" } } } ?: others.size
        val prev = others.getOrNull(at - 1)?.sortOrder
        val next = others.getOrNull(at)?.sortOrder
        val order = when {
            prev == null && next == null -> 0.0
            prev == null -> requireNotNull(next) - 1
            next == null -> prev + 1
            else -> (prev + next) / 2
        }
        val id = stepId(ifId, habitId)
        val t = clock.tick()
        fun place(stepId: String, at: Double) {
            store.put(requireNotNull(store.row(stepId)).set(ORDER, t, mapOf("sort_order" to at)))
        }
        if (prev == null || next == null || order > prev && order < next) {
            place(id, order)
        } else {
            // Two devices joining at once can give their steps one place; no number fits between
            // them, so the steps are numbered again in their order with this one at its place.
            others.map { it.id }.toMutableList().apply { add(at, id) }.forEachIndexed { i, s -> place(s, i.toDouble()) }
        }
    }

    /** How [habitId] comes up in [ifId]'s runs (SPEC:R244): at its time, in its turn, or null for the default. */
    suspend fun setTiming(ifId: String, habitId: String, timing: StepTiming?) = writes.write(mapOf(ROUTINE_STEP to listOf(stepId(ifId, habitId)))) { store ->
        val row = requireNotNull(store.row(stepId(ifId, habitId))?.takeIf { it.toStepEntity().isMember }) { "$habitId is not a step of $ifId" }
        store.put(row.set(TIMING, clock.tick(), mapOf("timing" to timing?.name)))
    }

    /**
     * A copy of the routine [ifId] at another [window] (SPEC:R221, owner 2026-12-06): its words, its
     * [name] or the routine's, and its live steps, the same habits in the same order and timing. The
     * window differs from the routine's and shares time with no other (SPEC:R243). Steps the window
     * misses are copied only with [consent] (SPEC:R242), asked under [NEW_ROUTINE].
     */
    suspend fun duplicate(ifId: String, window: RoutineWindow, name: String? = null, consent: LeaveConsent? = null): String {
        val copy = newId()
        writes.write({
            val from = requireNotNull(items.ifs(listOf(ifId)).singleOrNull()) { "no if $ifId" }
            require(window != from.window) { "a copy runs at another time than its routine" }
            items.refuseOverlap(copy, window)
            val steps = stepsIn(ifId)
            mapOf(HABIT_IF to listOf(ifId, copy), ROUTINE_STEP to steps.map { it.id } + steps.map { stepId(copy, it.habitId) }, ITEM to steps.map { it.habitId })
        }) { store, targets ->
            val s = clock.tick()
            val from = requireNotNull(store.row(ifId)).toIfEntity()
            val steps = targets.getValue(ROUTINE_STEP).mapNotNull { store.row(it)?.toStepEntity() }.filter { it.ifId == ifId }
            askBefore(lossesOf(NEW_ROUTINE, window, null, steps.associate { it.habitId to requireNotNull(store.row(it.habitId)).times() }), consent)
            val words = mapOf("connective" to from.connective, "premise" to from.premise, "name" to (name?.trim()?.takeIf { it.isNotEmpty() } ?: from.name))
            writes.merger.created(store, Row(HABIT_IF, copy, mapOf(WHOLE to Group(s, words), WINDOW to Group(s, windowValues(window)))))
            steps.forEach { writes.merger.created(store, stepRow(copy, it.habitId, it.sortOrder, s, it.stepTiming)) }
        }
        return copy
    }

    /** New words for [ifId], for every habit naming it. */
    suspend fun rewordIf(ifId: String, connective: Connective, premise: String) {
        require(premise.isNotBlank()) { "an if has words of its own" }
        writes.edit(HABIT_IF, ifId, WHOLE) { mapOf("connective" to connective.name, "premise" to premise.trim()) }
    }

    /** A routine's name, or none (SPEC:R221). */
    suspend fun nameIf(ifId: String, name: String?) = writes.edit(HABIT_IF, ifId, WHOLE) { mapOf("name" to name?.trim()?.takeIf { it.isNotEmpty() }) }

    /**
     * A routine's days and window, all day with no times, or none (SPEC:R221, owner 2026-12-06); its
     * steps keep their own times. A window sharing time with another routine's is refused (SPEC:R243). A
     * live step the new window misses that the old one held is left out of it only with [consent]
     * (SPEC:R242), so a moved or shortened routine never loses a step unsaid.
     */
    suspend fun setWindow(ifId: String, window: RoutineWindow?, consent: LeaveConsent? = null) = writes.write({
        require(items.ifs(listOf(ifId)).isNotEmpty()) { "no if $ifId" }
        items.refuseOverlap(ifId, window)
        mapOf(HABIT_IF to listOf(ifId), ITEM to stepsIn(ifId).map { it.habitId })
    }) { store, targets ->
        val was = requireNotNull(store.row(ifId)).toIfEntity().window
        val steps = targets.getValue(ITEM).associateWith { requireNotNull(store.row(it)).times() }
        askBefore(lossesOf(ifId, window, was?.let { w -> steps.filterValues { !misses(w, it) }.keys }, steps), consent)
        store.put(requireNotNull(store.row(ifId)).set(WINDOW, clock.tick(), windowValues(window)))
    }

    /** [habitId]'s days and "at" times (SPEC:R224), or null for a rule they cannot say (PLANNED, ROLLING, cron). */
    suspend fun timesOf(habitId: String): HabitTimes? = liveHabit(habitId).let { h ->
        runCatching { h.recurrence() }.getOrNull()?.let { HabitTimes.of(h.startTime?.let(LocalTime::parse), it) }
    }

    /**
     * Gives [habitId] [times] (SPEC:R224), its own alone: a step keeps its own times inside each of its
     * routines' windows (SPEC:R221). Times a routine's window would miss, where it held the old ones,
     * are written only with [consent] (SPEC:R242).
     */
    suspend fun setTimes(habitId: String, times: HabitTimes, consent: LeaveConsent? = null) {
        writes.write({ liveHabit(habitId); mapOf(ITEM to listOf(habitId), HABIT_IF to items.routinesOf(habitId)) }) { store, targets ->
            val (at, recurrence) = times.schedule()
            val values = mapOf("start_time" to at?.toString()) + recurrenceValues(recurrence)
            val was = requireNotNull(store.row(habitId))
            askBeforeStepLeaving(store, was, values, targets.getValue(HABIT_IF), consent)
            store.put(was.edit(SCHEDULE, clock.tick(), values))
        }
    }

    /** [habitId]'s energy level (SPEC:R222): MID when it has none. */
    suspend fun energyOf(habitId: String): Energy = liveHabit(habitId).energyLevel()

    suspend fun setEnergy(habitId: String, energy: Energy) = writes.write({ liveHabit(habitId); mapOf(ITEM to listOf(habitId)) }) { store, _ ->
        store.put(requireNotNull(store.row(habitId)).set(ENERGY, clock.tick(), mapOf("energy" to energy.name)))
    }

    /**
     * The ids a write touching an if needs: the new if's, or the offered one's. A window that would
     * share time is refused (SPEC:R243): a new routine's, and an offered one's with no live step, which
     * the join brings back.
     */
    private suspend fun ifTargets(takes: IfChoice?, newIf: String?): Map<String, List<String>> = when (takes) {
        is IfChoice.New -> mapOf(HABIT_IF to listOf(requireNotNull(newIf))).also { items.refuseOverlap(newIf, takes.window) }
        is IfChoice.Existing -> mapOf(HABIT_IF to listOf(takes.ifId)).also {
            val offered = requireNotNull(items.ifs(listOf(takes.ifId)).singleOrNull()) { "no if ${takes.ifId}" }
            if (stepsIn(takes.ifId).isEmpty()) items.refuseOverlap(takes.ifId, offered.window)
        }
        null -> emptyMap()
    }

    /** The step rows a write making [habitId] a step of [takes] reads: the routine's, read in the write's transaction, and its own. */
    private suspend fun stepTargets(takes: IfChoice?, newIf: String?, habitId: String): Map<String, List<String>> = when (takes) {
        is IfChoice.New -> mapOf(ROUTINE_STEP to listOf(stepId(requireNotNull(newIf), habitId)))
        is IfChoice.Existing -> mapOf(ROUTINE_STEP to (items.stepsIn(listOf(takes.ifId)).map { it.id } + stepId(takes.ifId, habitId)).distinct())
        null -> mapOf(ROUTINE_STEP to emptyList())
    }

    /**
     * [habitId] becomes a step of the if [takes] gives: a new one made from its words, with its window
     * when given, or an offered one, placed after its last step, keeping its own days and times
     * (SPEC:R221). One whose every occurrence the routine's window misses joins only with [consent];
     * without it the write throws [StepsWouldLeave] and nothing is written (SPEC:R242). [asked] names
     * the habit in the question, and [NEW_ROUTINE] a routine being made. A step already in stays as it is.
     */
    private fun addStep(store: StagedStore, habitId: String, takes: IfChoice, newIf: String?, steps: List<String>, consent: LeaveConsent?, asked: String = habitId) {
        val s = clock.tick()
        val ifId = when (takes) {
            is IfChoice.New -> requireNotNull(newIf).also { id ->
                require(takes.premise.isNotBlank()) { "an if has words of its own" }
                val words = WHOLE to Group(s, mapOf(
                    "connective" to takes.connective.name, "premise" to takes.premise.trim(), "name" to takes.name?.trim()?.takeIf { it.isNotEmpty() },
                ))
                writes.merger.created(store, Row(HABIT_IF, id, listOfNotNull(words, takes.window?.let { WINDOW to Group(s, windowValues(it)) }).toMap()))
            }
            is IfChoice.Existing -> takes.ifId
        }
        val id = stepId(ifId, habitId)
        val was = store.row(id)
        if (was?.toStepEntity()?.isMember == true) return
        val asIf = if (takes is IfChoice.New) NEW_ROUTINE else ifId
        askBefore(lossesOf(asIf, requireNotNull(store.row(ifId)).toIfEntity().window, null, mapOf(asked to requireNotNull(store.row(habitId)).times())), consent)
        val last = steps.filter { it != id }.mapNotNull { store.row(it)?.toStepEntity() }.filter { it.isMember }.maxOfOrNull { it.sortOrder }
        val order = last?.plus(1) ?: 0.0
        if (was == null) {
            writes.merger.created(store, stepRow(ifId, habitId, order, s))
        } else {
            store.put(was.set(MEMBER, s, mapOf("member" to 1L)).set(ORDER, s, mapOf("sort_order" to order)))
        }
    }

    private suspend fun liveHabit(habitId: String): ItemEntity = habitAndTracker(habitId).first

    /**
     * Logs [habitId] at [at], a "yes" unless [yes] says no (SPEC:R83); [occurrence] names which occurrence this
     * Log is for. An older version's number habit Logs its own amount per Log; one with none, or a rating habit,
     * is refused, as there is no value to write.
     */
    suspend fun log(habitId: String, at: LocalDateTime, yes: Boolean = true, occurrence: LocalDateTime? = null): String {
        val (habit, tracker) = habitAndTracker(habitId)
        // One its series does not give is a moved one's new place, which it names by that alone (SPEC:R50).
        val day = occurrence?.let { habit.series(items.liveEditsOf(habitId).map { e -> e.toEdit() }, personal.dayStart())?.name(it)?.day ?: "" }
        val yesNo = tracker.type == TrackerType.BOOLEAN.name
        return trackers.log(
            tracker.id, at, yes = yes.takeIf { yesNo }, number = tracker.defaultNumber.takeIf { yes && !yesNo },
            occurrence = occurrence, habitId = habitId.takeIf { occurrence != null }, occurrenceDay = day,
        )
    }

    suspend fun presence(habitId: String, today: LocalDate): HabitPresence = presenceOf(logsOf(habitId), today, personal.dayStart())

    /** Pauses [habitId] from [from], until [until] or until resumed. */
    suspend fun pause(habitId: String, from: LocalDate, until: LocalDate? = null) =
        writes.edit(ITEM, habitId, SCHEDULE) { mapOf("pause_from" to from.toString(), "pause_until" to until?.toString()) }

    suspend fun resume(habitId: String) = writes.edit(ITEM, habitId, SCHEDULE) { mapOf("pause_from" to null, "pause_until" to null) }

    /**
     * The plan of the week holding [day] (Tendril's planner, ADR 04's PLANNED): every live habit's
     * occurrences, edits applied and paused days gone, placed in the day's time blocks, with the
     * days suggested for each "n a week" habit whose week is not confirmed yet. A habit whose rule
     * this version cannot read is left out, not the whole plan. An occurrence a routine's window holds
     * is left to the routine (SPEC:R221): the routine is the block it runs in. Its days are personal ones
     * (SPEC:R94), so the last one's hours past midnight are read too.
     */
    suspend fun planWeek(day: LocalDate): PlanWeek = planWeek(day, rolledBefore = null)

    /** [planWeek], in which a habit that rolls rolls from its last Log before [rolledBefore], when that is given. */
    private suspend fun planWeek(day: LocalDate, rolledBefore: LocalDateTime?): PlanWeek {
        val dayStart = personal.dayStart()
        val monday = mondayOf(day)
        val week = (0 until 7).map { monday.plus(it, DateTimeUnit.DAY) }
        val from = LocalDateTime(monday, MIDNIGHT)
        val to = LocalDateTime(monday.plus(7, DateTimeUnit.DAY), dayStart)
        val habits = items.liveHabits()
        val edits = items.liveEdits().groupBy({ it.itemId }, { it.toEdit() })
        val states = habitStates(readings, habits.map { HabitRef(it.id, requireNotNull(it.trackerId), it.pauseFrom, it.pauseUntil) }, dayStart, from, to, rolledBefore)
        val routines = routineWindows(habits.map { it.id }.toSet())
        val plan = habits.mapNotNull { h ->
            val recurrence = runCatching { h.recurrence() }.getOrElse { return@mapNotNull null }
            val start = requireNotNull(h.dtstart())
            val state = states.getValue(h.id)
            val mine = edits[h.id].orEmpty()
            val rules = (week + to.date).associateWith { recurrence.inForceOn(it, mine) }
            PlanHabit(
                itemId = h.id,
                rules = rules,
                blockId = h.blockId,
                durationMin = (h.durationMin ?: 0).toInt(),
                setTime = h.startTime != null,
                occurrences = recurrence.occurrencesWithEdits(h.id, start, h.title, h.durationMin, mine, from, to, state.lastDone, dayStart, h.startTime != null)
                    .filter { o -> recurrence.timed(o, mine, h.startTime != null).let { t -> !state.paused(o, t) && ownerOf(o, t, routines[h.id].orEmpty()) == null } },
                pool = week.filter { d ->
                    val r = rules.getValue(d) as? Recurrence.Planned
                    r?.per == Recurrence.Planned.Per.WEEK && d.dayOfWeek in r.days && d >= start.date && !state.pausedOn(d) &&
                        mine.none { it.changes.skip == true && it.reaches(LocalDateTime(d, start.time)) }
                },
                confirmed = mine.any { it.scope == EditScope.WEEK && it.date == monday && it.changes.weekDays != null },
                sortOrder = h.sortOrder ?: 0.0,
            )
        }
        return planWeek(monday, blocks(), plan, dayStart)
    }

    /** For each of [live], the routines with a window it is a step of, with those windows (SPEC:R221). */
    private suspend fun routineWindows(live: Set<String>): Map<String, List<Pair<String, RoutineWindow>>> {
        val steps = items.memberSteps().filter { it.habitId in live }
        val windows = steps.map { it.ifId }.distinct().chunked(StagedStore.CHUNK).flatMap { items.ifs(it) }.mapNotNull { r -> r.window?.let { r.id to it } }.toMap()
        return steps.filter { it.ifId in windows }.groupBy({ it.habitId }, { it.ifId to windows.getValue(it.ifId) })
    }

    /**
     * For each routine with a window, the occurrences of [live] steps its run on the personal day [day]
     * holds (SPEC:R223), those Logged that day too: the run is filed on the personal day its window
     * starts (SPEC:R232), so a run past midnight holds the next morning's occurrences up to its end.
     */
    private suspend fun heldOn(day: LocalDate, live: Map<String, ItemEntity>, steps: List<RoutineStepEntity>, windows: Map<String, RoutineWindow>): Map<String, List<Held>> {
        val routines = steps.filter { it.ifId in windows }.groupBy({ it.habitId }, { it.ifId to windows.getValue(it.ifId) })
        val habits = routines.keys.map { live.getValue(it) }
        val from = LocalDateTime(day, MIDNIGHT)
        val to = LocalDateTime(day.plus(2, DateTimeUnit.DAY), MIDNIGHT)
        val edits = items.liveEdits().groupBy({ it.itemId }, { it.toEdit() })
        val dayStart = personal.dayStart()
        val states = habitStates(
            readings, habits.map { HabitRef(it.id, requireNotNull(it.trackerId), it.pauseFrom, it.pauseUntil) }, dayStart, from, to, rolledBefore = LocalDateTime(day, dayStart),
        )
        val held = mutableMapOf<String, MutableList<Held>>()
        habits.forEach { h ->
            val recurrence = runCatching { h.recurrence() }.getOrElse { return@forEach }
            val mine = edits[h.id].orEmpty()
            val state = states.getValue(h.id)
            recurrence.occurrencesWithEdits(h.id, requireNotNull(h.dtstart()), h.title, h.durationMin, mine, from, to, state.lastDone, dayStart, h.startTime != null).forEach { o ->
                val timed = recurrence.timed(o, mine, h.startTime != null)
                val owner = ownerOf(o, timed, routines.getValue(h.id)) ?: return@forEach
                val window = windows.getValue(owner)
                val opened = if (window.runDay(o.at.dayOfWeek, o.at.time.takeIf { timed }) == o.at.dayOfWeek) o.at.date else o.at.date.plus(-1, DateTimeUnit.DAY)
                val run = if (timed) dayOf(LocalDateTime(opened, window.start ?: o.at.time), dayStart) else opened
                if (run == day && !state.paused(o, timed)) held.getOrPut(owner) { mutableListOf() } += Held(h.id, o, timed)
            }
        }
        return held
    }

    /**
     * The personal day [day]'s habits as Habits lists them (SPEC:R251): each time block's in the day's order, from its start
     * hour, those at a time no block holds where that time falls among them, and last those at any time. A
     * routine's steps sit under its header, where its window starts or, with no window, where its first step
     * falls; a lone habit's if is on its row; one that rolls is due by its Logs of the days before, so the day's
     * own Log marks it done and leaves it there. Rows [filter] hides are left out, a routine keeping its header
     * while it hides any (SPEC:R223), and Logged rows are folded into [HabitsDay.done].
     */
    suspend fun day(day: LocalDate, filter: Energy): HabitsDay {
        val dayStart = personal.dayStart()
        val plan = planWeek(day, rolledBefore = LocalDateTime(day, dayStart)).days.single { it.date == day }
        val live = items.liveHabits().associateBy { it.id }
        val names = items.liveBlocks().associate { it.id to it.name }
        val ifs = ifs()
        val windows = ifs.mapNotNull { f -> f.window?.let { f.id to it } }.toMap()
        val held = heldOn(day, live, items.memberSteps().filter { it.habitId in live }, windows)

        /** How far into the personal day [minute] of the clock is (SPEC:R94); none comes after them all. */
        fun inDay(minute: Int?) = minute?.let { (it - dayStart.hour * 60 - dayStart.minute).mod(MINUTES_A_DAY) } ?: MINUTES_A_DAY
        /** Where [block] opens in the personal day: at its head when the day starts within it, as a Morning from 06:30 does in a day from 07:00. */
        fun opens(block: TimeBlock) = if (dayStart.hour * 60 + dayStart.minute in block.start until block.end) 0 else inDay(block.start)
        // The day's places in order: the blocks as they open at the odd numbers, what falls between them at the even ones, and any time last.
        val blocks = plan.blocks.map { it.block }.sortedBy(::opens)
        val anyTime = blocks.size * 2 + 1
        fun placeOf(blockId: String) = blocks.indexOfFirst { it.id == blockId } * 2 + 1
        fun placeAt(minute: Int) = plan.blocks.firstOrNull { minute >= it.block.start && minute < it.block.end }?.let { placeOf(it.block.id) }
            ?: (blocks.count { opens(it) <= inDay(minute) } * 2)

        // Every occurrence of the day and where it goes: a place and, held by a run, a routine.
        class Spot(val habitId: String, val o: Occurrence, val minute: Int?, val place: Int, val order: Int, val routine: String?)
        val spots = mutableListOf<Spot>()
        plan.blocks.forEach { pb -> (pb.timed + pb.flexible).forEach { p -> spots += Spot(p.itemId, p.occurrence, p.minute, placeOf(pb.block.id), spots.size, null) } }
        (plan.outside + plan.anyTime).forEach { p -> spots += Spot(p.itemId, p.occurrence, p.minute, p.minute?.let(::placeAt) ?: anyTime, spots.size, null) }
        held.forEach { (ifId, run) ->
            val home = windows.getValue(ifId).start?.let { placeAt(it.hour * 60 + it.minute) } ?: anyTime
            run.forEach { h -> spots += Spot(h.habitId, h.occurrence, h.occurrence.at.time.takeIf { h.timed }?.let { it.hour * 60 + it.minute }, home, spots.size, ifId) }
        }

        // A routine with no window holds its steps' rows wherever they fall; a habit in two shows under the first.
        val looseRoutine = ifs.filter { it.isRoutine && it.window == null }.flatMap { f -> f.steps.map { it.habitId to f.id } }
            .groupBy({ it.first }, { it.second }).mapValues { (_, f) -> f.min() }
        val cueOf = ifs.filter { !it.isRoutine }.flatMap { f -> f.steps.map { it.habitId to Cue(f.connective, f.premise) } }.toMap()
        val edits = readChunked(live.keys.toList()) { items.liveEditsOfItems(it) }.groupBy({ it.itemId }, { it.toEdit() })
        val states = habitStates(
            readings, live.values.map { HabitRef(it.id, requireNotNull(it.trackerId), it.pauseFrom, it.pauseUntil) }, dayStart,
            LocalDateTime(day, MIDNIGHT), LocalDateTime(day.plus(1, DateTimeUnit.DAY), MIDNIGHT),
        )
        fun sorted(of: List<Spot>) = of.sortedWith(compareBy({ it.place }, { inDay(it.minute) }, { it.order }))

        class Placed(val line: HabitLine, val spot: Spot, val routine: String?)
        val placed = spots.groupBy { it.habitId }.flatMap { (id, mine) ->
            val h = live.getValue(id)
            val ordered = sorted(mine)
            val open = states.getValue(id).unlogged(ordered.map { it.o }, h.series(edits[id].orEmpty(), dayStart)) { o -> ordered.first { it.o == o }.minute != null }.toSet()
            ordered.map { s ->
                val line = HabitLine(
                    id, h.title, s.o.original ?: s.o.at, s.minute?.let { s.o.at.time }, s.minute != null, cueOf[id], s.o !in open, h.energyLevel(),
                    s.o.at.takeIf { s.o.original != null },
                )
                Placed(line, s, s.routine ?: looseRoutine[id])
            }
        }
        val shown = placed.filter { it.line.energy.shownUnder(filter) }

        val entries = mutableMapOf<Int, MutableList<Pair<Int, HabitEntry>>>()
        fun key(s: Spot) = inDay(s.minute) * spots.size + s.order
        placed.filter { it.routine == null && it.line.energy.shownUnder(filter) && !it.line.done }.forEach { p ->
            entries.getOrPut(p.spot.place) { mutableListOf() } += key(p.spot) to HabitEntry.Single(p.line)
        }
        val ifById = ifs.associateBy { it.id }
        placed.filter { it.routine != null }.groupBy { it.routine!! }.forEach { (ifId, mine) ->
            val f = ifById.getValue(ifId)
            val first = sorted(mine.map { it.spot }).first()
            val visible = mine.filter { it.line.energy.shownUnder(filter) }
            val steps = sorted(visible.filter { !it.line.done }.map { it.spot }).map { s -> visible.first { it.spot == s }.line.copy(cue = null) }
            if (steps.isEmpty() && visible.size == mine.size) return@forEach
            val at = inDay(f.window?.start?.let { it.hour * 60 + it.minute } ?: first.minute)
            // A step is a habit, however many of its times the routine holds (SPEC:R221).
            fun List<Placed>.steps() = distinctBy { it.spot.habitId }.size
            entries.getOrPut(first.place) { mutableListOf() } += at * spots.size + first.order to
                HabitEntry.Routine(ifId, f.name, Cue(f.connective, f.premise), steps, visible.steps(), mine.steps())
        }
        return HabitsDay(
            day, filter,
            entries.keys.sorted().map { place ->
                val block = blocks.getOrNull(place / 2)?.id?.takeIf { place % 2 == 1 }
                HabitSection(block, block?.let(names::get), entries.getValue(place).sortedBy { it.first }.map { it.second }, anyTime = place == anyTime)
            },
            sorted(shown.filter { it.line.done }.map { it.spot }).map { s -> shown.first { it.spot == s }.line },
        )
    }

    /**
     * Takes back [habitId]'s Log of [occurrence] (SPEC:R251): every live Log naming it (SPEC:R88), so one made on another
     * device goes too; when none names it, the Log naming none that counted it, the latest of its personal day
     * ([timed]: the day its time counts for). A [moved] occurrence is also taken back by a Log naming where it
     * now falls, and its day is the one it falls on. An older version's number or rating habit, done by any Log
     * of its day, loses the day's latest. False when there was none.
     */
    suspend fun unlog(habitId: String, occurrence: LocalDateTime, timed: Boolean, moved: LocalDateTime? = null): Boolean {
        var any = false
        writes.write({
            val (habit, tracker) = habitAndTracker(habitId)
            val presence = readings.liveReadingsOf(listOf(tracker.id)).filter { it.toLog().isPresence }
            val dayStart = personal.dayStart()
            val falls = moved ?: occurrence
            val day = if (timed) dayOf(falls, dayStart) else falls.date
            val series = habit.series(items.liveEditsOf(habitId).map { it.toEdit() }, dayStart)
            val by = OccurrenceRecords(series, presence.filter { it.occurrence != null }) { it.nameFor(habitId) }
            val named = (by.of(occurrence) + presence.filter { r -> moved != null && r.occurrence?.let(LocalDateTime::parse) == moved }).distinctBy { it.id }
            val going = named.ifEmpty {
                listOfNotNull(presence.filter { (it.occurrence == null || it.boolValue == null) && dayOf(LocalDateTime.parse(it.at), dayStart) == day }.maxByOrNull { Stamp(it.hlc, it.device) })
            }
            any = going.isNotEmpty()
            mapOf(TRACKER_READING to going.map { it.id })
        }) { store, targets ->
            val s = clock.tick()
            for (id in targets.getValue(TRACKER_READING)) store.put(requireNotNull(store.row(id)) { "no Log $id" }.edit(WHOLE, s, mapOf("deleted_at" to s.hlc)))
        }
        return any
    }

    /** The live time blocks, in their order. */
    suspend fun blocks(): List<TimeBlock> = items.liveBlocks().map { it.toBlock() }

    suspend fun addBlock(start: Int, end: Int, name: String, icon: String? = null, hue: Int? = null): String {
        val id = newId()
        val position = items.liveBlocks().maxOfOrNull { it.position + 1 } ?: 0
        writes.write(mapOf(HABIT_BLOCK to listOf(id))) { store ->
            writes.merger.created(store, Row(HABIT_BLOCK, id, mapOf(WHOLE to Group(clock.tick(), mapOf(
                "name" to name, "start_minute" to start.toLong(), "end_minute" to end.toLong(), "position" to position, "icon" to icon,
                "hue" to hue?.toLong(), "overrides" to null, "deleted_at" to null,
            )))))
        }
        return id
    }

    /**
     * Gives [blockId] new usual times, or new times on [on] those weekdays only. Weekday times stay
     * until retimed: a block retimed for weekends keeps those hours when its usual ones change.
     */
    suspend fun retimeBlock(blockId: String, start: Int, end: Int, on: Set<DayOfWeek> = emptySet()) = writes.write(mapOf(HABIT_BLOCK to listOf(blockId))) { store ->
        val row = requireNotNull(store.row(blockId)) { "no block $blockId" }
        val values = if (on.isEmpty()) {
            mapOf("start_minute" to start.toLong(), "end_minute" to end.toLong())
        } else {
            val kept = Overrides.parse(row.groups.getValue(WHOLE).values["overrides"] as String?)
                .mapNotNull { o -> (o.days - on).takeIf { it.isNotEmpty() }?.let { o.copy(days = it) } }
            mapOf("overrides" to Overrides.format(kept + BlockOverride(on, start, end)))
        }
        store.put(row.edit(WHOLE, clock.tick(), values))
    }

    suspend fun renameBlock(blockId: String, name: String) = writes.edit(HABIT_BLOCK, blockId, WHOLE) { mapOf("name" to name) }

    /** Deletes [blockId]; habits in it are then placed at any time of the day, as in Tendril. */
    suspend fun deleteBlock(blockId: String) = writes.edit(HABIT_BLOCK, blockId, WHOLE) { s -> mapOf("deleted_at" to s.hlc) }

    private suspend fun logsOf(habitId: String): List<Log> = trackers.logs(habitAndTracker(habitId).second.id)

    /** The live habit and its live tracker: a habit whose tracker was deleted (on any device) is deleted too. */
    private suspend fun habitAndTracker(habitId: String) = run {
        val habit = requireNotNull(items.items(listOf(habitId)).singleOrNull()?.takeIf { it.kind == ItemKind.HABIT.name && it.deletedAt == null }) { "no habit $habitId" }
        habit to requireNotNull(readings.trackers(listOf(requireNotNull(habit.trackerId))).singleOrNull()?.takeIf { it.deletedAt == null }) { "habit $habitId has no tracker" }
    }
}

/**
 * What decides a habit's occurrences beyond its rule (ADR 06): the day of its last presence Log,
 * which a rolling habit rolls from; its pause; and which occurrences are already Logged. All by the
 * personal day ([dayStart]): a timed occurrence's is the day its time counts for, a whole-day
 * one's is its own date (`timed`, from the series and its edits). [counted] holds the days an older
 * version's number or rating habit has any Log, which is all it takes to be done (SPEC:R82).
 */
internal class HabitState(
    val lastDone: LocalDate?,
    private val pauseFrom: LocalDate?,
    private val pauseUntil: LocalDate?,
    private val dayStart: LocalTime,
    private val named: List<OccurrenceName>,
    private val unnamedPerDay: Map<LocalDate, Int>,
    private val counted: Set<LocalDate>,
) {
    fun pausedOn(day: LocalDate): Boolean = pauseFrom != null && day >= pauseFrom && (pauseUntil == null || day <= pauseUntil)

    fun paused(o: Occurrence, timed: Boolean): Boolean = pausedOn(dayOf(o, timed))

    private fun dayOf(o: Occurrence, timed: Boolean): LocalDate = if (timed) dayOf(o.at, dayStart) else o.at.date

    /**
     * [occurrences] (in time order) less those already Logged: one a presence Log names, as [series] has it since its
     * time changed (SPEC:R88), and for each Log that names none, the first other occurrence of its day. Three doses a
     * day, one Logged, leave two.
     */
    fun unlogged(occurrences: List<Occurrence>, series: Series? = null, timed: (Occurrence) -> Boolean): List<Occurrence> {
        val left = unnamedPerDay.toMutableMap()
        val by = OccurrenceRecords(series, named) { it }
        return occurrences.filter { o ->
            if (by.has(o) || named.any { it.at == o.at }) return@filter false
            val day = dayOf(o, timed(o))
            if (day in counted) return@filter false
            val n = left[day] ?: 0
            if (n > 0) left[day] = n - 1
            n == 0
        }
    }

    companion object {
        val NONE = HabitState(null, null, null, LocalTime(0, 0), emptyList(), emptyMap(), emptySet())
    }
}

/** A habit as [habitStates] reads it: its tracker, whose Logs it counts, and its own pause. */
internal class HabitRef(val id: String, val trackerId: String, val pauseFrom: String?, val pauseUntil: String?)

/**
 * The [HabitState] of each of [habits] over `[from, to)`, by habit id: the last presence from one
 * query, and only the Logs of that window (a day either side, for the personal day). Habits that
 * share a tracker share its Logs, each with its own pause. Given [rolledBefore], the last presence is
 * the one before it: what a rolling habit was due by when that day began.
 */
internal suspend fun habitStates(
    dao: TrackerDao,
    habits: Collection<HabitRef>,
    dayStart: LocalTime,
    from: LocalDateTime,
    to: LocalDateTime,
    rolledBefore: LocalDateTime? = null,
): Map<String, HabitState> {
    val ids = habits.map { it.trackerId }.distinct()
    if (ids.isEmpty()) return emptyMap()
    val last = ids.chunked(StagedStore.CHUNK).flatMap { dao.lastPresence(it, rolledBefore?.toString()) }.associate { it.trackerId to dayOf(LocalDateTime.parse(it.at), dayStart) }
    val lo = LocalDateTime(from.date.plus(-1, DateTimeUnit.DAY), from.time).toString()
    val hi = LocalDateTime(to.date.plus(1, DateTimeUnit.DAY), to.time).toString()
    val logs = ids.chunked(StagedStore.CHUNK).flatMap { dao.presenceBetween(it, lo, hi) }.groupBy { it.trackerId }
    return habits.associate { h ->
        val window = logs[h.trackerId].orEmpty()
        h.id to HabitState(
            lastDone = last[h.trackerId],
            pauseFrom = h.pauseFrom?.let(LocalDate::parse),
            pauseUntil = h.pauseUntil?.let(LocalDate::parse),
            dayStart = dayStart,
            named = window.filter { it.occurrence != null }.map { it.nameFor(h.id) },
            unnamedPerDay = window.filter { it.occurrence == null }.groupingBy { dayOf(LocalDateTime.parse(it.at), dayStart) }.eachCount(),
            counted = window.filter { it.boolValue == null }.map { dayOf(LocalDateTime.parse(it.at), dayStart) }.toSet(),
        )
    }
}

/**
 * The occurrence of [habitId] this Log names. It names another habit's on the same tracker, or one from before Schema 37
 * whose habit is not known, by its date-time alone: a day followed to the wrong habit would silence it.
 */
private fun TrackerReadingEntity.nameFor(habitId: String) = OccurrenceName(LocalDateTime.parse(requireNotNull(occurrence)), if (this.habitId == habitId) occurrenceDay else "")

/**
 * The routine of [routines] an occurrence [o] belongs to (SPEC:R221): the one whose window holds it, a
 * timed window before an all-day one, then the earlier window; an untimed occurrence is held by any
 * window on its day. Null when none holds it.
 */
internal fun ownerOf(o: Occurrence, timed: Boolean, routines: List<Pair<String, RoutineWindow>>): String? =
    routines.filter { (_, w) -> w.contains(o.at.dayOfWeek, if (timed) o.at.time else null) }
        .minWithOrNull(compareBy({ it.second.allDay }, { it.second.start }, { it.first }))?.first
