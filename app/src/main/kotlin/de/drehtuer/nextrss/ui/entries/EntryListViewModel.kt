package de.drehtuer.nextrss.ui.entries

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.drehtuer.nextrss.AppContainer
import de.drehtuer.nextrss.domain.entry.EntryListState
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn

/** The entry list's state from the container, and pull-to-refresh. */
class EntryListViewModel(private val container: AppContainer) : ViewModel() {
    /** Null until the stored entries are read. */
    val state: StateFlow<EntryListState?> =
        container.entryListState.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), null)

    fun refresh() = container.syncController.requestSync()

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
    }
}
