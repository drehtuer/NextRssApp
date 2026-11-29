package de.drehtuer.nextrss.domain.sync

import de.drehtuer.nextrss.domain.entry.FakeLocalStore
import de.drehtuer.nextrss.domain.entry.SyncPlan
import de.drehtuer.nextrss.domain.entry.TestData.feed
import de.drehtuer.nextrss.domain.entry.TestData.item
import de.drehtuer.nextrss.domain.service.ServiceError
import kotlin.test.assertEquals
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test

class SyncEngineTest {
    private val store = FakeLocalStore()
    private val server = FakeNewsService(feeds = listOf(feed(1, "A")), unread = listOf(item(10, 1), item(11, 1)))
    private var authenticationFailures = 0
    private val engine = SyncEngine(ReadMarkPusher(store, server), server, store, store) { authenticationFailures++ }

    private suspend fun listedIds() = store.unreadEntries().first().map { it.itemId }

    @Test
    fun `a sync stores the server's unread entries`() = runTest {
        assertEquals(SyncResult.Success, engine.sync())
        assertEquals(listOf(11L, 10L), listedIds())
    }

    @Test
    fun `read-marks are delivered before the entries are fetched (feed-sync Entry read offline)`() = runTest {
        engine.sync()
        store.markRead(10, at = 1)

        engine.sync()

        assertEquals(listOf("feeds", "items", "read", "feeds", "items"), server.requests)
        assertEquals(listOf(listOf(10L)), server.markedRead)
        assertEquals(listOf(11L), listedIds())
    }

    @Test
    fun `if delivering read-marks fails, nothing is fetched and the entries stay as they are`() = runTest {
        engine.sync()
        store.markRead(10, at = 1)
        server.markReadFailure = ServiceError.Connectivity

        assertEquals(SyncResult.Failure(ServiceError.Connectivity), engine.sync())

        assertEquals(listOf("feeds", "items", "read"), server.requests)
        assertEquals(listOf(11L), listedIds())
        assertEquals(1, store.all().size)
    }

    @Test
    fun `without network the local entries are kept (feed-sync No network)`() = runTest {
        engine.sync()
        server.failure = ServiceError.Connectivity

        assertEquals(SyncResult.Failure(ServiceError.Connectivity), engine.sync())
        assertEquals(listOf(11L, 10L), listedIds())
    }

    @Test
    fun `a failure fetching the items keeps the local entries`() = runTest {
        engine.sync()
        val itemsFail = object : NewsService by server {
            override suspend fun unreadItems() =
                de.drehtuer.nextrss.domain.service.ServiceResult.Failure(ServiceError.Server(503))
        }
        val failing = SyncEngine(ReadMarkPusher(store, server), itemsFail, store, store) { authenticationFailures++ }

        assertEquals(SyncResult.Failure(ServiceError.Server(503)), failing.sync())
        assertEquals(listOf(11L, 10L), listedIds())
    }

    @Test
    fun `an authentication failure is reported to the account (feed-sync Authentication failure)`() = runTest {
        server.failure = ServiceError.Authentication

        assertEquals(SyncResult.Failure(ServiceError.Authentication), engine.sync())
        assertEquals(1, authenticationFailures)
    }

    @Test
    fun `other failures are not authentication failures`() = runTest {
        server.failure = ServiceError.Server(500)
        engine.sync()
        assertEquals(0, authenticationFailures)
    }

    @Test
    fun `entries read elsewhere and unsubscribed feeds disappear`() = runTest {
        store.apply(SyncPlan(listOf(feed(1, "A"), feed(2, "B")), itemsToUpsert = listOf(item(9, 1), item(20, 2))))

        engine.sync()

        assertEquals(setOf(1L), store.feedIds())
        assertEquals(listOf(11L, 10L), listedIds())
    }
}
