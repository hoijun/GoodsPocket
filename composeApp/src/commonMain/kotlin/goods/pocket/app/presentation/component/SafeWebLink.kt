package goods.pocket.app.presentation.component

/** Only web URLs with an explicit host may be handed to a platform URI handler. */
internal fun safeWebLink(value: String?): String? {
    val link = value?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    if (link.any { it.isWhitespace() || it.code < 32 || it == '\\' }) return null
    val schemeEnd = link.indexOf("://")
    if (schemeEnd < 0 || link.take(schemeEnd).lowercase() !in listOf("http", "https")) {
        return null
    }
    val authority = link.drop(schemeEnd + 3).takeWhile { it !in "/?#" }
    if (!WebAuthority.matches(authority)) return null
    return link
}

private val WebAuthority = Regex(
    "(?:[A-Za-z0-9](?:[A-Za-z0-9.-]*[A-Za-z0-9])?|\\[[0-9A-Fa-f:]+\\])(?::[0-9]{1,5})?",
)
