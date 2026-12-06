package goods.pocket.app.data.repository

import goods.pocket.app.data.local.GoodsPocketStore
import goods.pocket.app.domain.tutorial.TutorialRepository

class SqlTutorialRepository(private val store: GoodsPocketStore) : TutorialRepository {
    override suspend fun hasSeenIntro(): Boolean = store.read {
        it.goodsPocketDatabaseQueries.selectIntroSeen().executeAsOneOrNull() == 1L
    }

    override suspend fun markIntroSeen(): Unit = store.write {
        it.goodsPocketDatabaseQueries.markIntroSeen()
    }
}
