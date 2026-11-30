package de.drehtuer.nextrss.data

import de.drehtuer.nextrss.domain.Fixtures
import de.drehtuer.nextrss.domain.account.Credentials
import de.drehtuer.nextrss.domain.account.FakeSecretCipher
import de.drehtuer.nextrss.domain.account.SecretCipher
import java.io.File
import java.nio.file.Files
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** nextcloud-auth "Credential storage", with the fake cipher; the Keystore cipher itself is tested on the emulator. */
@RunWith(RobolectricTestRunner::class)
class DataStoreCredentialStoreTest {
    private val directory = Files.createTempDirectory("credentials").toFile()
    private val file = File(directory, "account.bin")
    private val scopes = mutableListOf<CoroutineScope>()
    private val credentials = Credentials(Fixtures.SERVER_URL, Fixtures.LOGIN_NAME, Fixtures.APP_PASSWORD)

    /** A store as the app creates it at start; each one has its own scope, like a new process. */
    private fun store(cipher: SecretCipher = FakeSecretCipher()): DataStoreCredentialStore {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO).also { scopes += it }
        return DataStoreCredentialStore.create(file, cipher, scope)
    }

    /**
     * Ends the first store as its process ending would. DataStore releases the file only once the scope has completed,
     * not when it is cancelled, so a store created before that fails with "multiple DataStores active for the same file".
     */
    private suspend fun endFirstStore() = scopes.first().coroutineContext.job.cancelAndJoin()

    @After
    fun cleanUp() {
        runBlocking { scopes.forEach { it.coroutineContext.job.cancelAndJoin() } }
        directory.deleteRecursively()
    }

    @Test
    fun `nothing is stored at first`() = runBlocking {
        assertNull(store().load())
    }

    @Test
    fun `saved credentials are loaded again`() = runBlocking {
        val store = store()
        store.save(credentials)
        assertEquals(credentials, store.load())
    }

    @Test
    fun `credentials survive a restart (nextcloud-auth Credentials survive restart)`() = runBlocking {
        val first = store()
        first.save(credentials)
        endFirstStore()
        assertEquals(credentials, store().load())
    }

    @Test
    fun `the stored bytes do not contain the app password in plain text`() = runBlocking {
        store().save(credentials)
        val stored = file.readBytes().toString(Charsets.ISO_8859_1)
        assertFalse(Fixtures.APP_PASSWORD in stored)
        assertTrue(stored.isNotEmpty())
    }

    @Test
    fun `clearing removes the credentials`() = runBlocking {
        val store = store()
        store.save(credentials)
        store.clear()
        assertNull(store.load())
    }

    @Test
    fun `data that cannot be decrypted, as after the key was lost, counts as no credentials`() = runBlocking {
        store().save(credentials)
        endFirstStore()
        val broken = object : SecretCipher {
            override fun encrypt(plaintext: ByteArray) = plaintext

            override fun decrypt(ciphertext: ByteArray): ByteArray = throw java.security.GeneralSecurityException("key gone")
        }
        assertNull(store(broken).load())
    }

    @Test
    fun `values with any characters round-trip`() = runBlocking {
        val unusual = Credentials("https://cloud.example.org/näxt", "ünïcødé user", "pässwörd/with:colons")
        val store = store()
        store.save(unusual)
        assertEquals(unusual, store.load())
    }
}
