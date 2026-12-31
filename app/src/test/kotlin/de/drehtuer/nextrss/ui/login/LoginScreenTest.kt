package de.drehtuer.nextrss.ui.login

import android.content.Context
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import de.drehtuer.nextrss.R
import de.drehtuer.nextrss.domain.account.Credentials
import de.drehtuer.nextrss.domain.account.ServerUrl
import de.drehtuer.nextrss.domain.login.FakeLoginFlowService
import de.drehtuer.nextrss.domain.login.LoginError
import de.drehtuer.nextrss.domain.login.LoginEvent
import de.drehtuer.nextrss.domain.login.LoginState
import de.drehtuer.nextrss.domain.service.ServiceError
import de.drehtuer.nextrss.ui.LargestText
import de.drehtuer.nextrss.ui.assertFitsVertically
import de.drehtuer.nextrss.ui.theme.BannerTags
import java.time.Instant
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

/** The login screen in every state of the login state machine (nextcloud-auth spec). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LoginScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val events = mutableListOf<LoginEvent>()
    private val server = "https://cloud.example.org"
    private val start = FakeLoginFlowService.START

    private fun show(state: LoginState) = compose.setContent { LoginScreen(state, onEvent = { events += it }) }

    private fun text(id: Int) = compose.onNodeWithText(context.getString(id))

    @Test
    fun `the server URL is asked for, and connecting submits it (Server URL entry)`() {
        show(LoginState.EnteringUrl())
        compose.onNodeWithTag(LoginTags.URL_FIELD).performTextInput("cloud.example.org")
        text(R.string.login_connect).performClick()
        assertEquals(listOf(LoginEvent.UrlChanged("cloud.example.org"), LoginEvent.Submit), events)
    }

    @Test
    fun `the entered URL is shown`() {
        show(LoginState.EnteringUrl("cloud.example.org"))
        compose.onNodeWithText("cloud.example.org").assertIsDisplayed()
    }

    private fun prefix() = compose.onNodeWithText(context.getString(R.string.login_url_prefix), useUnmergedTree = true)

    @Test
    fun `the empty address field shows the fixed https prefix and the hint once it has focus (Fixed HTTPS prefix)`() {
        show(LoginState.EnteringUrl())
        compose.onNodeWithTag(LoginTags.URL_FIELD).performClick()
        prefix().assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.login_url_hint), useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    fun `a filled address field shows the fixed https prefix before the address (Fixed HTTPS prefix)`() {
        show(LoginState.EnteringUrl("cloud.example.org"))
        prefix().assertIsDisplayed()
    }

    @Test
    fun `plain HTTP is rejected with a message (Plain HTTP rejected)`() {
        show(LoginState.EnteringUrl("http://cloud.example.org", LoginError.Url(ServerUrl.Problem.NOT_HTTPS)))
        text(R.string.login_error_not_https).assertIsDisplayed()
    }

    @Test
    fun `an empty or malformed address is explained`() {
        show(LoginState.EnteringUrl("", LoginError.Url(ServerUrl.Problem.EMPTY)))
        text(R.string.login_error_empty).assertIsDisplayed()
    }

    @Test
    fun `a malformed address is explained`() {
        show(LoginState.EnteringUrl("https://a b", LoginError.Url(ServerUrl.Problem.MALFORMED)))
        text(R.string.login_error_malformed).assertIsDisplayed()
    }

    @Test
    fun `a server that is not Nextcloud is reported on the URL step (Server is not a Nextcloud instance)`() {
        show(LoginState.EnteringUrl(server, LoginError.NotNextcloud))
        text(R.string.login_error_not_nextcloud).assertIsDisplayed()
        compose.onNodeWithTag(LoginTags.URL_FIELD).assertIsDisplayed()
    }

    @Test
    fun `an unreachable server is reported (Certificate invalid)`() {
        show(LoginState.EnteringUrl(server, LoginError.Unreachable(ServiceError.Connectivity)))
        text(R.string.error_unreachable).assertIsDisplayed()
    }

    @Test
    fun `a server error while starting the login is reported`() {
        show(LoginState.EnteringUrl(server, LoginError.Unreachable(ServiceError.Server(500))))
        text(R.string.error_server).assertIsDisplayed()
    }

    @Test
    fun `while the login starts, progress is shown`() {
        show(LoginState.Initiating(server))
        text(R.string.login_connecting).assertIsDisplayed()
        compose.onNodeWithTag(LoginTags.PROGRESS).assertIsDisplayed()
    }

    @Test
    fun `while the browser is open, the user can check again, reopen the browser or start over`() {
        show(LoginState.WaitingForBrowser(server, start, Instant.EPOCH))
        text(R.string.login_waiting).assertIsDisplayed()
        text(R.string.login_check_again).performClick()
        text(R.string.login_reopen_browser).performClick()
        text(R.string.login_start_over).performClick()
        assertEquals(listOf(LoginEvent.CheckAgain, LoginEvent.ReopenBrowser, LoginEvent.StartOver), events)
    }

    private val buttons = listOf(R.string.login_check_again, R.string.login_reopen_browser, R.string.login_start_over)

    @Test
    fun `the buttons are 48 dp high at 100 percent`() {
        show(LoginState.WaitingForBrowser(server, start, Instant.EPOCH))
        buttons.forEach { text(it).assertHeightIsEqualTo(48.dp) }
    }

    @Test
    fun `the buttons grow with the largest text and can be reached (app-settings Largest text)`() {
        compose.setContent {
            LargestText { LoginScreen(LoginState.WaitingForBrowser(server, start, Instant.EPOCH), onEvent = {}) }
        }
        buttons.forEach {
            compose.onNodeWithText(context.getString(it), useUnmergedTree = true).assertFitsVertically(text(it))
            text(it).performScrollTo().assertIsDisplayed()
        }
    }

    @Test
    fun `returning without granting access says that login is not finished (Returned without completing login)`() {
        show(LoginState.WaitingForBrowser(server, start, Instant.EPOCH, notFinished = true))
        text(R.string.login_not_finished).assertIsDisplayed()
        text(R.string.login_check_again).assertIsDisplayed()
        text(R.string.login_reopen_browser).assertIsDisplayed()
    }

    @Test
    fun `a check that failed says why`() {
        show(
            LoginState.WaitingForBrowser(
                server,
                start,
                Instant.EPOCH,
                notFinished = true,
                error = ServiceError.Connectivity,
            ),
        )
        text(R.string.error_unreachable).assertIsDisplayed()
        compose.onNodeWithTag(BannerTags.INFO).assertIsDisplayed()
        compose.onNodeWithTag(BannerTags.OFFLINE).assertIsDisplayed()
    }

    @Test
    fun `a check the server answered with an error is shown in the error style`() {
        show(
            LoginState.WaitingForBrowser(
                server,
                start,
                Instant.EPOCH,
                notFinished = true,
                error = ServiceError.Server(500),
            ),
        )
        text(R.string.error_server).assertIsDisplayed()
        compose.onNodeWithTag(BannerTags.ERROR).assertIsDisplayed()
    }

    @Test
    fun `while the browser is open and nothing failed, no banner is shown`() {
        show(LoginState.WaitingForBrowser(server, start, Instant.EPOCH))
        compose.onNodeWithTag(BannerTags.INFO).assertDoesNotExist()
        compose.onNodeWithTag(BannerTags.OFFLINE).assertDoesNotExist()
        compose.onNodeWithTag(BannerTags.ERROR).assertDoesNotExist()
    }

    @Test
    fun `while the login is checked, progress is shown`() {
        show(LoginState.Polling(server, start, Instant.EPOCH))
        text(R.string.login_checking).assertIsDisplayed()
    }

    @Test
    fun `an expired login offers to start again (Login token expired)`() {
        show(LoginState.Expired(server))
        text(R.string.login_expired).assertIsDisplayed()
        text(R.string.login_start_again).performClick()
        assertEquals(listOf<LoginEvent>(LoginEvent.StartOver), events)
    }

    @Test
    fun `a completed login shows progress until the entry list opens`() {
        show(LoginState.LoggedIn(Credentials(server, "reader", "secret")))
        text(R.string.login_logged_in).assertIsDisplayed()
    }
}
