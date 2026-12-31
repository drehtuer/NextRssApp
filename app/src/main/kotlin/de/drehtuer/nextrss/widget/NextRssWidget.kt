package de.drehtuer.nextrss.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.TextUnit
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
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.items
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.color.ColorProvider
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.RowScope
import androidx.glance.layout.Spacer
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
import de.drehtuer.nextrss.domain.entry.EmptyKind
import de.drehtuer.nextrss.domain.entry.EntryList
import de.drehtuer.nextrss.domain.entry.EntrySummary
import de.drehtuer.nextrss.domain.entry.ListTitle
import de.drehtuer.nextrss.domain.settings.UiTextSize
import de.drehtuer.nextrss.domain.widget.WidgetState
import de.drehtuer.nextrss.ui.EntryIntents
import de.drehtuer.nextrss.ui.MainActivity
import de.drehtuer.nextrss.ui.theme.DarkColors
import de.drehtuer.nextrss.ui.theme.LightColors
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * The home-screen widget (design.md §9): each instance shows its own list, chosen in [WidgetConfigActivity], with the
 * same sync status as the entry list.
 */
class NextRssWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val container = context.container
        val states = container.widgetState(GlanceAppWidgetManager(context).getAppWidgetId(id))
        // Every redraw may start anew here. Until the content is provided, the launcher keeps what the widget
        // showed, so wait for the stored list and look instead of drawing an empty widget or another
        // size first.
        val stored = states.first { it != WidgetState.Loading }
        val storedLook = container.widgetLook.first()
        provideContent {
            val state by states.collectAsState(stored)
            val look by container.widgetLook.collectAsState(storedLook)
            GlanceTheme(colors = ColorProviders(light = LightColors, dark = DarkColors)) {
                WidgetContent(state, look)
            }
        }
    }
}

class NextRssWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget = NextRssWidget()

    /** Removed widgets forget their lists. */
    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        val container = context.container
        container.scope.launch { container.configureWidget.removed(appWidgetIds.toList()) }
        super.onDeleted(context, appWidgetIds)
    }
}

/** The header's refresh button: the same unique sync as pull-to-refresh (feed-sync "Single sync at a time"). */
class RefreshAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        context.container.syncController.requestSync()
    }
}

/** Redraws the widgets whenever what they show changes (home-widget "Widget stays current"). */
object WidgetUpdates {
    /** Redraws every widget of [context]'s app for the first of [states] and for each one that differs from before. */
    suspend fun run(context: Context, states: Flow<*>) = run(states) { NextRssWidget().updateAll(context) }

    /** Calls [update] for the first of [states] and for each one that differs from the one before. */
    suspend fun run(states: Flow<*>, update: suspend () -> Unit) {
        states.distinctUntilChanged().collect { update() }
    }
}

object WidgetTags {
    const val LIST = "widget-list"
    const val PROGRESS = "widget-progress"
    const val LOGGED_OUT = "widget-logged-out"
    const val TITLE = "widget-title"

    fun row(itemId: Long) = "widget-row-$itemId"

    fun star(itemId: Long) = "widget-star-$itemId"
}

/** The rows' colour, Cloudsync's surface-container, which Glance's colour providers have no role for. */
private val RowColor = ColorProvider(day = LightColors.surfaceContainer, night = DarkColors.surfaceContainer)

/** The text size [WidgetContent] was given; every text takes its size from [scaled]. */
private val LocalTextSize = staticCompositionLocalOf { UiTextSize.P100 }

/** The designed size [sp] in the widget's text size (home-widget "Widget text size"). */
@Composable
@ReadOnlyComposable
private fun scaled(sp: Int): TextUnit = (sp * LocalTextSize.current.factor).sp

@Composable
fun WidgetContent(state: WidgetState, look: WidgetLook) {
    CompositionLocalProvider(LocalTextSize provides look.textSize) { Content(state, look.compact) }
}

@Composable
private fun Content(state: WidgetState, compact: Boolean) {
    Column(
        GlanceModifier.fillMaxSize().appWidgetBackground().background(GlanceTheme.colors.surface)
            .cornerRadius(android.R.dimen.system_app_widget_background_radius)
            .padding(start = 8.dp, end = 8.dp, top = 4.dp, bottom = 8.dp),
    ) {
        Header(state)
        when (state) {
            WidgetState.Loading -> Unit
            WidgetState.LoggedOut -> LoggedOut()
            is WidgetState.Entries -> state.emptyKind?.let { Empty(it) } ?: Entries(state, compact)
        }
    }
}

