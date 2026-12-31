package de.drehtuer.nextrss.ui.settings

import de.drehtuer.nextrss.BuildConfig
import de.drehtuer.nextrss.TestApplication
import de.drehtuer.nextrss.awaitTrue
import de.drehtuer.nextrss.awaitValue
import de.drehtuer.nextrss.domain.account.AccountState
import de.drehtuer.nextrss.domain.entry.SyncPlan
import de.drehtuer.nextrss.domain.entry.TestData.feed
import de.drehtuer.nextrss.domain.entry.TestData.item
import de.drehtuer.nextrss.domain.service.ServiceError
import de.drehtuer.nextrss.domain.settings.ReaderSettings
import de.drehtuer.nextrss.domain.settings.UiTextSize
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
                UiTextSize.P100,
                UiTextSize.P100,
            ),
            state,
        )
    }

    @Test
    fun `a changed text size is stored and shown, and the other one stays (Independent sizes)`() {
        val vm = SettingsViewModel(container)

        vm.changeAppTextSize(UiTextSize::larger)
        awaitTrue { app.settings.settings.value == ReaderSettings(appTextSize = UiTextSize.P115) }

        vm.changeWidgetTextSize(UiTextSize::smaller)
        val both = ReaderSettings(appTextSize = UiTextSize.P115, widgetTextSize = UiTextSize.P85)
        awaitTrue { app.settings.settings.value == both }
        awaitValue(vm.state) { it.appTextSize == UiTextSize.P115 && it.widgetTextSize == UiTextSize.P85 }
    }

    @Test
    fun `each row spacing is stored and shown (Independent switches)`() {
        val vm = SettingsViewModel(container)

        vm.setCompactWidget(true)
        awaitTrue { app.settings.settings.value == ReaderSettings(compactWidget = true) }
        vm.setCompactList(true)
        awaitValue(vm.state) { it.compactList && it.compactWidget }
        vm.setCompactWidget(false)

        awaitTrue { app.settings.settings.value == ReaderSettings(compactList = true) }
    }

    @Test
    fun `at a limit the stored text sizes stay (Limits)`() {
        val limits = ReaderSettings(appTextSize = UiTextSize.P150, widgetTextSize = UiTextSize.P85)
        app.settings.settings.value = limits
        val vm = SettingsViewModel(container)

        vm.changeAppTextSize(UiTextSize::larger)
        vm.changeWidgetTextSize(UiTextSize::smaller)

        awaitTrue { app.settings.updates == 2 }
        assertEquals(limits, app.settings.settings.value)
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
