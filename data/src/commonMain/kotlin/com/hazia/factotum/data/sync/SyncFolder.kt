package com.hazia.factotum.data.sync

/**
 * The folder Syncthing keeps in step between devices, seen through `/`-separated relative paths.
 * Blocking: call it off the main thread.
 */
interface SyncFolder {
    /** The names of the files and directories directly under [dir]; empty when [dir] does not exist. */
    fun list(dir: String): List<String>

    /**
     * [list] of a directory only this device writes, once what a stopped [replace] left there is finished
     * or undone. No other call but [listShared] may change a file the person's other devices write: Syncthing
     * would carry the change to them, against their own writing.
     */
    fun listOwn(dir: String): List<String> = list(dir)

    /**
     * [list] of a directory every device writes, once the old copies a stopped [replace] left beside files that are
     * in their place are deleted: whoever finds one clears it, as its own device may never write that file again.
     */
    fun listShared(dir: String): List<String> = list(dir)

    /** The file's length in bytes, or null when it does not exist. */
    fun size(path: String): Long?

    /** The whole file, or null when it does not exist. */
    fun read(path: String): ByteArray?

    /** The file's first [count] bytes, or all of a shorter one, read without the rest; null when it does not exist. */
    fun start(path: String, count: Int): ByteArray?

    /**
     * Replaces the file at [path] with [bytes] in one step (SPEC:R36, requirement 3): readers, this
     * device's and its peers' alike, see the old file or the new one, never a mix. The bytes go first to `TEMP_PREFIX + name` beside it, which a
     * crash can leave behind; the exporter clears those in its own directory.
     */
    fun replace(path: String, bytes: ByteArray)

    fun delete(path: String)
}

internal const val TEMP_PREFIX = ".tmp-"

/** Where each device's files sit (ADR 13): `devices/<device-id>/log-<seq>.jsonl` and `snapshot-<seq>.jsonl`. */
internal object FolderLayout {
    const val DEVICES = "devices"
    private val SEGMENT = Regex("""log-(\d{6,})\.jsonl""")
    private val SNAPSHOT = Regex("""snapshot-(\d{6,})\.jsonl""")

    fun dir(device: String) = "$DEVICES/$device"
    fun segment(device: String, seq: Long) = "${dir(device)}/log-${pad(seq)}.jsonl"
    fun snapshot(device: String, seq: Long) = "${dir(device)}/snapshot-${pad(seq)}.jsonl"

    fun segmentSeq(name: String): Long? = SEGMENT.matchEntire(name)?.groupValues?.get(1)?.toLong()
    fun snapshotSeq(name: String): Long? = SNAPSHOT.matchEntire(name)?.groupValues?.get(1)?.toLong()

    /** Syncthing's name for the losing side of a clash on one file; only possible here if a device id was cloned. */
    fun isConflictCopy(name: String) = ".sync-conflict-" in name

    private fun pad(seq: Long) = seq.toString().padStart(6, '0')
}
