package goods.pocket.app.domain.tutorial

interface TutorialRepository {
    suspend fun hasSeenIntro(): Boolean
    suspend fun markIntroSeen()
}
