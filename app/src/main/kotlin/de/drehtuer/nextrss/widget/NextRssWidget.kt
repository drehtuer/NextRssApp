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
import androidx.glance.action.Action
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.CircularProgressIndicator
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.items
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.color.ColorProvider
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.material3.ColorProviders
import androidx.glance.semantics.semantics
import androidx.glance.semantics.testTag
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import de.drehtuer.nextrss.R
import de.drehtuer.nextrss.container
import de.drehtuer.nextrss.domain.widget.WidgetState
import de.drehtuer.nextrss.ui.EntryIntents
import de.drehtuer.nextrss.ui.MainActivity
import de.drehtuer.nextrss.ui.theme.DarkColors
import de.drehtuer.nextrss.ui.theme.LightColors
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged

/** The home-screen widget (design.md §10): all unread entries, with the same sync status as the entry list. */
class NextRssWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val states = context.container.widgetState
        provideContent {
            val state by states.collectAsState(WidgetState.Loading)
            GlanceTheme(colors = ColorProviders(light = LightColors, dark = DarkColors)) { WidgetContent(state) }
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
    const val LOGGED_OUT = "widget-logged-out"

    fun row(itemId: Long) = "widget-row-$itemId"
}

/** The rows' colour, Cloudsync's surface-container, which Glance's colour providers have no role for. */
private val RowColor = ColorProvider(day = LightColors.surfaceContainer, night = DarkColors.surfaceContainer)

@Composable
fun WidgetContent(state: WidgetState) {
    Column(
        GlanceModifier.fillMaxSize().appWidgetBackground().background(GlanceTheme.colors.surface)
            .cornerRadius(android.R.dimen.system_app_widget_background_radius)
            .padding(start = 8.dp, end = 8.dp, top = 4.dp, bottom = 8.dp),
    ) {
        Header(state)
        when (state) {
            WidgetState.Loading -> Unit
            WidgetState.LoggedOut -> LoggedOut()
            is WidgetState.Entries -> if (state.entries.isEmpty()) NothingUnread() else Entries(state)
        }
    }
}

@Composable
private fun Header(state: WidgetState) {
    val context = LocalContext.current
    Row(GlanceModifier.fillMaxWidth().height(48.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            context.getString(R.string.app_name),
            style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 16.sp, fontWeight = FontWeight.Medium),
            maxLines = 1,
            modifier = GlanceModifier.defaultWeight().padding(start = 8.dp).clickable(openApp(context, state)),
        )
        if (state is WidgetState.Entries) {
            if (state.failed) {
                Box(GlanceModifier.width(32.dp).height(48.dp), contentAlignment = Alignment.Center) {
                    Image(
                        ImageProvider(R.drawable.ic_sync_problem),
                        contentDescription = context.getString(R.string.widget_refresh_failed),
                        colorFilter = ColorFilter.tint(GlanceTheme.colors.error),
                        modifier = GlanceModifier.size(20.dp),
                    )
                }
            }
            if (state.refreshing) {
                Box(GlanceModifier.size(48.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(
                        GlanceModifier.size(18.dp).semantics {
                            testTag = WidgetTags.PROGRESS
                        },
                        color = GlanceTheme.colors.primary,
                    )
                }
            } else {
                Image(
                    ImageProvider(R.drawable.ic_refresh),
                    contentDescription = context.getString(R.string.widget_refresh),
                    colorFilter = ColorFilter.tint(GlanceTheme.colors.onSurfaceVariant),
                    modifier = GlanceModifier.size(48.dp).padding(12.dp).clickable(actionRunCallback<RefreshAction>()),
                )
            }
        }
    }
}

/** The header opens the widget's list in the app (home-widget "Open the list from the header"), or just the app. */
private fun openApp(context: Context, state: WidgetState): Action = when (state) {
    is WidgetState.Entries -> actionStartActivity(EntryIntents.showList(context, state.list))
    WidgetState.Loading, WidgetState.LoggedOut -> actionStartActivity<MainActivity>()
}

@Composable
private fun Entries(state: WidgetState.Entries) {
    val context = LocalContext.current
    LazyColumn(GlanceModifier.fillMaxSize().semantics { testTag = WidgetTags.LIST }) {
        items(state.entries, itemId = { it.itemId }) { entry ->
            Box(GlanceModifier.fillMaxWidth().padding(bottom = 4.dp)) {
                Column(
                    GlanceModifier.fillMaxWidth().background(
                        RowColor,
                    ).cornerRadius(12.dp).padding(horizontal = 12.dp, vertical = 10.dp)
                        .clickable(actionStartActivity(EntryIntents.open(context, entry.itemId, state.list)))
                        .semantics { testTag = WidgetTags.row(entry.itemId) },
                ) {
                    Text(
                        entry.title ?: context.getString(R.string.entry_untitled),
                        style = TextStyle(
                            color = if (entry.title ==
                                null
                            ) {
                                GlanceTheme.colors.onSurfaceVariant
                            } else {
                                GlanceTheme.colors.onSurface
                            },
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                        ),
                        maxLines = 2,
                    )
                    Text(
                        entry.feedTitle,
                        style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 12.sp),
                        maxLines = 1,
                        modifier = GlanceModifier.padding(top = 2.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun NothingUnread() {
    Box(GlanceModifier.fillMaxSize().padding(bottom = 24.dp), contentAlignment = Alignment.Center) {
        Text(
            LocalContext.current.getString(R.string.entries_empty),
            style = TextStyle(
                color = GlanceTheme.colors.onSurfaceVariant,
                fontSize = 14.sp,
                textAlign = TextAlign.Center,
            ),
        )
    }
}

/** The whole area below the header opens the app, which shows the login. */
@Composable
private fun LoggedOut() {
    Column(
        GlanceModifier.fillMaxSize().padding(
            start = 12.dp,
            end = 12.dp,
            bottom = 24.dp,
        ).clickable(actionStartActivity<MainActivity>())
            .semantics { testTag = WidgetTags.LOGGED_OUT },
        verticalAlignment = Alignment.CenterVertically,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Image(
            ImageProvider(R.drawable.ic_cloud_off),
            contentDescription = null,
            colorFilter = ColorFilter.tint(GlanceTheme.colors.onSurfaceVariant),
            modifier = GlanceModifier.size(24.dp),
        )
        Text(
            LocalContext.current.getString(R.string.widget_logged_out),
            style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 14.sp, textAlign = TextAlign.Center),
            modifier = GlanceModifier.padding(top = 8.dp),
        )
    }
}
