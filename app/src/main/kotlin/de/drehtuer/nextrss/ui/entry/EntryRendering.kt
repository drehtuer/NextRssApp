package de.drehtuer.nextrss.ui.entry

import android.content.Context
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import coil3.ImageLoader
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import de.drehtuer.nextrss.domain.content.RichText
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import okhttp3.OkHttpClient

/** :domain's styled text as Compose text; links open through the LocalUriHandler, i.e. in the browser. */
fun RichText.toAnnotatedString(linkColor: Color): AnnotatedString = buildAnnotatedString {
    append(text)
    spans.forEach { span ->
        when (val style = span.style) {
            RichText.Style.Bold -> addStyle(SpanStyle(fontWeight = FontWeight.Bold), span.start, span.end)
            RichText.Style.Italic -> addStyle(SpanStyle(fontStyle = FontStyle.Italic), span.start, span.end)
            RichText.Style.Code -> addStyle(SpanStyle(fontFamily = FontFamily.Monospace), span.start, span.end)
            is RichText.Style.Link -> addLink(
                LinkAnnotation.Url(style.url, TextLinkStyles(SpanStyle(color = linkColor, textDecoration = TextDecoration.Underline))),
                span.start,
                span.end,
            )
        }
    }
}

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
