package com.personalvault.app.app.navigation

import com.personalvault.app.domain.model.VaultModuleType

/**
 * Top-level navigation destinations. Never place secrets in route arguments.
 */
enum class VaultDestination(val route: String) {
    SETUP("setup"),
    RESTORE_ONBOARDING("restore_onboarding"),
    UNLOCK("unlock"),
    RECOVER("recover"),
    HOME("home"),
    PASSWORDS("passwords"),
    PASSWORD_DETAIL("password_detail/{entryId}"),
    PASSWORD_EDITOR("password_editor?entryId={entryId}"),
    LINKS("links"),
    FINANCE("finance"),
    NOTES("notes"),
    NOTE_EDITOR("note_editor?noteId={noteId}"),
    DOCUMENTS("documents"),
    CATEGORIES("categories/{moduleType}"),
    BACKUP_RESTORE("backup_restore"),
    SECURITY_SETTINGS("security_settings");

    companion object {
        fun passwordDetailRoute(entryId: String): String = "password_detail/$entryId"
        fun passwordEditorRoute(entryId: String? = null): String =
            if (entryId == null) "password_editor" else "password_editor?entryId=$entryId"
        fun noteEditorRoute(noteId: String? = null): String =
            if (noteId == null) "note_editor" else "note_editor?noteId=$noteId"
        fun categoriesRoute(moduleType: VaultModuleType): String = "categories/${moduleType.name}"
    }
}
