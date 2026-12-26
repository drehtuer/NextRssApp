package de.drehtuer.nextrss.ui.entry

import android.content.Context
import android.view.View
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertLeftPositionInRootIsEqualTo
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performFirstLinkClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.core.view.WindowInsetsControllerCompat
import androidx.test.core.app.ApplicationProvider
import de.drehtuer.nextrss.R
import de.drehtuer.nextrss.domain.content.ContentBlock
import de.drehtuer.nextrss.domain.content.RichText
import de.drehtuer.nextrss.domain.entry.Entry
import de.drehtuer.nextrss.domain.entry.ImmersiveEvent
import de.drehtuer.nextrss.domain.entry.ImmersiveState
import de.drehtuer.nextrss.domain.entry.OpenedEntry
import de.drehtuer.nextrss.domain.entry.PagerSnapshot
import de.drehtuer.nextrss.domain.entry.TestData.item
import de.drehtuer.nextrss.ui.theme.ReadingPadding
import de.drehtuer.nextrss.ui.theme.TopBarHeight
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** entry-view "Immersive reading mode" and design.md §8: the top bar, the taps and the window's system bars. */
@RunWith(RobolectricTestRunner::class)
class EntryImmersiveTest {
    @get:Rule
    val compose = createComposeRule()

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val events = mutableListOf<ImmersiveEvent>()
    private val opened = mutableListOf<String>()
    private lateinit var view: View

    private val actions = object : EntryViewActions {
        override fun onImmersive(event: ImmersiveEvent) {
            events += event
        }
    }

    private val link =
        RichText("read more", listOf(RichText.Span(5, 9, RichText.Style.Link("https://example.org/more"))))

    private val wholeLink =
        RichText("whole link", listOf(RichText.Span(0, 10, RichText.Style.Link("https://example.org/whole"))))

    private val blocks = listOf(
        ContentBlock.Paragraph(RichText("Plain text")),
        ContentBlock.Paragraph(link),
        ContentBlock.Paragraph(wholeLink),
        ContentBlock.Image("https://example.org/comic.png", "The comic", null),
    ) + (1..40).map { ContentBlock.Paragraph(RichText("Paragraph $it")) }

    private val entry = EntryViewState.Shown(
        OpenedEntry(Entry(item(10, 1, title = "Episode 42"), "Example Comic"), blocks),
    )

    private var state by mutableStateOf(ImmersiveState.OFF)
    private var shown by mutableStateOf(true)

    private fun show(immersive: ImmersiveState) {
        state = immersive
        compose.setContent {
            view = LocalView.current
            val handler = object : UriHandler {
                override fun openUri(uri: String) {
                    opened += uri
                }
            }
            CompositionLocalProvider(LocalUriHandler provides handler) {
                if (shown) {
                    EntryScreen(
                        pages = PagerSnapshot(listOf(10), 0),
                        pageState = { entry },
                        imageLoader = testImageLoader(context),
                        actions = actions,
                        immersive = state,
                    )
                }
            }
        }
        compose.waitForIdle()
    }

    /**
     * Whether the window asks for the system bars, as the platform's insets controller recorded the last show or hide.
     * Robolectric has no system bars to lay out, so the root insets cannot tell.
     */
    private fun barsVisible(): Boolean {
        val controller = (view.context as android.app.Activity).window.insetsController!!
        val requested = org.robolectric.util.ReflectionHelpers.callInstanceMethod<Int>(
            controller,
            "getRequestedVisibleTypes",
        )
        val bars = android.view.WindowInsets.Type.systemBars()
        return requested and bars == bars
    }

    private fun back() = compose.onNodeWithContentDescription(context.getString(R.string.action_back))

    private fun menuItem() = compose.onNode(hasText(context.getString(R.string.entry_immersive)) and hasClickAction())

    @Test
    fun `off, the top bar and the system bars are shown (Turn immersive mode off)`() {
        show(ImmersiveState.OFF)
        back().assertExists()
        assertTrue(barsVisible())
    }

    @Test
    fun `hidden, the top bar and the system bars are hidden (Turn immersive mode on)`() {
        show(ImmersiveState.HIDDEN)
        back().assertDoesNotExist()
        assertFalse(barsVisible())
    }

    @Test
    fun `the edge back gesture works at once while the system bars are hidden`() {
        show(ImmersiveState.HIDDEN)
        val controller = androidx.core.view.WindowCompat.getInsetsController(
            (view.context as android.app.Activity).window,
            view,
        )
        // With BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE the first edge swipe only shows the bars and turns the page.
        assertEquals(WindowInsetsControllerCompat.BEHAVIOR_DEFAULT, controller.systemBarsBehavior)
    }

