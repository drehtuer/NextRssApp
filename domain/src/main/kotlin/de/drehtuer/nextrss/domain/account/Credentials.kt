package de.drehtuer.nextrss.domain.account

/** What the login flow returns and every request authenticates with. [appPassword] must never be logged. */
data class Credentials(val serverUrl: String, val loginName: String, val appPassword: String) {
    override fun toString(): String = "Credentials(serverUrl=$serverUrl, loginName=$loginName, appPassword=***)"
}

/** Keeps the [Credentials] in app-private storage, encrypted at rest (nextcloud-auth "Credential storage"). */
interface CredentialStore {
    suspend fun load(): Credentials?

    suspend fun save(credentials: Credentials)

    suspend fun clear()
}

/** Encrypts secrets at rest; on Android with a key in the Android Keystore (design.md §4). */
interface SecretCipher {
    fun encrypt(plaintext: ByteArray): ByteArray

    fun decrypt(ciphertext: ByteArray): ByteArray
}
