package de.drehtuer.nextrss.domain.entry

import kotlin.test.assertFailsWith
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.DynamicTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestFactory

/** The fake runs the same contract as the Room implementation, so tests that use it test real behaviour. */
class FakeLocalStoreTest {
    @TestFactory
    fun `store contract`(): List<DynamicTest> = EntryStoreContract.cases.map { case ->
        DynamicTest.dynamicTest(case.name) {
            runTest {
                val store = FakeLocalStore()
                case.check(LocalStores(store, store, store))
            }
        }
    }

    @Test
    fun `an item of a feed that is not stored is refused, like the foreign key in Room`() = runTest {
        assertFailsWith<IllegalArgumentException> {
            FakeLocalStore().apply(SyncPlan(itemsToUpsert = listOf(TestData.item(10, feedId = 1))))
        }
    }
}
