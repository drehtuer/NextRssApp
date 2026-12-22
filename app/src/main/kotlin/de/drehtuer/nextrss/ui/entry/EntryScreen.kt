package de.drehtuer.nextrss.ui.entry

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import coil3.ImageLoader
import coil3.compose.SubcomposeAsyncImage
import de.drehtuer.nextrss.R
import de.drehtuer.nextrss.domain.content.ContentBlock
import de.drehtuer.nextrss.domain.entry.OpenedEntry
import de.drehtuer.nextrss.domain.entry.PagerSnapshot
import de.drehtuer.nextrss.ui.theme.NextRssTopBar
import de.drehtuer.nextrss.ui.theme.ReaderTypography
import de.drehtuer.nextrss.ui.theme.ReadingPadding
import java.time.ZoneId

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
}

/**
 * The entry view (entry-view spec): a pager over the [pages] of the list it was opened from, one entry with its
 * natively rendered content per page. [pages] is null until they are taken. [pageState] gives the state of the entry
 * with an id; a page asks for it only when it is composed, and the pager composes no page beyond the visible ones.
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
    Scaffold(
        modifier = Modifier.nestedScroll(scroll.nestedScrollConnection),
        topBar = {
            NextRssTopBar(
                title = "",
                scrollBehavior = scroll,
                navigationIcon = {
                    IconButton(onClick = actions::onBack) {
                        Icon(
                            painterResource(R.drawable.ic_arrow_back),
                            contentDescription = stringResource(R.string.action_back),
                        )
                    }
                },
            )
        },
    ) { insets ->
        if (pages == null) {
            Progress(Modifier.padding(insets))
        } else {
            Pager(pages, pageState, imageLoader, actions, Modifier.padding(insets))
        }
    }
}

/**
 * The pages of [pages], starting at its start page. Only the page the pager settles on is reported, never a neighbour
 * it lays out while swiping; the pager stops at the first and the last page.
 */
@Composable
private fun Pager(
    pages: PagerSnapshot,
    pageState: @Composable (itemId: Long) -> EntryViewState,
    imageLoader: ImageLoader,
    actions: EntryViewActions,
    modifier: Modifier,
) {
    val pager = rememberPagerState(initialPage = pages.startPage) { pages.itemIds.size }
    LaunchedEffect(pager) { snapshotFlow { pager.settledPage }.collect { actions.onSettled(it) } }
    HorizontalPager(
        state = pager,
        beyondViewportPageCount = 0,
        key = { pages.itemIds[it] },
        modifier = modifier.fillMaxSize().testTag(EntryTags.PAGER),
    ) { page ->
        when (val state = pageState(pages.itemIds[page])) {
            EntryViewState.Loading -> Progress(Modifier)
            // The entry the view was opened at leaves with a message; one gone while swiping says so on its page.
            EntryViewState.Missing -> if (page == pages.startPage) {
                LaunchedEffect(Unit) { actions.onMissing() }
                Progress(Modifier)
            } else {
                Gone()
            }
            is EntryViewState.Shown -> Content(state.entry, imageLoader, Modifier)
        }
    }
}

@Composable
private fun Progress(modifier: Modifier) {
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(Modifier.offset(y = (-120).dp).size(40.dp).testTag(EntryTags.LOADING))
    }
}

@Composable
private fun Gone() {
    Box(Modifier.fillMaxSize().padding(horizontal = ReadingPadding), contentAlignment = Alignment.Center) {
        Text(
            stringResource(R.string.entry_missing),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.offset(y = (-120).dp),
        )
    }
}

