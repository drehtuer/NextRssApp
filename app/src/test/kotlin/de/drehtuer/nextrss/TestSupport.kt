package de.drehtuer.nextrss

import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout

/** Waits for the first value of [flow] that matches [predicate]; work and Room run on their own threads in these tests. */
fun <T> awaitValue(flow: Flow<T>, predicate: (T) -> Boolean): T = runBlocking { withTimeout(10.seconds) { flow.first(predicate) } }

/** Waits until [condition] holds. */
fun awaitTrue(condition: () -> Boolean) = runBlocking {
    withTimeout(10.seconds) {
        while (!condition()) kotlinx.coroutines.delay(10)
    }
}
