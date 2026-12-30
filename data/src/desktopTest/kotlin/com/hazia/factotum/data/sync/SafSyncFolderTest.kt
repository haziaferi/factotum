package com.hazia.factotum.data.sync

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * A tree of documents as Android's ExternalStorageProvider keeps one: a new document or a rename onto
 * a name in use takes a second name, `name (1)`, never replacing the first; a write truncates ("wt").
 *
 * With [stopAt] set, the change of that number (a create, write, rename or delete, counted from 1)
 * stops the process: it throws, and a write it stops has truncated the file and written only a third,
 * as a write in place does when the app is killed part way.
 */
internal class SafDocuments(var stopAt: Int? = null) : Documents {
    private var changes = 0

    private fun change(stopped: () -> Unit = {}) {
        changes++
        if (changes == stopAt) {
            stopped()
            throw java.io.IOException("stopped at change $changes")
        }
    }

    private class Node(var name: String, val parent: String?, val directory: Boolean, var bytes: ByteArray = ByteArray(0))

    private val nodes = linkedMapOf<String, Node>()
    private var next = 0
    var writes = 0
        private set

    /** How many times a directory was listed: one provider query each. */
    var listings = 0

    override fun children(dir: String?): List<Documents.Doc> {
        listings++
        return nodes.filter { it.value.parent == dir }.map { (id, n) -> Documents.Doc(n.name, id, n.directory) }
    }

    /** Deletes the directory at [path] and makes it again with [files], as Syncthing may: a new id for the same path. */
    fun remake(path: String, files: Map<String, ByteArray>) {
        val parts = path.split('/')
        var parent: String? = null
        for (name in parts.dropLast(1)) parent = nodes.entries.single { it.value.parent == parent && it.value.name == name }.key
        nodes.entries.singleOrNull { it.value.parent == parent && it.value.name == parts.last() }?.let { delete(it.key) }
        val dir = createDirectory(parent, parts.last())
        files.forEach { (name, bytes) -> write(createFile(dir, name), bytes) }
    }

    private fun unique(dir: String?, name: String): String {
        val taken = children(dir).map { it.name }.toSet()
        if (name !in taken) return name
        return generateSequence(1) { it + 1 }.map { "$name ($it)" }.first { it !in taken }
    }

    private fun create(dir: String?, name: String, directory: Boolean): String {
        change()
        return "doc${next++}".also { nodes[it] = Node(unique(dir, name), dir, directory) }
    }

    override fun createFile(dir: String?, name: String) = create(dir, name, false)
    override fun createDirectory(dir: String?, name: String) = create(dir, name, true)

    override fun write(id: String, bytes: ByteArray) {
        val n = nodes[id] ?: throw java.io.FileNotFoundException("no document $id")
        // A third, mid-line: never a whole earlier version by chance.
        change { n.bytes = bytes.copyOf(bytes.size / 3) }
        n.bytes = bytes.copyOf()
        writes++
    }

    override fun read(id: String) = nodes[id]?.bytes?.copyOf()
    override fun start(id: String, count: Int) = nodes[id]?.bytes?.let { it.copyOf(minOf(count, it.size)) }
    override fun size(id: String) = nodes[id]?.bytes?.size?.toLong()

    /** As Android's external storage provider does, whose ids are paths: the renamed document has a new id, and the old one names nothing. */
    override fun rename(id: String, name: String): String {
        change()
        val n = nodes.remove(id) ?: error("no document $id")
        n.name = unique(n.parent, name)
        val renamed = "doc${next++}"
        nodes[renamed] = n
        nodes.filter { it.value.parent == id }.forEach { (child, c) -> nodes[child] = Node(c.name, renamed, c.directory, c.bytes) }
        return renamed
    }

    override fun delete(id: String) {
        change()
        nodes.remove(id) ?: throw java.io.FileNotFoundException("no document $id")
        nodes.filter { it.value.parent == id }.keys.forEach(::delete)
    }

    /** The changes made so far, so a test can stop the next one. */
    fun changesSoFar() = changes

    /** Every file's path, `/`-separated, as a person would see the folder. */
    fun paths(): List<String> = nodes.filterValues { !it.directory }.map { (id, _) -> path(id) }.sorted()

    private fun path(id: String): String = nodes.getValue(id).let { n -> (n.parent?.let { path(it) + "/" } ?: "") + n.name }
}

class SafSyncFolderTest {

    /** A file's start is read by its path, as the whole file is; a missing one has none. */
    @Test
    fun aFilesStartIsReadByItsPath() {
        val folder = SafSyncFolder(SafDocuments())
        folder.replace("old/a.fbak", "FCTB and the rest".encodeToByteArray())

        assertContentEquals("FCTB".encodeToByteArray(), folder.start("old/a.fbak", 4))
        assertNull(folder.start("old/absent", 4))
    }

