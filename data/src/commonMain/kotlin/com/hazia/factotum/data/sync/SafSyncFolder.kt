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
    fun size(id: String): Long?

    /** Renames the document; a provider may give it a new id, which is returned. */
    fun rename(id: String, name: String): String
    fun delete(id: String)

    data class Doc(val name: String, val id: String, val directory: Boolean)
}

/**
 * SPEC:R45: the sync folder on Android's shared storage, chosen with the system folder picker. SAF has
 * no replace in one step: a rename onto a name in use makes a second name ("log (1)"), not a
 * replace. So a new file is written whole under `TEMP_PREFIX + name` and renamed into place, which is
 * a replace in one step; a file that exists is written in place, and a reader that meets it torn
 * reads it again from the start (SPEC:R36, R40).
 */
class SafSyncFolder(private val docs: Documents) : SyncFolder {

    override fun list(dir: String): List<String> = dirId(dir.parts(), create = false).let { id ->
        if (id == MISSING) emptyList() else docs.children(id).map { it.name }
    }

    override fun size(path: String): Long? = find(path)?.let(docs::size)

    override fun read(path: String): ByteArray? = find(path)?.let(docs::read)

    override fun replace(path: String, bytes: ByteArray) {
        val parts = path.parts()
        val dir = dirId(parts.dropLast(1), create = true)
        val name = parts.last()
        val existing = docs.children(dir).firstOrNull { it.name == name && !it.directory }
        if (existing != null) {
            docs.write(existing.id, bytes)
            return
        }
        // A temp file a stopped write left behind is written over, not doubled.
        val tmpName = TEMP_PREFIX + name
        val tmp = docs.children(dir).firstOrNull { it.name == tmpName }?.id ?: docs.createFile(dir, tmpName)
        docs.write(tmp, bytes)
        docs.rename(tmp, name)
    }

    override fun delete(path: String) {
        find(path)?.let(docs::delete)
    }

    private fun find(path: String): String? {
        val parts = path.parts()
        val dir = dirId(parts.dropLast(1), create = false)
        if (dir == MISSING) return null
        return docs.children(dir).firstOrNull { it.name == parts.last() && !it.directory }?.id
    }

    /** The id of the directory at [parts] under the root (null is the root), made when [create]. */
    private fun dirId(parts: List<String>, create: Boolean): String? {
        var id: String? = null
        for (name in parts) {
            val child = docs.children(id).firstOrNull { it.name == name && it.directory }?.id
            id = child ?: if (create) docs.createDirectory(id, name) else return MISSING
        }
        return id
    }

    private fun String.parts() = split('/').filter { it.isNotEmpty() }.also { p ->
        require(p.none { it == "." || it == ".." }) { "not a folder path: $this" }
    }

    private companion object {
        const val MISSING = "\u0000missing"
    }
}
