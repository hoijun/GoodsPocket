package goods.pocket.app.presentation.component

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SafeWebLinkTest {
    @Test
    fun allowsOnlyWebLinksWithAHost() {
        assertEquals("https://example.com/item?q=1", safeWebLink(" https://example.com/item?q=1 "))
        assertEquals("HTTP://example.com", safeWebLink("HTTP://example.com"))
        for (link in listOf(
            null, "", "https://", "https:///path", "javascript:alert(1)",
            "file:///tmp/item", "intent://example.com", "example.com", "https://exa mple.com",
            "https://example.com\n/path", "https://user@example.com", "https://example.com\\other",
        )) {
            assertNull(safeWebLink(link), link)
        }
    }
}
