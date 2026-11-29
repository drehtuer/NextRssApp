package de.drehtuer.nextrss.domain.sync

import de.drehtuer.nextrss.domain.entry.FakeLocalStore
import de.drehtuer.nextrss.domain.entry.PendingOp
import de.drehtuer.nextrss.domain.entry.SyncPlan
import de.drehtuer.nextrss.domain.entry.TestData.feed
import de.drehtuer.nextrss.domain.entry.TestData.item
import de.drehtuer.nextrss.domain.service.ServiceError
import de.drehtuer.nextrss.domain.service.ServiceResult
import kotlin.test.assertEquals
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

class ReadMarkPusherTest {
    private val store = FakeLocalStore()
    private val server = FakeNewsService()
    private val pusher = ReadMarkPusher(store, server)

    @BeforeEach
    fun entries() = runTest {
        store.apply(SyncPlan(listOf(feed(1)), itemsToUpsert = (10L..13L).map { item(it, 1) }))
    }

    @Test
    fun `with nothing queued, nothing is sent`() = runTest {
        assertEquals(ServiceResult.Success(Unit), pusher.deliver())
        assertEquals(emptyList(), server.requests)
        assertEquals(0, pusher.pendingCount())
    }

    @Test
    fun `queued read-marks are sent in one request and removed when the server confirms them`() = runTest {
        store.markRead(11, at = 2)
        store.markRead(10, at = 1)
        assertEquals(2, pusher.pendingCount())

        assertEquals(ServiceResult.Success(Unit), pusher.deliver())

        assertEquals(listOf(listOf(10L, 11L)), server.markedRead)
        assertEquals(0, pusher.pendingCount())
    }

    @Test
    fun `read-marks stay queued when sending fails (feed-sync Server unreachable during sync)`() = runTest {
        store.markRead(10, at = 1)
        server.failure = ServiceError.Connectivity

        assertEquals(ServiceResult.Failure(ServiceError.Connectivity), pusher.deliver())

        assertEquals(listOf(PendingOp(10, PendingOp.Op.READ, 1)), store.all())
    }

    @Test
    fun `a read-mark queued while sending stays for the next delivery`() = runTest {
        store.markRead(10, at = 1)
        val racing = object : NewsService by server {
            override suspend fun markRead(itemIds: Collection<Long>): ServiceResult<Unit> {
                store.markRead(12, at = 3)
                return server.markRead(itemIds)
            }
        }

        ReadMarkPusher(store, racing).deliver()

        assertEquals(listOf(PendingOp(12, PendingOp.Op.READ, 3)), store.all())
    }
}
