package goods.pocket.app.domain.service

interface AppClock {
    fun currentDate(): String

    fun currentTimestamp(): String
}
