package de.drehtuer.nextrss.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import de.drehtuer.nextrss.domain.entry.EntryStoreContract
import de.drehtuer.nextrss.domain.entry.LocalStores
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner

/** The Room implementation runs the same contract as the in-memory fake (tasks.md 4.1, 6.2). */
@RunWith(ParameterizedRobolectricTestRunner::class)
class RoomLocalStoreContractTest(private val case: EntryStoreContract.Case) {
    private val database = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), NextRssDatabase::class.java)
        .allowMainThreadQueries()
        .build()

    @After
    fun close() = database.close()

    @Test
    fun contract() = runBlocking {
        val store = RoomLocalStore(database)
        case.check(LocalStores(store, store, store))
    }

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun cases(): List<Array<Any>> = EntryStoreContract.cases.map { arrayOf(it) }
    }
}
