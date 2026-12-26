package com.hazia.factotum.data.sync

/**
 * What a folder of documents offers, as Android's Storage Access Framework gives it: children by
 * name, a new document, a write that truncates, a read, a rename and a delete. [SafSyncFolder] is
 * written against this, so its rules are tested on the JVM and [ContractDocuments] alone talks to
 * the provider.
 */
interface Documents {
    /** The children of the directory [dir] (null for the tree's root): name to id, with whether each is a directory. */
    fun children(dir: String?): List<Doc>

    fun createFile(dir: String?, name: String): String
    fun createDirectory(dir: String?, name: String): String

    /** Replaces the document's bytes, truncating first ("wt"). */
    fun write(id: String, bytes: ByteArray)
    fun read(id: String): ByteArray?

    /** The document's first [count] bytes, or all of a shorter one, read without the rest. */
    fun start(id: String, count: Int): ByteArray?
    fun size(id: String): Long?

    /** Renames the document; a provider may give it a new id, which is returned. */
    fun rename(id: String, name: String): String
    fun delete(id: String)

    data class Doc(val name: String, val id: String, val directory: Boolean)
}

/**
 * SPEC:R45: the sync folder on Android's shared storage, chosen with the system folder picker. SAF has
 * no replace in one step: a rename onto a name in use makes a second name ("log (1)"), not a replace,
 * and a write in place that stops part way leaves the file cut short (SPEC:R36). So a file is always
 * written whole under `TEMP_PREFIX + name` first, and then swapped in:
 *
 * 1. the old file, if any, is renamed `OLD_PREFIX + name`;
 * 2. the new one is renamed `name`;
 * 3. the old one is deleted.
 *
 * A stop between the steps is finished or undone by the device whose swap it was, the next time it
 * lists its own directory ([listOwn]) or replaces that file ([heal]): with `name` gone, a `.tmp-`
 * beside an `.old-` was written whole before the swap began, so it goes into place; an `.old-` alone
 * goes back. Any other read changes nothing: a swap in another device's directory may only be half
 * carried by Syncthing, and a file written there by two devices at once is a clash. With `name` gone it
 * reads the `.old-` as `name` ([shown]). A reader therefore meets one whole version or the other, never
 * a file cut short. In a directory every device writes, any of them takes step 3 for another ([listShared]),
 * and only that one: with `name` in its place, the `.old-` is read by nobody.
 */
class SafSyncFolder(private val docs: Documents) : SyncFolder {

    /**
     * Directory ids by path, as walks from the root found them, so a pass's reads do not each walk
     * the path again, one provider query a step. Only a find trusts them, since a hit proves its
     * directory still holds the file; a miss walks again, for a folder deleted or remade outside the
     * app. A write always walks. Replaced whole, never changed in place: two threads at worst walk twice.
     */
    @kotlin.concurrent.Volatile private var dirs: Map<List<String>, String?> = emptyMap()

    override fun list(dir: String): List<String> =
        cached(dir.parts()) { id -> shown(id).map { it.name }.ifEmpty { null } }.orEmpty()

    override fun listOwn(dir: String): List<String> =
        cached(dir.parts()) { id -> heal(id).map { it.name }.ifEmpty { null } }.orEmpty()

    override fun listShared(dir: String): List<String> = cached(dir.parts()) { id ->
        val children = docs.children(id)
        for (old in children) if (!old.directory && old.name.startsWith(OLD_PREFIX) && children.file(old.name.removePrefix(OLD_PREFIX)) != null) docs.delete(old.id)
        shown(children).map { it.name }.ifEmpty { null }
    }.orEmpty()

    override fun size(path: String): Long? = find(path)?.let(docs::size)

    override fun read(path: String): ByteArray? = find(path)?.let(docs::read)

    override fun start(path: String, count: Int): ByteArray? = find(path)?.let { docs.start(it, count) }

