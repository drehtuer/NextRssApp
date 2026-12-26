package de.drehtuer.nextrss.domain.sync

import de.drehtuer.nextrss.domain.entry.EntryList
import de.drehtuer.nextrss.domain.entry.EntrySource
import de.drehtuer.nextrss.domain.entry.EntryStore
import de.drehtuer.nextrss.domain.entry.FakeLocalStore
import de.drehtuer.nextrss.domain.entry.StateFilter
import de.drehtuer.nextrss.domain.entry.SyncPlan
import de.drehtuer.nextrss.domain.entry.TestData.feed
import de.drehtuer.nextrss.domain.entry.TestData.folder
import de.drehtuer.nextrss.domain.entry.TestData.item
import de.drehtuer.nextrss.domain.service.ServiceError
import de.drehtuer.nextrss.domain.service.ServiceResult
import de.drehtuer.nextrss.domain.settings.FakeSettingsStore
import de.drehtuer.nextrss.domain.settings.ReaderSettings
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.yield
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource

class SyncEngineTest {
    private val comics = folder(5, "Comics")
    private val feedA = feed(1, "A", folderId = comics.id)
    private val feedB = feed(2, "B")
    private val store = FakeLocalStore()
    private val settings = FakeSettingsStore()
    private val server = FakeNewsService(
        folders = listOf(comics),
        feeds = listOf(feedA, feedB),
        items = listOf(
            item(10, 1),
            item(11, 1),
            item(20, 2, unread = false),
            item(3, 2, unread = false, starred = true),
        ),
    )
    private var authenticationFailures = 0
    private val engine =
        SyncEngine(StateChangePusher(store, server), server, store, store, settings) { authenticationFailures++ }

    private suspend fun listedIds(list: EntryList = EntryList()) = store.entries(list).first().map { it.itemId }

    private val downloads = listOf("folders", "feeds", "items/unread", "items/recent", "items/starred")

    @Test
    fun `a sync stores the folders, the feeds and the unread, recent and starred entries`() = runTest {
        assertEquals(SyncResult.Success, engine.sync())
        assertEquals(listOf(comics), store.folders().first())
        assertEquals(setOf(feedA, feedB), store.feeds().first().toSet())
        assertEquals(setOf(10L, 11L, 20L, 3L), store.itemIds())
        assertEquals(listOf(11L, 10L), listedIds())
        assertEquals(listOf(20L, 3L), listedIds(EntryList(StateFilter.READ)))
        assertEquals(listOf(3L), listedIds(EntryList(StateFilter.STARRED)))
    }

    @Test
    fun `the downloads run in order after the push, and the recent items are the newest 200`() = runTest {
        engine.sync()
        assertEquals(downloads, server.requests)
        assertEquals(listOf(RECENT_ITEM_COUNT), server.recentLimits)
        assertEquals(200, RECENT_ITEM_COUNT)
    }

    @Test
    fun `state changes are delivered before anything is downloaded (Entry read offline, Entry starred offline)`() =
        runTest {
            engine.sync()
            store.setRead(10, read = true, at = 1)
            store.setStarred(11, starred = true, at = 2)
            server.requests.clear()

            engine.sync()

            assertEquals(listOf("read", "star") + downloads, server.requests)
            assertEquals(listOf(11L), listedIds())
            assertEquals(listOf(11L, 3L), listedIds(EntryList(StateFilter.STARRED)))
            assertEquals(emptyList<Nothing>(), store.all())
        }

    @Test
    fun `if delivering the changes fails, nothing is downloaded and the entries keep their local state`() = runTest {
        engine.sync()
        store.setRead(10, read = true, at = 1)
        server.failures["read"] = ServiceError.Connectivity
        server.requests.clear()

        assertEquals(SyncResult.Failure(ServiceError.Connectivity), engine.sync())

        assertEquals(listOf("read"), server.requests)
        assertEquals(listOf(11L), listedIds())
        assertEquals(1, store.all().size)
    }

    @ParameterizedTest
    @ValueSource(strings = ["folders", "feeds", "items/unread", "items/recent", "items/starred"])
    fun `a failed download leaves the store and the settings unchanged`(request: String) = runTest {
        engine.sync()
        settings.settings.value = ReaderSettings(appList = EntryList(source = EntrySource.Feed(feedB.id)))
        server.feeds = listOf(feedA)
        server.items = emptyList()
        server.failures[request] = ServiceError.Server(503)

        assertEquals(SyncResult.Failure(ServiceError.Server(503)), engine.sync())

        assertEquals(setOf(10L, 11L, 20L, 3L), store.itemIds())
        assertEquals(2, store.feeds().first().size)
        assertEquals(EntryList(source = EntrySource.Feed(feedB.id)), settings.settings.value.appList)
    }

    @Test
    fun `without network the local entries are kept (No network)`() = runTest {
        engine.sync()
        server.failure = ServiceError.Connectivity

        assertEquals(SyncResult.Failure(ServiceError.Connectivity), engine.sync())
        assertEquals(listOf(11L, 10L), listedIds())
    }

