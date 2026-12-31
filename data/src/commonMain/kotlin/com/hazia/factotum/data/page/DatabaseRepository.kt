package com.hazia.factotum.data.page

import com.hazia.factotum.core.formula.FormulaAst
import com.hazia.factotum.core.formula.FormulaNode
import com.hazia.factotum.core.formula.FormulaPropertyKind
import com.hazia.factotum.core.formula.FormulaSyntaxError
import com.hazia.factotum.core.formula.FormulaType
import com.hazia.factotum.core.formula.FormulaValue
import com.hazia.factotum.core.formula.RollupAggregation
import com.hazia.factotum.core.formula.checkAllFormulas
import com.hazia.factotum.core.formula.evaluateFormula
import com.hazia.factotum.core.formula.formatNumber
import com.hazia.factotum.core.formula.formulasOnCycles
import com.hazia.factotum.core.formula.parseFormula
import com.hazia.factotum.core.formula.propertyReferences
import com.hazia.factotum.core.formula.rewriteKeys
import com.hazia.factotum.core.formula.rewriteKeysMapped
import com.hazia.factotum.core.formula.rollup
import com.hazia.factotum.core.formula.toCellText
import com.hazia.factotum.core.page.keyAfter
import com.hazia.factotum.core.page.keyBetween
import com.hazia.factotum.core.recurrence.Interval
import com.hazia.factotum.core.sync.Group
import com.hazia.factotum.core.sync.Row
import com.hazia.factotum.core.sync.Stamp
import com.hazia.factotum.core.sync.byHand
import com.hazia.factotum.data.FactotumDatabase
import com.hazia.factotum.data.LocalWrites
import com.hazia.factotum.data.label.labelKey
import com.hazia.factotum.data.label.nfc
import com.hazia.factotum.data.label.resolver
import com.hazia.factotum.data.sync.StagedStore
import com.hazia.factotum.data.sync.readChunked
import kotlinx.datetime.LocalDate

data class Property(val id: String, val name: String, val type: PropertyType)

/** A formula refused when written: its message, in property names, and where in what was typed it points, if anywhere. */
class FormulaInputException(message: String, val position: Int?) : IllegalArgumentException(message)

data class SelectOption(val id: String, val name: String, val color: Long?)

/**
 * A cell as read under its property's type now (a type change rewrites no value, owner 2026-10-03):
 * [text] for the text types and the names of the options, [number], [date] and [checked] when the
 * stored text reads as one, and [options] the live options picked, merged ones read as their target.
 * A relation's [pages] are the linked pages, whatever their state ([DatabaseRepository.pageStates]).
 * A [fixed] cell is shown, not edited: a task's repeat richer than an interval (rows as tasks).
 */
data class Cell(val text: String?, val number: Double?, val date: LocalDate?, val checked: Boolean, val options: List<String>, val pages: List<String> = emptyList(), val fixed: Boolean = false)

data class DatabaseRow(val pageId: String, val title: String, val cells: Map<String, Cell>)

/** A Board column: the rows whose Select is [optionId], or that have none ([optionId] null, first). */
data class BoardColumn(val optionId: String?, val rows: List<DatabaseRow>)

data class View(
    val id: String, val name: String, val type: ViewType, val groupBy: String?, val dateProperty: String?, val endDateProperty: String?,
    val shown: List<String>?, val sortProperty: String?, val sortDescending: Boolean, val filterProperty: String?, val filterOp: FilterOp?, val filterValue: String?,
)

/**
 * Tendril's page databases (ADR 12, slice 12b): a database page, its properties, a Select's options
 * as rows, each page's values, and views. Its rows are the pages made in it (its sub-pages) and the
 * pages carrying its doorway label (owner, 2026-10-03). Every row syncs per ADR 01 group; a cell is
 * kept when a sync replaces it, like a block's text (ADR 12).
 */
