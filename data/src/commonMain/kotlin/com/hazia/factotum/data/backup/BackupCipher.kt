package com.hazia.factotum.data.backup

/**
 * Seals a backup or one of its pictures with a passphrase (SPEC:R218). A sealed file carries a plain
 * [header] the seal authenticates: what a device may read without the passphrase, such as which
 * pictures a backup names, so it can collect its own pictures (SPEC:R217) without opening a backup.
 */
interface BackupCipher {
    /** The bytes every sealed file starts with, so another file is told from one by its start alone. */
    val mark: ByteArray

    fun seal(passphrase: String, header: ByteArray, plain: ByteArray): ByteArray

    /** The plain bytes, or null when [passphrase] does not open [sealed], or it was changed, or it is no sealed file. */
    fun open(passphrase: String, sealed: ByteArray): ByteArray?

    /** The plain header of [sealed], unchecked, or null when it is no sealed file; its first [headerNeeds] bytes are enough. */
    fun header(sealed: ByteArray): ByteArray?

    /** How many of a sealed file's first bytes [headerNeeds] reads. */
    val lead: Int

    /** How many of a sealed file's first bytes [header] needs, told by its first [lead] of them, or null when they start no sealed file. */
    fun headerNeeds(start: ByteArray): Long?

    /**
     * A name for [passphrase]'s key on [device], the same at every run: two passphrases get two, so their
     * pictures never share a file (SPEC:R235). It is as slow to try a passphrase against as a sealed file
     * is, and a guess tried against one device's name tells nothing about another's.
     */
    fun keyId(passphrase: String, device: String): String
}
