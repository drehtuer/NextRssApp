package de.drehtuer.nextrss.ui.theme

import androidx.compose.foundation.layout.Box
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import de.drehtuer.nextrss.domain.settings.UiTextSize
import de.drehtuer.nextrss.ui.LargestText
import de.drehtuer.nextrss.ui.assertFitsVertically
import de.drehtuer.nextrss.ui.textLayout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

/** The shared top bar grows with its title (app-settings "Text fits at every size"). */
@OptIn(ExperimentalMaterial3Api::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TopBarTest {
    @get:Rule
    val compose = createComposeRule()

    private var height: Dp = Dp.Unspecified

    @Composable
    private fun Bar(title: String) {
        height = topBarHeight()
        Box(Modifier.testTag(BAR)) { NextRssTopBar(title, TopAppBarDefaults.pinnedScrollBehavior()) }
    }

    private fun bar() = compose.onNodeWithTag(BAR)

    @Test
    fun `at 100 percent the bar is 64 dp high`() {
        compose.setContent { NextRssTheme(UiTextSize.P100) { Bar("Settings") } }
        bar().assertHeightIsEqualTo(64.dp)
        assertEquals(64.dp, height)
    }

    @Test
    fun `the largest title fits into the bar, which is as high as it says (Largest text)`() {
        compose.setContent { LargestText { Bar("Settings") } }
        compose.onNodeWithText("Settings").assertFitsVertically(bar())
        assertTrue("$height", height > 64.dp)
        bar().assertHeightIsEqualTo(height)
    }

    @Test
    fun `a long title is shortened to one line`() {
        val title = "A feed whose name is much too long for one line of the top bar"
        compose.setContent { LargestText { Bar(title) } }
        val layout = compose.onNodeWithText(title).textLayout()
        assertEquals(1, layout.lineCount)
        assertTrue(layout.isLineEllipsized(0))
    }

    private companion object {
        const val BAR = "bar"
    }
}
