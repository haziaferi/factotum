package com.hazia.factotum.core.sync

/** What the merge reads and writes on this device; the importer in `:data` stages it over the database. */
interface SyncStore {
    fun row(id: String): Row?
    fun put(row: Row)
    fun remove(id: String)

    /**
     * The purge registry (ADR 01): the stamp of [id]'s purge, if it was purged. It does not expire;
     * only an edit later than the purge, bringing the row back, removes it (SPEC:R28); the store that
     * removes one owes a read of every folder file again, its own too, kept until that read is done.
     */
    fun purge(id: String): Stamp?
    fun putPurge(id: String, stamp: Stamp)
    fun removePurge(id: String)

    /** The last stamp both sides agreed on for an asking group; local only, never synced. */
    fun base(id: String, group: String): Stamp?
    fun putBase(id: String, group: String, stamp: Stamp)

    /** A clash a person must settle: [theirs] waits beside the local group, which is left as it is. */
    fun ask(id: String, group: String, theirs: Group)
    fun asked(id: String, group: String): Group?
    fun clearAsk(id: String, group: String)

    /** A version a keep-loser group lost to a later one: kept for the person to recover (ADR 12). */
    fun lost(row: Row, group: String, loser: Group)
}

/**
 * Applies a peer's rows and purge registry (ADR 01, hybrid+).
 *
 * Each group takes the higher stamp, except a group in [askGroups] that both sides changed since
 * their base to different values: that one is left alone and handed to a person. A group in
 * [keepLoserGroups] (ADR 12, a page's text) takes the later version even then, and the version it
 * replaced goes to [SyncStore.lost], so nothing typed is lost. A purge holds against every row that
 * has not been edited since it, and a row purged more than once is held to its latest purge.
 */
class Merger(private val clock: HybridClock, private val askGroups: Set<String>, private val keepLoserGroups: Set<String> = emptySet()) {

    private val baseGroups = askGroups + keepLoserGroups

    /** A row created on this device: its creation is the base both sides start from. */
    fun created(store: SyncStore, row: Row) {
        store.put(row)
        baseGroups.forEach { g -> row.groups[g]?.let { store.putBase(row.id, g, it.stamp) } }
    }

    /**
     * A group added on this device to a row made before the group existed (or without it): its
     * first version is the base, as [created] makes one, so a later version from a peer that has
     * seen it is no clash.
     */
    fun added(store: SyncStore, id: String, group: String) {
        if (group in baseGroups) requireNotNull(store.row(id)?.groups?.get(group)) { "row $id has no group $group" }.let { store.putBase(id, group, it.stamp) }
    }

    /** "Delete forever": the row goes, and its purge travels so no peer brings it back. */
    fun purge(store: SyncStore, id: String) {
        store.putPurge(id, clock.tick())
        store.remove(id)
    }

    /**
     * [own] says the rows come from this device's own files (SPEC:R34): a version there no newer than
     * the one it holds is its own writing echoed back, which no other side has seen, so it must
     * neither move a base nor be asked about as a peer's change.
     */
    fun import(store: SyncStore, rows: Iterable<Row>, purges: Map<String, Stamp>, own: Boolean = false) {
        purges.values.forEach(clock::observe)
        // The registry keeps each row's latest delete forever (SPEC:R27): one held already or an earlier
        // one brings nothing, and a later one raises the entry, so an edit made between two deletes
        // never brings the row back, whichever order they arrive in.
        for ((id, stamp) in purges) {
            val known = store.purge(id)
            if (known != null && stamp <= known) continue
            store.putPurge(id, stamp)
            val local = store.row(id) ?: continue
            if (local.newest > stamp) store.removePurge(id) else store.remove(id)
        }
        val read = mutableSetOf<String>()
        for (incoming in rows) {
            incoming.groups.values.forEach { clock.observe(it.stamp) }
            val again = !read.add(incoming.id)
            val purge = store.purge(incoming.id)
            if (purge != null) {
                if (incoming.newest <= purge) continue
                store.removePurge(incoming.id)
            }
            val local = store.row(incoming.id)
            if (local == null) {
                created(store, incoming)
            } else {
                val merged = mergeRow(store, local, incoming, own, again)
                if (merged != local) store.put(merged)
            }
        }
    }

    /**
     * This version, with the fields only [theirs] still has when both are one write, under one stamp (SPEC:R41): a
     * device of an older version passes a version on without the fields it does not know. A field missing here
     * altogether is one this device does not know itself, unless the row came in this same read ([raw]), as its line
     * had it. Two devices can each write the app's own stamp, so one of those says nothing about the fields.
     */
    private fun Group.filledFrom(theirs: Group, raw: Boolean): Group {
        if (stamp != theirs.stamp || !stamp.byHand) return this
        val dropped = theirs.values.filter { (k, v) -> v != null && values[k] == null && (raw || k in values) }
        return if (dropped.isEmpty()) this else copy(values = values + dropped)
    }

