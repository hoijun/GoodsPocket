package goods.pocket.app.domain.service

import kotlinx.datetime.LocalDate

internal fun String.isoCalendarDateOrNull(): LocalDate? {
    if (length != 10) return null
    return LocalDate.Formats.ISO.parseOrNull(this)?.takeIf { it.toString() == this }
}

internal fun String.isIsoCalendarDate(): Boolean = isoCalendarDateOrNull() != null
