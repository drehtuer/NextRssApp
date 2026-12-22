package de.drehtuer.nextrss.ui.settings

import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import de.drehtuer.nextrss.BuildConfig
import de.drehtuer.nextrss.R
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** app-settings spec. */
@RunWith(RobolectricTestRunner::class)
class SettingsScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val calls = mutableListOf<String>()
    private val opened = mutableListOf<String>()

    private fun show(
        dialog: LogoutDialog? = null,
        serverUrl: String? = "https://cloud.example.org",
        loginName: String? = "reader",
    ) = compose.setContent {
        CompositionLocalProvider(
            LocalUriHandler provides object : UriHandler {
                override fun openUri(uri: String) {
                    opened += uri
                }
            },
        ) {
            SettingsScreen(
                state = SettingsState(
                    serverUrl,
                    loginName,
                    versionName = "0.1.0",
                    versionCode = 1,
                    dialog = dialog,
                ),
                onLogout = { calls += "logout" },
                onConfirmLogout = { calls += "confirm" },
                onConfirmOfflineLogout = { calls += "confirm offline" },
                onDismissDialog = { calls += "dismiss" },
                onLicenses = { calls += "licenses" },
                onBack = { calls += "back" },
            )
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
