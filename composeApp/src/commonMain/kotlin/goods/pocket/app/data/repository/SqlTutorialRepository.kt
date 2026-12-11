package goods.pocket.app.data.repository

import goods.pocket.app.data.local.TutorialLocalDataSource
import goods.pocket.app.domain.tutorial.TutorialRepository

class SqlTutorialRepository(private val local: TutorialLocalDataSource) : TutorialRepository {
    override suspend fun hasSeenIntro(): Boolean = repositoryRead {
        local.getIntroSeen() == 1L
    }

    override suspend fun markIntroSeen(): Unit = repositoryWrite {
        local.markIntroSeen()
    }
}
