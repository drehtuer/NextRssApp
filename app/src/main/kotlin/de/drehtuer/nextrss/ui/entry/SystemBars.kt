package de.drehtuer.nextrss.ui.entry

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.Window
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat

/**
 * Shows the system bars while [visible], hides them otherwise, and shows them again when it leaves the composition, so
 * the bars are back when the entry view is left (design.md §8). The edge back gesture works while they are hidden.
 */
@Composable
internal fun SystemBarsEffect(visible: Boolean) {
    val view = LocalView.current
    val window = view.context.findWindow() ?: return
    DisposableEffect(window, visible) {
        val controller = WindowCompat.getInsetsController(window, view)
        SystemBars.apply(controller, visible)
        onDispose { SystemBars.apply(controller, visible = true) }
    }
}

/** What immersive mode asks of the window's [WindowInsetsControllerCompat]. */
internal object SystemBars {
    fun apply(controller: WindowInsetsControllerCompat, visible: Boolean) {
        // Not BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE: with it, Android gives the first edge swipe to the pager and only
        // shows the bars, so going back took two swipes.
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_DEFAULT
        if (visible) {
            controller.show(WindowInsetsCompat.Type.systemBars())
        } else {
            controller.hide(WindowInsetsCompat.Type.systemBars())
        }
    }
}

/** The window of the activity this context belongs to, or null outside an activity. */
internal tailrec fun Context.findWindow(): Window? = when (this) {
    is Activity -> window
    is ContextWrapper -> baseContext.findWindow()
    else -> null
}
