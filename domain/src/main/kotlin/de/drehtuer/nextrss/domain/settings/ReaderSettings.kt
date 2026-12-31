package de.drehtuer.nextrss.domain.settings

import de.drehtuer.nextrss.domain.entry.EntryList
import de.drehtuer.nextrss.domain.entry.EntrySource
import de.drehtuer.nextrss.domain.entry.Feed
import de.drehtuer.nextrss.domain.entry.Folder
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.Serializable

/**
 * The reader's remembered choices (design.md §5): the list the app shows ([appList], entry-list "Remembered list"),
 * whether immersive mode is on ([immersive], entry-view "Remembered reading mode"), the list of each widget by its
 * `appWidgetId` ([widgetLists]), and the text sizes of the app and of all widgets ([appTextSize], [widgetTextSize],
 * app-settings "Remembered text sizes"), and whether the rows of the entry list and of all widgets are compact
 * ([compactList], [compactWidget], app-settings "Row spacing section"). The defaults are the MVP's behaviour. Stored
 * as JSON, without secrets.
 */
@Serializable
data class ReaderSettings(
    val appList: EntryList = EntryList.DEFAULT,
    val immersive: Boolean = false,
    val widgetLists: Map<Int, EntryList> = emptyMap(),
    val appTextSize: UiTextSize = UiTextSize.P100,
    val widgetTextSize: UiTextSize = UiTextSize.P100,
    val compactList: Boolean = false,
    val compactWidget: Boolean = false,
) {
    /** The list of the widget [appWidgetId]: the stored one, or all unread for a widget that has none yet. */
    fun widgetList(appWidgetId: Int): EntryList = widgetLists[appWidgetId] ?: EntryList.DEFAULT

    fun withWidgetList(appWidgetId: Int, list: EntryList): ReaderSettings = copy(
        widgetLists =
        widgetLists + (appWidgetId to list),
    )

    /** Forgets the list of a widget that was removed from the home screen. */
    fun withoutWidget(appWidgetId: Int): ReaderSettings = copy(widgetLists = widgetLists - appWidgetId)

    /**
     * The settings after logout: the next account may have other ids, so the app's list is the default again and every
     * widget shows all feeds, keeping its state filter. The reading mode, the text sizes
     * and the row spacing are preferences and stay.
     */
    fun loggedOut(): ReaderSettings = copy(
        appList = EntryList.DEFAULT,
        widgetLists = widgetLists.mapValues { (_, list) ->
            list.copy(source = EntrySource.All)
        },
    )
}

/** Where [ReaderSettings] are kept. */
interface SettingsStore {
    /** The current settings, then every change. */
    val settings: Flow<ReaderSettings>

    /** Replaces the settings with [transform] of the current ones, atomically. */
    suspend fun update(transform: (ReaderSettings) -> ReaderSettings)
}

/**
 * The settings after a sync that left these [folders] and [feeds]: every list whose folder or feed disappeared shows
 * all feeds with its state filter (entry-filters "Source that disappeared", home-widget "Widget whose source
 * disappeared"). Resolving once, at sync time, means a source that comes back later does not bring back the list.
 */
fun resolveLists(settings: ReaderSettings, folders: Collection<Folder>, feeds: Collection<Feed>): ReaderSettings =
    settings.copy(
        appList = settings.appList.resolve(folders, feeds),
        widgetLists = settings.widgetLists.mapValues { (_, list) -> list.resolve(folders, feeds) },
    )
