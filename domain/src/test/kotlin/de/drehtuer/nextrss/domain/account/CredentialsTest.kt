package de.drehtuer.nextrss.domain.account

import de.drehtuer.nextrss.domain.Fixtures
import de.drehtuer.nextrss.domain.login.FakeLoginFlowService
import kotlin.test.assertContentEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test

class CredentialsTest {
    private val credentials = Credentials(Fixtures.SERVER_URL, Fixtures.LOGIN_NAME, Fixtures.APP_PASSWORD)

    @Test
    fun `toString never contains the app password`() {
        assertFalse(Fixtures.APP_PASSWORD in credentials.toString())
        assertTrue(Fixtures.LOGIN_NAME in credentials.toString())
    }

    @Test
    fun `toString of a login flow start never contains the poll token`() {
        assertFalse("poll-token" in FakeLoginFlowService.START.toString())
    }

    @Test
    fun `the fake store keeps what was saved until cleared`() = runTest {
        val store = FakeCredentialStore()
        store.save(credentials)
        kotlin.test.assertEquals(credentials, store.load())
        store.clear()
        kotlin.test.assertNull(store.load())
    }

    @Test
    fun `the fake cipher round-trips and changes the bytes`() {
        val cipher = FakeSecretCipher()
        val plain = "secret".toByteArray()
        val encrypted = cipher.encrypt(plain)
        assertFalse(encrypted.contentEquals(plain))
        assertContentEquals(plain, cipher.decrypt(encrypted))
        assertFailsWith<IllegalArgumentException> { cipher.decrypt(plain) }
    }
}
