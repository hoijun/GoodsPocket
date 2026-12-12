package goods.pocket.app.restoration

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.LocalSaveableStateRegistry
import androidx.compose.runtime.saveable.SaveableStateRegistry
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import goods.pocket.app.data.restoration.UiCheckpointStore
import kotlinx.coroutines.CancellationException

private const val HOST_CHECKPOINT_KEY = "goods-pocket-ui-checkpoint-v1"

/**
 * Android saved-instance data takes precedence over the last background checkpoint. The same
 * versioned primitive checkpoint also restores a new iOS host after process termination.
 */
@Composable
internal fun ProvideAppRestoration(
    onFailure: (
        Exception,
    ) -> Unit = { println("UI restoration unavailable (${it::class.simpleName})") },
    content: @Composable () -> Unit,
) {
    val reportFailure by rememberUpdatedState(onFailure)
    val parent = LocalSaveableStateRegistry.current
    val hostCheckpoint =
        remember(parent) { parent?.consumeRestored(HOST_CHECKPOINT_KEY) as? String }
    val store = remember { UiCheckpointStore() }
    var loaded by remember(store) { mutableStateOf<LoadedCheckpoint?>(null) }
    LaunchedEffect(store) {
        val value = try {
            store.read()
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: Exception) {
            reportFailure(exception)
            null
        }
        loaded = LoadedCheckpoint(value)
    }
    val checkpoint = loaded ?: return
    val registry = remember(parent, store) {
        SaveableStateRegistry(
            restoredValues = UiCheckpointCodec.decode(hostCheckpoint)
                ?: UiCheckpointCodec.decode(checkpoint.value),
            // Preserve native widget Savers; only portable values enter the durable checkpoint.
            canBeSaved = { parent?.canBeSaved(it) != false || UiCheckpointCodec.supports(it) },
        )
    }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(parent, registry, lifecycle, store) {
        fun snapshot(): String? = try {
            UiCheckpointCodec.encodePortable(registry.performSave())
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: Exception) {
            reportFailure(exception)
            null
        }
        val registration = parent?.registerProvider(HOST_CHECKPOINT_KEY) { snapshot() }
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                snapshot()?.let { value ->
                    try {
                        store.write(value)
                    } catch (exception: CancellationException) {
                        throw exception
                    } catch (exception: Exception) {
                        reportFailure(exception)
                    }
                }
            }
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            registration?.unregister()
        }
    }
    CompositionLocalProvider(LocalSaveableStateRegistry provides registry, content = content)
}

private class LoadedCheckpoint(val value: String?)
