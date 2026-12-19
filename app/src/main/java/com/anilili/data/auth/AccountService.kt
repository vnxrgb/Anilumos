package com.anilili.data.auth

/** Both accounts can be linked; the preferred linked service supplies library reads. */
enum class AccountService(val label: String) {
    ANILIST("AniList"),
    MAL("MyAnimeList"),
    ;

    internal fun syncSession(): String? = when (this) {
        ANILIST -> AuthManager.syncSession()
        MAL -> MalAuthManager.syncSession()
    }

    companion object {
        val linked: List<AccountService>
            get() = buildList {
                if (AuthManager.isLoggedIn) add(ANILIST)
                if (MalAuthManager.isLoggedIn) add(MAL)
            }
        val active: AccountService? get() = linked.firstOrNull()
        // Primary read source; mutation ownership stays stable and list edits still sync to both.
        val libraryView: AccountService? get() = selectLibraryView(linked, com.anilili.data.settings.SettingsStore.libraryViewService.value)
        internal fun selectLibraryView(connected: List<AccountService>, preference: String): AccountService? =
            connected.firstOrNull { it.name == preference } ?: connected.firstOrNull()
    }
}
