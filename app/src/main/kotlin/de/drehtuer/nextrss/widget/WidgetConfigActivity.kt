package de.drehtuer.nextrss.widget

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.glance.appwidget.updateAll
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import de.drehtuer.nextrss.container
import de.drehtuer.nextrss.domain.entry.EntrySource
import de.drehtuer.nextrss.domain.entry.StateFilter
import de.drehtuer.nextrss.ui.theme.NextRssTheme

object WidgetConfigTags {
    const val LIST = "widget-config-list"

    fun state(filter: StateFilter) = "widget-config-state-$filter"

    fun source(source: EntrySource) = "widget-config-source-$source"
}

/**
 * The launcher opens this when a widget is placed and when the user reconfigures it (`android:configure` in
 * `widget_info.xml`, design.md §9). It always answers `RESULT_OK`: `RESULT_CANCELED` would make the launcher drop a
 * widget being placed, and cancelling stores nothing, so that widget shows all unread and a placed one keeps its list.
 */
class WidgetConfigActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val appWidgetId = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }
        setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId))
        val app = applicationContext
        setContent {
            NextRssTheme(container.settings) {
                val model = viewModel {
                    WidgetConfigViewModel(container, appWidgetId) { NextRssWidget().updateAll(app) }
                }
                val state by model.state.collectAsStateWithLifecycle()
                WidgetConfigScreen(
                    state,
                    onState = model::selectState,
                    onSource = model::selectSource,
                    onDone = {
                        model.done()
                        finish()
                    },
                    onCancel = ::finish,
                )
            }
        }
    }
}
