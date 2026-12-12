package goods.pocket.app.data.restoration

import android.content.Context
import android.content.SharedPreferences
import goods.pocket.app.data.androidDatabaseContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

internal actual class UiCheckpointStore actual constructor(
    private val dispatcher: CoroutineDispatcher,
) {
    private lateinit var preferences: SharedPreferences

    actual suspend fun read(): String? = withContext(dispatcher) {
        preferences =
            androidDatabaseContext.getSharedPreferences("ui-restoration", Context.MODE_PRIVATE)
        preferences.getString("checkpoint-v1", null)
    }

    actual fun write(value: String) {
        check(::preferences.isInitialized) { "Read the checkpoint before writing it" }
        preferences.edit().putString("checkpoint-v1", value).apply()
    }

    actual fun clear() {
        check(::preferences.isInitialized) { "Read the checkpoint before clearing it" }
        preferences.edit().remove("checkpoint-v1").apply()
    }
}
