package de.drehtuer.nextrss.data

import de.drehtuer.nextrss.domain.entry.EntryList
import de.drehtuer.nextrss.domain.entry.EntrySource
import de.drehtuer.nextrss.domain.entry.StateFilter
import de.drehtuer.nextrss.domain.settings.ReaderSettings
import de.drehtuer.nextrss.domain.settings.UiTextSize
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The settings file (design.md §5, tasks.md 6.3). */
@RunWith(RobolectricTestRunner::class)
class DataStoreSettingsStoreTest {
    private val directory = java.nio.file.Files.createTempDirectory("settings").toFile()
    private val file = java.io.File(directory, DataStoreSettingsStore.FILE_NAME)
    private val scopes = mutableListOf<CoroutineScope>()

    private val folderStarred = EntryList(StateFilter.STARRED, EntrySource.Folder(5))
    private val feedRead = EntryList(StateFilter.READ, EntrySource.Feed(3))

    /** A store as the app creates it at start; each one has its own scope, like a new process. */
    private fun store(): DataStoreSettingsStore {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO).also { scopes += it }
        return DataStoreSettingsStore.create(file, scope)
    }

    /** A store in a new process: the previous one is ended first, as DataStore allows only one per file. */
    private suspend fun restarted(): DataStoreSettingsStore {
        scopes.forEach { it.coroutineContext.job.cancelAndJoin() }
        return store()
    }

    @After
    fun cleanUp() {
        runBlocking { scopes.forEach { it.coroutineContext.job.cancelAndJoin() } }
        directory.deleteRecursively()
    }

    @Test
    fun `the defaults apply while the file is missing`() = runBlocking {
        assertEquals(ReaderSettings(), store().settings.first())
        assertEquals(false, file.exists())
    }

    @Test
    fun `the app's list survives a restart (entry-list Remembered list)`() = runBlocking {
        store().update { it.copy(appList = folderStarred) }
        assertEquals(folderStarred, restarted().settings.first().appList)
    }

    @Test
    fun `immersive mode survives a restart (entry-view Remembered reading mode)`() = runBlocking {
        store().update { it.copy(immersive = true) }
        assertEquals(true, restarted().settings.first().immersive)
    }

    @Test
    fun `both text sizes survive a restart (app-settings Remembered text sizes)`() = runBlocking {
        store().update { it.copy(appTextSize = UiTextSize.P130, widgetTextSize = UiTextSize.P85) }
        assertEquals(
            ReaderSettings(appTextSize = UiTextSize.P130, widgetTextSize = UiTextSize.P85),
            restarted().settings.first(),
        )
    }

    @Test
    fun `each row spacing survives a restart (app-settings Row spacing remembered)`() = runBlocking {
        store().update { it.copy(compactList = true) }
        assertEquals(ReaderSettings(compactList = true), restarted().settings.first())
        restarted().update { ReaderSettings(compactWidget = true) }
        assertEquals(ReaderSettings(compactWidget = true), restarted().settings.first())
    }

    @Test
    fun `a file from before the text sizes reads as 100 percent`() = runBlocking {
        file.writeText("""{"immersive":true,"widgetLists":{}}""")
        assertEquals(
            ReaderSettings(immersive = true, appTextSize = UiTextSize.P100, widgetTextSize = UiTextSize.P100),
            store().settings.first(),
        )
    }

    @Test
    fun `a text size it does not know reads as 100 percent and keeps the other settings`() = runBlocking {
        file.writeText(
            """{"widgetLists":{"7":{"state":"READ","source":{"type":"feed","feedId":3}}},""" +
                """"appTextSize":"P175","widgetTextSize":"P115"}""",
        )
        assertEquals(
            ReaderSettings(widgetLists = mapOf(7 to feedRead), widgetTextSize = UiTextSize.P115),
            store().settings.first(),
        )
    }

    @Test
    fun `each widget's list survives a restart`() = runBlocking {
        store().update { it.withWidgetList(7, folderStarred).withWidgetList(12, feedRead) }
        assertEquals(mapOf(7 to folderStarred, 12 to feedRead), restarted().settings.first().widgetLists)
    }

    @Test
    fun `removing one widget keeps the others`() = runBlocking {
        val store = store()
        store.update { it.withWidgetList(7, folderStarred).withWidgetList(12, feedRead) }
        store.update { it.withoutWidget(7) }
        assertEquals(mapOf(12 to feedRead), restarted().settings.first().widgetLists)
    }

    @Test
    fun `an update is seen by the same store at once`() = runBlocking {
        val store = store()
        assertEquals(ReaderSettings(), store.settings.first())
        store.update { it.copy(immersive = true) }
        assertEquals(ReaderSettings(immersive = true), store.settings.first())
    }

    @Test
    fun `the file is JSON with every setting written out`() = runBlocking {
        store().update { it.withWidgetList(7, feedRead) }
        val json = file.readText()
        assertTrue(json, "\"appList\":{\"state\":\"UNREAD\",\"source\":{\"type\":\"all\"}}" in json)
        assertTrue(json, "\"immersive\":false" in json)
        assertTrue(json, "\"7\":{\"state\":\"READ\",\"source\":{\"type\":\"feed\",\"feedId\":3}}" in json)
    }

    @Test
    fun `settings it does not know, from a newer version, are ignored`() = runBlocking {
        file.writeText("""{"immersive":true,"fontSize":"large"}""")
        assertEquals(ReaderSettings(immersive = true), store().settings.first())
    }

    @Test
    fun `a file that cannot be read gives the defaults and is replaced`() = runBlocking {
        file.writeText("not json")
        val store = store()
        assertEquals(ReaderSettings(), store.settings.first())
        store.update { it.copy(immersive = true) }
        assertEquals(ReaderSettings(immersive = true), restarted().settings.first())
    }
}
