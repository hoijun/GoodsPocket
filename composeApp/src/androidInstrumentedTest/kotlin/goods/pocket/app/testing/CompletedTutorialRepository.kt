package goods.pocket.app.testing

import goods.pocket.app.domain.tutorial.TutorialRepository

/** Existing feature fixtures explicitly start after onboarding. */
object CompletedTutorialRepository : TutorialRepository {
    override suspend fun hasSeenIntro(): Boolean = true
    override suspend fun markIntroSeen() = Unit
}
