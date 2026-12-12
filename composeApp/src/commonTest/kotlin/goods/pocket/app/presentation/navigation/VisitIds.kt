package goods.pocket.app.presentation.navigation

import goods.pocket.app.domain.service.IdGenerator

internal class VisitIds : IdGenerator {
    private var counter = 0
    override fun generate(prefix: String): String = "$prefix-${counter++}"
}
