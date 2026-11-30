package de.drehtuer.nextrss.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.CircularProgressIndicator
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.items
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.semantics.semantics
import androidx.glance.semantics.testTag
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import de.drehtuer.nextrss.R
import de.drehtuer.nextrss.container
import de.drehtuer.nextrss.domain.entry.EntrySummary
import de.drehtuer.nextrss.domain.widget.WidgetState
import de.drehtuer.nextrss.ui.EntryIntents
import de.drehtuer.nextrss.ui.MainActivity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged

/** The home-screen widget (design.md §10): the same unread entries and sync status as the entry list. */
class NextRssWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val states = context.container.widgetState
        provideContent {
            val state by states.collectAsState(WidgetState.Loading)
            GlanceTheme { WidgetContent(state) }
        }
    }
}

class NextRssWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget = NextRssWidget()
}

/** The header's refresh button: the same unique sync as pull-to-refresh (feed-sync "Single sync at a time"). */
class RefreshAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        context.container.syncController.requestSync()
    }
}

/** Redraws the widget whenever what it shows changes (home-widget "Widget stays current"). */
object WidgetUpdates {
    suspend fun run(states: Flow<WidgetState>, update: suspend () -> Unit) {
        states.distinctUntilChanged().collect { update() }
    }
}

object WidgetTags {
    const val LIST = "widget-list"
    const val PROGRESS = "widget-progress"

    fun row(itemId: Long) = "widget-row-$itemId"
}

@Composable
fun WidgetContent(state: WidgetState) {
    Column(GlanceModifier.fillMaxSize().background(GlanceTheme.colors.widgetBackground).cornerRadius(16.dp).padding(12.dp)) {
        Header(state)
        Spacer(GlanceModifier.height(8.dp))
        when (state) {
            WidgetState.Loading -> Unit
            WidgetState.LoggedOut -> Message(R.string.widget_logged_out, GlanceModifier.clickable(actionStartActivity<MainActivity>()))
            is WidgetState.Entries -> if (state.entries.isEmpty()) Message(R.string.entries_empty) else Entries(state.entries)
        }
    }
}

@Composable
private fun Header(state: WidgetState) {
    val context = LocalContext.current
    Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            context.getString(R.string.app_name),
            style = TextStyle(color = GlanceTheme.colors.primary, fontSize = 16.sp, fontWeight = FontWeight.Bold),
            modifier = GlanceModifier.defaultWeight().clickable(actionStartActivity<MainActivity>()),
        )
        if (state is WidgetState.Entries) {
            if (state.failed) {
                Image(
                    ImageProvider(R.drawable.ic_error),
                    contentDescription = context.getString(R.string.widget_refresh_failed),
                    colorFilter = ColorFilter.tint(GlanceTheme.colors.error),
                    modifier = GlanceModifier.size(24.dp),
                )
            }
            if (state.refreshing) {
                CircularProgressIndicator(GlanceModifier.size(24.dp).padding(2.dp).semantics { testTag = WidgetTags.PROGRESS })
            } else {
                Image(
                    ImageProvider(R.drawable.ic_refresh),
                    contentDescription = context.getString(R.string.widget_refresh),
                    colorFilter = ColorFilter.tint(GlanceTheme.colors.onSurface),
                    modifier = GlanceModifier.size(40.dp).padding(8.dp).clickable(actionRunCallback<RefreshAction>()),
                )
            }
        }
    }
}

@Composable
private fun Entries(entries: List<EntrySummary>) {
    val context = LocalContext.current
    LazyColumn(GlanceModifier.fillMaxSize().semantics { testTag = WidgetTags.LIST }) {
        items(entries, itemId = { it.itemId }) { entry ->
            Column(
                GlanceModifier.fillMaxWidth().padding(vertical = 6.dp)
                    .clickable(actionStartActivity(EntryIntents.open(context, entry.itemId)))
                    .semantics { testTag = WidgetTags.row(entry.itemId) },
            ) {
                Text(
                    entry.title ?: context.getString(R.string.entry_untitled),
                    style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 14.sp),
                    maxLines = 2,
                )
                Text(entry.feedTitle, style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 12.sp), maxLines = 1)
            }
        }
    }
}

@Composable
private fun Message(text: Int, modifier: GlanceModifier = GlanceModifier) {
    Text(
        LocalContext.current.getString(text),
        style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 14.sp),
        modifier = modifier.fillMaxWidth().padding(vertical = 8.dp),
    )
}
