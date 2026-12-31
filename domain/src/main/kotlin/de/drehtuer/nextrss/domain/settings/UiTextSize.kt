package de.drehtuer.nextrss.domain.settings

import kotlinx.serialization.Serializable

/**
 * The steps of the app's and the widget's text size (app-settings "Text size steps"), in [percent] of the designed
 * size. The size applies on top of the system's font size. The names are stored in the settings file.
 */
@Serializable
enum class UiTextSize(val percent: Int) {
    P85(85),
    P100(100),
    P115(115),
    P130(130),
    P150(150),
    ;

    /** What a designed text size is multiplied by. */
    val factor: Float = percent / 100f

    /** The next larger size, or null for the largest one. */
    fun larger(): UiTextSize? = entries.getOrNull(ordinal + 1)

    /** The next smaller size, or null for the smallest one. */
    fun smaller(): UiTextSize? = entries.getOrNull(ordinal - 1)
}
