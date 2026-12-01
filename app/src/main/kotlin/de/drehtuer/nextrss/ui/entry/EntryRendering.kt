package de.drehtuer.nextrss.ui.entry

import android.content.Context
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.ImageLoader
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import de.drehtuer.nextrss.domain.content.ContentBlock
import de.drehtuer.nextrss.domain.content.RichText
import de.drehtuer.nextrss.ui.theme.ReaderTypography
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import okhttp3.OkHttpClient

/**
 * :domain's styled text as Compose text; links open through the LocalUriHandler, i.e. in the browser. Inline code is
 * [ReaderTypography.code] on [codeBackground].
 */
fun RichText.toAnnotatedString(linkColor: Color, codeBackground: Color): AnnotatedString = buildAnnotatedString {
    append(text)
    spans.forEach { span ->
        when (val style = span.style) {
            RichText.Style.Bold -> addStyle(SpanStyle(fontWeight = FontWeight.Bold), span.start, span.end)
            RichText.Style.Italic -> addStyle(SpanStyle(fontStyle = FontStyle.Italic), span.start, span.end)
            RichText.Style.Code -> addStyle(
                SpanStyle(fontFamily = ReaderTypography.code.fontFamily, fontSize = ReaderTypography.code.fontSize, background = codeBackground),
                span.start,
                span.end,
            )
            is RichText.Style.Link -> addLink(
                LinkAnnotation.Url(style.url, TextLinkStyles(SpanStyle(color = linkColor, textDecoration = TextDecoration.Underline))),
                span.start,
                span.end,
            )
        }
    }
}

/**
 * The space above [block] when it follows [previous] (null for the first block): 16 dp between blocks, 4 dp between
 * items of one list, 24 dp around a rule, and 8 dp extra above a heading.
 */
fun blockGap(previous: ContentBlock?, block: ContentBlock): Dp {
    if (previous == null) return if (block is ContentBlock.Heading) HEADING_EXTRA else 0.dp
    val after = when (previous) {
        ContentBlock.Rule -> RULE_SPACE
        is ContentBlock.ListItem -> if (block is ContentBlock.ListItem) LIST_ITEM_SPACE else BLOCK_SPACE
        else -> BLOCK_SPACE
    }
    val before = if (block == ContentBlock.Rule) RULE_SPACE else 0.dp
    return maxOf(after, before) + if (block is ContentBlock.Heading) HEADING_EXTRA else 0.dp
}

private val BLOCK_SPACE = 16.dp
private val LIST_ITEM_SPACE = 4.dp
private val RULE_SPACE = 24.dp
private val HEADING_EXTRA = 8.dp

/** The publish date in [locale] and [zone], the device's (entry-view "Entry header"). */
fun formatPublished(epochSeconds: Long, locale: Locale, zone: ZoneId): String =
    DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
        .withLocale(locale)
        .withZone(zone)
        .format(Instant.ofEpochSecond(epochSeconds))

/** The image loader of the entry view (design.md §9). */
object EntryImages {
    /**
     * No disk cache: images are loaded live (entry-view "Live image loading"). The memory cache stays, so scrolling
     * within an entry does not load them again; the entry view clears it when it is left. [client] is HTTPS only.
     */
    fun newImageLoader(context: Context, client: () -> OkHttpClient): ImageLoader = ImageLoader.Builder(context)
        .diskCache(null)
        .components { add(OkHttpNetworkFetcherFactory(callFactory = client)) }
        .build()
}
