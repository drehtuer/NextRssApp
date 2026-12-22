package de.drehtuer.nextrss.widget

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.drehtuer.nextrss.AppContainer
import de.drehtuer.nextrss.domain.entry.EntryList
import de.drehtuer.nextrss.domain.entry.EntrySource
import de.drehtuer.nextrss.domain.entry.StateFilter
import de.drehtuer.nextrss.domain.widget.WidgetConfigState
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** What the configuration screen shows: the [choice] from :domain and the list [selected] now. */
data class WidgetConfigScreenState(val choice: WidgetConfigState.Choosing, val selected: EntryList)

/**
 * The configuration of the widget [appWidgetId] (home-widget "Choosing the widget's list"): starts with :domain's
 * preselection, stores the selection only on [done], and [redraw]s the widgets when the screen is gone, also after
 * cancelling, because a widget being placed is drawn only then.
 */
class WidgetConfigViewModel(
    private val container: AppContainer,
    private val appWidgetId: Int,
    private val redraw: suspend () -> Unit,
) : ViewModel() {
    /** What the user selected, or null while the preselection stands. */
    private val selection = MutableStateFlow<EntryList?>(null)
    private var saving: Job? = null

    /** Null until the account is read. */
    val state: StateFlow<WidgetConfigScreenState?> =
        combine(container.widgetConfigState(appWidgetId), selection) { choice, selected ->
            when (choice) {
                WidgetConfigState.Loading -> null
                is WidgetConfigState.Choosing -> WidgetConfigScreenState(choice, selected ?: choice.preselected)
            }
        }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    fun selectState(filter: StateFilter) = select { it.copy(state = filter) }

    fun selectSource(source: EntrySource) = select { it.copy(source = source) }

    private fun select(change: (EntryList) -> EntryList) {
        state.value?.let { selection.value = change(it.selected) }
    }

    /** Stores the selected list; the process scope finishes it after the screen is gone. */
    fun done() {
        val list = state.value?.selected ?: return
        saving = container.scope.launch { container.configureWidget(appWidgetId, list) }
    }

    override fun onCleared() {
        val stored = saving
        container.scope.launch {
            stored?.join()
            redraw()
        }
    }
}
