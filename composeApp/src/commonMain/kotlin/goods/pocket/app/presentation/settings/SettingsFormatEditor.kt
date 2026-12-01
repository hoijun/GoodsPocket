package goods.pocket.app.presentation.settings

enum class SettingsFormat(val values: List<String>) {
    CURRENCY(listOf("KRW", "USD", "JPY", "EUR")),
    DATE(listOf("yyyy-MM-dd", "MM/dd/yyyy", "dd/MM/yyyy", "yyyy.MM.dd")),
}

data class SettingsFormatEditor(val format: SettingsFormat, val selectedValue: String)