internal class DatabaseRepository(
    private val db: FactotumDatabase,
    private val writes: LocalWrites,
    private val newId: () -> String,
    private val pages: PageRepository,
) {
    private val dao = db.databaseDao()
    private val pageDao = db.pageDao()
    private val labels = db.labelDao()
    private val links = db.linkDao()
    private val clock = writes.clock

    /** A new database page under [parentId], with one table view. */
    suspend fun create(title: String, parentId: String? = null): String {
        val id = newId()
        val view = newId()
        writes.write({
            parentId?.let { p -> require(live(p).isTemplate != true) { "nothing goes under a template" } }
            mapOf(PAGE to listOf(id), PAGE_DATABASE to listOf(shellId(id)), PAGE_VIEW to listOf(view))
        }) { store, _ ->
            val s = clock.tick()
            writes.merger.created(store, newPageRow(id, s, title, null, parentId, DATABASE_KIND))
            writes.merger.created(store, Row(PAGE_DATABASE, shellId(id), mapOf(
                MADE to Group(s, mapOf("page_id" to id)),
                DOORWAY to Group(s, mapOf("label_id" to null)),
                LOOK to Group(s, mapOf("hue" to null)),
            )))
            writes.merger.created(store, newView(view, id, s, "Table", ViewType.TABLE, keyBetween(null, null)))
        }
        return id
    }

    /** The label whose pages are rows too (ADR 08's doorway), or none. */
    suspend fun setDoorway(databaseId: String, labelId: String?) = writes.write({
        shell(databaseId)
        labelId?.let { l -> require(labels.labels(listOf(l)).singleOrNull()?.takeIf { it.deletedAt == null } != null) { "no label $l" } }
        mapOf(PAGE_DATABASE to listOf(shellId(databaseId)))
    }) { store, _ -> store.put(requireNotNull(store.row(shellId(databaseId))).edit(DOORWAY, clock.tick(), mapOf("label_id" to labelId))) }

    suspend fun setHue(databaseId: String, hue: Int?) {
        require(hue == null || hue in 0..359) { "a hue is 0 to 359" }
        writes.write({ shell(databaseId); mapOf(PAGE_DATABASE to listOf(shellId(databaseId))) }) { store, _ ->
            store.put(requireNotNull(store.row(shellId(databaseId))).edit(LOOK, clock.tick(), mapOf("hue" to hue?.toLong())))
        }
    }

    /** The database's rows: the pages made in it and the pages carrying its doorway label, by id (a ULID begins with the time it was made). */
    suspend fun members(databaseId: String): List<String> {
        val shell = shell(databaseId)
        val made = pageDao.childrenOf(databaseId).filter { it.deletedAt == null && it.isTemplate != true }.map { it.id }
        val all = labels.allLabels()
        val r = resolver(all)
        val doorway = shell.labelId?.let(r)
        val labelled = if (doorway == null) emptyList() else {
            val carrying = readChunked(all.map { it.id }.filter { r(it) == doorway }) { pageDao.pagesLabelled(it) }.map { it.pageId }.distinct()
            readChunked(carrying) { pageDao.pages(it) }.filter { it.deletedAt == null && it.isTemplate != true && it.id != databaseId }.map { it.id }
        }
        return (made + labelled).distinct().sorted()
    }

    /** How the pages a relation shows read: live, in the Trash (marked), deleted for good (a placeholder), or not here yet (owner, 2026-10-03). */
    suspend fun pageStates(ids: List<String>): Map<String, PageState> = pageStates(db, ids)

    /**
     * A relation from [databaseId] to [targetDatabaseId], always two-way (owner, 2026-10-03): a
     * column here named [name], and a matching one there named after this database, both last, in
     * one write. A relation within one database is two columns in it.
     */
    suspend fun addRelation(databaseId: String, name: String, targetDatabaseId: String): String {
        val forward = newId()
        val reverse = newId()
        var keys = "" to ""
        var title = ""
        writes.write({
            shell(databaseId)
            shell(targetDatabaseId)
            title = pageDao.pages(listOf(databaseId)).single().title.ifBlank { "Related" }
            val here = keyBetween(dao.propertiesOf(databaseId).maxOfOrNull { it.sortKey }, null)
            val there = if (targetDatabaseId == databaseId) keyBetween(here, null) else keyBetween(dao.propertiesOf(targetDatabaseId).maxOfOrNull { it.sortKey }, null)
            keys = here to there
            mapOf(PROPERTY to listOf(forward, reverse))
        }) { store, _ ->
            val s = clock.tick()
            writes.merger.created(store, relationColumn(forward, databaseId, checkedName(name), keys.first, targetDatabaseId, reverse, s))
            writes.merger.created(store, relationColumn(reverse, targetDatabaseId, title, keys.second, databaseId, forward, s))
        }
        return forward
    }

    /**
     * A formula column, last (Tendril's): [expression] names properties as a person does, and is
     * stored with their ids, so a rename never breaks it (owner, 2026-10-03). A formula with an error,
     * or one that makes a cycle, is refused with its message.
     */
    suspend fun addFormula(databaseId: String, name: String, expression: String): String {
        val id = newId()
        var stored = ""
        var key = ""
        writes.write({
            shell(databaseId)
            stored = checkedFormula(databaseId, id, checkedName(name), expression)
            key = keyBetween(dao.propertiesOf(databaseId).maxOfOrNull { it.sortKey }, null)
            mapOf(PROPERTY to listOf(id))
        }) { store, _ -> writes.merger.created(store, computedColumn(id, databaseId, checkedName(name), key, clock.tick(), stored, null, null, null)) }
        return id
    }

    /** Changes a formula column's expression, checked as [addFormula] checks one. */
    suspend fun setFormula(propertyId: String, expression: String) {
        var stored = ""
        writes.edit(PROPERTY, propertyId, FORMULA, {
            val p = property(propertyId)
            require(p.type == PropertyType.COMPUTED.name && p.formula != null) { "${p.name} is not a formula" }
            stored = checkedFormula(p.databaseId, p.id, p.name, expression)
        }) { mapOf("expression" to stored, "rollup_relation" to null, "rollup_target" to null, "rollup_aggregation" to null) }
    }

    /** A formula as a person reads it, with the property names of the day; a property deleted since keeps its id. */
    suspend fun formulaText(propertyId: String): String? {
        val p = property(propertyId)
        val names = dao.propertiesOf(p.databaseId).associate { it.id to it.name }
        return p.formula?.let { f -> runCatching { rewriteKeys(f) { names[it] } }.getOrDefault(f) }
    }

    /**
     * A rollup column, last (Tendril's): [aggregation] over [target]'s values in the rows the relation
     * column [relation] links, live rows only (owner, 2026-10-03); COUNT needs no target.
     */
    suspend fun addRollup(databaseId: String, name: String, relation: String, aggregation: RollupAggregation, target: String? = null): String {
        val id = newId()
        var key = ""
        writes.write({
            shell(databaseId)
            val r = property(relation)
            require(r.type == PropertyType.RELATION.name && r.databaseId == databaseId) { "a rollup reads a relation of its own database" }
            require(aggregation == RollupAggregation.COUNT || target != null) { "$aggregation needs a property to read" }
            target?.let { t ->
                val p = property(t)
                require(p.databaseId == r.targetDatabaseId) { "the property a rollup reads is in the related database" }
                // A rollup of a rollup, or of links, would read blank: the related rows are read without their rollups.
                require(p.type != PropertyType.RELATION.name && (p.type != PropertyType.COMPUTED.name || p.formula != null)) { "a rollup reads a value, not a relation or another rollup" }
                val there = dao.propertiesOf(p.databaseId)
                require(t !in readingRollups(parsedFormulas(there), there.associateBy { it.id })) { "a rollup reads a value, and ${p.name} reads another rollup" }
            }
            key = keyBetween(dao.propertiesOf(databaseId).maxOfOrNull { it.sortKey }, null)
            mapOf(PROPERTY to listOf(id))
        }) { store, _ ->
            writes.merger.created(store, computedColumn(id, databaseId, checkedName(name), key, clock.tick(), null, relation, target, aggregation.name))
        }
        return id
    }

    /** Links row [pageId] to [targetId] through the relation column [propertyId]; linking again after an unlink brings the link back. */
    suspend fun link(pageId: String, propertyId: String, targetId: String) {
        var l: RelationLinkEntity? = null
        writes.write({
            l = linkOf(pageId, propertyId, targetId, check = true)
            mapOf(RELATION_LINK to listOf(l!!.id))
        }) { store, _ -> link(store, l!!) }
    }

    private fun link(store: StagedStore, l: RelationLinkEntity) {
        val id = l.id
        val s = clock.tick()
        val row = store.row(id)
        if (row == null) {
            writes.merger.created(store, Row(RELATION_LINK, id, mapOf(
                MADE to Group(s, mapOf("property_id" to l.propertyId, "page_id" to l.pageId, "target_id" to l.targetId)),
                GONE to Group(s, mapOf("deleted_at" to null)),
            )))
        } else if (row.groups.getValue(GONE).values["deleted_at"] != null) {
            store.put(row.edit(GONE, s, mapOf("deleted_at" to null)))
        }
    }

    /** Takes the link between row [pageId] and [targetId] out of the relation column [propertyId] (owner, 2026-10-03). */
    suspend fun unlink(pageId: String, propertyId: String, targetId: String) = writes.write({
        property(propertyId)
        val id = linkOf(pageId, propertyId, targetId).id
        mapOf(RELATION_LINK to listOfNotNull(links.links(listOf(id)).singleOrNull()?.takeIf { it.deletedAt == null }?.id))
    }) { store, targets ->
        val s = clock.tick()
        targets.getValue(RELATION_LINK).forEach { store.put(requireNotNull(store.row(it)).edit(GONE, s, mapOf("deleted_at" to s.hlc))) }
    }

    /** The self-relation whose links say what blocks a row (Tendril's Timeline), or none. */
    suspend fun setBlockedBy(databaseId: String, propertyId: String?) = writes.write({
        shell(databaseId)
        propertyId?.let { p ->
            val prop = property(p)
            require(prop.type == PropertyType.RELATION.name && prop.databaseId == databaseId && prop.targetDatabaseId == databaseId) { "only a relation within the database says what blocks" }
        }
        mapOf(PAGE_DATABASE to listOf(shellId(databaseId)))
    }) { store, _ -> store.put(requireNotNull(store.row(shellId(databaseId))).set(BLOCKED, clock.tick(), mapOf("blocked_by" to propertyId))) }

    /**
     * The rows something live blocks: a blocker in the Trash, or deleted for good, does not block
     * (owner, 2026-10-03), nor, while the rows are tasks, one that is done or skipped (owner,
     * 2026-12-26, SPEC:R180).
     */
    suspend fun blocked(databaseId: String): Set<String> {
        val shell = shell(databaseId)
        val by = shell.blockedBy?.let { dao.properties(listOf(it)).singleOrNull() }?.takeIf { it.deletedAt == null } ?: return emptySet()
        val rows = read(databaseId, members(databaseId))
        val blockers = rows.flatMap { it.cells[by.id]?.pages.orEmpty() }.distinct()
        val states = pageStates(blockers)
        val finished = if (shell.tasksOn == true) finishedRows(db, blockers) else emptySet()
        return rows.filter { row -> (row.cells[by.id]?.pages.orEmpty() - finished).any { states[it] == PageState.LIVE } }.map { it.pageId }.toSet()
    }

    suspend fun properties(databaseId: String): List<Property> =
        dao.propertiesOf(databaseId).sortedWith(compareBy({ it.sortKey }, { it.id })).map { Property(it.id, it.name, PropertyType.valueOf(it.type)) }

    /** Adds a property after [after] (first when null). */
    suspend fun addProperty(databaseId: String, name: String, type: PropertyType, after: String? = null): String {
        require(type != PropertyType.RELATION) { "a relation is made with addRelation, which makes its pair" }
        require(type != PropertyType.COMPUTED) { "a computed column is made with addFormula or addRollup" }
        val id = newId()
        var key = ""
        writes.write({
            shell(databaseId)
            key = keyAfter(dao.propertiesOf(databaseId).map { it.id to it.sortKey }, after)
            mapOf(PROPERTY to listOf(id))
        }) { store, _ ->
            val s = clock.tick()
            writes.merger.created(store, Row(PROPERTY, id, mapOf(
                MADE to Group(s, mapOf("database_id" to databaseId)),
                NAME to Group(s, mapOf("name" to checkedName(name))),
                PROPERTY_TYPE to Group(s, mapOf("type" to type.name)),
                PLACE to Group(s, mapOf("sort_key" to key)),
            )))
        }
        return id
    }

    suspend fun renameProperty(id: String, name: String) = writes.edit(PROPERTY, id, NAME, { property(id) }) { mapOf("name" to checkedName(name)) }

    suspend fun moveProperty(id: String, after: String?) {
        var key = ""
        writes.edit(PROPERTY, id, PLACE, { key = keyAfter(dao.propertiesOf(property(id).databaseId).filter { it.id != id }.map { it.id to it.sortKey }, after) }) { mapOf("sort_key" to key) }
    }

    /**
     * Changes a property's type. No value is rewritten (owner, 2026-10-03): each is read under the
     * new type, and changing back reads it as before. A change to a Select or a Multi-select makes
     * an option for each stored text no option has yet, so those values read as picked.
     */
    suspend fun setType(id: String, type: PropertyType) {
        var made = emptyList<Pair<String, String>>()
        var last: String? = null
        writes.write({
            val p = property(id)
            require(p.taskRole == null) { "${p.name} shows a task field: unbind it first" }
            require(p.type != PropertyType.RELATION.name && type != PropertyType.RELATION) { "a type never changes to or from a relation (Tendril)" }
            require(p.type != PropertyType.COMPUTED.name && type != PropertyType.COMPUTED) { "a type never changes to or from a computed column (Tendril)" }
            if (type == PropertyType.SELECT || type == PropertyType.MULTI_SELECT) {
                val options = dao.optionsOf(listOf(id))
                val known = options.map { it.id }.toSet() + options.filter { it.deletedAt == null }.map { labelKey(it.name) }
                val texts = dao.valuesOf(id).mapNotNull { it.value }
                    .flatMap { if (type == PropertyType.MULTI_SELECT) it.split(',') else listOf(it) }.map { nfc(it.trim()) }
                    .filter { it.isNotEmpty() && it !in known && labelKey(it) !in known }.distinctBy(::labelKey)
                made = texts.map { newId() to it }
                last = options.maxOfOrNull { it.sortKey }
            }
            mapOf(PROPERTY to listOf(id), PROPERTY_OPTION to made.map { it.first })
        }) { store, _ ->
            val s = clock.tick()
            store.put(requireNotNull(store.row(id)).edit(PROPERTY_TYPE, s, mapOf("type" to type.name)))
            for ((optionId, name) in made) {
                last = keyBetween(last, null)
                writes.merger.created(store, newOption(optionId, id, s, name, null, last!!))
            }
        }
    }

    /**
     * Moves a property to the Trash (owner, 2026-10-09; ADR 12 had purged it at once), its values,
     * options and links kept, so a restore brings them back; a relation goes with its matching column,
     * in one stamp, as it is always two-way. Until then it reads as gone everywhere but the Trash.
     */
    suspend fun deleteProperty(id: String) = writes.write({
        val p = property(id)
        mapOf(PROPERTY to listOfNotNull(id, p.pairPropertyId?.let { dao.properties(listOf(it)).singleOrNull() }?.takeIf { it.deletedAt == null }?.id))
    }) { store, targets ->
        val s = clock.tick()
        targets.getValue(PROPERTY).forEach { store.put(requireNotNull(store.row(it)).set(GONE, s, mapOf("deleted_at" to s.hlc))) }
    }

    /** Restores a property from the Trash with its values, and a relation with the matching column deleted with it. */
    suspend fun restoreProperty(id: String) = writes.write({
        val p = requireNotNull(dao.properties(listOf(id)).singleOrNull()?.takeIf { it.deletedAt != null }) { "property $id is not in the Trash" }
        shell(p.databaseId)
        mapOf(PROPERTY to listOfNotNull(id, pairDeletedWith(p)?.id))
    }) { store, targets ->
        val s = clock.tick()
        targets.getValue(PROPERTY).forEach { store.put(requireNotNull(store.row(it)).edit(GONE, s, mapOf("deleted_at" to null))) }
    }

    /** The live database [databaseId]'s properties in the Trash, each once: a relation within it shows one of its two columns. */
    suspend fun trashedProperties(databaseId: String): List<Property> {
        shell(databaseId)
        return dao.everyPropertyOf(databaseId).filter { p -> p.deletedAt != null && pairDeletedWith(p)?.takeIf { it.databaseId == databaseId && it.id < p.id } == null }
            .sortedBy { it.id }.map { Property(it.id, it.name, PropertyType.valueOf(it.type)) }
    }

    /**
     * "Delete forever", from the Trash: the property and a relation's matching column deleted with it,
     * for good, with their values, options and links (by the foreign keys); the purges travel.
     */
    suspend fun purgeProperty(id: String) = writes.write({
        val p = requireNotNull(dao.properties(listOf(id)).singleOrNull()?.takeIf { it.deletedAt != null }) { "only a property in the Trash is deleted forever" }
        mapOf(PROPERTY to listOfNotNull(id, pairDeletedWith(p)?.id))
    }) { store, targets -> targets.getValue(PROPERTY).forEach { writes.merger.purge(store, it) } }

    /** A relation's matching column when it was deleted in [p]'s one stamp. */
    private suspend fun pairDeletedWith(p: PropertyEntity): PropertyEntity? =
        p.pairPropertyId?.let { dao.properties(listOf(it)).singleOrNull() }?.takeIf { it.deletedAt != null && it.goneHlc == p.goneHlc && it.goneDevice == p.goneDevice }

    /** The live options of a Select or Multi-select, in order. */
    suspend fun options(propertyId: String): List<SelectOption> =
        dao.optionsOf(listOf(propertyId)).filter { it.deletedAt == null }.sortedWith(compareBy({ it.sortKey }, { it.id })).map { SelectOption(it.id, it.name, it.color) }

    /** A new option, last; its name is not another live option's of this property, ignoring case. */
    suspend fun addOption(propertyId: String, name: String, color: Long? = null): String {
        val id = newId()
        var clean = ""
        var key = ""
        writes.write({
            choice(propertyId)
            clean = uniqueOption(propertyId, name, except = null)
            key = keyBetween(dao.optionsOf(listOf(propertyId)).maxOfOrNull { it.sortKey }, null)
            mapOf(PROPERTY_OPTION to listOf(id))
        }) { store, _ -> writes.merger.created(store, newOption(id, propertyId, clock.tick(), clean, color, key)) }
        return id
    }

    suspend fun renameOption(id: String, name: String) {
        var clean = ""
        writes.edit(PROPERTY_OPTION, id, NAME, { clean = uniqueOption(liveOption(id).propertyId, name, except = id) }) { mapOf("name" to clean) }
    }

    suspend fun recolorOption(id: String, color: Long?) = writes.edit(PROPERTY_OPTION, id, LOOK, { liveOption(id) }) { mapOf("color" to color) }

    suspend fun moveOption(id: String, after: String?) {
        var key = ""
        writes.edit(PROPERTY_OPTION, id, PLACE, {
            val option = liveOption(id)
            key = keyAfter(dao.optionsOf(listOf(option.propertyId)).filter { it.deletedAt == null && it.id != id }.map { it.id to it.sortKey }, after)
        }) { mapOf("sort_key" to key) }
    }

    /** Moves an option to the Trash: the cells that picked it read as empty and keep the pick, which brings it back if made again elsewhere (owner, 2026-10-03). */
    suspend fun deleteOption(id: String) = writes.edit(PROPERTY_OPTION, id, GONE, { liveOption(id) }) { s -> mapOf("deleted_at" to s.hlc, "merged_into" to null) }

    /** Restores an option from the Trash; the cells that picked it read it again. One whose name a live option has taken since is refused. */
    suspend fun restoreOption(id: String) = writes.edit(PROPERTY_OPTION, id, GONE, {
        val o = requireNotNull(dao.options(listOf(id)).singleOrNull()?.takeIf { it.deletedAt != null && it.mergedInto == null }) { "option $id is not in the Trash" }
        choice(o.propertyId)
        uniqueOption(o.propertyId, o.name, except = id)
    }) { mapOf("deleted_at" to null, "merged_into" to null) }

    /** A live property's options in the Trash; one merged into another of its name is not there, as no person deleted it. */
    suspend fun trashedOptions(propertyId: String): List<SelectOption> =
        dao.optionsOf(listOf(choice(propertyId).id)).filter { it.deletedAt != null && it.mergedInto == null }.sortedBy { it.id }.map { SelectOption(it.id, it.name, it.color) }

    /** "Delete forever", from the Trash: the purge travels, and a cell that picked it reads as empty for good. */
    suspend fun purgeOption(id: String) = writes.write({
        requireNotNull(dao.options(listOf(id)).singleOrNull()?.takeIf { it.deletedAt != null && it.mergedInto == null }) { "only an option in the Trash is deleted forever" }
        mapOf(PROPERTY_OPTION to listOf(id))
    }) { store, _ -> writes.merger.purge(store, id) }

    /** Sets a text, URL, e-mail or phone cell; blank clears it. */
    suspend fun setText(pageId: String, propertyId: String, text: String?) =
        setCell(pageId, propertyId, setOf(PropertyType.TEXT, PropertyType.URL, PropertyType.EMAIL, PropertyType.PHONE)) { text?.takeIf { it.isNotBlank() } }

    suspend fun setNumber(pageId: String, propertyId: String, number: Double?) = setCell(pageId, propertyId, setOf(PropertyType.NUMBER)) {
        number?.also { require(it.isFinite()) { "a number is finite" } }?.let(::formatNumber)
    }

    suspend fun setChecked(pageId: String, propertyId: String, checked: Boolean) = setCell(pageId, propertyId, setOf(PropertyType.CHECKBOX)) { checked.toString() }

    suspend fun setDate(pageId: String, propertyId: String, date: LocalDate?) = setCell(pageId, propertyId, setOf(PropertyType.DATE)) { date?.toString() }

    /** Sets an interval cell, "every n days, weeks or months", or clears it. */
    suspend fun setInterval(pageId: String, propertyId: String, interval: Interval?) = setCell(pageId, propertyId, setOf(PropertyType.INTERVAL)) { interval?.stored() }

    /** Picks a Select's option, or none; moving a Board card is this. */
    suspend fun setOption(pageId: String, propertyId: String, optionId: String?) = setCell(pageId, propertyId, setOf(PropertyType.SELECT)) {
        optionId?.also { o -> require(liveOption(o).propertyId == propertyId) { "option $o is not $propertyId's" } }
    }

    /** Picks an option in a Multi-select cell; picks made on two devices both stay (owner, 2026-10-03). */
    suspend fun pick(pageId: String, propertyId: String, optionId: String) {
        pages.snapshotIfDue(pageId)
        writes.write({
            member(pageId, property(propertyId), setOf(PropertyType.MULTI_SELECT))
            require(liveOption(optionId).propertyId == propertyId) { "option $optionId is not $propertyId's" }
            mapOf(VALUE_PICK to listOf(pickId(pageId, propertyId, optionId)))
        }) { store, targets ->
            val id = targets.getValue(VALUE_PICK).single()
            val s = clock.tick()
            val row = store.row(id)
            if (row == null) {
                writes.merger.created(store, Row(VALUE_PICK, id, mapOf(
                    MADE to Group(s, mapOf("page_id" to pageId, "property_id" to propertyId, "option_id" to optionId)),
                    GONE to Group(s, mapOf("deleted_at" to null)),
                )))
            } else if (row.groups.getValue(GONE).values["deleted_at"] != null) {
                store.put(row.edit(GONE, s, mapOf("deleted_at" to null)))
            }
        }
    }

    /**
     * Takes an option out of a Multi-select cell, with any option merged into it, as the cell shows
     * them as one; a pick the cell's text makes (it was another type before) is taken out of the text.
     */
    suspend fun unpick(pageId: String, propertyId: String, optionId: String) {
        pages.snapshotIfDue(pageId)
        var text: String? = null
        writes.write({
            property(propertyId)
            val options = dao.optionsOf(listOf(propertyId))
            val r = optionResolver(options)
            val tokens = tokensOf(dao.values(listOf(valueId(pageId, propertyId))).singleOrNull()?.value)
            val kept = tokens.filter { optionOfToken(it, options, r) != optionId }
            text = kept.joinToString(", ").ifEmpty { null }
            mapOf(
                VALUE_PICK to dao.picksOfPages(listOf(pageId)).filter { it.propertyId == propertyId && it.deletedAt == null && r(it.optionId) == optionId }.map { it.id },
                PROPERTY_VALUE to if (kept.size != tokens.size) listOf(valueId(pageId, propertyId)) else emptyList(),
            )
        }) { store, targets ->
            val s = clock.tick()
            targets.getValue(VALUE_PICK).forEach { store.put(requireNotNull(store.row(it)).edit(GONE, s, mapOf("deleted_at" to s.hlc))) }
            targets.getValue(PROPERTY_VALUE).forEach { store.put(requireNotNull(store.row(it)).edit(CELL, s, mapOf("value" to text))) }
        }
    }

    /** The cells of [pageId] for [databaseId]'s properties, read under their types now. */
    suspend fun cells(databaseId: String, pageId: String): Map<String, Cell> = read(databaseId, listOf(pageId)).single().cells

    /** The live views, in order; a shown property deleted since is left out. A live database found with none is given one first (SPEC:R157). */
    suspend fun views(databaseId: String): List<View> {
        if (dao.viewsOf(databaseId).none { it.deletedAt == null } && shellOrNull(databaseId) != null) {
            giveViewsBack()
            makeView(databaseId)
        }
        val properties = dao.propertiesOf(databaseId).map { it.id }.toSet()
        return dao.viewsOf(databaseId).filter { it.deletedAt == null }.sortedWith(compareBy({ it.sortKey }, { it.id }))
            .map { v -> v.toView().let { it.copy(shown = it.shown?.filter(properties::contains)) } }
    }

    suspend fun addView(databaseId: String, name: String, type: ViewType): String {
        val id = newId()
        var key = ""
        writes.write({
            shell(databaseId)
            key = keyAfter(dao.viewsOf(databaseId).filter { it.deletedAt == null }.map { it.id to it.sortKey }, null, last = true)
            mapOf(PAGE_VIEW to listOf(id))
        }) { store, _ -> writes.merger.created(store, newView(id, databaseId, clock.tick(), checkedName(name), type, key)) }
        return id
    }

    suspend fun renameView(id: String, name: String) = writes.edit(PAGE_VIEW, id, NAME, { liveView(id) }) { mapOf("name" to checkedName(name)) }

    /** A view's layout: its type, the Select a Board groups by, and the dates a Calendar or a Timeline reads. */
    suspend fun setLayout(id: String, type: ViewType, groupBy: String? = null, dateProperty: String? = null, endDateProperty: String? = null) =
        writes.edit(PAGE_VIEW, id, VIEW_KIND, {
            val view = liveView(id)
            groupBy?.let { ofType(view.databaseId, it, PropertyType.SELECT) }
            dateProperty?.let { ofType(view.databaseId, it, PropertyType.DATE) }
            endDateProperty?.let { ofType(view.databaseId, it, PropertyType.DATE) }
        }) { mapOf("view_type" to type.name, "group_by" to groupBy, "date_property" to dateProperty, "end_date_property" to endDateProperty) }

    /** The properties a view shows, in order; null shows them all. */
    suspend fun setShown(id: String, shown: List<String>?) = writes.edit(PAGE_VIEW, id, VIEW_SHOW, {
        val view = liveView(id)
        require(shown == null || shown.distinct().size == shown.size) { "a property is shown once" }
        shown?.forEach { ofType(view.databaseId, it, null) }
    }) { mapOf("shown" to shown?.joinToString(",")) }

    suspend fun setSort(id: String, propertyId: String?, descending: Boolean = false) = writes.edit(PAGE_VIEW, id, VIEW_SORT, {
        val view = liveView(id)
        propertyId?.let { ofType(view.databaseId, it, null) }
    }) { mapOf("sort_property" to propertyId, "sort_descending" to descending) }

    suspend fun setFilter(id: String, propertyId: String?, op: FilterOp? = null, value: String? = null) = writes.edit(PAGE_VIEW, id, VIEW_FILTER, {
        val view = liveView(id)
        require((propertyId == null) == (op == null)) { "a filter has a property and a test" }
        propertyId?.let { ofType(view.databaseId, it, null) }
    }) { mapOf("filter_property" to propertyId, "filter_op" to op?.name, "filter_value" to value) }

    suspend fun moveView(id: String, after: String?) {
        var key = ""
        writes.edit(PAGE_VIEW, id, PLACE, {
            val view = liveView(id)
            key = keyAfter(dao.viewsOf(view.databaseId).filter { it.deletedAt == null && it.id != id }.map { it.id to it.sortKey }, after)
        }) { mapOf("sort_key" to key) }
    }

    /** Moves a view to the Trash; a database keeps at least one, after a sync too ([settle]). */
    suspend fun deleteView(id: String) = writes.edit(PAGE_VIEW, id, GONE, {
        val view = liveView(id)
        require(dao.viewsOf(view.databaseId).count { it.deletedAt == null } > 1) { "a database keeps one view" }
    }) { s -> mapOf("deleted_at" to s.hlc) }

    /** Restores a view from the Trash. */
    suspend fun restoreView(id: String) = writes.edit(PAGE_VIEW, id, GONE, {
        shell(requireNotNull(dao.views(listOf(id)).singleOrNull()?.takeIf { it.deletedAt != null }) { "view $id is not in the Trash" }.databaseId)
    }) { mapOf("deleted_at" to null) }

    /** The live database [databaseId]'s views in the Trash. */
    suspend fun trashedViews(databaseId: String): List<View> =
        dao.viewsOf(shell(databaseId).pageId).filter { it.deletedAt != null }.sortedBy { it.id }.map { it.toView() }

    /** "Delete forever", from the Trash: the purge travels. */
    suspend fun purgeView(id: String) = writes.write({
        requireNotNull(dao.views(listOf(id)).singleOrNull()?.takeIf { it.deletedAt != null }) { "only a view in the Trash is deleted forever" }
        mapOf(PAGE_VIEW to listOf(id))
    }) { store, _ -> writes.merger.purge(store, id) }

    /**
     * A view's rows: the members passing its filter, in its sort (typed: numbers as numbers, dates
     * as dates, a Select by its options' order), an empty cell last either way, then oldest first.
     * A setting naming a property that is gone reads as no setting; a filter naming an option merged
     * since reads as the option it went into.
     */
    suspend fun rows(viewId: String): List<DatabaseRow> {
        val view = liveView(viewId)
        val properties = dao.propertiesOf(view.databaseId).associateBy { it.id }
        val options = readChunked(properties.keys.toList()) { dao.optionsOf(it) }
        val optionOrder = options.associate { it.id to orderKey(it) }
        var rows = read(view.databaseId, members(view.databaseId))
        val filter = view.filterProperty?.let(properties::get)
        if (filter != null && view.filterOp != null) {
            val type = PropertyType.valueOf(filter.type)
            val op = FilterOp.valueOf(view.filterOp)
            val value = if (type == PropertyType.SELECT || type == PropertyType.MULTI_SELECT) view.filterValue?.let { optionResolver(options)(it) ?: it } else view.filterValue
            rows = rows.filter { passes(it.cells.getValue(filter.id), type, op, value) }
        }
        val sort = view.sortProperty?.let(properties::get) ?: return rows
        val type = PropertyType.valueOf(sort.type)
        val (empty, full) = rows.partition { isEmpty(it.cells.getValue(sort.id), type) }
        val byValue = Comparator<DatabaseRow> { a, b -> compare(a.cells.getValue(sort.id), b.cells.getValue(sort.id), type, optionOrder) }
        return full.sortedWith(if (view.sortDescending) byValue.reversed() else byValue) + empty
    }

    /** A Board: a column for no option, then one per live option in order. Null when the view groups by no Select (the screen's empty state). */
    suspend fun board(viewId: String): List<BoardColumn>? {
        val view = liveView(viewId)
        val property = view.groupBy?.let { dao.properties(listOf(it)).singleOrNull() }?.takeIf { it.type == PropertyType.SELECT.name && it.deletedAt == null } ?: return null
        val rows = rows(viewId)
        val columns = listOf<String?>(null) + options(property.id).map { it.id }
        return columns.map { o -> BoardColumn(o, rows.filter { it.cells.getValue(property.id).options.firstOrNull() == o }) }
    }

    /**
     * After every import: a property in the Trash that a person edited on another device after its
     * deletion comes back, with a relation's matching column deleted with it (ADR 12's revive, as a
     * purged column edited after its purge came back before the Trash); an option deleted on one
     * device and picked later on another, itself or an option merged into it, comes back (owner,
     * 2026-10-03); each stamped just above its deletion as a revived page is; then live options of one property with one name merge into the one with the
     * lowest id, the one made first (owner, 2026-10-03, ADR 08's rule). A merge is stamped just above
     * the merged option's own last stamp, not with a fresh tick: every device writes the same row, and
     * a merge is never an edit that would bring back a trashed database (ADR 12's revive). Last, a
     * live database whose views are all in the Trash, as two devices each deleting one can leave it,
     * gets back the one deleted last ([giveViewsBack]).
     */
    suspend fun settle() {
        var revived = emptyMap<String, Stamp>()
        writes.write({
            val found = HashMap<String, Stamp>()
            for (p in dao.deletedProperties()) {
                val gone = Stamp(requireNotNull(p.goneHlc), requireNotNull(p.goneDevice))
                val edits = listOfNotNull(
                    Stamp(p.nameHlc, p.nameDevice), Stamp(p.typeHlc, p.typeDevice), Stamp(p.placeHlc, p.placeDevice),
                    p.formulaHlc?.let { Stamp(it, requireNotNull(p.formulaDevice)) }, p.roleHlc?.let { Stamp(it, requireNotNull(p.roleDevice)) },
                )
                if ((latestByHand(edits) ?: continue) <= gone) continue
                found[p.id] = gone
                pairDeletedWith(p)?.let { found[it.id] = gone }
            }
            revived = found
            mapOf(PROPERTY to found.keys.toList())
        }) { store, _ ->
            for ((id, gone) in revived) store.put(requireNotNull(store.row(id)).edit(GONE, automatic(gone), mapOf("deleted_at" to null)))
        }
        var back = emptyMap<String, Stamp>()
        writes.write({
            // Most imports have none waiting to come back: this step then reads nothing. The merge below reads every option each time.
            if (!dao.anyOptionDeleted()) return@write emptyMap()
            val all = dao.allOptions()
            val byId = all.associateBy { it.id }
            val deleted = all.filter { it.deletedAt != null && it.mergedInto == null }.associateBy { it.id }
            val found = HashMap<String, Stamp>()
            if (deleted.isNotEmpty()) {
                fun touch(optionId: String?, at: Stamp) {
                    val end = generateSequence(optionId?.let(byId::get)) { it.mergedInto?.let(byId::get) }.take(all.size + 1).lastOrNull()
                    val o = end?.id?.let(deleted::get) ?: return
                    if (at.byHand && at > Stamp(o.goneHlc, o.goneDevice)) found[o.id] = Stamp(o.goneHlc, o.goneDevice)
                }
                val properties = all.filter { it.deletedAt != null }.map { it.propertyId }.distinct()
                properties.flatMap { dao.valuesOf(it) }.forEach { touch(it.value, Stamp(it.cellHlc, it.cellDevice)) }
                properties.flatMap { dao.picksOf(it) }.filter { it.deletedAt == null }.forEach { touch(it.optionId, maxOf(Stamp(it.madeHlc, it.madeDevice), Stamp(it.goneHlc, it.goneDevice))) }
            }
            back = found
            mapOf(PROPERTY_OPTION to found.keys.toList())
        }) { store, _ ->
            for ((id, gone) in back) store.put(requireNotNull(store.row(id)).edit(GONE, automatic(gone), mapOf("deleted_at" to null, "merged_into" to null)))
        }
        var into = emptyMap<String, Pair<String, Stamp>>()
        writes.write({
            into = dao.allOptions().filter { it.deletedAt == null }.groupBy { it.propertyId to labelKey(it.name) }.values.filter { it.size > 1 }
                .flatMap { same -> val first = same.minOf { it.id }; same.filter { it.id != first }.map { it.id to (first to it.lastStamp()) } }.toMap()
            mapOf(PROPERTY_OPTION to into.keys.toList())
        }) { store, _ ->
            for ((id, merge) in into) {
                val (survivor, last) = merge
                store.put(requireNotNull(store.row(id)).edit(GONE, automatic(last), mapOf("deleted_at" to last.hlc, "merged_into" to survivor)))
            }
        }
        giveViewsBack()
    }

    /** Gives every live database whose views are all in the Trash the one deleted last, stamped just above its deletion (SPEC:R157). */
    private suspend fun giveViewsBack() {
        var shown = emptyMap<String, Stamp>()
        writes.write({
            shown = dao.viewsWithNoneLive().groupBy { it.databaseId }.values
                .associate { gone -> gone.maxWith(compareBy({ Stamp(it.goneHlc, it.goneDevice) }, { it.id })).let { it.id to Stamp(it.goneHlc, it.goneDevice) } }
            mapOf(PAGE_VIEW to shown.keys.toList())
        }) { store, _ ->
            for ((id, gone) in shown) store.put(requireNotNull(store.row(id)).edit(GONE, automatic(gone), mapOf("deleted_at" to null)))
        }
    }

    /**
     * Makes the live database [databaseId] one Table when it has no view at all, as two devices each deleting one of its
     * last two forever leave it (SPEC:R157). Its id is the database's and its stamp the app's lowest, so every device makes
     * the same row; one known to have been deleted for good is made again with a fresh stamp, as a journal day is. Made as
     * the database is opened, never after an import, which may have read only part of what a peer wrote.
     */
    private suspend fun makeView(databaseId: String) {
        val id = "view:$databaseId"
        var none = false
        var purged = false
        writes.write({
            none = shellOrNull(databaseId) != null && dao.viewsOf(databaseId).isEmpty()
            purged = db.syncDao().purges(listOf(id)).isNotEmpty()
            if (none) mapOf(PAGE_VIEW to listOf(id)) else emptyMap()
        }) { store, _ ->
            fun table(s: Stamp) = newView(id, databaseId, s, "Table", ViewType.TABLE, keyBetween(null, null))
            if (none && purged) {
                store.removePurge(id)
                store.put(table(automatic(clock.tick())))
            } else if (none) {
                writes.merger.created(store, table(VIEW_STAMP))
            }
        }
    }

    /**
     * [pageIds]' cells in [databaseId], each read under its column's type now. Computed columns are
     * worked out here, so a view sorts and filters on them (Tendril's read them as blank there): a
     * formula from its own row, a rollup from the live rows its relation links, when [rollups] (a
     * rollup's own reading of related rows computes formulas only, so two databases rolling up each
     * other never loop).
     */
    private suspend fun read(databaseId: String, pageIds: List<String>, rollups: Boolean = true): List<DatabaseRow> {
        val properties = dao.propertiesOf(databaseId)
        val options = readChunked(properties.map { it.id }) { dao.optionsOf(it) }
        val r = optionResolver(options)
        val byProperty = options.groupBy { it.propertyId }
        val values = readChunked(pageIds) { dao.valuesOfPages(it) }.associateBy { it.pageId to it.propertyId }
        val picks = readChunked(pageIds) { dao.picksOfPages(it) }.filter { it.deletedAt == null }.groupBy({ it.pageId to it.propertyId }, { it.optionId })
        val titles = readChunked(pageIds) { pageDao.pages(it) }.associate { it.id to it.title }
        // A relation's links: each is stored under the pair's lower-id column, from that column's side,
        // and a column reads it from its own side (as row in the stored one, as target in its pair).
        val relations = properties.filter { it.type == PropertyType.RELATION.name }
        val pairs = readChunked(relations.mapNotNull { it.pairPropertyId }) { dao.properties(it) }.map { it.id }.toSet()
        val linked = HashMap<Pair<String, String>, MutableList<Pair<Stamp, String>>>()
        if (relations.isNotEmpty()) {
            val rows = pageIds.toSet()
            for (l in readChunked(pageIds) { links.linksTouching(it) }.filter { it.deletedAt == null }) {
                for (q in relations) {
                    if (stored(q, q.pairPropertyId in pairs) != l.propertyId) continue
                    val (row, other) = if (q.id == l.propertyId) l.pageId to l.targetId else l.targetId to l.pageId
                    if (row in rows) linked.getOrPut(row to q.id) { mutableListOf() } += Stamp(l.madeHlc, l.madeDevice) to other
                }
            }
        }
        val rows = pageIds.map { pageId ->
            pageId to properties.associate { p ->
                val raw = values[pageId to p.id]?.value
                val cell = cellOf(PropertyType.valueOf(p.type), raw, picks[pageId to p.id].orEmpty(), byProperty[p.id].orEmpty(), r)
                p.id to cell.copy(pages = linked[pageId to p.id].orEmpty().sortedWith(compareBy({ it.first }, { it.second })).map { it.second }.distinct())
            }.toMutableMap()
        }
        // A column showing a task field reads the task, so formulas, rollups, sorts and filters see it too.
        val bound = boundCells(db, databaseId, pageIds)
        for ((pageId, cells) in rows) bound[pageId]?.let(cells::putAll)
        val computed = properties.filter { it.type == PropertyType.COMPUTED.name }
        if (computed.isNotEmpty()) {
            val byId = properties.associateBy { it.id }
            if (rollups) fillRollups(computed.filter { it.formula == null }, byId, rows)
            val formulas = computed.filter { it.formula != null }
            val parsed = parsedFormulas(formulas)
            val cyclic = formulasOnCycles(parsed.mapNotNull { (id, ast) -> ast?.let { FormulaNode(id, it) } })
            // Read without its rollups, a formula over one could give a wrong answer, not only a blank: it reads blank whole.
            val blank = if (rollups) cyclic else cyclic + readingRollups(parsed, byId)
            for ((_, cells) in rows) {
                val memo = blank.associateWithTo(HashMap<String, FormulaValue>()) { FormulaValue.Empty }
                for (p in formulas) cells[p.id] = formulaValue(p, cells, byId, parsed, memo).asCell()
            }
        }
        return rows.map { (pageId, cells) -> DatabaseRow(pageId, titles[pageId].orEmpty(), cells) }
    }

    /** Each rollup's cell on [rows]: its aggregation over the live rows its relation links, read in the related database. */
    private suspend fun fillRollups(rollups: List<PropertyEntity>, byId: Map<String, PropertyEntity>, rows: List<Pair<String, MutableMap<String, Cell>>>) {
        val valid = rollups.filter { p -> byId[p.rollupRelation]?.type == PropertyType.RELATION.name }
        val states = pageStates(rows.flatMap { (_, cells) -> valid.flatMap { cells[it.rollupRelation]?.pages.orEmpty() } })
        val related = HashMap<String, Map<String, DatabaseRow>>()
        for (p in valid) {
            val relation = byId.getValue(requireNotNull(p.rollupRelation))
            val target = p.rollupTarget?.let { dao.properties(listOf(it)).singleOrNull() }?.takeIf { it.deletedAt == null }
            val db = requireNotNull(relation.targetDatabaseId)
            val linked = { cells: Map<String, Cell> -> cells.getValue(relation.id).pages.filter { states[it] == PageState.LIVE } }
            val read = if (target == null) emptyMap() else related.getOrPut(relation.id) {
                read(db, rows.flatMap { (_, c) -> linked(c) }.distinct(), rollups = false).associateBy { it.pageId }
            }
            for ((_, cells) in rows) {
                val live = linked(cells)
                val texts = if (target == null) emptyList() else live.mapNotNull { read[it]?.cells?.get(target.id)?.let { c -> rolledText(c, target) } }
                val text = rollup(RollupAggregation.valueOf(requireNotNull(p.rollupAggregation)), live.size, texts)
                cells[p.id] = Cell(text, text?.toDoubleOrNull(), text?.let { runCatching { LocalDate.parse(it) }.getOrNull() }, false, emptyList())
            }
        }
    }

    /**
     * A formula's value on one row: each `prop(…)` key names a column of its database, read from its
     * cell (a number, a checkbox, a date, a rollup as what it holds, text; a Select's option by name),
     * another formula worked out once per row ([memo]), a relation as blank. Every formula on a cycle
     * a sync made is in [memo] as blank before any is worked out, so each reads blank whatever order
     * they come in, and none is entered twice; so is one over a rollup that is not read here.
     */
    private fun formulaValue(
        p: PropertyEntity, cells: Map<String, Cell>, byId: Map<String, PropertyEntity>, parsed: Map<String, FormulaAst?>,
        memo: MutableMap<String, FormulaValue>,
    ): FormulaValue {
        memo[p.id]?.let { return it }
        val ast = parsed[p.id]
        val value = if (ast == null) FormulaValue.Empty else evaluateFormula(ast) { key ->
            val q = byId[key] ?: return@evaluateFormula FormulaValue.Empty
            val cell = cells[q.id]
            when (PropertyType.valueOf(q.type)) {
                PropertyType.NUMBER -> cell?.number?.let { FormulaValue.Number(it) }
                // A box never ticked reads unchecked, as the cell shows it (Tendril read it blank, so if() on it was blank).
                PropertyType.CHECKBOX -> FormulaValue.Bool(cell?.checked == true)
                PropertyType.DATE -> cell?.date?.let { FormulaValue.DateValue(it) }
                PropertyType.RELATION -> null
                PropertyType.COMPUTED -> if (q.formula != null) formulaValue(q, cells, byId, parsed, memo) else cell?.asValue()
                else -> cell?.text?.let { FormulaValue.Text(it) }
            } ?: FormulaValue.Empty
        }
        return value.also { memo[p.id] = it }
    }

    /**
     * [expression], written with names, stored with ids, checked with every other formula of the
     * database (Tendril's write-time check). Refused, with a message in names: a name two columns
     * share; an error in it; a cycle among the database's formulas, this one's or one a sync made
     * elsewhere, which leaves nothing to check against; and an edit that breaks a formula naming this
     * one. Only an error in it and a cycle through it give the position the person typed.
     */
    private suspend fun checkedFormula(databaseId: String, id: String, name: String, expression: String): String {
        val properties = dao.propertiesOf(databaseId)
        val names = properties.associate { it.id to it.name } + (id to name)
        val byName = names.entries.groupBy({ it.value }, { it.key })
        val (stored, typedAt) = try {
            rewriteKeysMapped(expression) { n -> byName[n]?.let { same -> if (same.size > 1) throw FormulaInputException("two properties are named \"$n\"", null); same.single() } }
                .also { parseFormula(it.first) }
        } catch (e: FormulaSyntaxError) {
            throw FormulaInputException(e.message.orEmpty(), e.position)
        }
        val byId = properties.associateBy { it.id }
        val kinds = { key: String -> byId[key]?.let(::kindOf) }
        val others = properties.filter { it.formula != null && it.id != id }.mapNotNull { p -> runCatching { FormulaNode(p.id, parseFormula(requireNotNull(p.formula))) }.getOrNull() }
        val before = checkAllFormulas(others, kinds)
        val after = checkAllFormulas(others + FormulaNode(id, parseFormula(stored)), kinds)
        fun named(message: String) = names.entries.fold(message) { m, (pid, n) -> m.replace(pid, n) }
        val own = after[id]?.errors ?: after.values.firstOrNull { it.errors.isNotEmpty() }?.errors.orEmpty().map { it.copy(position = -1) }
        own.firstOrNull()?.let { e -> throw FormulaInputException(named(e.message), e.position.takeIf { it >= 0 }?.let(typedAt)) }
        val broken = others.firstOrNull { before[it.key]?.errors.isNullOrEmpty() && !after[it.key]?.errors.isNullOrEmpty() }
        if (broken != null) throw FormulaInputException("this breaks the formula ${names[broken.key]}: ${named(after.getValue(broken.key).errors.first().message)}", null)
        return stored
    }

    private fun kindOf(p: PropertyEntity): FormulaPropertyKind = when (PropertyType.valueOf(p.type)) {
        PropertyType.RELATION -> FormulaPropertyKind.Relation
        PropertyType.NUMBER -> FormulaPropertyKind.Typed(FormulaType.NUMBER)
        PropertyType.CHECKBOX -> FormulaPropertyKind.Typed(FormulaType.BOOLEAN)
        PropertyType.DATE -> FormulaPropertyKind.Typed(FormulaType.DATE)
        PropertyType.COMPUTED -> FormulaPropertyKind.Typed(FormulaType.ANY)
        else -> FormulaPropertyKind.Typed(FormulaType.TEXT)
    }

    private fun computedColumn(id: String, databaseId: String, name: String, key: String, s: Stamp, formula: String?, relation: String?, target: String?, aggregation: String?) =
        PropertyEntity(id, databaseId, s.hlc, s.device, name, s.hlc, s.device, PropertyType.COMPUTED.name, s.hlc, s.device, key, s.hlc, s.device,
            formula = formula, rollupRelation = relation, rollupTarget = target, rollupAggregation = aggregation, formulaHlc = s.hlc, formulaDevice = s.device).toRow()

    /**
     * Writes a cell under one of [types]. Where a cell would show the picks a Multi-select left, a new
     * value takes them out too, and so does clearing it, as [unpick] does: they would show again once
     * the value was gone. The type change kept them, the person did not.
     */
    private suspend fun setCell(pageId: String, propertyId: String, types: Set<PropertyType>, value: suspend () -> String?) {
        pages.snapshotIfDue(pageId)
        var v: String? = null
        writes.write({
            val p = property(propertyId)
            member(pageId, p, types)
            require(bindingsOf(db, p.databaseId).values.none { it.id == propertyId }) { "a column showing a task field is set through the row's task" }
            v = value()
            val left = if (PropertyType.valueOf(p.type) !in SHOWS_PICKS) emptyList()
            else dao.picksOfPages(listOf(pageId)).filter { it.propertyId == propertyId && it.deletedAt == null }.map { it.id }
            mapOf(PROPERTY_VALUE to listOf(valueId(pageId, propertyId)), VALUE_PICK to left)
        }) { store, targets ->
            val s = clock.tick()
            putCell(store, pageId, propertyId, v, s)
            targets.getValue(VALUE_PICK).forEach { store.put(requireNotNull(store.row(it)).edit(GONE, s, mapOf("deleted_at" to s.hlc))) }
        }
    }

    /**
     * The one stored link between row [pageId] (in [propertyId]'s database) and [targetId] (in its
     * related one): held under the column of the pair with the lower id, from that column's side.
     * With [check], [pageId] must be a row here and [targetId] a live row there.
     */
    private suspend fun linkOf(pageId: String, propertyId: String, targetId: String, check: Boolean = false): RelationLinkEntity {
        val p = property(propertyId)
        require(p.type == PropertyType.RELATION.name) { "${p.name} is not a relation" }
        if (check) {
            member(pageId, p, setOf(PropertyType.RELATION))
            require(targetId in members(requireNotNull(p.targetDatabaseId))) { "page $targetId is not a row of ${p.targetDatabaseId}" }
        }
        val stored = stored(p, pairHere(p))
        val (row, target) = if (stored == p.id) pageId to targetId else targetId to pageId
        return RelationLinkEntity(linkId(stored, row, target), stored, row, target, 0, "", null, 0, "")
    }

    /** Whether [p]'s matching column is on this device, in the Trash or not: where a link is stored never moves. */
    private suspend fun pairHere(p: PropertyEntity) = p.pairPropertyId?.let { dao.properties(listOf(it)).isNotEmpty() } == true

    private suspend fun member(pageId: String, property: PropertyEntity, types: Set<PropertyType>) {
        require(PropertyType.valueOf(property.type) in types) { "${property.name} is a ${property.type}" }
        val db = property.databaseId
        val page = pageDao.pages(listOf(pageId)).singleOrNull()?.takeIf { it.deletedAt == null && it.isTemplate != true && it.id != db }
        val r = resolver(labels.allLabels())
        val doorway = shell(db).labelId?.let(r)
        val labelled = doorway != null && pageDao.labelsOfPages(listOf(pageId)).any { it.deletedAt == null && r(it.labelId) == doorway }
        require(page != null && (page.parentId == db || labelled)) { "page $pageId is not a row of $db" }
    }

    private suspend fun ofType(databaseId: String, propertyId: String, type: PropertyType?) {
        val p = property(propertyId)
        require(p.databaseId == databaseId) { "$propertyId is not this database's" }
        require(type == null || p.type == type.name) { "${p.name} is not a $type" }
    }

    private suspend fun uniqueOption(propertyId: String, name: String, except: String?): String {
        val clean = checkedName(name)
        require(dao.optionsOf(listOf(propertyId)).none { it.deletedAt == null && it.id != except && labelKey(it.name) == labelKey(clean) }) { "there is already an option \"$clean\"" }
        return clean
    }

    private suspend fun choice(propertyId: String) = property(propertyId).also {
        require(it.type == PropertyType.SELECT.name || it.type == PropertyType.MULTI_SELECT.name) { "${it.name} has no options" }
    }

    private suspend fun shell(id: String) = requireNotNull(shellOrNull(id)) { "no database $id" }

    private suspend fun shellOrNull(id: String) = dao.databases(listOf(shellId(id))).singleOrNull()?.takeIf { pageDao.pages(listOf(id)).singleOrNull()?.deletedAt == null }

    /** A live property of a live database: an edit to a trashed one's would bring it back (ADR 12's revive). */
    private suspend fun property(id: String) = requireNotNull(dao.properties(listOf(id)).singleOrNull()?.takeIf { it.deletedAt == null }) { "no property $id" }.also { shell(it.databaseId) }

    private suspend fun liveOption(id: String) = requireNotNull(dao.options(listOf(id)).singleOrNull()?.takeIf { it.deletedAt == null }) { "no option $id" }.also { property(it.propertyId) }

    private suspend fun liveView(id: String) = requireNotNull(dao.views(listOf(id)).singleOrNull()?.takeIf { it.deletedAt == null }) { "no view $id" }.also { shell(it.databaseId) }

    private suspend fun live(id: String) = requireNotNull(pageDao.pages(listOf(id)).singleOrNull()?.takeIf { it.deletedAt == null }) { "no page $id" }
}

