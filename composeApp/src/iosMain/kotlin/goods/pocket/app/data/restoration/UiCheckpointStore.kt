package goods.pocket.app.data.restoration

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import platform.Foundation.NSUserDefaults

internal actual class UiCheckpointStore actual constructor(
    private val dispatcher: CoroutineDispatcher,
) {
    private val defaults: NSUserDefaults get() = NSUserDefaults.standardUserDefaults

    actual suspend fun read(): String? = withContext(dispatcher) {
        defaults.stringForKey("goods-pocket-ui-checkpoint-v1")
    }

    actual fun write(value: String) {
        defaults.setObject(value, forKey = "goods-pocket-ui-checkpoint-v1")
    }

    actual fun clear() {
        defaults.removeObjectForKey("goods-pocket-ui-checkpoint-v1")
    }
}
