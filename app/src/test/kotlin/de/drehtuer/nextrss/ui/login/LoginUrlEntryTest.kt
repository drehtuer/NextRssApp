package de.drehtuer.nextrss.ui.login

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import de.drehtuer.nextrss.R
import de.drehtuer.nextrss.domain.login.LoginEffect
import de.drehtuer.nextrss.domain.login.LoginState
import de.drehtuer.nextrss.domain.login.LoginStateMachine
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * The server address field with its fixed `https://` prefix, run by the real login state machine (nextcloud-auth
 * "Server URL entry"): what is typed or pasted, and which server the login starts with.
 */
@RunWith(RobolectricTestRunner::class)
class LoginUrlEntryTest {
    @get:Rule
    val compose = createComposeRule()

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val machine = LoginStateMachine { java.time.Instant.EPOCH }

    /** The servers the login was started with. */
    private val initiated = mutableListOf<String>()

    private fun show(initial: LoginState = LoginState.EnteringUrl()) {
        var state by mutableStateOf(initial)
        compose.setContent {
            LoginScreen(state) { event ->
                val transition = machine.transition(state, event)
                state = transition.state
                initiated += transition.effects.filterIsInstance<LoginEffect.Initiate>().map { it.serverUrl }
            }
        }
    }

    private fun field() = compose.onNodeWithTag(LoginTags.URL_FIELD)

    private fun connect() = compose.onNodeWithText(context.getString(R.string.login_connect)).performClick()

    @Test
    fun `entering only the host connects to it over HTTPS (Missing scheme)`() {
        show()
        field().performTextInput("cloud.example.org")
        connect()
        assertEquals(listOf("https://cloud.example.org"), initiated)
    }

    @Test
    fun `a pasted https URL is not prefixed twice (Pasted HTTPS URL)`() {
        show()
        field().performTextInput("https://cloud.example.org")
        field().assert(hasText("cloud.example.org"))
        connect()
        assertEquals(listOf("https://cloud.example.org"), initiated)
    }

    @Test
    fun `a pasted http URL is still rejected (Plain HTTP rejected)`() {
        show()
        field().performTextInput("http://cloud.example.org")
        connect()
        compose.onNodeWithText(context.getString(R.string.login_error_not_https)).assertIsDisplayed()
        assertEquals(emptyList<String>(), initiated)
    }

    @Test
    fun `reconnecting shows the server of the account after the prefix, and connects to it`() {
        show(LoginState.EnteringUrl.forServer("https://cloud.example.org"))
        field().assert(hasText("cloud.example.org"))
        connect()
        assertEquals(listOf("https://cloud.example.org"), initiated)
    }
}