internal const val DATABASE_KIND = "DATABASE"

/** The stamp a view is made with for a database left with none: the lowest there is, and the app's, as the journal's pages have. */
private val VIEW_STAMP = Stamp(0, "view~")

/**
 * Writes [pageId]'s cell of [propertyId] as [value], stamped [s], when it differs; an empty cell
 * never written stays unwritten. A new cell has no base: another device may fill it first, under
 * the same id, and the two must meet as a clash, not as one side's agreed version (ADR 12's notice).
 */
internal fun putCell(store: StagedStore, pageId: String, propertyId: String, value: String?, s: Stamp) {
    val id = valueId(pageId, propertyId)
    val row = store.row(id)
    if (row == null) {
        if (value != null) store.put(Row(PROPERTY_VALUE, id, mapOf(MADE to Group(s, mapOf("page_id" to pageId, "property_id" to propertyId)), CELL to Group(s, mapOf("value" to value)))))
    } else if (row.groups.getValue(CELL).values["value"] != value) {
        store.put(row.edit(CELL, s, mapOf("value" to value)))
    }
}

private fun checkedName(name: String): String = nfc(name.trim()).also { require(it.isNotEmpty()) { "a name is needed" } }


/** The types, besides a Multi-select, whose cell with no stored value reads the picks a Multi-select left ([cellOf]). */
private val SHOWS_PICKS = setOf(PropertyType.SELECT, PropertyType.TEXT, PropertyType.URL, PropertyType.EMAIL, PropertyType.PHONE)

