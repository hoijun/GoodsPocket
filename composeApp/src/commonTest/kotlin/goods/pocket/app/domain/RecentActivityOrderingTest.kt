package goods.pocket.app.domain

import goods.pocket.app.domain.collection.CollectionEntry
import goods.pocket.app.domain.collection.CollectionEntryStatus
import goods.pocket.app.domain.dashboard.GetRecentActivitiesUseCase
import kotlin.test.Test
import kotlin.test.assertEquals

class RecentActivityOrderingTest {
    private val recentActivities = GetRecentActivitiesUseCase()

    @Test
    fun `recent activities order mixed timestamp precision by instant before limiting`() {
        val entries = listOf(
            entry("second", "2026-11-29T03:00:00Z"),
            entry("millisecond", "2026-11-29T03:00:00.100Z"),
            entry("microsecond", "2026-11-29T03:00:00.100001Z"),
            entry("nanosecond", "2026-11-29T03:00:00.100001001Z"),
        )

        val result = recentActivities(entries, limit = 3)

        assertEquals(listOf("nanosecond", "microsecond", "millisecond"), result.map { it.id })
        assertEquals(entries.last().updatedAt, result.first().happenedAt)
    }

    @Test
    fun `equal instants use ascending identity regardless of timestamp format or input order`() {
        val entries = listOf(
            entry("a", "2026-11-29T03:00:00.100Z"),
            entry("b", "2026-11-29T03:00:00.100000Z"),
            entry("c", "2026-11-29T04:00:00.100+01:00"),
        )

        for (input in listOf(entries, entries.reversed())) {
            assertEquals(listOf("a", "b"), recentActivities(input, limit = 2).map { it.id })
        }
    }

    private fun entry(id: String, timestamp: String): CollectionEntry = CollectionEntry(
        id = id,
        name = id,
        category = "goods",
        status = CollectionEntryStatus.OWNED,
        createdAt = timestamp,
        updatedAt = timestamp,
    )
}
