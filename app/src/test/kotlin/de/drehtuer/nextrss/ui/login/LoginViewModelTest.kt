package de.drehtuer.nextrss.ui.login

import androidx.lifecycle.SavedStateHandle
import androidx.work.WorkManager
import de.drehtuer.nextrss.TestApplication
import de.drehtuer.nextrss.domain.account.AccountState
import de.drehtuer.nextrss.domain.login.FakeLoginFlowService
import de.drehtuer.nextrss.domain.login.LoginEvent
import de.drehtuer.nextrss.domain.login.LoginState
import de.drehtuer.nextrss.domain.login.PollResult
import de.drehtuer.nextrss.sync.SyncController
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class LoginViewModelTest {
    private val app = TestApplication.current
    private val saved = SavedStateHandle()

    @Before
    fun mainDispatcher() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun resetMainDispatcher() = Dispatchers.resetMain()

    private fun viewModel(serverUrl: String? = null) = LoginViewModel(app.container, saved, serverUrl)

    @Test
    fun `a new login starts with an empty URL, or the server of the account to reconnect`() {
        assertEquals(LoginState.EnteringUrl(""), viewModel().state.value)
        val reconnect = LoginViewModel(app.container, SavedStateHandle(), "https://cloud.example.org")
        // The field shows the address after its fixed https:// prefix ("Fixed HTTPS prefix").
        assertEquals(LoginState.EnteringUrl("cloud.example.org"), reconnect.state.value)
    }

    @Test
    fun `starting the login opens the login page in the browser (Login page opens in browser)`() = runBlocking {
        val vm = viewModel()
        vm.dispatch(LoginEvent.UrlChanged("cloud.example.org"))
        vm.dispatch(LoginEvent.Submit)

        assertEquals(listOf("https://cloud.example.org"), app.loginService.initiated)
        assertIs<LoginState.WaitingForBrowser>(vm.state.value)
        assertEquals(FakeLoginFlowService.START.loginUrl, vm.browserRequests.first())
    }

    @Test
    fun `nothing is polled until the app is back in front, then the login completes (Login completed in browser)`() {
        val vm = viewModel()
        vm.dispatch(LoginEvent.UrlChanged("cloud.example.org"))
        vm.dispatch(LoginEvent.Submit)
        assertEquals(emptyList(), app.loginService.polled)

        app.loginService.pollResults.addLast(PollResult.Granted(TestApplication.CREDENTIALS))
        vm.dispatch(LoginEvent.Resumed)

        assertEquals(LoginState.LoggedIn(TestApplication.CREDENTIALS), vm.state.value)
        de.drehtuer.nextrss.awaitValue(app.container.account.state) {
            it == AccountState.LoggedIn(TestApplication.CREDENTIALS)
        }
        de.drehtuer.nextrss.awaitTrue {
            WorkManager.getInstance(app).getWorkInfosForUniqueWork(SyncController.SYNC).get().isNotEmpty()
        }
    }

    @Test
    fun `the login continues after the process was restarted while the browser was open`() {
        val first = viewModel()
        first.dispatch(LoginEvent.UrlChanged("cloud.example.org"))
        first.dispatch(LoginEvent.Submit)

        val restored = viewModel()

        assertIs<LoginState.WaitingForBrowser>(restored.state.value)
        restored.dispatch(LoginEvent.Resumed)
        assertEquals(listOf(FakeLoginFlowService.START), app.loginService.polled)
    }
}
