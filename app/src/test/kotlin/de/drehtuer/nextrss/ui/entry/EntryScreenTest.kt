package de.drehtuer.nextrss.ui.entry

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertLeftPositionInRootIsEqualTo
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performFirstLinkClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import coil3.asImage
import coil3.memory.MemoryCache
import de.drehtuer.nextrss.R
import de.drehtuer.nextrss.domain.content.ContentBlock
import de.drehtuer.nextrss.domain.content.RichText
import de.drehtuer.nextrss.domain.entry.Entry
import de.drehtuer.nextrss.domain.entry.OpenedEntry
import de.drehtuer.nextrss.domain.entry.PagerSnapshot
import de.drehtuer.nextrss.domain.entry.TestData.item
import de.drehtuer.nextrss.ui.theme.ReadingPadding
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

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

    private fun entry(blocks: List<ContentBlock>, author: String? = "Jane Doe", title: String? = "Episode 42") =
        OpenedEntry(
            Entry(item(10, 1, title = title, author = author, pubDate = 1_764_000_000), "Example Comic"),
            blocks,
        )

    private val actions = object : EntryViewActions {
        override fun onBack() {
            calls += "back"
        }

        override fun onMissing() {
            calls += "missing"
        }

        override fun onSettled(page: Int) {
            calls += "settled $page"
        }

        override fun onStar(itemId: Long, starred: Boolean) {
            calls += "star $itemId $starred"
        }

        override fun onMarkUnread(itemId: Long) {
            calls += "unread $itemId"
        }
    }

    /** The page states the pager asked for, in order. */
    private val requested = mutableListOf<Long>()

    private fun showPages(pages: PagerSnapshot?, states: Map<Long, EntryViewState>) = compose.setContent {
        CompositionLocalProvider(LocalUriHandler provides uriHandler) {
            EntryScreen(
                pages = pages,
                pageState = { itemId ->
                    SideEffect { requested += itemId }
                    states.getValue(itemId)
                },
                imageLoader = testImageLoader(context),
                actions = actions,
            )
        }
    }

    /** One entry on its own, as opened from a list that no longer contains it. */
    private fun show(state: EntryViewState) = showPages(PagerSnapshot(listOf(10), 0), mapOf(10L to state))

    private fun text(id: Int) = compose.onNodeWithText(context.getString(id))

    private fun paragraph(text: String) = ContentBlock.Paragraph(RichText(text))

    @Test
    fun `the header shows title, feed, date and author (Header with author)`() {
        show(EntryViewState.Shown(entry(emptyList())))
        compose.onNodeWithText("Episode 42").assertIsDisplayed()
        compose.onNodeWithText("Example Comic").assertIsDisplayed()
        compose.onNodeWithText(
            formatPublished(1_764_000_000, java.util.Locale.getDefault(), java.time.ZoneId.systemDefault()),
        ).assertIsDisplayed()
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
        compose.onNodeWithTag(
            EntryTags.CONTENT,
        ).performScrollToNode(androidx.compose.ui.test.hasTestTag(EntryTags.RULE))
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
        show(
            EntryViewState.Shown(
                entry(listOf(ContentBlock.AttachmentLink("https://example.org/42.mp3", "audio/mpeg"))),
            ),
        )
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
        show(
            EntryViewState.Shown(
                entry(
                    listOf(ContentBlock.Image("https://example.org/comic.png", "The comic", null), paragraph("after")),
                ),
            ),
        )
        compose.waitUntil {
            compose.onAllNodes(
                androidx.compose.ui.test.hasContentDescription("The comic"),
            ).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithContentDescription("The comic").assertIsDisplayed()
        compose.onNodeWithTag(EntryTags.IMAGE_FAILED).assertDoesNotExist()
    }

    @Test
    fun `while an image loads a placeholder is shown`() {
        show(EntryViewState.Shown(entry(listOf(ContentBlock.Image("https://example.org/slow.png", null, null)))))
        compose.onNodeWithTag(EntryTags.IMAGE_LOADING).assertExists()
    }

    @Test
    fun `an image that cannot be loaded shows the failure and the rest stays readable (Image fails to load)`() {
        show(
            EntryViewState.Shown(
                entry(listOf(ContentBlock.Image("https://example.org/fail.png", null, null), paragraph("after"))),
            ),
        )
        compose.waitUntil {
            compose.onAllNodes(
                androidx.compose.ui.test.hasTestTag(EntryTags.IMAGE_FAILED),
            ).fetchSemanticsNodes().isNotEmpty()
        }
        text(R.string.entry_image_failed).assertIsDisplayed()
        compose.onNodeWithText("after").assertIsDisplayed()
    }

    @Test
    fun `images in memory are dropped when the entry is left, so reopening loads them again (Reopening an entry)`() {
        val loader = testImageLoader(context)
        loader.memoryCache!![MemoryCache.Key("https://example.org/comic.png")] =
            MemoryCache.Value(
                android.graphics.Bitmap.createBitmap(4, 4, android.graphics.Bitmap.Config.ARGB_8888).asImage(),
            )
        var shown by mutableStateOf(true)
        compose.setContent {
            if (shown) {
                EntryScreen(
                    pages = PagerSnapshot(listOf(10), 0),
                    pageState = { EntryViewState.Shown(entry(emptyList())) },
                    imageLoader = loader,
                    actions = object : EntryViewActions {},
                )
            }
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
        assertEquals(listOf("back"), calls.filter { it == "back" })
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

    // Phase 2: the entry pager.

    private fun titled(id: Long, title: String) = EntryViewState.Shown(
        OpenedEntry(Entry(item(id, 1, title = title), "Example Comic"), emptyList()),
    )

    private val three = mapOf(1L to titled(1, "First"), 2L to titled(2, "Second"), 3L to titled(3, "Third"))

    private fun swipe(toNext: Boolean) {
        compose.onNodeWithTag(EntryTags.PAGER).performTouchInput { if (toNext) swipeLeft() else swipeRight() }
        compose.waitForIdle()
    }

    private fun settled() = calls.filter { it.startsWith("settled") }

    @Test
    fun `while the pages are taken, progress is shown`() {
        showPages(null, emptyMap())
        compose.onNodeWithTag(EntryTags.LOADING).assertExists()
        compose.onNodeWithTag(EntryTags.PAGER).assertDoesNotExist()
    }

    @Test
    fun `the view opens at the start page and reports it settled (Opening an unread entry)`() {
        showPages(PagerSnapshot(listOf(1, 2, 3), 1), three)
        compose.onNodeWithText("Second").assertIsDisplayed()
        compose.waitForIdle()
        assertEquals(listOf("settled 1"), settled())
    }

    @Test
    fun `no neighbour is composed beyond the visible page, so none is marked read`() {
        showPages(PagerSnapshot(listOf(1, 2, 3), 1), three)
        compose.waitForIdle()
        assertEquals(setOf(2L), requested.toSet())
        compose.onNodeWithText("First").assertDoesNotExist()
        compose.onNodeWithText("Third").assertDoesNotExist()
    }

    @Test
    fun `swiping shows the next entry and reports only that page (Swipe to the next entry)`() {
        showPages(PagerSnapshot(listOf(1, 2, 3), 1), three)
        swipe(toNext = true)
        compose.onNodeWithText("Third").assertIsDisplayed()
        assertEquals(listOf("settled 1", "settled 2"), settled())
    }

    @Test
    fun `swiping back shows the previous entry again (Entries read while swiping)`() {
        showPages(PagerSnapshot(listOf(1, 2, 3), 0), three)
        swipe(toNext = true)
        swipe(toNext = false)
        compose.onNodeWithText("First").assertIsDisplayed()
        assertEquals(listOf("settled 0", "settled 1", "settled 0"), settled())
    }

    @Test
    fun `at the last entry a swipe to the next keeps it shown (End of the list)`() {
        showPages(PagerSnapshot(listOf(1, 2, 3), 2), three)
        swipe(toNext = true)
        compose.onNodeWithText("Third").assertIsDisplayed()
        assertEquals(listOf("settled 2"), settled())
    }

    @Test
    fun `at the first entry a swipe to the previous keeps it shown`() {
        showPages(PagerSnapshot(listOf(1, 2, 3), 0), three)
        swipe(toNext = false)
        compose.onNodeWithText("First").assertIsDisplayed()
        assertEquals(listOf("settled 0"), settled())
    }

    @Test
    fun `an entry gone while swiping says so on its page and the view stays`() {
        showPages(PagerSnapshot(listOf(1, 2), 0), mapOf(1L to titled(1, "First"), 2L to EntryViewState.Missing))
        swipe(toNext = true)
        text(R.string.entry_missing).assertIsDisplayed()
        assertEquals(emptyList<String>(), calls.filter { it == "missing" })
    }

    // Phase 2: the top bar's actions.

    private fun withItem(
        title: String? = "Episode 42",
        url: String? = "https://comic.example.org/episode-42",
        unread: Boolean = true,
        starred: Boolean = false,
    ) = EntryViewState.Shown(
        OpenedEntry(
            Entry(item(10, 1, title = title, url = url).copy(unread = unread, starred = starred), "Example Comic"),
            emptyList(),
        ),
    )

    private fun action(id: Int) = compose.onNodeWithContentDescription(context.getString(id))

    private fun openMenu() = action(R.string.entry_more_actions).performClick()

    @Test
    fun `an unstarred entry shows the star off and starring it is reported (Star an entry)`() {
        show(withItem())
        action(R.string.entry_star).assertIsOff().performClick()
        assertEquals(listOf("star 10 true"), calls.filter { it.startsWith("star") })
    }

    @Test
    fun `a starred entry shows the star on and unstarring it is reported (Unstar an entry)`() {
        show(withItem(starred = true))
        action(R.string.entry_star).assertIsOn().performClick()
        assertEquals(listOf("star 10 false"), calls.filter { it.startsWith("star") })
    }

    @Test
    fun `open in browser starts the browser with the entry's link (Open the entry's page)`() {
        show(withItem())
        action(R.string.entry_open_in_browser).performClick()
        val started = shadowOf(context as android.app.Application).nextStartedActivity
        assertEquals(Intent.ACTION_VIEW, started.action)
        assertEquals("https://comic.example.org/episode-42", started.dataString)
    }

    @Test
    fun `share opens the share sheet with title and link (Share an entry)`() {
        show(withItem())
        openMenu()
        text(R.string.entry_share).performClick()
        val chooser = shadowOf(context as android.app.Application).nextStartedActivity
        assertEquals(Intent.ACTION_CHOOSER, chooser.action)
        val send = chooser.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)!!
        assertEquals(Intent.ACTION_SEND, send.action)
        assertEquals("text/plain", send.type)
        assertEquals("Episode 42\nhttps://comic.example.org/episode-42", send.getStringExtra(Intent.EXTRA_TEXT))
        assertEquals("Episode 42", send.getStringExtra(Intent.EXTRA_TITLE))
    }

    @Test
    fun `without a link neither open in browser nor share is offered (Entry without a link)`() {
        show(withItem(url = null))
        action(R.string.entry_open_in_browser).assertDoesNotExist()
        action(R.string.entry_mark_unread).assertExists()
        openMenu()
        text(R.string.entry_share).assertDoesNotExist()
    }

    @Test
    fun `mark unread on a read entry is reported`() {
        show(withItem(unread = false))
        action(R.string.entry_mark_unread).assertIsEnabled().performClick()
        assertEquals(listOf("unread 10"), calls.filter { it.startsWith("unread") })
    }

    @Test
    fun `mark unread is disabled while the entry is unread`() {
        show(withItem(unread = true))
        action(R.string.entry_mark_unread).assertIsNotEnabled()
    }

    @Test
    fun `mark unread sits in the top bar right after the star, not in the overflow menu`() {
        show(withItem(unread = false))
        val star = action(R.string.entry_star).getBoundsInRoot()
        val markUnread = action(R.string.entry_mark_unread).getBoundsInRoot()
        assertEquals(star.top, markUnread.top)
        // The next action in the bar: no other button fits in between.
        assertTrue(markUnread.left >= star.right && markUnread.left - star.right < 16.dp)
        openMenu()
        compose.onNode(hasText(context.getString(R.string.entry_mark_unread)) and hasClickAction()).assertDoesNotExist()
    }

    @Test
    fun `no action is offered before the entry is shown`() {
        show(EntryViewState.Loading)
        action(R.string.entry_star).assertDoesNotExist()
        action(R.string.entry_more_actions).assertDoesNotExist()
        action(R.string.action_back).assertExists()
    }

    @Test
    fun `the actions apply to the entry of the current page`() {
        showPages(PagerSnapshot(listOf(1, 2, 3), 0), three)
        swipe(toNext = true)
        action(R.string.entry_star).performClick()
        assertEquals(listOf("star 2 true"), calls.filter { it.startsWith("star") })
    }

    @Test
    fun `the actions do nothing unless a caller overrides them`() {
        val none = object : EntryViewActions {}
        none.onBack()
        none.onMissing()
        none.onSettled(0)
        none.onStar(10, true)
        none.onMarkUnread(10)
        none.onImmersive(de.drehtuer.nextrss.domain.entry.ImmersiveEvent.TOGGLE)
    }
}
