package goods.pocket.app.presentation.tutorial

data class TutorialUiState(
    val step: TutorialStep? = null,
    val shouldAutoStart: Boolean = false,
    val isLoading: Boolean = true,
    val hasLoadFailure: Boolean = false,
    val isSaving: Boolean = false,
    val hasSaveFailure: Boolean = false,
    val shouldReturnHome: Boolean = false,
) {
    val isActive: Boolean
        get() = step != null
}
