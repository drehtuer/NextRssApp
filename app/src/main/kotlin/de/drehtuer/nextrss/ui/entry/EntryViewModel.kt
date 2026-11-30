package de.drehtuer.nextrss.ui.entry

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.drehtuer.nextrss.AppContainer
import de.drehtuer.nextrss.domain.entry.OpenedEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface EntryViewState {
    data object Loading : EntryViewState

    data class Shown(val entry: OpenedEntry) : EntryViewState

    /** The entry is not stored any more (home-widget "Entry no longer available"). */
    data object Missing : EntryViewState
}

/**
 * Opens the entry once, with :domain's OpenEntry, which also marks it read. The ViewModel keeps the opened entry, so
 * it stays readable after it has left the unread entries (entry-view "Mark read on open").
 */
class EntryViewModel(container: AppContainer, itemId: Long) : ViewModel() {
    private val mutableState = MutableStateFlow<EntryViewState>(EntryViewState.Loading)
    val state: StateFlow<EntryViewState> = mutableState.asStateFlow()

    init {
        viewModelScope.launch {
            // Parsing the body is CPU work.
            val opened = withContext(Dispatchers.Default) { container.openEntry(itemId) }
            mutableState.value = opened?.let(EntryViewState::Shown) ?: EntryViewState.Missing
        }
    }
}
