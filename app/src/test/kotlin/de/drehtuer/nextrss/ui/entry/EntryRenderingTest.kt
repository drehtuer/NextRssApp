package de.drehtuer.nextrss.ui.entry

import android.content.Context
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.test.core.app.ApplicationProvider
import coil3.SingletonImageLoader
import de.drehtuer.nextrss.domain.content.ContentBlock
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
    private val codeBackground = Color.Gray

    @Test
    fun `styles become span styles at their ranges`() {
        val text = RichText(
            "bold italic code",
            listOf(
                RichText.Span(0, 4, RichText.Style.Bold),
                RichText.Span(5, 11, RichText.Style.Italic),
                RichText.Span(12, 16, RichText.Style.Code),
            ),
        ).toAnnotatedString(linkColor, codeBackground)

        assertEquals("bold italic code", text.text)
        assertEquals(
            listOf(
                SpanStyle(fontWeight = FontWeight.Bold) to (0 until 4),
                SpanStyle(fontStyle = FontStyle.Italic) to (5 until 11),
                SpanStyle(fontFamily = FontFamily.Monospace, fontSize = 15.sp, background = codeBackground) to (12 until 16),
            ),
            text.spanStyles.map { it.item to (it.start until it.end) },
        )
    }

    @Test
    fun `links become URL link annotations`() {
        val text = RichText("see here", listOf(RichText.Span(4, 8, RichText.Style.Link("https://example.org")))).toAnnotatedString(linkColor, codeBackground)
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

    private val paragraph = ContentBlock.Paragraph(RichText("text"))
    private val heading = ContentBlock.Heading(2, RichText("heading"))
    private fun listItem(depth: Int = 0) = ContentBlock.ListItem(RichText("item"), depth = depth, number = null)

    @Test
    fun `the first block starts right below the header`() {
        assertEquals(0.dp, blockGap(null, paragraph))
    }

    @Test
    fun `blocks are 16 dp apart`() {
        assertEquals(16.dp, blockGap(paragraph, paragraph))
        assertEquals(16.dp, blockGap(ContentBlock.Image("https://example.org/a.png", null, null), paragraph))
        assertEquals(16.dp, blockGap(ContentBlock.Quote(listOf(paragraph)), paragraph))
        assertEquals(16.dp, blockGap(heading, paragraph))
    }

    @Test
    fun `a heading gets 8 dp extra space above`() {
        assertEquals(24.dp, blockGap(paragraph, heading))
        assertEquals(8.dp, blockGap(null, heading))
    }

    @Test
    fun `items of one list stay close, and the list keeps 16 dp to what follows`() {
        assertEquals(4.dp, blockGap(listItem(), listItem()))
        assertEquals(4.dp, blockGap(listItem(), listItem(depth = 1)))
        assertEquals(16.dp, blockGap(listItem(), paragraph))
        assertEquals(16.dp, blockGap(paragraph, listItem()))
    }

    @Test
    fun `a rule keeps 24 dp above and below`() {
        assertEquals(24.dp, blockGap(paragraph, ContentBlock.Rule))
        assertEquals(24.dp, blockGap(ContentBlock.Rule, paragraph))
        assertEquals(32.dp, blockGap(ContentBlock.Rule, heading))
    }
}
