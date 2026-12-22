package de.drehtuer.nextrss.data

import android.content.Context
import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import de.drehtuer.nextrss.domain.entry.EntryList
import de.drehtuer.nextrss.domain.entry.PendingOp
import de.drehtuer.nextrss.domain.entry.StateFilter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Schema 1 to 2 against the exported schemas (design.md §11, tasks.md 6.1): queued read-marks survive the update as
 * `(READ, 1)`, and the result is the schema Room expects.
 */
@RunWith(RobolectricTestRunner::class)
class NextRssDatabaseMigrationTest {
    @get:Rule
    val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), NextRssDatabase::class.java)

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private var opened: NextRssDatabase? = null

    @After
    fun close() {
        opened?.close()
        context.deleteDatabase(NextRssDatabase.NAME)
    }

    /** A schema 1 database as the MVP leaves it: two unread items, and the queued read-marks of two deleted ones. */
    private fun mvpDatabase() = helper.createDatabase(NextRssDatabase.NAME, 1).apply {
        execSQL(
            "INSERT INTO feeds (id, title, url, faviconLink, folderId) " +
                "VALUES (1, 'Feed A', 'https://a.example', NULL, 5)",
        )
        execSQL(
            "INSERT INTO items " +
                "(id, feedId, title, author, url, pubDate, body, enclosureMime, enclosureLink, starred) " +
                "VALUES (10, 1, 'Ten', NULL, NULL, 1000, '<p>10</p>', NULL, NULL, 0)",
        )
        execSQL(
            "INSERT INTO items " +
                "(id, feedId, title, author, url, pubDate, body, enclosureMime, enclosureLink, starred) " +
                "VALUES (11, 1, 'Eleven', NULL, NULL, 1100, NULL, NULL, NULL, 1)",
        )
        execSQL("INSERT INTO pending_ops (itemId, op, createdAt) VALUES (20, 'READ', 500)")
        execSQL("INSERT INTO pending_ops (itemId, op, createdAt) VALUES (21, 'READ', 400)")
        close()
    }

    private fun SupportSQLiteDatabase.rows(sql: String): List<List<Any?>> = query(sql).use { cursor ->
        buildList {
            while (cursor.moveToNext()) {
                add((0 until cursor.columnCount).map { if (cursor.isNull(it)) null else cursor.getString(it) })
            }
        }
    }

    /** The database as the app opens it, with every migration. */
    private fun appDatabase() = NextRssDatabase.create(context).also { opened = it }

    @Test
    fun `a queued READ of schema 1 is a queued (READ, 1) in schema 2, and the schema validates`() {
        mvpDatabase()
        val migrated = helper.runMigrationsAndValidate(NextRssDatabase.NAME, 2, true, MIGRATION_1_2)
        assertEquals(
            listOf(listOf("20", "READ", "1", "500"), listOf("21", "READ", "1", "400")),
            migrated.rows("SELECT itemId, kind, value, createdAt FROM pending_ops ORDER BY itemId"),
        )
        migrated.close()
    }

    @Test
    fun `the migration keeps the items unread and adds an empty folders table`() {
        mvpDatabase()
        val migrated = helper.runMigrationsAndValidate(NextRssDatabase.NAME, 2, true, MIGRATION_1_2)
        assertEquals(
            listOf(listOf("10", "1", "0"), listOf("11", "1", "1")),
            migrated.rows("SELECT id, unread, starred FROM items ORDER BY id"),
        )
        assertEquals(emptyList<List<Any?>>(), migrated.rows("SELECT * FROM folders"))
        migrated.close()
    }

    @Test
    fun `an empty schema 1 database migrates`() {
        helper.createDatabase(NextRssDatabase.NAME, 1).close()
        val migrated = helper.runMigrationsAndValidate(NextRssDatabase.NAME, 2, true, MIGRATION_1_2)
        assertEquals(emptyList<List<Any?>>(), migrated.rows("SELECT * FROM pending_ops"))
        migrated.close()
    }

    @Test
    fun `the app's database migrates an MVP database and delivers its read-marks oldest first`() = runBlocking {
        mvpDatabase()
        val store = RoomLocalStore(appDatabase())
        assertEquals(
            listOf(
                PendingOp(21, PendingOp.Kind.READ, value = true, createdAt = 400),
                PendingOp(20, PendingOp.Kind.READ, value = true, createdAt = 500),
            ),
            store.all(),
        )
        assertEquals(listOf(11L, 10L), store.entryIds(EntryList.DEFAULT))
        assertEquals(listOf(11L), store.entryIds(EntryList(StateFilter.STARRED)))
    }

    @Test
    fun `state changes after the migration queue one op per item and kind`() = runBlocking {
        mvpDatabase()
        val store = RoomLocalStore(appDatabase())
        assertTrue(store.setRead(10, read = true, at = 600))
        assertTrue(store.setStarred(10, starred = true, at = 700))
        assertTrue(store.setRead(10, read = false, at = 800))
        assertEquals(
            listOf(
                PendingOp(21, PendingOp.Kind.READ, value = true, createdAt = 400),
                PendingOp(20, PendingOp.Kind.READ, value = true, createdAt = 500),
                PendingOp(10, PendingOp.Kind.STARRED, value = true, createdAt = 700),
                PendingOp(10, PendingOp.Kind.READ, value = false, createdAt = 800),
            ),
            store.all(),
        )
        assertEquals(mapOf(1L to 2), store.unreadCounts().first())
    }
}
