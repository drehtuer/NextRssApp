package de.drehtuer.nextrss.ui.settings

import de.drehtuer.nextrss.BuildConfig
import de.drehtuer.nextrss.TestApplication
import de.drehtuer.nextrss.awaitValue
import de.drehtuer.nextrss.domain.account.AccountState
import de.drehtuer.nextrss.domain.entry.SyncPlan
import de.drehtuer.nextrss.domain.entry.TestData.feed
import de.drehtuer.nextrss.domain.entry.TestData.item
import de.drehtuer.nextrss.domain.service.ServiceError
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class SettingsViewModelTest {
    private val app = TestApplication.current
    private val container = app.container

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        runBlocking { container.account.loggedIn(TestApplication.CREDENTIALS) }
    }

    @After
    fun resetMainDispatcher() = Dispatchers.resetMain()

    @Test
    fun `the account and the built version are shown`() {
        val state = awaitValue(SettingsViewModel(container).state) { it.serverUrl != null }
        assertEquals(
            SettingsState(
                TestApplication.CREDENTIALS.serverUrl,
                TestApplication.CREDENTIALS.loginName,
                BuildConfig.VERSION_NAME,
                BuildConfig.VERSION_CODE,
                null,
            ),
            state,
        )
    }

    @Test
    fun `logout is confirmed first, then revokes the password and deletes everything (User logs out while online)`() {
        val vm = SettingsViewModel(container)
        vm.logoutRequested()
        assertEquals(LogoutDialog.Confirm, vm.state.value.dialog)

        vm.logoutConfirmed()

        awaitValue(container.account.state) { it == AccountState.LoggedOut }
        assertEquals(listOf(TestApplication.CREDENTIALS), app.loginService.revoked)
        assertEquals(null, awaitValue(vm.state) { it.dialog == null }.dialog)
    }

    @Test
    fun `offline, logout warns and only logs out locally when confirmed again (User logs out while offline)`() =
        runBlocking {
            container.localStore.apply(SyncPlan(listOf(feed(1)), itemsToUpsert = listOf(item(10, 1))))
            container.markRead(10)
            app.server.failure = ServiceError.Connectivity
            val vm = SettingsViewModel(container)

            vm.logoutRequested()
            vm.logoutConfirmed()

            val offline = awaitValue(vm.state) { it.dialog is LogoutDialog.Offline }.dialog
            assertEquals(LogoutDialog.Offline(unsentChanges = 1, passwordStillValid = true), offline)
            assertEquals(AccountState.LoggedIn(TestApplication.CREDENTIALS), container.account.state.value)

            vm.offlineLogoutConfirmed()

            awaitValue(container.account.state) { it == AccountState.LoggedOut }
            assertEquals(emptyList<Any>(), app.loginService.revoked)
        }

    @Test
    fun `dismissing a dialog keeps the account`() {
        val vm = SettingsViewModel(container)
        vm.logoutRequested()
        vm.dialogDismissed()
        assertEquals(null, vm.state.value.dialog)
        assertEquals(AccountState.LoggedIn(TestApplication.CREDENTIALS), container.account.state.value)
    }
}