@Composable
private fun Content(opened: OpenedEntry, imageLoader: ImageLoader, modifier: Modifier) {
    LazyColumn(
        modifier = modifier.fillMaxSize().testTag(EntryTags.CONTENT),
        contentPadding = PaddingValues(start = ReadingPadding, end = ReadingPadding, top = 8.dp, bottom = 32.dp),
    ) {
        item { Header(opened) }
        itemsIndexed(opened.blocks) { index, block ->
            Block(block, imageLoader, Modifier.padding(top = blockGap(opened.blocks.getOrNull(index - 1), block)))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Header(opened: OpenedEntry) {
    val item = opened.entry.item
    val colors = MaterialTheme.colorScheme
    Column {
        Text(opened.entry.feedTitle, style = MaterialTheme.typography.labelMedium, color = colors.primary)
        Text(
            item.title ?: stringResource(R.string.entry_untitled),
            style = MaterialTheme.typography.headlineSmall,
            color = if (item.title == null) colors.onSurfaceVariant else colors.onSurface,
            modifier = Modifier.padding(top = 8.dp),
        )
        val meta = MaterialTheme.typography.bodyMedium
        FlowRow(Modifier.padding(top = 8.dp)) {
            val locale = LocalConfiguration.current.locales[0]
            Text(
                formatPublished(item.pubDate, locale, ZoneId.systemDefault()),
                style = meta,
                color = colors.onSurfaceVariant,
            )
            item.author?.takeIf { it.isNotBlank() }?.let {
                Text(" · ", style = meta, color = colors.onSurfaceVariant)
                Text(it, style = meta, color = colors.onSurfaceVariant, modifier = Modifier.testTag(EntryTags.AUTHOR))
            }
        }
        HorizontalDivider(Modifier.padding(vertical = 24.dp), thickness = 1.dp, color = colors.outlineVariant)
    }
}

@Composable
private fun Block(
    block: ContentBlock,
    imageLoader: ImageLoader,
    modifier: Modifier = Modifier,
    textColor: Color = MaterialTheme.colorScheme.onSurface,
) {
    val colors = MaterialTheme.colorScheme
    val linkColor = colors.primary
    val codeBackground = colors.surfaceContainerHigh
    when (block) {
        is ContentBlock.Paragraph -> Text(
            block.text.toAnnotatedString(linkColor, codeBackground),
            style = ReaderTypography.body,
            color = textColor,
            modifier = modifier,
        )
        is ContentBlock.Heading -> Text(
            block.text.toAnnotatedString(linkColor, codeBackground),
            style = ReaderTypography.heading(block.level),
            color = if (block.level >= 6) colors.onSurfaceVariant else textColor,
            modifier = modifier,
        )
        is ContentBlock.ListItem -> ListItem(block, textColor, modifier)
        is ContentBlock.Quote -> Row(modifier.height(IntrinsicSize.Min)) {
            Box(Modifier.width(4.dp).fillMaxHeight().background(colors.primaryContainer))
            Column(Modifier.padding(start = 16.dp)) {
                block.blocks.forEachIndexed { index, child ->
                    Block(
                        child,
                        imageLoader,
                        Modifier.padding(top = blockGap(block.blocks.getOrNull(index - 1), child)),
                        colors.onSurfaceVariant,
                    )
                }
            }
        }
        is ContentBlock.Image -> Image(block, imageLoader, modifier)
        ContentBlock.Rule -> HorizontalDivider(
            modifier.testTag(EntryTags.RULE),
            thickness = 1.dp,
            color = colors.outlineVariant,
        )
        is ContentBlock.AttachmentLink -> Attachment(block, modifier)
    }
}

@Composable
private fun ListItem(block: ContentBlock.ListItem, textColor: Color, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    Row(modifier.padding(start = LIST_INDENT * block.depth)) {
        Text(
            block.number?.let { "$it." } ?: "•",
            modifier = Modifier.widthIn(min = LIST_INDENT),
            style = ReaderTypography.body,
            color = colors.onSurfaceVariant,
        )
        Text(
            block.text.toAnnotatedString(colors.primary, colors.surfaceContainerHigh),
            style = ReaderTypography.body,
            color = textColor,
        )
    }
}

/** An attachment is a button that opens its link in the browser. */
@Composable
private fun Attachment(block: ContentBlock.AttachmentLink, modifier: Modifier) {
    val uriHandler = LocalUriHandler.current
    OutlinedButton(
        onClick = { uriHandler.openUri(block.url) },
        modifier = modifier.fillMaxWidth().heightIn(min = 48.dp),
    ) {
        Icon(painterResource(R.drawable.ic_attach_file), contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(
            block.mimeType?.let { stringResource(R.string.entry_attachment, it) }
                ?: stringResource(R.string.entry_attachment_unknown),
        )
    }
}

/** Fitted to the content width with its aspect ratio; a placeholder while loading, an indicator if it fails. */
@Composable
private fun Image(block: ContentBlock.Image, imageLoader: ImageLoader, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.medium
    SubcomposeAsyncImage(
        model = block.url,
        contentDescription = block.alt,
        imageLoader = imageLoader,
        contentScale = ContentScale.FillWidth,
        modifier = modifier.fillMaxWidth().clip(shape),
        loading = {
            Box(
                Modifier.fillMaxWidth().height(
                    200.dp,
                ).background(colors.surfaceVariant).testTag(EntryTags.IMAGE_LOADING),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painterResource(R.drawable.ic_image),
                    contentDescription = null,
                    tint = colors.onSurfaceVariant,
                    modifier = Modifier.size(40.dp),
                )
            }
        },
        error = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth().heightIn(min = 72.dp).background(colors.errorContainer)
                    .padding(horizontal = 16.dp, vertical = 12.dp).testTag(EntryTags.IMAGE_FAILED),
            ) {
                Icon(
                    painterResource(R.drawable.ic_broken_image),
                    contentDescription = null,
                    tint = colors.onErrorContainer,
                )
                Text(
                    stringResource(R.string.entry_image_failed),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onErrorContainer,
                )
            }
        },
    )
}

private val LIST_INDENT = 24.dp
