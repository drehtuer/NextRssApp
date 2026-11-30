package de.drehtuer.nextrss.ui.entry

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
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
import de.drehtuer.nextrss.ui.theme.ScreenPadding
import java.time.ZoneId
import java.util.Locale

object EntryTags {
    const val CONTENT = "entry-content"
    const val AUTHOR = "entry-author"
    const val RULE = "entry-rule"
    const val LOADING = "entry-loading"
    const val IMAGE_LOADING = "entry-image-loading"
    const val IMAGE_FAILED = "entry-image-failed"
}

/** One entry with its natively rendered content (entry-view spec). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EntryScreen(state: EntryViewState, imageLoader: ImageLoader, onBack: () -> Unit, onMissing: () -> Unit) {
    // Images are kept in memory only while the entry is open (entry-view "Live image loading").
    DisposableEffect(imageLoader) { onDispose { imageLoader.memoryCache?.clear() } }
    if (state == EntryViewState.Missing) LaunchedEffect(Unit) { onMissing() }
    Scaffold(
        topBar = {
            TopAppBar(
                title = {},
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(painterResource(R.drawable.ic_arrow_back), contentDescription = stringResource(R.string.action_back))
                    }
                },
            )
        },
    ) { insets ->
        when (state) {
            EntryViewState.Loading, EntryViewState.Missing -> Box(Modifier.fillMaxSize().padding(insets), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(Modifier.testTag(EntryTags.LOADING))
            }
            is EntryViewState.Shown -> Content(state.entry, imageLoader, Modifier.padding(insets))
        }
    }
}

@Composable
private fun Content(opened: OpenedEntry, imageLoader: ImageLoader, modifier: Modifier) {
    LazyColumn(
        modifier = modifier.fillMaxSize().testTag(EntryTags.CONTENT),
        contentPadding = PaddingValues(start = ScreenPadding, end = ScreenPadding, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { Header(opened) }
        items(opened.blocks) { Block(it, imageLoader) }
    }
}

@Composable
private fun Header(opened: OpenedEntry) {
    val item = opened.entry.item
    Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.padding(bottom = 8.dp)) {
        Text(item.title ?: stringResource(R.string.entry_untitled), style = MaterialTheme.typography.headlineSmall)
        Text(opened.entry.feedTitle, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
        Text(formatPublished(item.pubDate, Locale.getDefault(), ZoneId.systemDefault()), style = MaterialTheme.typography.bodySmall)
        item.author?.takeIf { it.isNotBlank() }?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag(EntryTags.AUTHOR))
        }
    }
}

@Composable
private fun Block(block: ContentBlock, imageLoader: ImageLoader) {
    val linkColor = MaterialTheme.colorScheme.primary
    when (block) {
        is ContentBlock.Paragraph -> Text(block.text.toAnnotatedString(linkColor), style = MaterialTheme.typography.bodyLarge)
        is ContentBlock.Heading -> Text(
            block.text.toAnnotatedString(linkColor),
            style = when (block.level) {
                1, 2 -> MaterialTheme.typography.titleLarge
                3, 4 -> MaterialTheme.typography.titleMedium
                else -> MaterialTheme.typography.titleSmall
            },
        )
        is ContentBlock.ListItem -> Row(Modifier.padding(start = (block.depth * LIST_INDENT).dp)) {
            Text(block.number?.let { "$it." } ?: "•", modifier = Modifier.widthIn(min = 24.dp), style = MaterialTheme.typography.bodyLarge)
            Text(block.text.toAnnotatedString(linkColor), style = MaterialTheme.typography.bodyLarge)
        }
        is ContentBlock.Quote -> Row(Modifier.height(IntrinsicSize.Min)) {
            Box(Modifier.width(3.dp).fillMaxHeight().background(MaterialTheme.colorScheme.outlineVariant))
            Column(Modifier.padding(start = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                block.blocks.forEach { Block(it, imageLoader) }
            }
        }
        is ContentBlock.Image -> Image(block, imageLoader)
        ContentBlock.Rule -> HorizontalDivider(Modifier.testTag(EntryTags.RULE))
        is ContentBlock.AttachmentLink -> {
            val uriHandler = LocalUriHandler.current
            TextButton(onClick = { uriHandler.openUri(block.url) }) {
                Text(block.mimeType?.let { stringResource(R.string.entry_attachment, it) } ?: stringResource(R.string.entry_attachment_unknown))
            }
        }
    }
}

/** Fitted to the content width with its aspect ratio; a placeholder while loading, an indicator if it fails. */
@Composable
private fun Image(block: ContentBlock.Image, imageLoader: ImageLoader) {
    SubcomposeAsyncImage(
        model = block.url,
        contentDescription = block.alt,
        imageLoader = imageLoader,
        contentScale = ContentScale.FillWidth,
        modifier = Modifier.fillMaxWidth(),
        loading = {
            Box(Modifier.fillMaxWidth().height(160.dp).testTag(EntryTags.IMAGE_LOADING), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        },
        error = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceVariant).padding(16.dp)
                    .testTag(EntryTags.IMAGE_FAILED),
            ) {
                Icon(painterResource(R.drawable.ic_error), contentDescription = null)
                Text(stringResource(R.string.entry_image_failed))
            }
        },
    )
}

private const val LIST_INDENT = 16