private fun parsedFormulas(properties: List<PropertyEntity>): Map<String, FormulaAst?> =
    properties.filter { it.formula != null }.associate { it.id to runCatching { parseFormula(requireNotNull(it.formula)) }.getOrNull() }

/** Which of the formulas [parsed] read a rollup of [byId]'s, itself or through another formula. */
private fun readingRollups(parsed: Map<String, FormulaAst?>, byId: Map<String, PropertyEntity>): Set<String> {
    val found = byId.values.filter { it.type == PropertyType.COMPUTED.name && it.formula == null }.map { it.id }.toMutableSet()
    do {
        val more = parsed.filter { (id, ast) -> id !in found && ast?.propertyReferences().orEmpty().any { it.key in found } }.keys
    } while (found.addAll(more))
    return found.filterTo(mutableSetOf()) { it in parsed }
}

/** A stored text read as a Multi-select's: its comma-separated parts. */
private fun tokensOf(raw: String?): List<String> = raw?.split(',')?.map { it.trim() }?.filter { it.isNotEmpty() }.orEmpty()

/** The live option a stored text names: an option id of this property (read through merges), or a live option's name. */
private fun optionOfToken(token: String, options: List<OptionEntity>, resolve: (String?) -> String?): String? =
    if (options.any { it.id == token }) resolve(token) else options.firstOrNull { it.deletedAt == null && labelKey(it.name) == labelKey(token) }?.id

