package de.drehtuer.nextrss.ui.settings

import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import de.drehtuer.nextrss.R
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** app-settings "License information". */
@RunWith(RobolectricTestRunner::class)
class LicensesScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val opened = mutableListOf<String>()
    private var back = 0

    private fun show() = compose.setContent {
        CompositionLocalProvider(
            LocalUriHandler provides object : UriHandler {
                override fun openUri(uri: String) {
                    opened += uri
                }
            },
        ) {
            LicensesScreen(gplText = Licenses.gplText(context), onBack = { back++ })
        }
    }

    @Test
    fun `the GPLv3 notice, the third-party licenses and the license text are shown (View licenses)`() {
        show()
        compose.onNodeWithText(context.getString(R.string.licenses_notice)).assertIsDisplayed()
        for (library in Licenses.THIRD_PARTY) {
            compose.onNodeWithTag(LicensesTags.LIST).performScrollToNode(hasText(library.name))
            compose.onNodeWithText(library.name).assertIsDisplayed()
        }
        compose.onNodeWithTag(LicensesTags.LIST).performScrollToNode(hasText("GNU GENERAL PUBLIC LICENSE", substring = true))
    }

    @Test
    fun `a third-party license opens its text in the browser`() {
        show()
        val first = Licenses.THIRD_PARTY.first()
        compose.onNodeWithText(first.name).performClick()
        assertEquals(listOf(first.licenseUrl), opened)
    }

    @Test
    fun `the license text is the repository's GPLv3`() {
        val text = Licenses.gplText(context)
        assertTrue(text.trimStart().startsWith("GNU GENERAL PUBLIC LICENSE"))
        assertTrue("Version 3, 29 June 2007" in text)
    }

    @Test
    fun `every third-party library names its license and where to read it`() {
        for (library in Licenses.THIRD_PARTY) {
            assertTrue(library.license.isNotBlank() && library.licenseUrl.startsWith("https://"), library.toString())
        }
    }

    @Test
    fun `back leaves the licenses`() {
        show()
        compose.onNodeWithContentDescription(context.getString(R.string.action_back)).performClick()
        assertEquals(1, back)
    }
}
