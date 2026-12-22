package de.drehtuer.nextrss.widget

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import de.drehtuer.nextrss.TestApplication
import de.drehtuer.nextrss.awaitTrue
import de.drehtuer.nextrss.awaitValue
import de.drehtuer.nextrss.domain.account.AccountState
import de.drehtuer.nextrss.domain.entry.EntryList
import de.drehtuer.nextrss.domain.entry.EntrySource
import de.drehtuer.nextrss.domain.entry.StateFilter
import de.drehtuer.nextrss.domain.settings.ReaderSettings
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class WidgetConfigViewModelTest {
    private val app = TestApplication.current
    private val container = app.container
    private val redrawn = CompletableDeferred<ReaderSettings>()

    @Before
    fun mainDispatcher() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun resetMainDispatcher() = Dispatchers.resetMain()

    /** The activity's view model store; clearing it, as the activity's end does, reaches onCleared. */
    private val store = ViewModelStore()

    /** A model whose redraw records the settings it sees, to prove it comes after the stored list. */
    private fun model(appWidgetId: Int = 7): WidgetConfigViewModel {
        val factory = viewModelFactory {
            initializer {
                WidgetConfigViewModel(container, appWidgetId) { redrawn.complete(app.settings.settings.value) }
            }
        }
        return ViewModelProvider.create(store, factory)[WidgetConfigViewModel::class]
    }

    private fun clear() = store.clear()

    @Test
    fun `the selection starts at the preselection and changes state and source independently`() {
        awaitValue(container.account.state) { it != AccountState.Loading }
        val model = model()
        awaitTrue { model.state.value != null }
        assertEquals(EntryList.DEFAULT, model.state.value?.selected)

        model.selectState(StateFilter.STARRED)
        model.selectSource(EntrySource.All)

        awaitTrue { model.state.value?.selected == EntryList(StateFilter.STARRED) }
    }

    @Test
    fun `the widgets are redrawn after the chosen list is stored`() = runBlocking {
        awaitValue(container.account.state) { it != AccountState.Loading }
        val model = model()
        awaitTrue { model.state.value != null }
        model.selectState(StateFilter.STARRED)
        awaitTrue { model.state.value?.selected?.state == StateFilter.STARRED }

        model.done()
        clear()

        val seen = withTimeout(10_000) { redrawn.await() }
        assertEquals(EntryList(StateFilter.STARRED), seen.widgetList(7))
    }

    @Test
    fun `the widgets are redrawn after cancelling too, with nothing stored`() = runBlocking {
        model()
        clear()

        val seen = withTimeout(10_000) { redrawn.await() }
        assertEquals(ReaderSettings(), seen)
        assertEquals(0, app.settings.updates)
    }
}