/** An option's place, ties between options placed apart broken by id as the Board breaks them. */
private fun orderKey(o: OptionEntity) = o.sortKey + "\u0000" + o.id

private fun OptionEntity.lastStamp() = listOf(Stamp(madeHlc, madeDevice), Stamp(nameHlc, nameDevice), Stamp(lookHlc, lookDevice), Stamp(placeHlc, placeDevice), Stamp(goneHlc, goneDevice)).max()

/** Reads an option id as the live option it stands for: itself, the one it was merged into, or none once deleted. */
private fun optionResolver(options: List<OptionEntity>): (String?) -> String? {
    val byId = options.associateBy { it.id }
    return { start ->
        generateSequence(start?.let(byId::get)) { it.mergedInto?.let(byId::get) }.take(options.size + 1).firstOrNull { it.deletedAt == null }?.id
    }
}

/**
 * One cell under [type]. A stored text is read for what it can be: an option's id or name for a
 * Select (so text changed into a Select reads as picked), a number, a date, `true`; a text type
 * reads an option id as its name. A Multi-select is its picks and any options its text names, and only
 * what [SHOWS_PICKS] lists reads the picks one left: a number or a date has nothing to show of them.
 */
private fun cellOf(type: PropertyType, raw: String?, picks: List<String>, options: List<OptionEntity>, resolve: (String?) -> String?): Cell {
    val names = options.associate { it.id to it.name }
    val order = options.associate { it.id to orderKey(it) }
    val picked = when (type) {
        // A Multi-select changed into a Select reads its first pick.
        PropertyType.SELECT -> listOfNotNull(raw?.let { optionOfToken(it, options, resolve) } ?: picks.mapNotNull(resolve).minByOrNull { order.getValue(it) })
        PropertyType.MULTI_SELECT -> (picks.mapNotNull(resolve) + tokensOf(raw).mapNotNull { optionOfToken(it, options, resolve) }).distinct()
        else -> emptyList()
    }
    val text = when (type) {
        PropertyType.SELECT, PropertyType.MULTI_SELECT -> picked.joinToString(", ") { names.getValue(it) }.ifEmpty { null }
        else -> raw?.let { if (it in names) resolve(it)?.let(names::getValue) else it }
            ?: picks.takeIf { type in SHOWS_PICKS }.orEmpty().mapNotNull(resolve).distinct().joinToString(", ") { names.getValue(it) }.ifEmpty { null }
    }
    return Cell(
        text = text,
        number = raw?.toDoubleOrNull()?.takeIf { it.isFinite() },
        date = raw?.let { runCatching { LocalDate.parse(it) }.getOrNull() },
        checked = raw == "true",
        options = picked,
    )
}

