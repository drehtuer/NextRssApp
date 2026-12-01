package de.drehtuer.nextrss.ui.entry

import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import coil3.asImage
import coil3.memory.MemoryCache
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertLeftPositionInRootIsEqualTo
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performFirstLinkClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import de.drehtuer.nextrss.R
import de.drehtuer.nextrss.domain.content.ContentBlock
import de.drehtuer.nextrss.domain.content.RichText
import de.drehtuer.nextrss.domain.entry.Entry
import de.drehtuer.nextrss.domain.entry.OpenedEntry
import de.drehtuer.nextrss.domain.entry.TestData.item
import de.drehtuer.nextrss.ui.theme.ReadingPadding
import java.time.ZoneId
import java.util.Locale
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** entry-view spec. */
@RunWith(RobolectricTestRunner::class)
class EntryScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val opened = mutableListOf<String>()
    private val calls = mutableListOf<String>()
    private val uriHandler = object : UriHandler {
        override fun openUri(uri: String) {
            opened += uri
        }
    }

    private fun entry(blocks: List<ContentBlock>, author: String? = "Jane Doe", title: String? = "Episode 42") = OpenedEntry(
        Entry(item(10, 1, title = title, author = author, pubDate = 1_764_000_000), "Example Comic"),
        blocks,
    )

    private fun show(state: EntryViewState) = compose.setContent {
        CompositionLocalProvider(LocalUriHandler provides uriHandler) {
            EntryScreen(state, imageLoader = testImageLoader(context), onBack = { calls += "back" }, onMissing = { calls += "missing" })
        }
    }

    private fun text(id: Int) = compose.onNodeWithText(context.getString(id))

    private fun paragraph(text: String) = ContentBlock.Paragraph(RichText(text))

    @Test
    fun `the header shows title, feed, date and author (Header with author)`() {
        show(EntryViewState.Shown(entry(emptyList())))
        compose.onNodeWithText("Episode 42").assertIsDisplayed()
        compose.onNodeWithText("Example Comic").assertIsDisplayed()
        compose.onNodeWithText(formatPublished(1_764_000_000, Locale.getDefault(), ZoneId.systemDefault())).assertIsDisplayed()
        compose.onNodeWithText("Jane Doe").assertIsDisplayed()
    }

    @Test
    fun `without author no author line is shown (Header without author)`() {
        show(EntryViewState.Shown(entry(emptyList(), author = null)))
        compose.onNodeWithTag(EntryTags.AUTHOR).assertDoesNotExist()
        compose.onNodeWithText("Episode 42").assertIsDisplayed()
    }

    @Test
    fun `an entry without title shows the placeholder`() {
        show(EntryViewState.Shown(entry(emptyList(), title = null)))
        text(R.string.entry_untitled).assertIsDisplayed()
    }

    @Test
    fun `paragraphs, headings, lists and quotes are shown (Formatted text)`() {
        show(
            EntryViewState.Shown(
                entry(
                    listOf(
                        ContentBlock.Heading(2, RichText("Chapter")),
                        ContentBlock.Paragraph(RichText("Bold text", listOf(RichText.Span(0, 4, RichText.Style.Bold)))),
                        ContentBlock.ListItem(RichText("first"), depth = 0, number = null),
                        ContentBlock.ListItem(RichText("second"), depth = 1, number = 2),
                        ContentBlock.Quote(listOf(paragraph("quoted"))),
                        ContentBlock.Rule,
                    ),
                ),
            ),
        )
        compose.onNodeWithText("Chapter").assertIsDisplayed()
        compose.onNodeWithText("Bold text").assertIsDisplayed()
        compose.onNodeWithText("•").assertIsDisplayed()
        compose.onNodeWithText("first").assertIsDisplayed()
        compose.onNodeWithText("2.").assertIsDisplayed()
        compose.onNodeWithText("second").assertIsDisplayed()
        compose.onNodeWithText("quoted").assertIsDisplayed()
        compose.onNodeWithTag(EntryTags.CONTENT).performScrollToNode(androidx.compose.ui.test.hasTestTag(EntryTags.RULE))
        compose.onNodeWithTag(EntryTags.RULE).assertExists()
    }

    @Test
    fun `a tapped link opens in the browser (Tap on link)`() {
        val link = RichText("read more", listOf(RichText.Span(5, 9, RichText.Style.Link("https://example.org/more"))))
        show(EntryViewState.Shown(entry(listOf(ContentBlock.Paragraph(link)))))
        compose.onNodeWithText("read more").performFirstLinkClick()
        assertEquals(listOf("https://example.org/more"), opened)
    }

    @Test
    fun `an attachment is a link that opens in the browser (Audio enclosure)`() {
        show(EntryViewState.Shown(entry(listOf(ContentBlock.AttachmentLink("https://example.org/42.mp3", "audio/mpeg")))))
        compose.onNodeWithText(context.getString(R.string.entry_attachment, "audio/mpeg")).performClick()
        assertEquals(listOf("https://example.org/42.mp3"), opened)
    }

    @Test
    fun `an attachment of unknown type is a link too`() {
        show(EntryViewState.Shown(entry(listOf(ContentBlock.AttachmentLink("https://example.org/file", null)))))
        text(R.string.entry_attachment_unknown).performClick()
        assertEquals(listOf("https://example.org/file"), opened)
    }

    @Test
    fun `a loaded image is shown in place (Image loads)`() {
        show(EntryViewState.Shown(entry(listOf(ContentBlock.Image("https://example.org/comic.png", "The comic", null), paragraph("after")))))
        compose.waitUntil { compose.onAllNodes(androidx.compose.ui.test.hasContentDescription("The comic")).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithContentDescription("The comic").assertIsDisplayed()
        compose.onNodeWithTag(EntryTags.IMAGE_FAILED).assertDoesNotExist()
    }

    @Test
    fun `while an image loads a placeholder is shown`() {
        show(EntryViewState.Shown(entry(listOf(ContentBlock.Image("https://example.org/slow.png", null, null)))))
        compose.onNodeWithTag(EntryTags.IMAGE_LOADING).assertExists()
    }

    @Test
    fun `an image that cannot be loaded shows the failure indicator and the rest stays readable (Image fails to load)`() {
        show(EntryViewState.Shown(entry(listOf(ContentBlock.Image("https://example.org/fail.png", null, null), paragraph("after")))))
        compose.waitUntil { compose.onAllNodes(androidx.compose.ui.test.hasTestTag(EntryTags.IMAGE_FAILED)).fetchSemanticsNodes().isNotEmpty() }
        text(R.string.entry_image_failed).assertIsDisplayed()
        compose.onNodeWithText("after").assertIsDisplayed()
    }

    @Test
    fun `images kept in memory are dropped when the entry is left, so reopening loads them again (Reopening an entry)`() {
        val loader = testImageLoader(context)
        loader.memoryCache!![MemoryCache.Key("https://example.org/comic.png")] =
            MemoryCache.Value(android.graphics.Bitmap.createBitmap(4, 4, android.graphics.Bitmap.Config.ARGB_8888).asImage())
        var shown by mutableStateOf(true)
        compose.setContent {
            if (shown) EntryScreen(EntryViewState.Shown(entry(emptyList())), imageLoader = loader, onBack = {}, onMissing = {})
        }
        assertEquals(1, loader.memoryCache!!.keys.size)

        shown = false
        compose.waitForIdle()

        assertEquals(0, loader.memoryCache!!.keys.size)
    }

    @Test
    fun `long content scrolls to its end (Long entry)`() {
        val blocks = (1..60).map { paragraph("Paragraph $it") }
        show(EntryViewState.Shown(entry(blocks)))
        compose.onNodeWithTag(EntryTags.CONTENT).performScrollToNode(hasText("Paragraph 60"))
        compose.onNodeWithText("Paragraph 60").assertIsDisplayed()
    }

    @Test
    fun `content keeps the reading margin on both sides`() {
        show(EntryViewState.Shown(entry(listOf(paragraph("Margins")))))
        compose.onNodeWithText("Margins").assertLeftPositionInRootIsEqualTo(ReadingPadding)
    }

    @Test
    fun `back leaves the entry`() {
        show(EntryViewState.Shown(entry(emptyList())))
        compose.onNodeWithContentDescription(context.getString(R.string.action_back)).performClick()
        assertEquals(listOf("back"), calls)
    }

    @Test
    fun `a missing entry is reported to the caller (Entry no longer available)`() {
        show(EntryViewState.Missing)
        compose.waitUntil { "missing" in calls }
    }

    @Test
    fun `while the entry is opened, progress is shown`() {
        show(EntryViewState.Loading)
        compose.onNodeWithTag(EntryTags.LOADING).assertExists()
    }
}
