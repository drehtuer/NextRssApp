package de.drehtuer.nextrss.ui.entry

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import coil3.ImageLoader
import de.drehtuer.nextrss.domain.entry.ImmersiveEvent
import de.drehtuer.nextrss.domain.entry.ImmersiveState
import de.drehtuer.nextrss.domain.entry.OpenedEntry
import de.drehtuer.nextrss.domain.entry.PagerSnapshot
import de.drehtuer.nextrss.ui.theme.topBarHeight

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
    fun onBack() {
        // Ignored by default: a test or preview implements only the callbacks it needs.
    }

    /** The entry the view was opened at is not stored (home-widget "Entry no longer available"). */
    fun onMissing() {
        // Ignored by default: a test or preview implements only the callbacks it needs.
    }

    /** The pager settled on [page] (entry-view "Mark read on open"). */
    fun onSettled(page: Int) {
        // Ignored by default: a test or preview implements only the callbacks it needs.
    }

    /** The star of [itemId] was switched to [starred] (entry-view "Star and unstar"). */
    fun onStar(itemId: Long, starred: Boolean) {
        // Ignored by default: a test or preview implements only the callbacks it needs.
    }

    /** "Mark unread" was chosen for [itemId] (entry-view "Mark unread"). */
    fun onMarkUnread(itemId: Long) {
        // Ignored by default: a test or preview implements only the callbacks it needs.
    }

    /** The immersive reading mode toggle, a tap on the content or a scroll (entry-view "Immersive reading mode"). */
    fun onImmersive(event: ImmersiveEvent) {
        // Ignored by default: a test or preview implements only the callbacks it needs.
    }
}

/**
 * The entry view (entry-view spec): a pager over the [pages] of the list it was opened from, one entry with its
 * natively rendered content per page. [pages] is null until they are taken. [pageState] gives the state of the entry
 * with an id; a page asks for it only when it is composed, and the pager composes no page beyond the visible ones.
 * The top bar's actions apply to the entry of the current page.
 *
 * In [immersive] reading mode the top bar and the system bars are hidden, and while they are shown after a tap, the
 * top bar lies over the content, so the content does not move. The content starts a top bar's height lower, so the
 * shown top bar leaves the feed name and the title clear. The side margins stay.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EntryScreen(
    pages: PagerSnapshot?,
    pageState: @Composable (itemId: Long) -> EntryViewState,
    imageLoader: ImageLoader,
    actions: EntryViewActions,
    immersive: ImmersiveState = ImmersiveState.OFF,
) {
    // Images are kept in memory only while the entry view is open (entry-view "Live image loading").
    DisposableEffect(imageLoader) { onDispose { imageLoader.memoryCache?.clear() } }
    val scroll = TopAppBarDefaults.pinnedScrollBehavior()
    if (pages == null) {
        Scaffold(topBar = { TopBar(null, immersive, scroll, actions) }) { insets -> Progress(Modifier.padding(insets)) }
        return
    }
    SystemBarsEffect(visible = immersive.controlsVisible)
    val pager = rememberPagerState(initialPage = pages.startPage) { pages.itemIds.size }
    LaunchedEffect(pager) { snapshotFlow { pager.settledPage }.collect { actions.onSettled(it) } }
    val current = (pageState(pages.itemIds[pager.currentPage]) as? EntryViewState.Shown)?.entry?.entry?.item
    val hideOnScroll = remember(actions) { HideOnScroll(actions) }
    Box {
        Scaffold(
            modifier = Modifier.nestedScroll(scroll.nestedScrollConnection).nestedScroll(hideOnScroll),
            topBar = { if (!immersive.immersive) TopBar(current, immersive, scroll, actions) },
            // Without the top bar the content keeps clear of the camera cutout.
            contentWindowInsets = ScaffoldDefaults.contentWindowInsets.union(WindowInsets.displayCutout),
        ) { insets ->
            // Only the page the pager settles on is reported, never a neighbour it lays out while swiping; the pager
            // stops at the first and the last page.
            HorizontalPager(
                state = pager,
                beyondViewportPageCount = 0,
                key = { pages.itemIds[it] },
                modifier = Modifier.fillMaxSize().padding(insets).testTag(EntryTags.PAGER),
            ) { page ->
                val top = if (immersive.immersive) topBarHeight() else 0.dp
                Page(pages.itemIds[page], page == pages.startPage, pageState, actions) { opened, modifier ->
                    Content(opened, imageLoader, modifier, top)
                }
            }
        }
        if (immersive == ImmersiveState.SHOWN) TopBar(current, immersive, scroll, actions)
    }
}

/** Reports every scroll of the content or the pager, which hides the controls shown after a tap. */
private class HideOnScroll(private val actions: EntryViewActions) : NestedScrollConnection {
    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
        if (available != Offset.Zero) actions.onImmersive(ImmersiveEvent.SCROLL)
        return Offset.Zero
    }
}

/**
 * The page of [itemId]. The entry the view was opened at ([isStart]) leaves with a message when it is missing; an
 * entry gone while swiping says so on its page; a stored entry is shown by [content]. A tap outside links and images
 * is reported for the immersive mode.
 */
@Composable
private fun Page(
    itemId: Long,
    isStart: Boolean,
    pageState: @Composable (itemId: Long) -> EntryViewState,
    actions: EntryViewActions,
    content: @Composable (OpenedEntry, Modifier) -> Unit,
) {
    // Links, images and buttons consume their own taps first; any other tap reaches this one.
    val taps = Modifier.pointerInput(actions) { detectTapGestures { actions.onImmersive(ImmersiveEvent.TAP_CONTENT) } }
    when (val state = pageState(itemId)) {
        EntryViewState.Loading -> Progress(taps)
        EntryViewState.Missing -> if (isStart) {
            LaunchedEffect(Unit) { actions.onMissing() }
            Progress(taps)
        } else {
            Gone(taps)
        }
        is EntryViewState.Shown -> content(state.entry, taps)
    }
}
