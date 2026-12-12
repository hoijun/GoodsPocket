package goods.pocket.app.restoration

import goods.pocket.app.data.restoration.UiCheckpointStore
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.test.runTest

class IosUiCheckpointStoreTest {
    @Test
    fun checkpointSurvivesStoreRecreationAndCanBeCleared() = runTest {
        val first = UiCheckpointStore()
        val previous = first.read()
        try {
            val checkpoint = UiCheckpointCodec.encode(mapOf("navigation" to listOf(listOf("My"))))
            first.write(checkpoint)
            assertEquals(checkpoint, UiCheckpointStore().read())
            first.clear()
            assertNull(UiCheckpointStore().read())
        } finally {
            if (previous == null) first.clear() else first.write(previous)
        }
    }
}
