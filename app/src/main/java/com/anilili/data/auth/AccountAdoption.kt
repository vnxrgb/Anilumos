package com.anilili.data.auth

import com.anilili.data.library.LibraryStore

/** Adding a second service never logs out or replaces the existing one. */
internal object AccountAdoption {
    fun adoptAniList(token: String) {
        AuthManager.setToken(token)
        // The remote-only snapshot belongs to the former primary account.
        LibraryStore.clearRemoteLibrary()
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
        if (AccountService.active == AccountService.MAL) {
            LibraryStore.clearRemoteLibrary()
            LibraryStore.syncSavedToRemote()
        }
        LibraryStore.refreshRemoteLibrary(force = true)
    }
}
