package de.drehtuer.nextrss.ui.entries

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.drehtuer.nextrss.AppContainer
import de.drehtuer.nextrss.domain.entry.EntryList
import de.drehtuer.nextrss.domain.entry.EntryListState
import de.drehtuer.nextrss.domain.entry.EntrySource
import de.drehtuer.nextrss.domain.entry.SourceTree
import de.drehtuer.nextrss.domain.entry.StateFilter
import de.drehtuer.nextrss.domain.entry.sourceTree
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * The entry list's state from the container, the drawer's sources, pull-to-refresh and the choice of the list. The
 * chosen list is stored as `ReaderSettings.appList`, so it outlives the ViewModel and the process (entry-list
 * "Remembered list").
 */
class EntryListViewModel(private val container: AppContainer) : ViewModel() {
    /** Null until the stored entries are read. */
    val state: StateFlow<EntryListState?> =
        container.entryListState.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), null)

    /** The drawer: all feeds, the folders with their feeds and the feeds without folder, with unread counts. */
    val sources: StateFlow<SourceTree?> = with(container.localStore) {
        combine(folders(), feeds(), unreadCounts(), ::sourceTree)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), null)

    fun refresh() = container.syncController.requestSync()

    /** Shows [source] with the current state filter (entry-list "Choosing the source"). */
    fun chooseSource(source: EntrySource) = choose { it.copy(source = source) }

    /** Shows the current source with [filter] (entry-list "Choosing the state filter"). */
    fun chooseFilter(filter: StateFilter) = choose { it.copy(state = filter) }

    private fun choose(change: (EntryList) -> EntryList) {
        viewModelScope.launch { container.settings.update { it.copy(appList = change(it.appList)) } }
    }

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
    }
}
