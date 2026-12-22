package de.drehtuer.nextrss.domain.settings

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/** A [SettingsStore] in memory; [settings] can be set directly to arrange a test. */
class FakeSettingsStore(initial: ReaderSettings = ReaderSettings()) : SettingsStore {
    override val settings = MutableStateFlow(initial)

    /** How often [update] was called. */
    var updates = 0
        private set

    override suspend fun update(transform: (ReaderSettings) -> ReaderSettings) {
        updates++
        settings.update(transform)
    }
}
