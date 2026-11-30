package de.drehtuer.nextrss.ui

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import de.drehtuer.nextrss.container
import de.drehtuer.nextrss.ui.theme.NextRssTheme
import kotlinx.coroutines.flow.MutableStateFlow

/** The app's only activity; [NextRssNavigation] shows the screens. Widget rows open it with an [EntryIntents] intent. */
class MainActivity : ComponentActivity() {
    /** The entry a widget row asked to open, until the navigation has opened it. */
    private val requestedEntry = MutableStateFlow<Long?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        // After a configuration change the entry is already open.
        if (savedInstanceState == null) requestedEntry.value = EntryIntents.itemId(intent)
        setContent {
            NextRssTheme {
                NextRssNavigation(container, requestedEntry, onEntryRequestHandled = { requestedEntry.value = null })
            }
        }
    }

    public override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        EntryIntents.itemId(intent)?.let { requestedEntry.value = it }
    }
}
