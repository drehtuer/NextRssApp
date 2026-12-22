package de.drehtuer.nextrss.ui.entry

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

/** entry-view "Share" and "Open in browser". */
@RunWith(RobolectricTestRunner::class)
class EntryLinksTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    private fun sent(chooser: Intent): Intent {
        assertEquals(Intent.ACTION_CHOOSER, chooser.action)
        return chooser.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)!!
    }

    @Test
    fun `share sends the title and the link as plain text (Share an entry)`() {
        val send = sent(EntryLinks.share("Episode 42", "https://comic.example.org/episode-42"))
        assertEquals(Intent.ACTION_SEND, send.action)
        assertEquals("text/plain", send.type)
        assertEquals("Episode 42\nhttps://comic.example.org/episode-42", send.getStringExtra(Intent.EXTRA_TEXT))
        assertEquals("Episode 42", send.getStringExtra(Intent.EXTRA_SUBJECT))
        assertEquals("Episode 42", send.getStringExtra(Intent.EXTRA_TITLE))
    }

    @Test
    fun `an entry without title shares its link alone`() {
        val send = sent(EntryLinks.share(null, "https://comic.example.org/episode-42"))
        assertEquals("https://comic.example.org/episode-42", send.getStringExtra(Intent.EXTRA_TEXT))
        assertFalse(send.hasExtra(Intent.EXTRA_SUBJECT))
        assertNull(send.getStringExtra(Intent.EXTRA_TITLE))
    }

    @Test
    fun `the browser intent views the link`() {
        val view = EntryLinks.browser("https://comic.example.org/episode-42")
        assertEquals(Intent.ACTION_VIEW, view.action)
        assertEquals("https://comic.example.org/episode-42", view.dataString)
    }

    @Test
    fun `start starts the intent`() {
        EntryLinks.start(
            context,
            EntryLinks.browser("https://comic.example.org/").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
        assertEquals(
            "https://comic.example.org/",
            shadowOf(context as android.app.Application).nextStartedActivity.dataString,
        )
    }

    @Test
    fun `without an app for the intent nothing happens`() {
        val noApps = object : ContextWrapper(context) {
            override fun startActivity(intent: Intent?) = throw ActivityNotFoundException()
        }
        EntryLinks.start(noApps, EntryLinks.browser("https://comic.example.org/"))
    }
}
