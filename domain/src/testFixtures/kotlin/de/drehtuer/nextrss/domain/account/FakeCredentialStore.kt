package de.drehtuer.nextrss.domain.account

/** A [CredentialStore] in memory. */
class FakeCredentialStore(var stored: Credentials? = null) : CredentialStore {
    var saveCount = 0
        private set

    override suspend fun load(): Credentials? = stored

    override suspend fun save(credentials: Credentials) {
        saveCount++
        stored = credentials
    }

    override suspend fun clear() {
        stored = null
    }
}

/** A reversible [SecretCipher] whose output differs from its input, so tests can tell that something was encrypted. */
class FakeSecretCipher : SecretCipher {
    override fun encrypt(plaintext: ByteArray): ByteArray = MARKER + plaintext.reversedArray()

    override fun decrypt(ciphertext: ByteArray): ByteArray {
        require(ciphertext.take(MARKER.size) == MARKER.toList()) { "not encrypted by FakeSecretCipher" }
        return ciphertext.copyOfRange(MARKER.size, ciphertext.size).reversedArray()
    }

    private companion object {
        val MARKER = byteArrayOf(0x46, 0x41, 0x4B, 0x45)
    }
}