private fun isEmpty(cell: Cell, type: PropertyType) = when (type) {
    PropertyType.RELATION -> cell.pages.isEmpty()
    PropertyType.COMPUTED -> cell.text == null
    PropertyType.NUMBER -> cell.number == null
    PropertyType.DATE -> cell.date == null
    PropertyType.CHECKBOX -> !cell.checked
    PropertyType.SELECT, PropertyType.MULTI_SELECT -> cell.options.isEmpty()
    else -> cell.text == null
}

private fun compare(a: Cell, b: Cell, type: PropertyType, optionOrder: Map<String, String>): Int = when (type) {
    PropertyType.RELATION -> compareValues(a.pages.size, b.pages.size)
    // A computed value sorts as what it is, numbers before dates before text, so the order is one order.
    PropertyType.COMPUTED -> compareValuesBy(a, b, { it.computedRank() }, { it.number }, { it.date }, { it.text?.lowercase() })
    PropertyType.NUMBER -> compareValues(a.number, b.number)
    PropertyType.DATE -> compareValues(a.date, b.date)
    PropertyType.CHECKBOX -> compareValues(a.checked, b.checked)
    PropertyType.INTERVAL -> compareValues(Interval.parse(a.text)?.days(), Interval.parse(b.text)?.days())
    PropertyType.SELECT, PropertyType.MULTI_SELECT -> compareValues(a.options.firstOrNull()?.let(optionOrder::get), b.options.firstOrNull()?.let(optionOrder::get))
    else -> compareValues(a.text?.lowercase(), b.text?.lowercase())
}

