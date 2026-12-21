package goods.pocket.app.presentation.i18n

import platform.Foundation.NSUserDefaults

internal actual fun applyResourceLocale(languageCode: String): String {
    NSUserDefaults.standardUserDefaults.setObject(
        value = listOf(languageCode),
        forKey = "AppleLanguages",
    )

    return languageCode
}
