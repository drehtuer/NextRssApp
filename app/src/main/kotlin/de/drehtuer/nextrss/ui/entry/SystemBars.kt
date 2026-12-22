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
 * the bars are back when the entry view is left (design.md §8). Hidden bars come back for a moment on a swipe from the
 * edge, which keeps the edge back gesture working.
 */
@Composable
internal fun SystemBarsEffect(visible: Boolean) {
    val view = LocalView.current
    val window = view.context.window() ?: return
    DisposableEffect(window, visible) {
        val controller = WindowCompat.getInsetsController(window, view)
        SystemBars.apply(controller, visible)
        onDispose { SystemBars.apply(controller, visible = true) }
    }
}

/** What immersive mode asks of the window's [WindowInsetsControllerCompat]. */
internal object SystemBars {
    fun apply(controller: WindowInsetsControllerCompat, visible: Boolean) {
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (visible) {
            controller.show(WindowInsetsCompat.Type.systemBars())
        } else {
            controller.hide(WindowInsetsCompat.Type.systemBars())
        }
    }
}

private tailrec fun Context.window(): Window? = when (this) {
    is Activity -> window
    is ContextWrapper -> baseContext.window()
    else -> null
}
