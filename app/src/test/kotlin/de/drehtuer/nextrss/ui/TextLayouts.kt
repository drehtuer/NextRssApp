package de.drehtuer.nextrss.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.height
import de.drehtuer.nextrss.domain.settings.UiTextSize
import de.drehtuer.nextrss.ui.theme.NextRssTheme
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue

/** The layout of this text node; take the node from the unmerged tree when it is inside a button. */
fun SemanticsNodeInteraction.textLayout(): TextLayoutResult {
    val results = mutableListOf<TextLayoutResult>()
    val getLayout = requireNotNull(fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action)
    check(getLayout(results))
    return results.first()
}

/** The font size this text is shown in, before the system's font size applies. */
fun SemanticsNodeInteraction.fontSize(): TextUnit = textLayout().layoutInput.style.fontSize

/** All lines of this text are shown in full height, inside [container] (app-settings "Text fits at every size"). */
fun SemanticsNodeInteraction.assertFitsVertically(container: SemanticsNodeInteraction) {
    val layout = textLayout()
    assertFalse("the lines are higher than the text's place", layout.didOverflowHeight)
    val text = getUnclippedBoundsInRoot()
    val outer = container.getUnclippedBoundsInRoot()
    assertTrue("text of ${text.height} in $outer", text.top >= outer.top && text.bottom <= outer.bottom)
}

/** The largest text there is: the app at 150 % on top of a system font size of 200 %. */
@Composable
fun LargestText(content: @Composable () -> Unit) {
    val density = LocalDensity.current.density
    CompositionLocalProvider(LocalDensity provides Density(density, fontScale = 2f)) {
        NextRssTheme(UiTextSize.P150, content = content)
    }
}