    /**
     * SPEC:R36, R45: a replace stopped at any point (the app killed, a disk full) leaves, at the next
     * read, the old file or the new one whole, never one cut short, and no copy beside it; and the next
     * replace lands whole. A write in place would leave half the file, which the next export would
     * build on, and the lines cut off would reach no peer.
     */
    @Test
    fun aReplaceStoppedAtAnyPointLeavesTheOldFileOrTheNewOneWhole() {
        val path = FolderLayout.segment("A", 0)
        val old = "one\n".repeat(50).encodeToByteArray()
        val new = ("one\n".repeat(50) + "two\n".repeat(50)).encodeToByteArray()
        for (stop in 1..8) {
            val docs = SafDocuments()
            SafSyncFolder(docs).replace(path, old)
            docs.stopAt = stop + docs.changesSoFar()
            runCatching { SafSyncFolder(docs).replace(path, new) }
            docs.stopAt = null

            val peer = SafSyncFolder(docs)
            val before = docs.changesSoFar()
            val seen = peer.read(path)
            assertTrue(seen.contentEquals(old) || seen.contentEquals(new), "stopped at change $stop: a peer read ${seen?.size} bytes")
            assertEquals(before, docs.changesSoFar(), "stopped at change $stop: a peer's read wrote")

            val folder = SafSyncFolder(docs)
            assertEquals(listOf("log-000000.jsonl"), folder.listOwn(FolderLayout.dir("A")).filterNot { it.startsWith(TEMP_PREFIX) }, "stopped at change $stop")
            assertTrue(docs.paths().none { "/.old-" in it }, "stopped at change $stop: ${docs.paths()}")
            val read = folder.read(path)
            assertTrue(read.contentEquals(old) || read.contentEquals(new), "stopped at change $stop: ${read?.size} bytes read")
            assertEquals(listOf("log-000000.jsonl"), folder.list(FolderLayout.dir("A")).filterNot { it.startsWith(TEMP_PREFIX) }, "stopped at change $stop")

            folder.replace(path, new + "three\n".encodeToByteArray())
            assertContentEquals(new + "three\n".encodeToByteArray(), folder.read(path), "stopped at change $stop")
            assertEquals(listOf("devices/A/log-000000.jsonl"), docs.paths(), "stopped at change $stop")
        }
    }

    /**
     * SPEC:R35, R45: a swap that Syncthing has carried half way, or that another device stopped in, is that
     * device's to finish: a reader leaves the directory as it is and reads the old file, whole, as the one it stands
     * for; never the new one, whose bytes may still be on their way. A write here to that file settles it.
     */
    @Test
    fun anotherDevicesHalfDoneSwapIsReadWithoutTouchingItsFolder() {
        val docs = SafDocuments()
        val log = FolderLayout.segment("B", 5)
        docs.createDirectory(docs.createDirectory(null, "devices"), "B")
        docs.remake("devices/B", mapOf(
            ".old-log-000005.jsonl" to "one\n".encodeToByteArray(),
            ".tmp-log-000005.jsonl" to "one\ntw".encodeToByteArray(),
            ".old-log-000004.jsonl" to "older\n".encodeToByteArray(),
            "log-000004.jsonl" to "whole\n".encodeToByteArray(),
        ))
        val folder = SafSyncFolder(docs)
        val before = docs.changesSoFar() to docs.paths()

        assertEquals(setOf("log-000005.jsonl", ".tmp-log-000005.jsonl", "log-000004.jsonl"), folder.list("devices/B").toSet())
        assertContentEquals("one\n".encodeToByteArray(), folder.read(log))
        assertEquals(4L, folder.size(log))
        assertContentEquals("one".encodeToByteArray(), folder.start(log, 3))
        assertContentEquals("whole\n".encodeToByteArray(), folder.read(FolderLayout.segment("B", 4)))
        assertEquals(before, docs.changesSoFar() to docs.paths(), "a read wrote into another device's folder")

        // Its own device, back, finishes both swaps.
        assertEquals(setOf("log-000004.jsonl", "log-000005.jsonl"), folder.listOwn("devices/B").toSet())
        assertEquals(listOf("devices/B/log-000004.jsonl", "devices/B/log-000005.jsonl"), docs.paths())
    }

