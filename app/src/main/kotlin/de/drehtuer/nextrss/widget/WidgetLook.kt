package de.drehtuer.nextrss.widget

import de.drehtuer.nextrss.domain.settings.ReaderSettings
import de.drehtuer.nextrss.domain.settings.UiTextSize

/**
 * How all widgets show their content: the [textSize], and whether the rows are [compact] (home-widget "Widget text
 * size", "Compact widget rows").
 */
data class WidgetLook(val textSize: UiTextSize = UiTextSize.P100, val compact: Boolean = false)

/** The stored look of the widgets. */
val ReaderSettings.widgetLook: WidgetLook get() = WidgetLook(widgetTextSize, compactWidget)
