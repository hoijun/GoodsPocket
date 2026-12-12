package goods.pocket.app.data.restoration

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO

/** Small UI restoration checkpoints are separate from the application's business database. */
internal expect class UiCheckpointStore(dispatcher: CoroutineDispatcher = Dispatchers.IO) {
    suspend fun read(): String?

    /** Updates the native preferences cache and requests its asynchronous persistence. */
    fun write(value: String)

    fun clear()
}
