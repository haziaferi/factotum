package com.hazia.factotum.data

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.hazia.factotum.data.settings.AndroidKeystoreSeal
import org.junit.runner.RunWith
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull

/** SPEC:R118: the SECRET store's seal on the real Android Keystore, which Robolectric lacks. */
@RunWith(AndroidJUnit4::class)
class KeystoreSealOnDeviceTest {

    private val plain = "correct horse battery staple".encodeToByteArray()

    @Test
    fun aSealedSecretOpensWithTheKeystoreKeyAndAChangedOneDoesNot() {
        val seal = AndroidKeystoreSeal("factotum-secrets-test")
        val sealed = seal.seal(plain)

        assertFalse(sealed.decodeToString().contains("correct horse"))
        assertContentEquals(plain, seal.open(sealed))
        // Another alias holds no such key; a changed byte fails the tag.
        assertNull(AndroidKeystoreSeal("factotum-secrets-absent").open(sealed))
        assertNull(seal.open(sealed.copyOf().also { it[it.size - 1] = (it[it.size - 1] + 1).toByte() }))
    }

    /** A file cut short reads as no secret, whatever its length, rather than failing the read. */
    @Test
    fun aSecretFileCutShortReadsAsNone() {
        val seal = AndroidKeystoreSeal("factotum-secrets-test")
        val sealed = seal.seal(plain)

        for (length in listOf(0, 12, 13, 20, 27, 28, sealed.size - 1)) {
            assertNull(seal.open(sealed.copyOf(length)), "cut to $length bytes")
        }
    }
}
