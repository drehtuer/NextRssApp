package de.drehtuer.nextrss

import android.app.Application
import androidx.work.Configuration
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import de.drehtuer.nextrss.sync.NextRssWorkerFactory
import de.drehtuer.nextrss.ui.entry.EntryImages
import de.drehtuer.nextrss.widget.WidgetUpdates
import kotlinx.coroutines.launch

/** Creates the [AppContainer], configures WorkManager to build its workers from it and provides the image loader. */
open class NextRssApplication :
    Application(),
    Configuration.Provider,
    SingletonImageLoader.Factory {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = createContainer()
        container.scope.launch { container.loadAccount() }
        container.scope.launch { WidgetUpdates.run(this@NextRssApplication, container.allWidgets) }
    }

    /** Tests replace the real Keystore, network and database. */
    protected open fun createContainer(): AppContainer = AppContainer.create(this)

    /** The image loader of the entry view: live loading over the container's HTTPS-only client (design.md §9). */
    override fun newImageLoader(context: PlatformContext): ImageLoader =
        EntryImages.newImageLoader(context) { container.imageHttpClient() }

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().setWorkerFactory(NextRssWorkerFactory { container }).build()
}

/** The container of the app [this] context belongs to. */
val android.content.Context.container: AppContainer get() = (applicationContext as NextRssApplication).container
