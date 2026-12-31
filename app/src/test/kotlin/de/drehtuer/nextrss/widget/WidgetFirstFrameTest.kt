package de.drehtuer.nextrss.widget

import android.content.Context
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.ExperimentalGlanceApi
import androidx.glance.appwidget.runComposition
import de.drehtuer.nextrss.LoadingAccountApplication
import de.drehtuer.nextrss.R
import de.drehtuer.nextrss.TestApplication
import de.drehtuer.nextrss.domain.account.AccountState
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** What a widget draws first when it is redrawn right after the app's process started. */
@RunWith(RobolectricTestRunner::class)
@Config(application = LoadingAccountApplication::class)
class WidgetFirstFrameTest {
    private val app = TestApplication.current as LoadingAccountApplication

    @Test
    fun `nothing is drawn before the account is read, then the list`() = runBlocking {
        app.credentialStore.stored = TestApplication.CREDENTIALS
        assertEquals(AccountState.Loading, app.container.account.state.value)

        assertEquals(app.getString(R.string.widget_all_feeds), firstFrame(app, app.accountGate).first())
    }

    @Test
    fun `nothing is drawn before the account is read, then the login hint without one (Logged out)`() = runBlocking {
        assertEquals(
            listOf(app.getString(R.string.app_name), app.getString(R.string.widget_logged_out)),
            firstFrame(app, app.accountGate),
        )
    }
}

/** The texts a widget draws first, when [gate] holds what it needs until it had the time to draw without it. */
internal suspend fun firstFrame(context: Context, gate: CompletableDeferred<Unit>): List<String> =
    firstFrameView(context, gate).texts()

/** The view a widget draws first, as [firstFrame]. */
@OptIn(ExperimentalGlanceApi::class)
internal suspend fun firstFrameView(context: Context, gate: CompletableDeferred<Unit>): View = coroutineScope {
    val frame = async(Dispatchers.Default) {
        NextRssWidget().runComposition(context, sizes = listOf(DpSize(300.dp, 300.dp))).first()
    }
    delay(1_000)
    gate.complete(Unit)
    withTimeout(10_000) { frame.await() }.apply(context, FrameLayout(context))
}

/** The texts of this view and the views in it. */
private fun View.texts(): List<String> = when (this) {
    is TextView -> listOf(text.toString())
    is ViewGroup -> (0 until childCount).flatMap { getChildAt(it).texts() }
    else -> emptyList()
}
