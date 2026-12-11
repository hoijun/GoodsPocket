package goods.pocket.app.data.local

class TutorialLocalDataSource(private val store: GoodsPocketStore) {
    suspend fun getIntroSeen(): Long? = store.read {
        it.goodsPocketDatabaseQueries.selectIntroSeen().executeAsOneOrNull()
    }

    suspend fun markIntroSeen(): Unit = store.write {
        it.goodsPocketDatabaseQueries.markIntroSeen()
    }
}
