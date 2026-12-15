package com.anilili.data.remote

import java.io.IOException

/**
 * Shared by the catalogue and source paths. A secondary attempt happens at most once,
 * never on cancellation or an access refusal. Failures from the secondary are propagated,
 * not mistaken for another primary failure. An empty result can opt into fallback.
 */
internal suspend fun <T> withHiyoriFallback(
    primary: suspend () -> T,
    isEmpty: (T) -> Boolean = { false },
    secondary: (suspend (IOException?) -> T)?,
): T {
    val result = try {
        primary()
    } catch (failure: IOException) {
        if (secondary == null || !hiyoriTemporaryFailure(failure)) throw failure
        return secondary(failure)
    }
    return if (secondary != null && isEmpty(result)) secondary(null) else result
}
