package de.drehtuer.nextrss.ui.entry

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.drehtuer.nextrss.AppContainer
import de.drehtuer.nextrss.domain.entry.EntryList
import de.drehtuer.nextrss.domain.entry.EntryPagerSession
import de.drehtuer.nextrss.domain.entry.ImmersiveEvent
import de.drehtuer.nextrss.domain.entry.ImmersiveMode
import de.drehtuer.nextrss.domain.entry.ImmersiveState
import de.drehtuer.nextrss.domain.entry.OpenedEntry
import de.drehtuer.nextrss.domain.entry.PagerSnapshot
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What one page of the entry view shows. */
sealed interface EntryViewState {
    data object Loading : EntryViewState

    data class Shown(val entry: OpenedEntry) : EntryViewState

    /** The entry is not stored any more (home-widget "Entry no longer available"). */
    data object Missing : EntryViewState
}

/**
 * The entry view: a pager over the entries of [list], opened at [itemId] (design.md §7). It translates between the UI
 * and ``:domain``'s [EntryPagerSession], which takes the pages once and decides what is marked read, and
 * [ImmersiveMode], which starts from the stored preference. The session's
 * snapshot and the entries kept unread are kept in [saved], so after a process death the pages are the same and a kept
 * entry is not marked read again.
 */
class EntryViewModel(
    private val container: AppContainer,
    private val saved: SavedStateHandle,
    itemId: Long,
    list: EntryList,
) : ViewModel() {
    private val session = CompletableDeferred<EntryPagerSession>()
    private val snapshot = MutableStateFlow<PagerSnapshot?>(null)
    private val immersiveState = MutableStateFlow(ImmersiveState.OFF)
    private val pageStates = mutableMapOf<Long, StateFlow<EntryViewState>>()

    /** The pages, null until they are taken; [immersive] has its start state by then. */
    val pages: StateFlow<PagerSnapshot?> = snapshot.asStateFlow()

    /** The immersive reading mode (entry-view "Immersive reading mode"). */
    val immersive: StateFlow<ImmersiveState> = immersiveState.asStateFlow()

    init {
        viewModelScope.launch {
            immersiveState.value = ImmersiveMode.start(container.settings.settings.first().immersive)
            val opened = restore() ?: EntryPagerSession.open(
                container.localStore,
                list,
                itemId,
                container.markRead,
                container.markUnread,
            ).also(::save)
            session.complete(opened)
            snapshot.value = opened.snapshot
        }
    }

    /**
     * The entry of one page: loaded when the page is first shown, then live, for example after a star. The blocks are
     * parsed off the main thread.
     */
    fun page(itemId: Long): StateFlow<EntryViewState> = pageStates.getOrPut(itemId) {
        container.loadEntry(itemId)
            .map { opened -> opened?.let(EntryViewState::Shown) ?: EntryViewState.Missing }
            .flowOn(Dispatchers.Default)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), EntryViewState.Loading)
    }

    /** The pager settled on [page]; the session marks its entry read unless it is kept unread. */
    fun onSettled(page: Int) {
        change { it.onSettled(page) }
    }

    /** Marks [itemId] unread and keeps it unread until the entry view is left (entry-view "Mark unread"). */
    fun markUnread(itemId: Long) {
        change { current ->
            current.onMarkUnread(itemId)
            withContext(Dispatchers.Main) { saved[KEPT_UNREAD] = current.keptUnread.toLongArray() }
        }
    }

    /** Stars or unstars [itemId] (entry-view "Star and unstar"). */
    fun setStarred(itemId: Long, starred: Boolean) {
        change { container.setStarred(itemId, starred) }
    }

    /** Runs [event] through ``:domain``'s [ImmersiveMode] and stores the preference when it changes. */
    fun onImmersive(event: ImmersiveEvent) {
        val transition = ImmersiveMode.transition(immersiveState.value, event)
        immersiveState.value = transition.state
        transition.preference?.let { on ->
            container.scope.launch { container.settings.update { it.copy(immersive = on) } }
        }
    }

    /**
     * Runs a state change on the session in the container's scope, so it is not cancelled when the user leaves the
     * entry view right after it.
     */
    private fun change(block: suspend (EntryPagerSession) -> Unit) {
        container.scope.launch { block(session.await()) }
    }

    private fun restore(): EntryPagerSession? {
        val ids = saved.get<LongArray>(ITEM_IDS) ?: return null
        val start = saved.get<Int>(START_PAGE) ?: return null
        val kept = saved.get<LongArray>(KEPT_UNREAD)?.toSet().orEmpty()
        return EntryPagerSession(PagerSnapshot(ids.toList(), start), container.markRead, container.markUnread, kept)
    }

    private fun save(opened: EntryPagerSession) {
        saved[ITEM_IDS] = opened.snapshot.itemIds.toLongArray()
        saved[START_PAGE] = opened.snapshot.startPage
        saved[KEPT_UNREAD] = opened.keptUnread.toLongArray()
    }

    companion object {
        /** The keys in the `SavedStateHandle`. */
        const val ITEM_IDS = "pager.itemIds"
        const val START_PAGE = "pager.startPage"
        const val KEPT_UNREAD = "pager.keptUnread"
        private const val STOP_TIMEOUT_MS = 5_000L
    }
}
