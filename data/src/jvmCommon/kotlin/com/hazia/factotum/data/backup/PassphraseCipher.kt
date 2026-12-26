package com.hazia.factotum.data.backup

import java.nio.ByteBuffer
import java.security.SecureRandom
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * SPEC:R218: AES-256-GCM under a key derived from the passphrase with PBKDF2-HMAC-SHA256, both in
 * every JVM the app runs on (Android since API 26; `minSdk` is 30), so no library is added.
 *
 * A sealed file is `FCTB`, a format byte, the iterations, a 16-byte salt, a 12-byte nonce, the plain
 * header's length and the header, then the ciphertext with its 16-byte tag. Everything before the
 * ciphertext is the additional data, so a changed header or iteration count fails to open, as a wrong
 * passphrase does.
 *
 * Deriving a key is slow on purpose, so one instance keeps one salt and its key for every file it
 * seals (a backup and the pictures written with it), each under a nonce of its own, and remembers
 * every key it derived to open files.
 */
class PassphraseCipher(
    private val iterations: Int = ITERATIONS,
    private val random: SecureRandom = SecureRandom(),
) : BackupCipher {
    private var sealing: Triple<String, ByteArray, SecretKeySpec>? = null
    private val opened = mutableMapOf<Triple<String, String, Int>, SecretKeySpec>()
    private val ids = mutableMapOf<Pair<String, String>, String>()

    override val mark: ByteArray get() = MAGIC + FORMAT

    override fun seal(passphrase: String, header: ByteArray, plain: ByteArray): ByteArray {
        val (_, salt, key) = sealing?.takeIf { it.first == passphrase }
            ?: ByteArray(SALT).also(random::nextBytes).let { Triple(passphrase, it, derive(passphrase, it, iterations)) }.also { sealing = it }
        val nonce = ByteArray(NONCE).also(random::nextBytes)
        val head = ByteBuffer.allocate(PREFIX + header.size)
            .put(MAGIC).put(FORMAT).putInt(iterations).put(salt).put(nonce).putInt(header.size).put(header).array()
        val cipher = Cipher.getInstance(TRANSFORM).apply {
            init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(TAG_BITS, nonce))
            updateAAD(head)
        }
        return head + cipher.doFinal(plain)
    }

    override fun open(passphrase: String, sealed: ByteArray): ByteArray? {
        val parts = parse(sealed) ?: return null
        val key = opened.getOrPut(Triple(passphrase, parts.salt.toHex(), parts.iterations)) { derive(passphrase, parts.salt, parts.iterations) }
        val cipher = Cipher.getInstance(TRANSFORM).apply {
            init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, parts.nonce))
            updateAAD(sealed, 0, parts.bodyAt)
        }
        return try {
            cipher.doFinal(sealed, parts.bodyAt, sealed.size - parts.bodyAt)
        } catch (_: AEADBadTagException) {
            null
        }
    }

    override fun header(sealed: ByteArray): ByteArray? = parse(sealed)?.header

    override val lead: Int get() = PREFIX

    override fun headerNeeds(start: ByteArray): Long? {
        if (start.size < PREFIX || !marked(start)) return null
        val length = ByteBuffer.wrap(start, PREFIX - 4, 4).int
        return if (length < 0) null else PREFIX + length.toLong() + TAG_BITS / 8
    }

    /**
     * The first 8 bytes of a key derived from [passphrase] under a salt naming [device], at this
     * instance's iterations, in hex: the same for one passphrase on every run, and no quicker to guess
     * from than a sealed file. A salt shared by every device would let one list of guesses, worked out
     * once, be checked against every key id in any folder.
     */
    override fun keyId(passphrase: String, device: String): String =
        ids.getOrPut(passphrase to device) { derive(passphrase, KEY_ID_SALT + device.encodeToByteArray(), iterations).encoded.copyOf(KEY_ID_BYTES).toHex() }

    private class Parts(val iterations: Int, val salt: ByteArray, val nonce: ByteArray, val header: ByteArray, val bodyAt: Int)

    private fun marked(bytes: ByteArray) = bytes.copyOfRange(0, MAGIC.size).contentEquals(MAGIC) && bytes[MAGIC.size] == FORMAT

    private fun parse(sealed: ByteArray): Parts? {
        if (sealed.size < PREFIX + TAG_BITS / 8 || !marked(sealed)) return null
        val b = ByteBuffer.wrap(sealed, MAGIC.size + 1, sealed.size - MAGIC.size - 1)
        val iterations = b.int
        if (iterations !in 1..MAX_ITERATIONS) return null
        val salt = ByteArray(SALT).also(b::get)
        val nonce = ByteArray(NONCE).also(b::get)
        val length = b.int
        if (length < 0 || length > b.remaining() - TAG_BITS / 8) return null
        val header = ByteArray(length).also(b::get)
        return Parts(iterations, salt, nonce, header, PREFIX + length)
    }

    private fun derive(passphrase: String, salt: ByteArray, iterations: Int): SecretKeySpec {
        val spec = PBEKeySpec(passphrase.toCharArray(), salt, iterations, KEY_BITS)
        try {
            return SecretKeySpec(SecretKeyFactory.getInstance(KDF).generateSecret(spec).encoded, "AES")
        } finally {
            spec.clearPassword()
        }
    }

    companion object {
        /** OWASP's 2023 count for PBKDF2-HMAC-SHA256. */
        const val ITERATIONS = 600_000
        /**
         * The most a file may ask for, ten times [ITERATIONS]: the count is read before anything is
         * checked, so a file in the folder could otherwise hold a restore for minutes per salt (SPEC:R218).
         */
        const val MAX_ITERATIONS = 10 * ITERATIONS
        private val MAGIC = "FCTB".encodeToByteArray()
        private const val FORMAT: Byte = 1
        private const val SALT = 16
        private val KEY_ID_SALT = "factotum backup key id".encodeToByteArray()
        private const val KEY_ID_BYTES = 8
        private const val NONCE = 12
        private const val TAG_BITS = 128
        private const val KEY_BITS = 256
        private const val PREFIX = 4 + 1 + 4 + SALT + NONCE + 4
        private const val TRANSFORM = "AES/GCM/NoPadding"
        private const val KDF = "PBKDF2WithHmacSHA256"
    }
}

private fun ByteArray.toHex() = joinToString("") { "%02x".format(it) }
