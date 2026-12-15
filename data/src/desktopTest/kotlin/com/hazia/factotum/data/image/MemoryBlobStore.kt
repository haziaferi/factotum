package com.hazia.factotum.data.image

/** A device's pictures in memory, as a test's devices keep them. */
internal class MemoryBlobStore : BlobStore {
    val files = mutableMapOf<String, ByteArray>()
    /** How many times a picture's bytes were read. */
    var reads = 0
    /** Set, the device's storage is full: a write fails. */
    var full = false

    override fun read(name: String) = files[name]?.copyOf()?.also { reads++ }
    override fun size(name: String) = files[name]?.size?.toLong()
    override fun write(name: String, bytes: ByteArray) {
        if (full) throw java.io.IOException("No space left on device")
        files[name] = bytes.copyOf()
    }
    override fun delete(name: String) { files.remove(name) }
    override fun list() = files.keys.toList()
}
