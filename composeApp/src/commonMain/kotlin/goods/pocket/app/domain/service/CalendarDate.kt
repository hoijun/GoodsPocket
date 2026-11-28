package goods.pocket.app.domain.service

import kotlinx.datetime.LocalDate

internal fun String.isIsoCalendarDate(): Boolean =
    length == 10 && LocalDate.Formats.ISO.parseOrNull(this)?.toString() == this
