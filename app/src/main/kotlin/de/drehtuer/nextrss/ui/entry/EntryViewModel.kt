package de.drehtuer.nextrss.ui.entry

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.drehtuer.nextrss.AppContainer
import de.drehtuer.nextrss.domain.entry.EntryList
import de.drehtuer.nextrss.domain.entry.EntryPagerSession
import de.drehtuer.nextrss.domain.entry.OpenedEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface EntryViewState {
    data object Loading : EntryViewState

    data class Shown(val entry: OpenedEntry) : EntryViewState

    /** The entry is not stored any more (home-widget "Entry no longer available"). */
    data object Missing : EntryViewState
}

/**
 * One entry of [list], opened at [itemId]. The entry comes from :domain's LoadEntry and stays readable after it has
 * left the list; it follows changes such as a star. Whether it is marked read is decided by an [EntryPagerSession] over
 * [list], which settles once on the opened entry (entry-view "Mark read on open"). The pager of task 8.2 replaces this
 * single page and keeps the session in the `SavedStateHandle`.
 */
class EntryViewModel(container: AppContainer, itemId: Long, list: EntryList) : ViewModel() {
    val state: StateFlow<EntryViewState> = container.loadEntry(itemId)
        .map { opened -> opened?.let(EntryViewState::Shown) ?: EntryViewState.Missing }
        // Parsing the body is CPU work.
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.Eagerly, EntryViewState.Loading)

    init {
        viewModelScope.launch {
            val session =
                EntryPagerSession.open(container.localStore, list, itemId, container.markRead, container.markUnread)
            session.onSettled(session.snapshot.startPage)
        }
    }
}
