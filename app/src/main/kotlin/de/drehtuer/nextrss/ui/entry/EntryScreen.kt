package de.drehtuer.nextrss.ui.entry

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.testTag
import coil3.ImageLoader
import de.drehtuer.nextrss.domain.entry.PagerSnapshot

object EntryTags {
    const val PAGER = "entry-pager"
    const val CONTENT = "entry-content"
    const val AUTHOR = "entry-author"
    const val RULE = "entry-rule"
    const val LOADING = "entry-loading"
    const val IMAGE_LOADING = "entry-image-loading"
    const val IMAGE_FAILED = "entry-image-failed"
}

/** What the entry view asks for; each callback only reports the user's input or the pager's position. */
interface EntryViewActions {
    fun onBack() {}

    /** The entry the view was opened at is not stored (home-widget "Entry no longer available"). */
    fun onMissing() {}

    /** The pager settled on [page] (entry-view "Mark read on open"). */
    fun onSettled(page: Int) {}

    /** The star of [itemId] was switched to [starred] (entry-view "Star and unstar"). */
    fun onStar(itemId: Long, starred: Boolean) {}

    /** "Mark unread" was chosen for [itemId] (entry-view "Mark unread"). */
    fun onMarkUnread(itemId: Long) {}
}

/**
 * The entry view (entry-view spec): a pager over the [pages] of the list it was opened from, one entry with its
 * natively rendered content per page. [pages] is null until they are taken. [pageState] gives the state of the entry
 * with an id; a page asks for it only when it is composed, and the pager composes no page beyond the visible ones.
 * The top bar's actions apply to the entry of the current page.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EntryScreen(
    pages: PagerSnapshot?,
    pageState: @Composable (itemId: Long) -> EntryViewState,
    imageLoader: ImageLoader,
    actions: EntryViewActions,
) {
    // Images are kept in memory only while the entry view is open (entry-view "Live image loading").
    DisposableEffect(imageLoader) { onDispose { imageLoader.memoryCache?.clear() } }
    val scroll = TopAppBarDefaults.pinnedScrollBehavior()
    if (pages == null) {
        Scaffold(topBar = { TopBar(null, scroll, actions) }) { insets -> Progress(Modifier.padding(insets)) }
        return
    }
    val pager = rememberPagerState(initialPage = pages.startPage) { pages.itemIds.size }
    LaunchedEffect(pager) { snapshotFlow { pager.settledPage }.collect { actions.onSettled(it) } }
    val current = (pageState(pages.itemIds[pager.currentPage]) as? EntryViewState.Shown)?.entry?.entry?.item
    Scaffold(
        modifier = Modifier.nestedScroll(scroll.nestedScrollConnection),
        topBar = { TopBar(current, scroll, actions) },
    ) { insets ->
        // Only the page the pager settles on is reported, never a neighbour it lays out while swiping; the pager stops
        // at the first and the last page.
        HorizontalPager(
            state = pager,
            beyondViewportPageCount = 0,
            key = { pages.itemIds[it] },
            modifier = Modifier.fillMaxSize().padding(insets).testTag(EntryTags.PAGER),
        ) { page -> Page(pages.itemIds[page], page == pages.startPage, pageState, imageLoader, actions) }
    }
}

/**
 * The page of [itemId]. The entry the view was opened at ([isStart]) leaves with a message when it is missing; an
 * entry gone while swiping says so on its page.
 */
@Composable
private fun Page(
    itemId: Long,
    isStart: Boolean,
    pageState: @Composable (itemId: Long) -> EntryViewState,
    imageLoader: ImageLoader,
    actions: EntryViewActions,
) {
    when (val state = pageState(itemId)) {
        EntryViewState.Loading -> Progress(Modifier)
        EntryViewState.Missing -> if (isStart) {
            LaunchedEffect(Unit) { actions.onMissing() }
            Progress(Modifier)
        } else {
            Gone()
        }
        is EntryViewState.Shown -> Content(state.entry, imageLoader, Modifier)
    }
}
