package goods.pocket.app.presentation.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import goods.pocket.app.presentation.designsystem.GoodsPocketVisualTokens
import goods.pocket.app.presentation.i18n.AppLanguage
import goods.pocket.app.presentation.i18n.tr
import goodspocket.composeapp.generated.resources.Res
import goodspocket.composeapp.generated.resources.action_back
import goodspocket.composeapp.generated.resources.action_reload
import goodspocket.composeapp.generated.resources.action_retry
import goodspocket.composeapp.generated.resources.nav_settings
import goodspocket.composeapp.generated.resources.settings_app
import goodspocket.composeapp.generated.resources.settings_currency
import goodspocket.composeapp.generated.resources.settings_date_format
import goodspocket.composeapp.generated.resources.settings_display_format
import goodspocket.composeapp.generated.resources.settings_language
import goodspocket.composeapp.generated.resources.settings_language_english
import goodspocket.composeapp.generated.resources.settings_language_korean
import goodspocket.composeapp.generated.resources.settings_load_failed
import goodspocket.composeapp.generated.resources.settings_loading
import goodspocket.composeapp.generated.resources.settings_quick_preferences
import goodspocket.composeapp.generated.resources.settings_save_failed
import goodspocket.composeapp.generated.resources.settings_saving

@Composable
fun SettingsScreen(
    state: SettingsUiState,
    appVersion: String?,
    onOpenLicenses: () -> Unit,
    onLanguageChange: (String) -> Unit,
    onBack: () -> Unit,
    onRetryLoad: () -> Unit,
    onRetrySave: () -> Unit,
    onEditFormat: (SettingsFormat) -> Unit = {},
    onReplayTutorial: () -> Unit = {},
) {
    val koreanCode = AppLanguage.KOREAN.code
    val englishCode = AppLanguage.ENGLISH.code

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(GoodsPocketVisualTokens.BACKGROUND)),
        contentPadding = PaddingValues(bottom = SettingsReferenceMetrics.BottomContentPadding),
    ) {
        item {
            SettingsPageHeader(
                title = tr(Res.string.nav_settings),
                backLabel = tr(Res.string.action_back),
                onBack = onBack,
            )
        }
        item {
            SettingsSectionHeader(
                title = tr(Res.string.settings_quick_preferences),
                topSpacing = SettingsReferenceMetrics.HeaderToFirstSectionSpacing,
            )
        }
        if (state.isLoading || state.hasLoadFailure) {
            item {
                SettingsFeedbackCard(
                    title = tr(
                        if (state.isLoading) {
                            Res.string.settings_loading
                        } else {
                            Res.string.settings_load_failed
                        },
                    ),
                    showProgress = state.isLoading,
                    retryLabel = tr(Res.string.action_reload),
                    onRetry = onRetryLoad,
                )
            }
        }
        if (state.hasLoaded) {
            if (state.command.isRunning || state.command.hasFailure) {
                item {
                    SettingsFeedbackCard(
                        title = tr(
                            if (state.command.isRunning) {
                                Res.string.settings_saving
                            } else {
                                Res.string.settings_save_failed
                            },
                        ),
                        showProgress = state.command.isRunning,
                        retryLabel = tr(Res.string.action_retry),
                        onRetry = onRetrySave,
                    )
                }
            }
            item {
                SettingsLanguageCard(
                    label = tr(Res.string.settings_language),
                    koreanLabel = tr(Res.string.settings_language_korean),
                    englishLabel = tr(Res.string.settings_language_english),
                    selectedLanguageCode = state.preferences.languageCode,
                    koreanCode = koreanCode,
                    englishCode = englishCode,
                    onLanguageChange = onLanguageChange,
                    isEnabled = state.canEdit,
                )
            }
            item {
                SettingsSectionHeader(
                    title = tr(Res.string.settings_display_format),
                    topSpacing = SettingsReferenceMetrics.LanguageCardToFormatTitleSpacing,
                )
            }
            item {
                SettingsFormatCard(
                    currency = tr(Res.string.settings_currency, state.preferences.currencyCode),
                    dateFormat = tr(Res.string.settings_date_format, state.preferences.dateFormat),
                    isEnabled = state.canEdit,
                    onCurrencyClick = { onEditFormat(SettingsFormat.CURRENCY) },
                    onDateFormatClick = { onEditFormat(SettingsFormat.DATE) },
                )
            }
        }
        item {
            SettingsSectionHeader(
                title = tr(Res.string.settings_app),
                topSpacing = SettingsReferenceMetrics.LanguageCardToFormatTitleSpacing,
            )
        }
        item {
            SettingsAppCard(
                appVersion = appVersion,
                onOpenLicenses = onOpenLicenses,
                isReplayEnabled = !state.command.isRunning,
                onReplayTutorial = onReplayTutorial,
            )
        }
    }
}
