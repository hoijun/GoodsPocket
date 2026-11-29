package goods.pocket.app

import androidx.compose.runtime.Composable
import androidx.lifecycle.viewmodel.compose.viewModel
import goods.pocket.app.data.local.GoodsPocketStore
import goods.pocket.app.di.GoodsPocketAppModule
import goods.pocket.app.presentation.GoodsPocketApp
import goods.pocket.app.presentation.PresentationSessionViewModel
import goods.pocket.app.presentation.designsystem.GoodsPocketTheme
import org.koin.core.KoinApplication
import org.koin.dsl.koinApplication
import org.koin.ksp.generated.module

@Composable
fun App() {
    val owner = viewModel<PresentationSessionViewModel> {
        val graph = koinApplication {
            modules(GoodsPocketAppModule().module)
        }
        createPresentationSessionOwner(graph)
    }
    GoodsPocketTheme {
        GoodsPocketApp(owner.session)
    }
}

internal fun createPresentationSessionOwner(graph: KoinApplication): PresentationSessionViewModel {
    val store = try {
        graph.koin.get<GoodsPocketStore>()
    } catch (error: Exception) {
        graph.close()
        throw error
    }
    val closeResources = { store.close().invokeOnCompletion { graph.close() } }
    return try {
        PresentationSessionViewModel(graph.koin.get()) { closeResources() }
    } catch (error: Exception) {
        closeResources()
        throw error
    }
}
