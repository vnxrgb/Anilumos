package com.anilili.data.auth

import com.anilili.data.library.LibraryStore

/** Adding a second service never logs out or replaces the existing one. */
internal object AccountAdoption {
    fun adoptAniList(token: String) {
        val previous = AccountService.libraryView
        AuthManager.setToken(token)
        // The snapshot belongs to the former primary account, if the preference switched sources.
        if (previous != AccountService.libraryView) LibraryStore.clearRemoteLibrary()
        // Do not bulk-copy one online list into another when linking.
        if (AccountService.linked.size == 1) LibraryStore.syncSavedToRemote()
        LibraryStore.refreshRemoteLibrary(force = true)
    }

    suspend fun adoptMalCode(code: String) {
        MalAuthManager.exchangeCode(code)
        afterMalLogin()
    }

    suspend fun adoptMalCode(code: String, verifier: String) {
        MalAuthManager.exchangeCodeWithVerifier(code, verifier)
        afterMalLogin()
    }

    private fun afterMalLogin() {
        if (AccountService.linked.size == 1) {
            LibraryStore.clearRemoteLibrary()
            LibraryStore.syncSavedToRemote()
        }
        LibraryStore.refreshRemoteLibrary(force = true)
    }
}