    @Test
    fun `an authentication failure is reported to the account (Authentication failure)`() = runTest {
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
    fun `entries read elsewhere outside the window, unsubscribed feeds and removed folders disappear`() = runTest {
        store.apply(
            SyncPlan(
                listOf(feedA, feed(9, "Gone")),
                itemsToUpsert = listOf(item(8, 1, unread = false), item(90, 9)),
                foldersToUpsert = listOf(comics, folder(6, "Gone too")),
            ),
        )

        engine.sync()

        assertEquals(setOf(1L, 2L), store.feeds().first().map { it.id }.toSet())
        assertEquals(listOf(comics), store.folders().first())
        assertEquals(setOf(10L, 11L, 20L, 3L), store.itemIds())
    }

    @Test
    fun `after the sync, a list whose source is gone shows all feeds, same state (Feed removed in Nextcloud)`() =
        runTest {
            settings.settings.value = ReaderSettings(
                appList = EntryList(StateFilter.STARRED, EntrySource.Feed(feedB.id)),
                widgetLists = mapOf(
                    1 to EntryList(StateFilter.STARRED, EntrySource.Folder(comics.id)),
                    2 to EntryList(StateFilter.UNREAD, EntrySource.Feed(feedA.id)),
                ),
            )
            server.folders = emptyList()
            server.feeds = listOf(feedA.copy(folderId = null))
            server.items = listOf(item(10, 1))

            engine.sync()

            assertEquals(
                ReaderSettings(
                    appList = EntryList(StateFilter.STARRED, EntrySource.All),
                    widgetLists = mapOf(
                        1 to EntryList(StateFilter.STARRED, EntrySource.All),
                        2 to EntryList(StateFilter.UNREAD, EntrySource.Feed(feedA.id)),
                    ),
                ),
                settings.settings.value,
            )
        }

    @ParameterizedTest
    @ValueSource(strings = ["folders", "feeds", "items/unread", "items/recent", "items/starred"])
    fun `changes made and delivered while a sync downloads are kept (Change made while a sync is under way)`(
        request: String,
    ) = runTest {
        engine.sync()
        server.requests.clear()
        server.onRequest = {
            if (it == request) {
                store.setRead(10, read = true, at = 1)
                store.setRead(20, read = false, at = 2)
                store.setStarred(11, starred = true, at = 3)
                store.setStarred(3, starred = false, at = 4)
                launch { engine.deliver() }
                // Lets the delivery run as far as it can before the download is answered.
                repeat(DELIVERY_STEPS) { yield() }
            }
        }

        assertEquals(SyncResult.Success, engine.sync())

        assertEquals(listOf(20L, 11L), listedIds())
        assertEquals(listOf(11L), listedIds(EntryList(StateFilter.STARRED)))
        testScheduler.advanceUntilIdle()
        assertEquals(downloads + listOf("read", "unread", "star", "unstar"), server.requests)
        assertEquals(emptyList<Nothing>(), store.all())
        assertEquals(listOf(20L, 11L), listedIds())
    }

    @Test
    fun `a sync that starts during a delivery waits for it`() = runTest {
        engine.sync()
        store.setRead(10, read = true, at = 1)
        server.requests.clear()
        server.onRequest = {
            if (it == "read") {
                launch { engine.sync() }
                repeat(DELIVERY_STEPS) { yield() }
            }
        }

        assertEquals(ServiceResult.Success(Unit), engine.deliver())
        testScheduler.advanceUntilIdle()

        assertEquals(listOf("read") + downloads, server.requests)
        assertEquals(listOf(11L), listedIds())
    }

    @Test
    fun `a change made just before the download is stored is kept`() = runTest {
        engine.sync()
        var changes = 0
        val changedMeanwhile = object : EntryStore by store {
            override suspend fun apply(plan: SyncPlan) {
                if (changes++ == 0) this@SyncEngineTest.store.setRead(10, read = true, at = 1)
                this@SyncEngineTest.store.apply(plan)
            }
        }

        SyncEngine(StateChangePusher(store, server), server, changedMeanwhile, store, settings) {}.sync()

        assertEquals(listOf(11L), listedIds())
        assertEquals(1, store.all().size)
    }

    @Test
    fun `after a failed sync, changes are still delivered`() = runTest {
        engine.sync()
        server.failures["feeds"] = ServiceError.Connectivity
        engine.sync()
        store.setRead(10, read = true, at = 1)
        assertEquals(1, engine.pendingCount())

        assertEquals(ServiceResult.Success(Unit), engine.deliver())

        assertEquals(0, engine.pendingCount())
        assertEquals(false, server.items.single { it.id == 10L }.unread)
    }

    private companion object {
        /** More suspension points than a delivery has. */
        const val DELIVERY_STEPS = 20
    }
}
