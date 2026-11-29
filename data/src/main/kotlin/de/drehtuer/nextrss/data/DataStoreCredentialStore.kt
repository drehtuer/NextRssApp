package de.drehtuer.nextrss.data

import androidx.datastore.core.DataStore
import androidx.datastore.core.DataStoreFactory
import androidx.datastore.core.Serializer
import de.drehtuer.nextrss.domain.account.CredentialStore
import de.drehtuer.nextrss.domain.account.Credentials
import de.drehtuer.nextrss.domain.account.SecretCipher
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.security.GeneralSecurityException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first

/**
 * The credentials in a DataStore file in app-private storage, encrypted as a whole with [cipher]
 * (nextcloud-auth "Credential storage", design.md §4). An empty file means no credentials.
 */
class DataStoreCredentialStore private constructor(
    private val dataStore: DataStore<ByteArray>,
    private val cipher: SecretCipher,
) : CredentialStore {
    /** Null if nothing is stored, or if it cannot be decrypted anymore, e.g. because the key is gone. */
    override suspend fun load(): Credentials? {
        val stored = dataStore.data.first()
        if (stored.isEmpty()) return null
        return try {
            decode(cipher.decrypt(stored))
        } catch (_: GeneralSecurityException) {
            null
        }
    }

    override suspend fun save(credentials: Credentials) {
        val encrypted = cipher.encrypt(encode(credentials))
        dataStore.updateData { encrypted }
    }

    override suspend fun clear() {
        dataStore.updateData { ByteArray(0) }
    }

    companion object {
        /** Only one store per [file] may exist in a process; [scope] lives as long as it. */
        fun create(file: File, cipher: SecretCipher, scope: CoroutineScope): DataStoreCredentialStore =
            DataStoreCredentialStore(DataStoreFactory.create(BytesSerializer, scope = scope, produceFile = { file }), cipher)

        private fun encode(credentials: Credentials): ByteArray = ByteArrayOutputStream().also { bytes ->
            DataOutputStream(bytes).use {
                it.writeUTF(credentials.serverUrl)
                it.writeUTF(credentials.loginName)
                it.writeUTF(credentials.appPassword)
            }
        }.toByteArray()

        private fun decode(bytes: ByteArray): Credentials =
            DataInputStream(ByteArrayInputStream(bytes)).use { Credentials(it.readUTF(), it.readUTF(), it.readUTF()) }
    }
}

/** The file holds the ciphertext as it is. */
private object BytesSerializer : Serializer<ByteArray> {
    override val defaultValue: ByteArray = ByteArray(0)

    override suspend fun readFrom(input: InputStream): ByteArray = input.readBytes()

    override suspend fun writeTo(t: ByteArray, output: OutputStream) = output.write(t)
}
