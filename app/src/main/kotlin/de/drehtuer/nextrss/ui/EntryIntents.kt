package de.drehtuer.nextrss.ui

import android.content.Context
import android.content.Intent
import androidx.core.net.toUri

/** The intent that opens an entry in the app, as the widget's rows send it (home-widget "Open entry from widget"). */
object EntryIntents {
    private const val SCHEME = "nextrss"
    private const val HOST = "entry"

    /** The id is in the data URI, so the intents of different entries are different pending intents. */
    fun open(context: Context, itemId: Long): Intent =
        Intent(context, MainActivity::class.java).setData("$SCHEME://$HOST/$itemId".toUri())

    /** The entry [intent] asks to open, or null. */
    fun itemId(intent: Intent?): Long? = intent?.data
        ?.takeIf { it.scheme == SCHEME && it.host == HOST }
        ?.lastPathSegment
        ?.toLongOrNull()
}