    override fun replace(path: String, bytes: ByteArray) {
        val parts = path.parts()
        val dir = dirId(parts.dropLast(1), create = true)
        val name = parts.last()
        val children = heal(dir, only = name)
        // A temp file a stopped write left behind is written over, not doubled.
        val tmp = children.file(TEMP_PREFIX + name)?.id ?: docs.createFile(dir, TEMP_PREFIX + name)
        docs.write(tmp, bytes)
        // A rename can give the document a new id (Android's external storage provider names them by
        // path), so the old copy is deleted by the id its rename returned, never by its id before.
        val old = children.file(name)?.let { docs.rename(it.id, OLD_PREFIX + name) }
        docs.rename(tmp, name)
        if (old != null) docs.delete(old)
    }

    override fun delete(path: String) {
        val parts = path.parts()
        val name = parts.last()
        // The set-aside copy first, or a stop between the two would leave it to be read as the file.
        cached(parts.dropLast(1)) { dir -> docs.children(dir).let { listOfNotNull(it.file(OLD_PREFIX + name), it.file(name)) }.ifEmpty { null } }
            ?.forEach { docs.delete(it.id) }
    }

    private fun find(path: String): String? {
        val parts = path.parts()
        return cached(parts.dropLast(1)) { dir -> shown(dir).file(parts.last())?.id }
    }

    /** [look] in the directory at [parts]: under its remembered id first, and on a miss under the id a walk finds now. */
    private fun <T : Any> cached(parts: List<String>, look: (String?) -> T?): T? {
        if (parts in dirs) look(dirs[parts])?.let { return it }
        val dir = dirId(parts, create = false)
        return if (dir == MISSING) null else look(dir)
    }

    /** The children of [dir] with nothing in it changed: a file set aside in a swap stands for its name while that is gone. */
    private fun shown(dir: String?): List<Documents.Doc> = shown(docs.children(dir))

    private fun shown(children: List<Documents.Doc>): List<Documents.Doc> = children.mapNotNull { d ->
        val name = d.name.removePrefix(OLD_PREFIX)
        when {
            d.directory || name == d.name -> d
            children.file(name) != null -> null
            else -> d.copy(name = name)
        }
    }

    /**
     * The children of [dir], once a swap a stop left part way is finished or undone (see the class): any
     * swap in a directory only this device writes, or [only] the one of the file it is about to replace.
     * A `.tmp-` with no `.old-` beside it is a write that stopped before its swap began: left as it is,
     * and written over by the next replace.
     */
    private fun heal(dir: String?, only: String? = null): List<Documents.Doc> {
        val children = docs.children(dir)
        var changed = false
        for (old in children.filter { !it.directory && it.name.startsWith(OLD_PREFIX) }) {
            val name = old.name.removePrefix(OLD_PREFIX)
            if (only != null && name != only) continue
            when {
                children.file(name) != null -> docs.delete(old.id)
                children.file(TEMP_PREFIX + name) != null -> {
                    docs.rename(children.file(TEMP_PREFIX + name)!!.id, name)
                    docs.delete(old.id)
                }
                else -> docs.rename(old.id, name)
            }
            changed = true
        }
        return if (changed) docs.children(dir) else children
    }

    private fun List<Documents.Doc>.file(name: String) = firstOrNull { it.name == name && !it.directory }

    /** The id of the directory at [parts] under the root (null is the root), made when [create]. */
    private fun dirId(parts: List<String>, create: Boolean): String? {
        var id: String? = null
        for (name in parts) {
            val child = docs.children(id).firstOrNull { it.name == name && it.directory }?.id
            id = child ?: if (create) docs.createDirectory(id, name) else return MISSING.also { dirs = dirs - listOf(parts) }
        }
        dirs = dirs + (parts to id)
        return id
    }

    private fun String.parts() = split('/').filter { it.isNotEmpty() }.also { p ->
        require(p.none { it == "." || it == ".." }) { "not a folder path: $this" }
    }

    private companion object {
        const val MISSING = "\u0000missing"

        /** The old copy of a file being swapped out (see the class). */
        const val OLD_PREFIX = ".old-"
    }
}
