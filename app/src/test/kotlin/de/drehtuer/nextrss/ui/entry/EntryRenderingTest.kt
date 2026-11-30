package de.drehtuer.nextrss.ui.entry

import android.content.Context
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.test.core.app.ApplicationProvider
import coil3.SingletonImageLoader
import de.drehtuer.nextrss.domain.content.RichText
import java.time.ZoneId
import java.util.Locale
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class EntryRenderingTest {
    private val linkColor = Color.Blue

    @Test
    fun `styles become span styles at their ranges`() {
        val text = RichText(
            "bold italic code",
            listOf(
                RichText.Span(0, 4, RichText.Style.Bold),
                RichText.Span(5, 11, RichText.Style.Italic),
                RichText.Span(12, 16, RichText.Style.Code),
            ),
        ).toAnnotatedString(linkColor)

        assertEquals("bold italic code", text.text)
        assertEquals(
            listOf(
                SpanStyle(fontWeight = FontWeight.Bold) to (0 until 4),
                SpanStyle(fontStyle = FontStyle.Italic) to (5 until 11),
                SpanStyle(fontFamily = FontFamily.Monospace) to (12 until 16),
            ),
            text.spanStyles.map { it.item to (it.start until it.end) },
        )
    }

    @Test
    fun `links become URL link annotations`() {
        val text = RichText("see here", listOf(RichText.Span(4, 8, RichText.Style.Link("https://example.org")))).toAnnotatedString(linkColor)
        val link = text.getLinkAnnotations(0, text.length).single()
        assertEquals("https://example.org", (link.item as LinkAnnotation.Url).url)
        assertEquals(4 until 8, link.start until link.end)
    }

    @Test
    fun `the publish date is shown in the device's locale and time zone (Entry header)`() {
        // 2025-11-24 16:00 UTC
        val german = formatPublished(1_764_000_000, Locale.GERMANY, ZoneId.of("UTC"))
        assertTrue("24.11.2025" in german && "16:00" in german, german)
        val berlin = formatPublished(1_764_000_000, Locale.GERMANY, ZoneId.of("Europe/Berlin"))
        assertTrue("17:00" in berlin, berlin)
    }

    @Test
    fun `images are not stored on disk, only kept in memory while the entry is open (Live image loading)`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val loader = EntryImages.newImageLoader(context) { de.drehtuer.nextrss.nextcloud.NextcloudHttp.client() }
        assertNull(loader.diskCache)
        assertNotNull(loader.memoryCache)
        assertNotNull(SingletonImageLoader.get(context).memoryCache)
        assertNull(SingletonImageLoader.get(context).diskCache)
    }
}
