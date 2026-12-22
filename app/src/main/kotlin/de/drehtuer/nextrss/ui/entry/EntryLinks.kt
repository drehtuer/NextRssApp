package de.drehtuer.nextrss.ui.entry

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.core.net.toUri

/** The intents of the entry view's link actions (entry-view "Share", "Open in browser"). */
object EntryLinks {
    /** The Android share sheet with the entry's [title], if it has one, and its [url]. */
    fun share(title: String?, url: String): Intent {
        val send = Intent(Intent.ACTION_SEND)
            .setType("text/plain")
            .putExtra(Intent.EXTRA_TEXT, listOfNotNull(title, url).joinToString("\n"))
        title?.let { send.putExtra(Intent.EXTRA_SUBJECT, it).putExtra(Intent.EXTRA_TITLE, it) }
        return Intent.createChooser(send, null)
    }

    /** The entry's web page in the browser, as content links open. */
    fun browser(url: String): Intent = Intent(Intent.ACTION_VIEW, url.toUri())

    /** Starts [intent]; without an app that handles it nothing happens. */
    fun start(context: Context, intent: Intent) {
        try {
            context.startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            // No browser or share target: the action is simply not carried out.
        }
    }
}
