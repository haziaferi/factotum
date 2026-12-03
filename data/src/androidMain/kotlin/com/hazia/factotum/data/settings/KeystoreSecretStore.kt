package com.hazia.factotum.data.settings

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING
import java.security.KeyStore
import javax.crypto.AEADBadTagException
import javax.crypto.BadPaddingException
import javax.crypto.Cipher
import javax.crypto.IllegalBlockSizeException
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Seals and opens a secret's bytes; [open] answers null for bytes it did not seal or that were changed. */
interface SecretSeal {
    fun seal(plain: ByteArray): ByteArray
    fun open(sealed: ByteArray): ByteArray?
}

/**
 * SPEC:R118, R121: the Android app's SECRET store. Each secret is a file of its own in [dir], sealed
 * by [seal], so the plain text never reaches the disk. A file [seal] cannot open (the Keystore key was
 * lost, as after a lock-screen reset on some phones, or the file was damaged) reads as no secret: the
 * person enters it again, which is the cost of a key that never leaves the device.
 */
class KeystoreSecretStore(private val dir: File, private val seal: SecretSeal = AndroidKeystoreSeal()) : SecretStore {

    override fun get(key: String): String? = file(key).takeIf { it.isFile }?.readBytes()?.let(seal::open)?.decodeToString()

    /** One write at a time, so two never share a temporary file. */
    @Synchronized
    override fun put(key: String, value: String?) {
        val target = file(key)
        if (value == null) {
            Files.deleteIfExists(target.toPath())
            return
        }
        dir.mkdirs()
        val tmp = File(dir, ".tmp-$key")
        tmp.writeBytes(seal.seal(value.encodeToByteArray()))
        Files.move(tmp.toPath(), target.toPath(), ATOMIC_MOVE, REPLACE_EXISTING)
    }

    /**
     * Setting keys are lower-case words joined by `_` (SPEC:R120), so no key walks out of [dir]. Only
     * SECRET keys reach this store; a DEVICE_STATE key such as `force_stop_sentinel`, or a PERSONAL one such as
     * `habit_energy_filter`, never does.
     */
    private fun file(key: String) = File(dir, key.also { require(KEY.matches(it)) { "not a setting key: $it" } })

    private companion object {
        val KEY = Regex("[a-z][a-z0-9_]*")
    }
}

/**
 * AES-GCM under a key the Android Keystore makes and keeps (SPEC:R118): the key never leaves the
 * Keystore, so a copy of the app's files opens nothing elsewhere. A sealed secret is the 12-byte IV,
 * then the cipher text with its tag.
 */
class AndroidKeystoreSeal(private val alias: String = "factotum-secrets") : SecretSeal {

    override fun seal(plain: ByteArray): ByteArray {
        val cipher = Cipher.getInstance(TRANSFORMATION).apply { init(Cipher.ENCRYPT_MODE, key()) }
        return cipher.iv + cipher.doFinal(plain)
    }

    /**
     * The plain bytes, or null when the key is gone or [sealed] is no secret it sealed: too short to
     * hold an IV and a tag, cut, or changed (its tag does not match). Any other failure, a Keystore that
     * does not answer for a moment, is thrown: read as no secret, it would let a different backup
     * passphrase replace the one set (SPEC:R218).
     */
    override fun open(sealed: ByteArray): ByteArray? {
        if (sealed.size < IV_BYTES + TAG_BITS / 8) return null
        val key = existingKey() ?: return null
        val cipher = Cipher.getInstance(TRANSFORMATION).apply { init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, sealed, 0, IV_BYTES)) }
        return try {
            cipher.doFinal(sealed, IV_BYTES, sealed.size - IV_BYTES)
        } catch (_: AEADBadTagException) {
            null
        } catch (_: BadPaddingException) {
            null
        } catch (_: IllegalBlockSizeException) {
            null
        }
    }

    private fun keyStore() = KeyStore.getInstance(PROVIDER).apply { load(null) }

    private fun existingKey(): SecretKey? = (keyStore().getEntry(alias, null) as? KeyStore.SecretKeyEntry)?.secretKey

    /** Made once: two first seals at once must not each make a key, the second replacing the first. */
    private fun key(): SecretKey = synchronized(KEY_LOCK) { existingKey() ?: generate() }

    private fun generate(): SecretKey = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, PROVIDER).run {
        init(
            KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        generateKey()
    }

    private companion object {
        const val PROVIDER = "AndroidKeyStore"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val IV_BYTES = 12
        const val TAG_BITS = 128

        /** One lock for every seal in the process: each alias's key is made once whichever instance asks. */
        val KEY_LOCK = Any()
    }
}