/** Tendril's single filter, typed: a Select or Multi-select is compared by option id, a number as a number, a date as a date. */
private fun passes(cell: Cell, type: PropertyType, op: FilterOp, value: String?): Boolean {
    fun equal(): Boolean = when (type) {
        PropertyType.RELATION -> value in cell.pages
        PropertyType.COMPUTED -> cell.text != null && value != null &&
            (if (cell.number != null && value.toDoubleOrNull() != null) value.toDouble() == cell.number else cell.text.equals(value, ignoreCase = true))
        PropertyType.SELECT, PropertyType.MULTI_SELECT -> value in cell.options
        PropertyType.NUMBER -> value?.toDoubleOrNull()?.let { it == cell.number } == true
        PropertyType.DATE -> value != null && runCatching { LocalDate.parse(value) }.getOrNull() == cell.date
        PropertyType.CHECKBOX -> (value == "true") == cell.checked
        else -> cell.text != null && value != null && cell.text.equals(value, ignoreCase = true)
    }
    return when (op) {
        FilterOp.IS_EMPTY -> isEmpty(cell, type)
        FilterOp.IS_NOT_EMPTY -> !isEmpty(cell, type)
        FilterOp.EQUALS -> equal()
        FilterOp.NOT_EQUALS -> !equal()
        FilterOp.CONTAINS -> when (type) {
            PropertyType.RELATION -> value in cell.pages
            PropertyType.SELECT, PropertyType.MULTI_SELECT -> value in cell.options
            else -> value != null && cell.text?.contains(value, ignoreCase = true) == true
        }
    }
}