    /** SPEC:R45: a file deleted while its old copy is still set aside is gone, not read again from that copy; no other file's swap is touched. */
    @Test
    fun aDeletedFileIsNotReadAgainFromItsOldCopy() {
        val docs = SafDocuments()
        docs.createDirectory(null, "blobs")
        docs.remake("blobs", mapOf(".old-a.jpg" to byteArrayOf(1), "a.jpg" to byteArrayOf(2), ".old-b.jpg" to byteArrayOf(3), ".old-c.jpg" to byteArrayOf(4)))
        val folder = SafSyncFolder(docs)

        folder.delete("blobs/a.jpg")
        folder.delete("blobs/b.jpg")

        assertNull(folder.read("blobs/a.jpg"))
        assertNull(folder.read("blobs/b.jpg"))
        assertEquals(listOf("c.jpg"), folder.list("blobs"))
        folder.replace("blobs/d.jpg", byteArrayOf(5))
        assertEquals(listOf("blobs/.old-c.jpg", "blobs/d.jpg"), docs.paths())
        folder.replace("blobs/c.jpg", byteArrayOf(6))
        assertEquals(listOf("blobs/c.jpg", "blobs/d.jpg"), docs.paths())
    }

    /** SPEC:R36, R45: a replace leaves one file of the name, whole, and no temporary file, though SAF cannot rename over a name in use. */
    @Test
    fun aReplaceLandsWholeAndLeavesNoTemporaryFile() {
        val docs = SafDocuments()
        val folder = SafSyncFolder(docs)
        val path = FolderLayout.segment("A", 0)

        folder.replace(path, "one\n".encodeToByteArray())
        folder.replace(path, "one\ntwo\n".encodeToByteArray())

        assertContentEquals("one\ntwo\n".encodeToByteArray(), folder.read(path))
        assertEquals(8L, folder.size(path))
        assertEquals(listOf("log-000000.jsonl"), folder.list(FolderLayout.dir("A")))
        assertEquals(listOf("A"), folder.list(FolderLayout.DEVICES))
        assertEquals(listOf("devices/A/log-000000.jsonl"), docs.paths())
    }

    /** SPEC:R36: a file new to the folder appears whole, under its own name, only once written. */
    @Test
    fun aNewFileIsWrittenUnderATemporaryNameAndRenamedIntoPlace() {
        val docs = SafDocuments()
        val folder = SafSyncFolder(docs)

        folder.replace("devices/A/snapshot-000064.jsonl", "all\n".encodeToByteArray())

        assertEquals(listOf("devices/A/snapshot-000064.jsonl"), docs.paths())
        assertContentEquals("all\n".encodeToByteArray(), folder.read("devices/A/snapshot-000064.jsonl"))
    }

    /** A temporary file a stopped write left is written over and renamed, not left beside a second one. */
    @Test
    fun aTemporaryFileAStoppedWriteLeftIsUsedAgain() {
        val docs = SafDocuments()
        val folder = SafSyncFolder(docs)
        folder.replace("devices/A/.tmp-log-000001.jsonl", "torn".encodeToByteArray())

        folder.replace("devices/A/log-000001.jsonl", "line\n".encodeToByteArray())

        assertEquals(listOf("devices/A/log-000001.jsonl"), docs.paths())
        assertContentEquals("line\n".encodeToByteArray(), folder.read("devices/A/log-000001.jsonl"))
    }

    /** A read lists only the file's own directory once its path was walked, and finds the file again when that directory is made anew. */
    @Test
    fun aReadWalksThePathOnceAndAgainOnlyWhenItsDirectoryIsRemade() {
        val docs = SafDocuments()
        val folder = SafSyncFolder(docs)
        folder.replace("devices/A/log-000000.jsonl", "one\n".encodeToByteArray())
        folder.replace("devices/A/log-000001.jsonl", "two\n".encodeToByteArray())

        assertContentEquals("one\n".encodeToByteArray(), folder.read("devices/A/log-000000.jsonl"))
        val before = docs.listings
        assertEquals(4L, folder.size("devices/A/log-000001.jsonl"))
        assertContentEquals("two\n".encodeToByteArray(), folder.read("devices/A/log-000001.jsonl"))
        assertEquals(2, docs.listings - before, "one listing each, of devices/A alone")

        docs.remake("devices/A", mapOf("log-000000.jsonl" to "new\n".encodeToByteArray()))
        assertContentEquals("new\n".encodeToByteArray(), folder.read("devices/A/log-000000.jsonl"))
        assertEquals(listOf("log-000000.jsonl"), folder.list("devices/A"))
        assertNull(folder.read("devices/A/log-000001.jsonl"))
        docs.remake("devices/A", emptyMap())
        assertEquals(emptyList(), folder.list("devices/A"))
    }

    @Test
    fun aMissingFileOrDirectoryReadsAsAbsentAndADeletedFileIsGone() {
        val docs = SafDocuments()
        val folder = SafSyncFolder(docs)

        assertNull(folder.read("devices/A/log-000000.jsonl"))
        assertNull(folder.size("devices/A/log-000000.jsonl"))
        assertEquals(emptyList(), folder.list("devices/A"))
        folder.delete("devices/A/log-000000.jsonl")

        folder.replace("devices/A/snapshot-000063.jsonl", byteArrayOf(1))
        folder.delete("devices/A/snapshot-000063.jsonl")
        assertEquals(emptyList(), docs.paths())
    }
}