    @Test
    fun `shown after a tap, the top bar and the system bars are back (Show the controls)`() {
        show(ImmersiveState.SHOWN)
        back().assertExists()
        assertTrue(barsVisible())
    }

    @Test
    fun `the system bars follow the state and are restored when the entry view is left`() {
        show(ImmersiveState.OFF)
        state = ImmersiveState.HIDDEN
        compose.waitForIdle()
        assertFalse(barsVisible())
        state = ImmersiveState.SHOWN
        compose.waitForIdle()
        assertTrue(barsVisible())
        state = ImmersiveState.HIDDEN
        compose.waitForIdle()
        assertFalse(barsVisible())

        shown = false
        compose.waitForIdle()

        assertTrue(barsVisible())
    }

    @Test
    fun `shown after a tap, the top bar leaves the feed and title clear and the content does not move`() {
        show(ImmersiveState.HIDDEN)
        val hidden = compose.onNodeWithText("Example Comic").getBoundsInRoot().top

        state = ImmersiveState.SHOWN
        compose.waitForIdle()

        val feed = compose.onNodeWithText("Example Comic").getBoundsInRoot().top
        assertEquals(hidden, feed)
        // Robolectric lays out no system bars, so the top bar ends at its own height.
        assertTrue("feed name at $feed lies under the top bar", feed >= TopBarHeight)
    }

    @Test
    fun `the side margins stay in immersive mode`() {
        show(ImmersiveState.HIDDEN)
        compose.onNodeWithText("Plain text").assertLeftPositionInRootIsEqualTo(ReadingPadding)
    }

    @Test
    fun `a tap on the content is reported`() {
        show(ImmersiveState.HIDDEN)
        compose.onNodeWithText("Plain text").performTouchInput { click() }
        compose.waitForIdle()
        assertEquals(listOf(ImmersiveEvent.TAP_CONTENT), events)
    }

    @Test
    fun `a tap on a link opens it without showing the controls`() {
        show(ImmersiveState.HIDDEN)
        compose.onNodeWithText("read more").performFirstLinkClick()
        compose.waitForIdle()
        assertEquals(listOf("https://example.org/more"), opened)
        assertEquals(emptyList<ImmersiveEvent>(), events)
    }

    @Test
    fun `a touch on a link opens it (entry-view links)`() {
        show(ImmersiveState.OFF)
        compose.onNodeWithText("whole link").performTouchInput { click() }
        compose.waitForIdle()
        assertEquals(listOf("https://example.org/whole"), opened)
    }

    @Test
    fun `a touch on a link opens it in immersive mode without showing the controls`() {
        show(ImmersiveState.HIDDEN)
        compose.onNodeWithText("whole link").performTouchInput { click() }
        compose.waitForIdle()
        assertEquals(listOf("https://example.org/whole"), opened)
        assertEquals(emptyList<ImmersiveEvent>(), events)
    }

    @Test
    fun `a tap on an image does not show the controls`() {
        show(ImmersiveState.HIDDEN)
        compose.waitUntil {
            compose.onAllNodes(
                androidx.compose.ui.test.hasContentDescription("The comic"),
            ).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithContentDescription("The comic").performTouchInput { click() }
        compose.waitForIdle()
        assertEquals(emptyList<ImmersiveEvent>(), events)
    }

    @Test
    fun `scrolling the content is reported`() {
        show(ImmersiveState.SHOWN)
        compose.onNodeWithTag(EntryTags.CONTENT).performTouchInput { swipeUp() }
        compose.waitForIdle()
        assertTrue(events.isNotEmpty())
        assertTrue(events.all { it == ImmersiveEvent.SCROLL })
    }

    @Test
    fun `the menu toggles immersive mode and shows it off`() {
        show(ImmersiveState.OFF)
        compose.onNodeWithContentDescription(context.getString(R.string.entry_more_actions)).performClick()
        menuItem().assertIsOff().performClick()
        assertEquals(listOf(ImmersiveEvent.TOGGLE), events)
    }

    @Test
    fun `the menu shows immersive mode on while the controls are shown`() {
        show(ImmersiveState.SHOWN)
        compose.onNodeWithContentDescription(context.getString(R.string.entry_more_actions)).performClick()
        menuItem().assertIsOn().performClick()
        assertEquals(listOf(ImmersiveEvent.TOGGLE), events)
    }

    @Test
    fun `the window is found through context wrappers, and there is none outside an activity`() {
        show(ImmersiveState.OFF)
        val activity = view.context as android.app.Activity
        assertTrue(android.content.ContextWrapper(activity).findWindow() === activity.window)
        assertEquals(null, context.findWindow())
    }
}
