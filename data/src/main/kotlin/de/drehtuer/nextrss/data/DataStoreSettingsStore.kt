package de.drehtuer.nextrss.data

import androidx.datastore.core.CorruptionException
import androidx.datastore.core.DataStore
import androidx.datastore.core.DataStoreFactory
import androidx.datastore.core.Serializer
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import de.drehtuer.nextrss.domain.settings.ReaderSettings
import de.drehtuer.nextrss.domain.settings.SettingsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.json.Json

/**
 * The [ReaderSettings] as JSON in a DataStore file (design.md §5). The app keeps it in `noBackupFilesDir`, like the
 * credentials; it holds no secrets and is not encrypted. A missing file means the defaults, as does a file that cannot
 * be read anymore.
 */
class DataStoreSettingsStore private constructor(private val dataStore: DataStore<ReaderSettings>) : SettingsStore {
    override val settings: Flow<ReaderSettings> = dataStore.data

    override suspend fun update(transform: (ReaderSettings) -> ReaderSettings) {
        dataStore.updateData { transform(it) }
    }

    companion object {
        /** The name of the file in `noBackupFilesDir`. */
        const val FILE_NAME = "settings.json"

        /** Only one store per [file] may exist in a process; [scope] lives as long as it. */
        fun create(file: java.io.File, scope: CoroutineScope): DataStoreSettingsStore = DataStoreSettingsStore(
            DataStoreFactory.create(
                SettingsSerializer,
                corruptionHandler = ReplaceFileCorruptionHandler { ReaderSettings() },
                scope = scope,
                produceFile = { file },
            ),
        )
    }
}

/**
 * Defaults are written out, so the file shows every setting; unknown keys, from a newer version that was rolled back,
 * are ignored. A value it does not know, such as a text size that was removed, reads as that setting's default, so the
 * other settings are kept.
 */
private object SettingsSerializer : Serializer<ReaderSettings> {
    private val json = Json {
        encodeDefaults = true
        ignoreUnknownKeys = true
        coerceInputValues = true
    }

    override val defaultValue = ReaderSettings()

    override suspend fun readFrom(input: java.io.InputStream): ReaderSettings = try {
        json.decodeFromString(ReaderSettings.serializer(), input.readBytes().decodeToString())
    } catch (e: IllegalArgumentException) {
        // SerializationException, for JSON that is broken or does not fit, is one.
        throw CorruptionException("settings cannot be read", e)
    }

    override suspend fun writeTo(t: ReaderSettings, output: java.io.OutputStream) =
        output.write(json.encodeToString(ReaderSettings.serializer(), t).encodeToByteArray())
}
