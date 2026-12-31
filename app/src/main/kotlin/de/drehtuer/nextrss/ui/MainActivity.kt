package de.drehtuer.nextrss.ui

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import de.drehtuer.nextrss.container
import de.drehtuer.nextrss.ui.theme.NextRssTheme
import kotlinx.coroutines.flow.MutableStateFlow

/** The app's only activity; [NextRssNavigation] shows the screens. Widgets open it with [EntryIntents] intents. */
class MainActivity : ComponentActivity() {
    /** What the widget asked to show, until the navigation has shown it. */
    private val deepLink = MutableStateFlow<DeepLink?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        // After a configuration change it is already shown.
        if (savedInstanceState == null) deepLink.value = EntryIntents.parse(intent)
        setContent {
            NextRssTheme(container.settings) {
                NextRssNavigation(container, deepLink, onDeepLinkHandled = { deepLink.value = null })
            }
        }
    }

    public override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        EntryIntents.parse(intent)?.let { deepLink.value = it }
    }
}