    private fun mergeRow(store: SyncStore, local: Row, incoming: Row, own: Boolean, again: Boolean): Row {
        val merged = local.groups.toMutableMap()
        for ((name, theirs) in incoming.groups) {
            val mine = merged[name]?.filledFrom(theirs, raw = again)?.also { merged[name] = it }
            if (mine == null) {
                // A group newer than the line that made the row here: theirs is where both start from.
                merged[name] = theirs
                if (name in baseGroups) store.putBase(local.id, name, theirs.stamp)
                continue
            }
            // Read as a peer's, the same version would make a later change from a peer look uncontested
            // ("both changed it alike"), and an earlier one would ask about the device's own two edits.
            if (own && theirs.stamp <= mine.stamp) continue
            if (name !in baseGroups) {
                if (theirs.stamp > mine.stamp) merged[name] = theirs
                continue
            }
            val base = store.base(local.id, name)
            // A version no newer than the base, such as one a log replays, brings nothing: it must
            // not move the base, or a later change from the other side would look uncontested.
            if (base != null && theirs.stamp <= base) continue
            // This device's own earlier change, passed back by another before that one had the later: nobody changed it there.
            if (name in askGroups && theirs.stamp.device == clock.device && theirs.stamp < mine.stamp) continue
            if (name in keepLoserGroups) {
                val winner = if (theirs.stamp > mine.stamp) theirs else mine
                // Both changed it since the base, to different text: the earlier is kept, not dropped.
                if (mine.stamp != base && mine.values != theirs.values) store.lost(local.copy(groups = merged), name, if (winner === theirs) mine else theirs)
                merged[name] = winner
                // The base is the newest version read from a peer, not the winner: a local version
                // that won is still this device's own, and must meet a third device's text as a clash.
                store.putBase(local.id, name, theirs.stamp)
                continue
            }
            if (mine.stamp != base && mine.values != theirs.values && theirs.settles != mine.stamp) {
                // A replay older than the version already waiting must not replace it.
                if ((store.asked(local.id, name)?.stamp ?: theirs.stamp) <= theirs.stamp) store.ask(local.id, name, theirs)
                continue
            }
            // Only they changed it since the base, both changed it alike, or theirs answers the clash.
            val winner = if (theirs.stamp > mine.stamp) theirs else mine
            merged[name] = winner
            if (winner.stamp != base) store.putBase(local.id, name, winner.stamp)
            if (store.asked(local.id, name) != null) store.clearAsk(local.id, name)
        }
        return local.copy(groups = merged)
    }

    /**
     * "Keep mine": the local group is re-stamped so it wins everywhere, settling the pending clash.
     * The base becomes their stamp, the last one both sides have seen; a further change is asked again.
     */
    fun keepMine(store: SyncStore, id: String, group: String) {
        val (local, theirs) = pending(store, id, group)
        clock.observe(theirs.stamp)
        val mine = local.groups.getValue(group).copy(stamp = clock.tick(), settles = theirs.stamp)
        store.put(local.copy(groups = local.groups + (group to mine)))
        store.putBase(id, group, theirs.stamp)
        store.clearAsk(id, group)
    }

    /**
     * "Take theirs": the other side's group replaces the local one, stamp and all when theirs is the
     * newer. When theirs is the older, it is re-stamped as "keep mine" is, settling the local version
     * it replaces: a device that already took that newer version would skip the older one as old news.
     * The base is the newer of the two, the last version both sides have seen.
     */
    fun takeTheirs(store: SyncStore, id: String, group: String) {
        val (local, theirs) = pending(store, id, group)
        val mine = local.groups.getValue(group)
        val taken = if (theirs.stamp > mine.stamp) theirs else {
            clock.observe(mine.stamp)
            theirs.copy(stamp = clock.tick(), settles = mine.stamp)
        }
        store.put(local.copy(groups = local.groups + (group to taken)))
        store.putBase(id, group, maxOf(theirs.stamp, mine.stamp))
        store.clearAsk(id, group)
    }

    /**
     * Settles a clash with no person: [settled] works the group out from the two versions, mine and
     * theirs, and must give every device the same group whichever side it holds. The base is their
     * stamp, as for [keepMine], so a third device's version still meets this one as a clash.
     */
    fun settle(store: SyncStore, id: String, group: String, settled: (Group, Group) -> Group) {
        val (local, theirs) = pending(store, id, group)
        store.put(local.copy(groups = local.groups + (group to settled(local.groups.getValue(group), theirs))))
        store.putBase(id, group, theirs.stamp)
        store.clearAsk(id, group)
    }

    /** "Keep both": keep mine, and their version becomes a new row with [newId] and fresh stamps. */
    fun keepBoth(store: SyncStore, id: String, group: String, newId: String): Row {
        val (local, theirs) = pending(store, id, group)
        keepMine(store, id, group)
        val stamp = clock.tick()
        val copy = Row(local.table, newId, (local.groups + (group to theirs)).mapValues { (_, g) -> Group(stamp, g.values) })
        created(store, copy)
        return copy
    }

    private fun pending(store: SyncStore, id: String, group: String): Pair<Row, Group> =
        requireNotNull(store.row(id)) { "no row $id" } to
            requireNotNull(store.asked(id, group)) { "no clash pending on $id/$group" }
}
