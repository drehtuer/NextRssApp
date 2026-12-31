package de.drehtuer.nextrss.ui.entry

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.sp
import androidx.test.core.app.ApplicationProvider
import de.drehtuer.nextrss.R
import de.drehtuer.nextrss.domain.content.ContentBlock
import de.drehtuer.nextrss.domain.content.RichText
import de.drehtuer.nextrss.domain.entry.Entry
import de.drehtuer.nextrss.domain.entry.ImmersiveState
import de.drehtuer.nextrss.domain.entry.OpenedEntry
import de.drehtuer.nextrss.domain.entry.PagerSnapshot
import de.drehtuer.nextrss.domain.entry.TestData.item
import de.drehtuer.nextrss.domain.settings.UiTextSize
import de.drehtuer.nextrss.ui.LargestText
import de.drehtuer.nextrss.ui.fontSize
import de.drehtuer.nextrss.ui.theme.NextRssTheme
import de.drehtuer.nextrss.ui.theme.topBarHeight
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

/** app-settings "App text size" in the entry view: the article keeps its size, the bar and the menu follow. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class EntryTextSizeTest {
    @get:Rule
    val compose = createComposeRule()

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val attachment = context.getString(R.string.entry_attachment, "audio/mpeg")
    private val entry = EntryViewState.Shown(
        OpenedEntry(
            Entry(item(10, 1, title = "Episode 42", author = "Jane Doe"), "Example Comic"),
            listOf(
                ContentBlock.Heading(2, RichText("Chapter")),
                ContentBlock.Paragraph(RichText("Plain text")),
                ContentBlock.AttachmentLink("https://example.org/a.mp3", "audio/mpeg"),
            ),
        ),
    )

    @androidx.compose.runtime.Composable
    private fun Screen(immersive: ImmersiveState = ImmersiveState.OFF) = EntryScreen(
        pages = PagerSnapshot(listOf(10), 0),
        pageState = { entry },
        imageLoader = testImageLoader(context),
        actions = object : EntryViewActions {},
        immersive = immersive,
    )

    /** The font size and the height of every text of the article. */
    private fun article(): Map<String, Pair<TextUnit, Dp>> =
        listOf("Example Comic", "Episode 42", "Jane Doe", "Chapter", "Plain text", attachment).associateWith {
            val node = compose.onNodeWithText(it, useUnmergedTree = true)
            node.fontSize() to node.getUnclippedBoundsInRoot().height
        }

    @Test
    fun `the article keeps its size and the menu is larger at 150 percent (Article text unchanged)`() {
        var size by mutableStateOf(UiTextSize.P100)
        compose.setContent { NextRssTheme(size) { Screen() } }
        val before = article()

        size = UiTextSize.P150
        compose.waitForIdle()

        assertEquals(before, article())
        compose.onNodeWithContentDescription(context.getString(R.string.entry_more_actions)).performClick()
        val share = compose.onNodeWithText(context.getString(R.string.entry_share), useUnmergedTree = true)
        assertEquals(21.sp, share.fontSize())
    }

    @Test
    fun `in immersive mode the largest bar shown after a tap covers no text (Largest text)`() {
        var height = 0.dp
        compose.setContent {
            LargestText {
                height = topBarHeight()
                Screen(ImmersiveState.SHOWN)
            }
        }
        val feed = compose.onNodeWithText("Example Comic").getUnclippedBoundsInRoot().top
        assertTrue("feed name at $feed lies under the top bar of $height", height > 64.dp && feed >= height)
    }
}
