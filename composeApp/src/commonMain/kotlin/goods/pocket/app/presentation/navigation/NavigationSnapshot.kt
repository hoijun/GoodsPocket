package goods.pocket.app.presentation.navigation

/** Versioned string-only state can cross Android saved state and the iOS host boundary. */
internal fun ShellUiState.toNavigationSnapshot(): List<String> {
    val overlay = when {
        editor is ActiveEditor.CollectionEntryEditor -> "collection-editor"
        editor is ActiveEditor.EventEditor -> "event-editor"
        detail is ActiveDetail.CollectionEntryDetail -> "collection-detail"
        detail is ActiveDetail.EventDetail -> "event-detail"
        pendingDelete is PendingDelete.ItemDelete -> "collection-delete"
        pendingDelete is PendingDelete.PreorderCancel -> "reservation-cancel"
        pendingDelete is PendingDelete.EventDelete -> "event-delete"
        isQuickAddOpen -> "quick-add"
        isNotificationSettingsOpen -> "notification-settings"
        else -> "none"
    }
    val targetId = when {
        editor is ActiveEditor.CollectionEntryEditor -> editor.entryId
        editor is ActiveEditor.EventEditor -> editor.eventId
        detail is ActiveDetail.CollectionEntryDetail -> detail.entryId
        detail is ActiveDetail.EventDetail -> detail.eventId
        pendingDelete is PendingDelete.ItemDelete -> pendingDelete.itemId
        pendingDelete is PendingDelete.PreorderCancel -> pendingDelete.preorderId
        pendingDelete is PendingDelete.EventDelete -> pendingDelete.eventId
        else -> ""
    }
    return listOf(
        "2",
        destination.route,
        primaryDestination.route,
        overlay,
        targetId,
        if (quickAddTarget == QuickAddTarget.EVENT) "event" else "collection",
        when {
            tutorialEntryId == null || checkingTutorialHistory -> "closed"
            tutorialReplay -> "replay"
            else -> "eligibility"
        },
        (editorSaveKey ?: quickAddSaveKey).orEmpty(),
    )
}

internal fun List<String>.toShellUiState(): ShellUiState? {
    if (size != 8 || this[0] != "2") return null
    // A fresh tutorial owner starts at the first step; its old overlay cannot resume alone.
    if (this[6] in listOf("eligibility", "replay")) {
        return ShellUiState(tutorialEntryId = 0L, tutorialReplay = this[6] == "replay")
    }
    val primary = AppDestination.primaryDestinations.firstOrNull { it.route == this[2] }
        ?: AppDestination.Home
    val destination = (AppDestination.primaryDestinations + AppDestination.Settings)
        .firstOrNull { it.route == this[1] } ?: primary
    val targetId = this[4].takeIf(String::isNotBlank)
    val overlay = this[3]
    return ShellUiState(
        destination = destination,
        primaryDestination = if (destination == AppDestination.Settings) primary else destination,
        isQuickAddOpen = overlay == "quick-add",
        quickAddSaveKey = this[7].quickAddKey().takeIf { overlay == "quick-add" },
        editorSaveKey = this[7].takeIf { key ->
            key.startsWith("editor-") &&
                key.length in 8..128 &&
                targetId != null &&
                (overlay == "collection-editor" || overlay == "event-editor")
        },
        quickAddTarget = if (this[5] ==
            "event"
        ) {
            QuickAddTarget.EVENT
        } else {
            QuickAddTarget.COLLECTION_ENTRY
        },
        detail = when (overlay) {
            "collection-detail" -> targetId?.let { ActiveDetail.CollectionEntryDetail(it) }
            "event-detail" -> targetId?.let { ActiveDetail.EventDetail(it) }
            else -> null
        },
        editor = when (overlay) {
            "collection-editor" -> targetId?.let { ActiveEditor.CollectionEntryEditor(it) }
            "event-editor" -> targetId?.let { ActiveEditor.EventEditor(it) }
            else -> null
        },
        pendingDelete = when (overlay) {
            "collection-delete" -> targetId?.let { PendingDelete.ItemDelete(it) }
            "reservation-cancel" -> targetId?.let { PendingDelete.PreorderCancel(it) }
            "event-delete" -> targetId?.let { PendingDelete.EventDelete(it) }
            else -> null
        },
        isNotificationSettingsOpen = overlay == "notification-settings",
    )
}

private fun String.quickAddKey(): String? {
    val prefix = "quick-add-"
    if (!startsWith(prefix)) return null
    val number = removePrefix(prefix).toLongOrNull() ?: return null
    return takeIf { number in 0..1_000_000_000_000L && it == "$prefix$number" }
}
