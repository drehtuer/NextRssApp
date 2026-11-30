package de.drehtuer.nextrss.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class EntryIntentsTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Test
    fun `the intent of an entry opens MainActivity with the entry's id`() {
        val intent = EntryIntents.open(context, 42)
        assertEquals(MainActivity::class.java.name, intent.component?.className)
        assertEquals(42L, EntryIntents.itemId(intent))
    }

    @Test
    fun `the intents of different entries differ, so each widget row opens its own entry`() {
        assertNotEquals(EntryIntents.open(context, 1).data, EntryIntents.open(context, 2).data)
    }

    @Test
    fun `other intents carry no entry`() {
        assertNull(EntryIntents.itemId(null))
        assertNull(EntryIntents.itemId(Intent(context, MainActivity::class.java)))
        assertNull(EntryIntents.itemId(Intent(Intent.ACTION_VIEW, Uri.parse("https://example.org/entry/1"))))
        assertNull(EntryIntents.itemId(Intent(Intent.ACTION_VIEW, Uri.parse("nextrss://other/1"))))
        assertNull(EntryIntents.itemId(Intent(Intent.ACTION_VIEW, Uri.parse("nextrss://entry/abc"))))
    }
}
