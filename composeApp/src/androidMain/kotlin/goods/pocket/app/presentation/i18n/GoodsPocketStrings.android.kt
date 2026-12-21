package goods.pocket.app.presentation.i18n

import java.util.Locale

internal actual fun applyResourceLocale(languageCode: String): String {
    Locale.setDefault(Locale.forLanguageTag(languageCode))
    return languageCode
}
