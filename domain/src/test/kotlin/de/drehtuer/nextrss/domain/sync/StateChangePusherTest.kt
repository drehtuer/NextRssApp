package de.drehtuer.nextrss.domain.sync

import de.drehtuer.nextrss.domain.entry.FakeLocalStore
import de.drehtuer.nextrss.domain.entry.PendingOp
import de.drehtuer.nextrss.domain.entry.SyncPlan
import de.drehtuer.nextrss.domain.entry.TestData.feed
import de.drehtuer.nextrss.domain.entry.TestData.item
import de.drehtuer.nextrss.domain.service.ServiceError
import de.drehtuer.nextrss.domain.service.ServiceResult
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

/** feed-sync "State change queue" and "State changes delivered first", from the pusher's side. */
class StateChangePusherTest {
    private val store = FakeLocalStore()
    private val server = FakeNewsService()
    private val pusher = StateChangePusher(store, server)

    @BeforeEach
    fun entries() = runTest {
        store.apply(
            SyncPlan(
                listOf(feed(1)),
                itemsToUpsert =
                (10L..13L).map { item(it, 1) } + (20L..23L).map { item(it, 1, unread = false, starred = true) },
            ),
        )
    }

    @Test
    fun `with nothing queued, nothing is sent`() = runTest {
        assertEquals(ServiceResult.Success(Unit), pusher.deliver())
        assertEquals(emptyList<Nothing>(), server.requests)
        assertEquals(0, pusher.pendingCount())
    }

    @Test
    fun `each kind of change is one request, sent in the order read, unread, star, unstar`() = runTest {
        store.setStarred(10, starred = true, at = 1)
        store.setStarred(21, starred = false, at = 2)
        store.setRead(20, read = false, at = 3)
        store.setRead(11, read = true, at = 4)
        store.setRead(12, read = true, at = 5)
        assertEquals(5, pusher.pendingCount())

        assertEquals(ServiceResult.Success(Unit), pusher.deliver())

        assertEquals(
            listOf(
                StateRequest(StateChange.READ, listOf(11, 12)),
                StateRequest(StateChange.UNREAD, listOf(20)),
                StateRequest(StateChange.STAR, listOf(10)),
                StateRequest(StateChange.UNSTAR, listOf(21)),
            ),
            server.stateRequests,
        )
        assertEquals(0, pusher.pendingCount())
    }

    @Test
    fun `kinds without queued changes send no request`() = runTest {
        store.setStarred(22, starred = false, at = 1)
        pusher.deliver()
        assertEquals(listOf("unstar"), server.requests)
    }

    @Test
    fun `changes stay queued when sending fails (Server unreachable during sync)`() = runTest {
        store.setRead(10, read = true, at = 1)
        server.failure = ServiceError.Connectivity

        assertEquals(ServiceResult.Failure(ServiceError.Connectivity), pusher.deliver())

        assertEquals(listOf(PendingOp(10, PendingOp.Kind.READ, value = true, createdAt = 1)), store.all())
    }

    @Test
    fun `the first failure stops delivery, and changes the server confirmed before are not sent again`() = runTest {
        store.setRead(10, read = true, at = 1)
        store.setRead(20, read = false, at = 2)
        store.setStarred(11, starred = true, at = 3)
        server.failures["unread"] = ServiceError.Server(500)

        assertEquals(ServiceResult.Failure(ServiceError.Server(500)), pusher.deliver())
        assertEquals(listOf("read", "unread"), server.requests)
        assertEquals(
            listOf(
                PendingOp(20, PendingOp.Kind.READ, value = false, createdAt = 2),
                PendingOp(11, PendingOp.Kind.STARRED, value = true, createdAt = 3),
            ),
            store.all(),
        )

        server.failures.clear()
        assertEquals(ServiceResult.Success(Unit), pusher.deliver())
        assertEquals(listOf("read", "unread", "unread", "star"), server.requests)
        assertEquals(emptyList<Nothing>(), store.all())
    }

    @Test
    fun `a change made meanwhile stays queued and goes out next (Change made while a delivery is under way)`() =
        runTest {
            server.items = listOf(item(10, 1))
            store.setRead(10, read = true, at = 1)
            server.onRequest = { request ->
                if (request == "read") store.setRead(10, read = false, at = 1)
            }

            pusher.deliver()
            assertEquals(listOf(PendingOp(10, PendingOp.Kind.READ, value = false, createdAt = 1)), store.all())

            server.onRequest = {}
            pusher.deliver()
            assertEquals(
                listOf(StateRequest(StateChange.READ, listOf(10)), StateRequest(StateChange.UNREAD, listOf(10))),
                server.stateRequests,
            )
            assertEquals(true, server.items.single { it.id == 10L }.unread)
            assertEquals(emptyList<Nothing>(), store.all())
        }

    @Test
    fun `the server ends up unread (Read, then marked unread before delivery)`() = runTest {
        server.items = listOf(item(10, 1))
        store.setRead(10, read = true, at = 1)
        store.setRead(10, read = false, at = 2)

        pusher.deliver()

        assertEquals(listOf(StateRequest(StateChange.UNREAD, listOf(10))), server.stateRequests)
        assertEquals(true, server.items.single().unread)
    }

    @Test
    fun `read and starred before delivery leaves the entry read and starred on the server (Read and starred)`() =
        runTest {
            server.items = listOf(item(10, 1))
            store.setRead(10, read = true, at = 1)
            store.setStarred(10, starred = true, at = 2)

            pusher.deliver()

            assertEquals(item(10, 1, unread = false, starred = true), server.items.single())
        }

    @Test
    fun `every change maps to its request`() {
        assertEquals(StateChange.READ, PendingOp(1, PendingOp.Kind.READ, value = true, createdAt = 0).change)
        assertEquals(StateChange.UNREAD, PendingOp(1, PendingOp.Kind.READ, value = false, createdAt = 0).change)
        assertEquals(StateChange.STAR, PendingOp(1, PendingOp.Kind.STARRED, value = true, createdAt = 0).change)
        assertEquals(StateChange.UNSTAR, PendingOp(1, PendingOp.Kind.STARRED, value = false, createdAt = 0).change)
    }
}
