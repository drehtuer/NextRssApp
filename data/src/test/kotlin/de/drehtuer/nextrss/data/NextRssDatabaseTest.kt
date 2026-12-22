package de.drehtuer.nextrss.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import java.io.File
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class NextRssDatabaseTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val database = NextRssDatabase.create(context)

    @After
    fun close() = database.close()

    @Test
    fun `the database is stored in the app's private files under its name`() = runBlocking {
        database.openHelper.writableDatabase
        assertTrue(context.getDatabasePath(NextRssDatabase.NAME).exists())
    }

    @Test
    fun `the schema of every version is kept in the repository`() {
        (1..database.openHelper.writableDatabase.version).forEach { version ->
            assertTrue(File("schemas/de.drehtuer.nextrss.data.NextRssDatabase/$version.json").isFile, "$version")
        }
    }
}
