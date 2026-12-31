package de.drehtuer.nextrss.ui.settings

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import de.drehtuer.nextrss.BuildConfig
import de.drehtuer.nextrss.R
import de.drehtuer.nextrss.domain.settings.UiTextSize
import de.drehtuer.nextrss.ui.LargestText
import de.drehtuer.nextrss.ui.assertFitsVertically
import de.drehtuer.nextrss.ui.fontSize
import de.drehtuer.nextrss.ui.textLayout
import de.drehtuer.nextrss.ui.theme.NextRssTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

/** app-settings spec. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SettingsScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val calls = mutableListOf<String>()
    private val opened = mutableListOf<String>()

    private var appSize by mutableStateOf(UiTextSize.P100)
    private var widgetSize by mutableStateOf(UiTextSize.P100)
    private var compactList by mutableStateOf(false)
    private var compactWidget by mutableStateOf(false)

    private fun show(
        dialog: LogoutDialog? = null,
        serverUrl: String? = "https://cloud.example.org",
        loginName: String? = "reader",
        theme: @Composable (@Composable () -> Unit) -> Unit = { content -> NextRssTheme(appSize, content = content) },
    ) = compose.setContent {
        CompositionLocalProvider(
            LocalUriHandler provides object : UriHandler {
                override fun openUri(uri: String) {
                    opened += uri
                }
            },
        ) {
            theme {
                SettingsScreen(
                    state = SettingsState(
                        serverUrl,
                        loginName,
                        versionName = "0.1.0",
                        versionCode = 1,
                        dialog = dialog,
                        appTextSize = appSize,
                        widgetTextSize = widgetSize,
                        compactList = compactList,
                        compactWidget = compactWidget,
                    ),
                    onAppTextSize = { step -> appSize = step(appSize) ?: appSize },
                    onWidgetTextSize = { step -> widgetSize = step(widgetSize) ?: widgetSize },
                    onCompactList = { compactList = it },
                    onCompactWidget = { compactWidget = it },
                    onLogout = { calls += "logout" },
                    onConfirmLogout = { calls += "confirm" },
                    onConfirmOfflineLogout = { calls += "confirm offline" },
                    onDismissDialog = { calls += "dismiss" },
                    onLicenses = { calls += "licenses" },
                    onBack = { calls += "back" },
                )
            }
        }
    }

    private fun text(id: Int) = compose.onNodeWithText(context.getString(id))

    @Test
    fun `the server URL and login name are shown (Account shown)`() {
        show()
        compose.onNodeWithText("https://cloud.example.org").assertIsDisplayed()
        compose.onNodeWithText("reader").assertIsDisplayed()
    }

    @Test
    fun `the logout row is 56 dp high at 100 percent`() {
        show()
        text(R.string.settings_logout).assertHeightIsEqualTo(56.dp)
    }

    @Test
    fun `the largest text fits into the rows, and every control can be reached (Largest text)`() {
        show(theme = { content -> LargestText(content) })
        listOf(
            R.string.settings_logout,
            R.string.settings_compact_list,
            R.string.settings_compact_widget,
            R.string.settings_licenses,
            R.string.settings_repository,
        ).forEach {
            val label = compose.onNodeWithText(context.getString(it), useUnmergedTree = true)
            label.assertFitsVertically(text(it))
            text(it).performScrollTo().assertIsDisplayed()
        }
        listOf(R.string.settings_text_size_app, R.string.settings_text_size_widget).forEach {
            text(it).performScrollTo().assertIsDisplayed().assertFitsVertically(text(it))
        }
        buttons.forEach { button(it).performScrollTo().assertIsDisplayed() }
    }

    @Test
    fun `the largest text of the logout dialogs can be read to its end by scrolling (Largest text)`() {
        show(
            LogoutDialog.Offline(unsentChanges = 3, passwordStillValid = true),
            theme = { content -> LargestText(content) },
        )
        val last = text(R.string.settings_logout_offline_password)
        assertFalse(last.textLayout().didOverflowHeight)
        last.performScrollTo().assertIsDisplayed()
        text(R.string.settings_logout_anyway).assertIsDisplayed()
    }

    private val buttons = listOf(
        R.string.settings_text_size_app_smaller,
        R.string.settings_text_size_app_larger,
        R.string.settings_text_size_widget_smaller,
        R.string.settings_text_size_widget_larger,
    )

    private fun button(description: Int) = compose.onNodeWithContentDescription(context.getString(description))

    private fun percent(value: Int) = context.getString(R.string.settings_text_size_percent, value)

    @Test
    fun `both sizes are shown, 100 percent at first (Sizes shown)`() {
        show()
        text(R.string.settings_text_size).performScrollTo().assertIsDisplayed()
        compose.onAllNodesWithText(percent(100)).assertCountEquals(2)
        buttons.forEach { button(it).performScrollTo().assertIsEnabled().assertHeightIsAtLeast(48.dp) }
    }

    @Test
    fun `the widget's size changes on its own (Independent sizes)`() {
        show()
        button(R.string.settings_text_size_widget_larger).performScrollTo().performClick()
        assertEquals(UiTextSize.P100 to UiTextSize.P115, appSize to widgetSize)
        compose.onNodeWithText(percent(100)).assertExists()
        compose.onNodeWithText(percent(115)).assertExists()
        button(R.string.settings_text_size_widget_smaller).performClick()
        assertEquals(UiTextSize.P100 to UiTextSize.P100, appSize to widgetSize)
    }

    @Test
    fun `a larger app size is announced and enlarges the screen at once (Next step, Larger app text)`() {
        show()
        button(R.string.settings_text_size_app_larger).performScrollTo().performClick()
        assertEquals(UiTextSize.P115 to UiTextSize.P100, appSize to widgetSize)
        compose.onNodeWithText(percent(115))
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite))
        assertEquals(16f * 1.15f, text(R.string.settings_text_size_app).fontSize().value, 0.01f)
        button(R.string.settings_text_size_app_smaller).performClick()
        assertEquals(16f, text(R.string.settings_text_size_app).fontSize().value, 0.01f)
    }

    @Test
    fun `at the largest and the smallest size the way further is disabled (Limits)`() {
        appSize = UiTextSize.P150
        widgetSize = UiTextSize.P85
        show()
        button(R.string.settings_text_size_app_larger).assertIsNotEnabled()
        button(R.string.settings_text_size_app_smaller).assertIsEnabled()
        button(R.string.settings_text_size_widget_larger).assertIsEnabled()
        button(R.string.settings_text_size_widget_smaller).assertIsNotEnabled()
    }

    @Test
    fun `both row spacing switches are off at first and change on their own (Independent switches)`() {
        show()
        text(R.string.settings_compact_list).performScrollTo().assertIsOff()
        text(R.string.settings_compact_widget).performScrollTo().assertIsOff().performClick().assertIsOn()
        assertEquals(false to true, compactList to compactWidget)
        text(R.string.settings_compact_list).performClick().assertIsOn()
        text(R.string.settings_compact_widget).performClick().assertIsOff()
        assertEquals(true to false, compactList to compactWidget)
    }

    @Test
    fun `selecting logout asks first (Logout needs confirmation)`() {
        show()
        text(R.string.settings_logout).performClick()
        assertEquals(listOf("logout"), calls)
    }

    @Test
    fun `the confirmation logs out or cancels`() {
        show(LogoutDialog.Confirm)
        text(R.string.settings_logout_confirm_message).assertIsDisplayed()
        compose.onNode(
            hasText(context.getString(R.string.settings_logout_confirm)) and hasAnyAncestor(isDialog()),
        ).performClick()
        text(R.string.action_cancel).performClick()
        assertEquals(listOf("confirm", "dismiss"), calls)
    }

    @Test
    fun `logging out offline warns about unsent changes and the password (User logs out while offline)`() {
        show(LogoutDialog.Offline(unsentChanges = 3, passwordStillValid = true))
        compose.onNodeWithText(
            context.resources.getQuantityString(R.plurals.settings_logout_offline_unsent, 3, 3),
            substring = true,
        ).assertIsDisplayed()
        text(R.string.settings_logout_offline_password).assertIsDisplayed()
        text(R.string.settings_logout_anyway).performClick()
        assertEquals(listOf("confirm offline"), calls)
    }

    @Test
    fun `without unsent changes or a valid password, the offline warning leaves them out`() {
        show(LogoutDialog.Offline(unsentChanges = 0, passwordStillValid = false))
        text(R.string.settings_logout_offline_password).assertDoesNotExist()
        text(R.string.settings_logout_offline).assertIsDisplayed()
    }

    @Test
    fun `while logging out progress is shown`() {
        show(LogoutDialog.Working)
        text(R.string.settings_logging_out).assertIsDisplayed()
    }

    @Test
    fun `the installed version is shown (Version shown)`() {
        show()
        compose.onNodeWithText(
            context.getString(R.string.settings_version_value, "0.1.0", 1),
        ).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `the repository link opens in the browser (Open repository)`() {
        show()
        text(R.string.settings_repository).performScrollTo().performClick()
        assertEquals(listOf(BuildConfig.REPOSITORY_URL), opened)
    }

    @Test
    fun `the license is stated and the licenses can be opened (View licenses)`() {
        show()
        text(R.string.settings_license_notice).performScrollTo().assertIsDisplayed()
        text(R.string.settings_licenses).performScrollTo().performClick()
        assertEquals(listOf("licenses"), calls)
    }

    @Test
    fun `back leaves settings`() {
        show()
        compose.onNodeWithContentDescription(context.getString(R.string.action_back)).performClick()
        assertEquals(listOf("back"), calls)
    }
}
