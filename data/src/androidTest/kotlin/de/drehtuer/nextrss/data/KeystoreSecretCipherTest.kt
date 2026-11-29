package de.drehtuer.nextrss.data

import androidx.test.ext.junit.runners.AndroidJUnit4
import java.security.KeyStore
import kotlin.test.assertContentEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith

/** The Android Keystore is not available under Robolectric, so this runs on the emulator (design.md §4, §14). */
@RunWith(AndroidJUnit4::class)
class KeystoreSecretCipherTest {
    private val alias = "nextrss-test-key"
    private val plaintext = "app-password-from-login-flow".toByteArray()

    @After
    fun deleteKey() {
        KeyStore.getInstance("AndroidKeyStore").apply { load(null) }.deleteEntry(alias)
    }

    @Test
    fun encryptsAndDecryptsAgain() {
        val cipher = KeystoreSecretCipher(alias)
        val encrypted = cipher.encrypt(plaintext)
        assertFalse(encrypted.contentEquals(plaintext))
        assertContentEquals(plaintext, cipher.decrypt(encrypted))
    }

    @Test
    fun theSameTextEncryptsDifferentlyEachTime() {
        val cipher = KeystoreSecretCipher(alias)
        assertFalse(cipher.encrypt(plaintext).contentEquals(cipher.encrypt(plaintext)))
    }

    @Test
    fun theKeyPersistsAcrossInstances() {
        val encrypted = KeystoreSecretCipher(alias).encrypt(plaintext)
        assertContentEquals(plaintext, KeystoreSecretCipher(alias).decrypt(encrypted))
        assertTrue(KeyStore.getInstance("AndroidKeyStore").apply { load(null) }.containsAlias(alias))
    }

    @Test
    fun tamperedDataIsRejected() {
        val cipher = KeystoreSecretCipher(alias)
        val encrypted = cipher.encrypt(plaintext)
        encrypted[encrypted.size - 1] = (encrypted.last() + 1).toByte()
        assertFailsWith<java.security.GeneralSecurityException> { cipher.decrypt(encrypted) }
    }

    @Test
    fun dataTooShortToHoldAnIvIsRejected() {
        assertFailsWith<java.security.GeneralSecurityException> { KeystoreSecretCipher(alias).decrypt(ByteArray(4)) }
    }
}