/** A computed cell's kind, for one sort order: a number, a date, then text. */
private fun Cell.computedRank() = when {
    number != null -> 0
    date != null -> 1
    else -> 2
}

/** A computed cell read back as a formula value: a number, a date or text, as it holds. */
private fun Cell.asValue(): FormulaValue? = number?.let { FormulaValue.Number(it) } ?: date?.let { FormulaValue.DateValue(it) } ?: text?.let { FormulaValue.Text(it) }

/** A formula's value as a cell: its text, and its number, date or truth when it is one. */
private fun FormulaValue.asCell() = Cell(toCellText(), (this as? FormulaValue.Number)?.value, (this as? FormulaValue.DateValue)?.value, this == FormulaValue.Bool(true), emptyList())

/** A related row's cell as a rollup reads it: a number or a date as such, else its text. */
private fun rolledText(cell: Cell, target: PropertyEntity): String? = when (PropertyType.valueOf(target.type)) {
    PropertyType.NUMBER -> cell.number?.let(::formatNumber)
    PropertyType.DATE -> cell.date?.toString()
    else -> cell.text
}

/**
 * The column of a relation's pair that holds its links: the one with the lower id, or [p] itself
 * when its pair is gone (purged on one device while the other kept this column with an edit).
 */
private fun stored(p: PropertyEntity, pairHere: Boolean) = if (pairHere) minOf(p.id, requireNotNull(p.pairPropertyId)) else p.id

private fun relationColumn(id: String, databaseId: String, name: String, key: String, target: String, pair: String, s: Stamp) = Row(PROPERTY, id, mapOf(
    MADE to Group(s, mapOf("database_id" to databaseId, "target_database_id" to target, "pair_property_id" to pair)),
    NAME to Group(s, mapOf("name" to name)),
    PROPERTY_TYPE to Group(s, mapOf("type" to PropertyType.RELATION.name)),
    PLACE to Group(s, mapOf("sort_key" to key)),
))



private fun newOption(id: String, propertyId: String, s: Stamp, name: String, color: Long?, key: String) = Row(PROPERTY_OPTION, id, mapOf(
    MADE to Group(s, mapOf("property_id" to propertyId)),
    NAME to Group(s, mapOf("name" to name)),
    LOOK to Group(s, mapOf("color" to color)),
    PLACE to Group(s, mapOf("sort_key" to key)),
    GONE to Group(s, mapOf("deleted_at" to null, "merged_into" to null)),
))

private fun newView(id: String, databaseId: String, s: Stamp, name: String, type: ViewType, key: String) = Row(PAGE_VIEW, id, mapOf(
    MADE to Group(s, mapOf("database_id" to databaseId)),
    NAME to Group(s, mapOf("name" to name)),
    VIEW_KIND to Group(s, mapOf("view_type" to type.name, "group_by" to null, "date_property" to null, "end_date_property" to null)),
    VIEW_SHOW to Group(s, mapOf("shown" to null)),
    VIEW_SORT to Group(s, mapOf("sort_property" to null, "sort_descending" to false)),
    VIEW_FILTER to Group(s, mapOf("filter_property" to null, "filter_op" to null, "filter_value" to null)),
    PLACE to Group(s, mapOf("sort_key" to key)),
    GONE to Group(s, mapOf("deleted_at" to null)),
))

private fun ViewEntity.toView() = View(
    id, name, ViewType.valueOf(viewType), groupBy, dateProperty, endDateProperty, shown?.split(',')?.filter { it.isNotEmpty() },
    sortProperty, sortDescending, filterProperty, filterOp?.let(FilterOp::valueOf), filterValue,
)