/** At least 48 dp high, the height of what stands beside the title, and higher when the title's lines need it. */
@Composable
private fun Header(state: WidgetState) {
    val context = LocalContext.current
    Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(
            GlanceModifier.defaultWeight().padding(start = 8.dp).clickable(openApp(context, state))
                .semantics { testTag = WidgetTags.TITLE },
        ) {
            Text(
                if (state is WidgetState.Entries) state.title.text(context) else context.getString(R.string.app_name),
                style = TextStyle(
                    color = GlanceTheme.colors.onSurface,
                    fontSize = scaled(16),
                    fontWeight = FontWeight.Medium,
                ),
                maxLines = 1,
            )
            if (state is WidgetState.Entries) {
                Text(
                    context.getString(state.list.state.label),
                    style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = scaled(12)),
                    maxLines = 1,
                )
            }
        }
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
        } else {
            // Without a width the spacer would take the whole row.
            Spacer(GlanceModifier.width(1.dp).height(48.dp))
        }
    }
}

/** The header opens the widget's list in the app (home-widget "Open the list from the header"), or just the app. */
private fun openApp(context: Context, state: WidgetState): Action = when (state) {
    is WidgetState.Entries -> actionStartActivity(EntryIntents.showList(context, state.list))
    WidgetState.Loading, WidgetState.LoggedOut -> actionStartActivity<MainActivity>()
}

@Composable
private fun Entries(state: WidgetState.Entries, compact: Boolean) {
    LazyColumn(GlanceModifier.fillMaxSize().semantics { testTag = WidgetTags.LIST }) {
        items(state.entries, itemId = { it.itemId }) { entry -> EntryRow(entry, state.list, compact) }
    }
}

/** The row of [entry] and the gap below it; a tap opens it in [list]. [compact] leaves less space in and below it. */
@Composable
internal fun EntryRow(entry: EntrySummary, list: EntryList, compact: Boolean) {
    val context = LocalContext.current
    Box(GlanceModifier.fillMaxWidth().padding(bottom = if (compact) 2.dp else 4.dp)) {
        Row(
            GlanceModifier.fillMaxWidth().background(RowColor).cornerRadius(12.dp)
                .padding(horizontal = 12.dp, vertical = if (compact) 6.dp else 10.dp)
                .clickable(actionStartActivity(EntryIntents.open(context, entry.itemId, list)))
                .semantics { testTag = WidgetTags.row(entry.itemId) },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            EntryTexts(entry, compact)
            if (entry.starred) StarMarker(entry.itemId)
        }
    }
}

/** The entry's title, or the placeholder, and its feed. */
@Composable
private fun RowScope.EntryTexts(entry: EntrySummary, compact: Boolean) {
    val context = LocalContext.current
    Column(GlanceModifier.defaultWeight()) {
        Text(
            entry.title ?: context.getString(R.string.entry_untitled),
            style = TextStyle(
                color = if (entry.title == null) GlanceTheme.colors.onSurfaceVariant else GlanceTheme.colors.onSurface,
                fontSize = scaled(14),
                fontWeight = FontWeight.Medium,
            ),
            maxLines = 2,
        )
        Text(
            entry.feedTitle,
            style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = scaled(12)),
            maxLines = 1,
            modifier = GlanceModifier.padding(top = if (compact) 0.dp else 2.dp),
        )
    }
}

/** The star marker of a starred entry (home-widget "Widget shows its own list"). */
@Composable
private fun StarMarker(itemId: Long) {
    Image(
        ImageProvider(R.drawable.ic_widget_star),
        contentDescription = LocalContext.current.getString(R.string.widget_starred),
        colorFilter = ColorFilter.tint(GlanceTheme.colors.primary),
        modifier = GlanceModifier.padding(start = 8.dp).size(24.dp).semantics { testTag = WidgetTags.star(itemId) },
    )
}

/** The header's name of a list's source. */
private fun ListTitle.text(context: Context): String = when (this) {
    ListTitle.AllFeeds -> context.getString(R.string.widget_all_feeds)
    is ListTitle.Named -> name
}

/** The empty state of the widget's list, with the refresh button still in the header (home-widget "Widget states"). */
@Composable
private fun Empty(kind: EmptyKind) {
    val text = when (kind) {
        EmptyKind.NOTHING_UNREAD -> R.string.entries_empty
        EmptyKind.NOTHING_READ -> R.string.widget_empty_read
        EmptyKind.NOTHING_STARRED -> R.string.widget_empty_starred
    }
    Box(GlanceModifier.fillMaxSize().padding(bottom = 24.dp), contentAlignment = Alignment.Center) {
        Text(
            LocalContext.current.getString(text),
            style = TextStyle(
                color = GlanceTheme.colors.onSurfaceVariant,
                fontSize = scaled(14),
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
            style = TextStyle(
                color = GlanceTheme.colors.onSurface,
                fontSize = scaled(14),
                textAlign = TextAlign.Center,
            ),
            modifier = GlanceModifier.padding(top = 8.dp),
        )
    }
}
