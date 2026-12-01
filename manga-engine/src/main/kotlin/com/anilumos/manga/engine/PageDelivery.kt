package com.anilumos.manga.engine

import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import okhttp3.Request
import okhttp3.Response
import java.io.IOException

/** Bounded delivery through the same reviewed, isolated session as the parser.
 * Only bounded same-origin or explicitly configured CDN HTTPS redirects are accepted; access denials are not retried. */
internal class PageDelivery(private val scope: SourceScope, private val session: SourceSession, private val transform: okhttp3.Interceptor? = null) {
    suspend fun load(url: String): ByteArray = withContext(Dispatchers.IO) {
        for (attempt in 0..1) {
            try {
                return@withContext loadOnce(url)
            } catch (e: IOException) {
                if (attempt == 1 || !retryable(e)) throw e
                kotlinx.coroutines.delay(750L)
            }
        }
        error("Unreachable image retry state")
    }

    private suspend fun loadOnce(url: String): ByteArray = withContext(Dispatchers.IO) {
        var current = scope.requireImageUrl(url)
        val visited = mutableSetOf<HttpUrl>()
        repeat(4) { hop ->
            if (!visited.add(current)) throw ProviderCompatibilityException("IMAGE_REDIRECT_LOOP", ProbeStage.PAGE_DOWNLOAD.name)
            val request = Request.Builder().url(current).header("Accept", imageAccept(Build.VERSION.SDK_INT)).build()
            try {
                session.imageCall(request, transform).execute().use { response ->
                    if (response.code !in setOf(301, 302, 303, 307, 308)) return@withContext readImage(response)
                    if (hop == 3) throw ProviderCompatibilityException("IMAGE_REDIRECT_LIMIT", ProbeStage.PAGE_DOWNLOAD.name)
                    val next = redirectTarget(scope, current, response.header("Location"))
                    current = if (transform != null) next.newBuilder().fragment(current.fragment).build() else next
                }
            } catch (e: IOException) {
                throw withImageHost(e, request.url.host)
            }
        }
        throw ProviderCompatibilityException("IMAGE_REDIRECT_LIMIT", ProbeStage.PAGE_DOWNLOAD.name)
    }
    companion object {
        internal fun retryable(error: IOException): Boolean = when (error) {
            is ProviderCompatibilityException -> error.reason in setOf("NETWORK_TIMEOUT", "CONNECTION_FAILURE") ||
                (error.reason == "IMAGE_HTTP_ERROR" && error.status in setOf(502, 503, 504))
            is java.net.SocketTimeoutException -> true
            is java.net.ConnectException -> true
            else -> false
        }
        internal fun withImageHost(error: IOException, host: String): IOException {
            if (error is SourceScopeException || error is ProviderAccessException) return error
            val failure = compatibilityFailure(ProbeStage.PAGE_DOWNLOAD, error)
            if (failure.candidateHost != null) return failure
            return ProviderCompatibilityException(failure.reason, failure.stage, failure.status,
                LiveProviderProfiles.domain(host), failure.imageFormat, failure.imageBytes,
                failure.sourceWidth, failure.sourceHeight, failure.transform).also { it.initCause(error) }
        }
        internal fun imageAccept(api: Int): String =
            if (api >= 31) "image/avif,image/webp,image/png,image/jpeg,image/gif"
            else "image/webp,image/png,image/jpeg,image/gif"
        private const val MAX_BYTES = 16 * 1024 * 1024
        internal fun redirectTarget(scope: SourceScope, from: HttpUrl, location: String?): HttpUrl {
            val next = scope.requireImageUrl(location ?: throw ProviderCompatibilityException("IMAGE_REDIRECT_MISSING", ProbeStage.PAGE_DOWNLOAD.name), from.toString())
            if (!scope.permitsImageRedirect(from, next)) throw scope.denied(next)
            return next
        }
        internal fun readImage(response: Response): ByteArray {
            if (!response.isSuccessful) throw ProviderCompatibilityException("IMAGE_HTTP_ERROR", ProbeStage.PAGE_DOWNLOAD.name, response.code)
            val body = response.body
            val type = body.contentType()
            val format = type?.takeIf { it.type == "image" }?.subtype
            val length = body.contentLength().takeIf { it >= 0 }
            val genericBinary = type == null || (type.type == "application" && type.subtype == "octet-stream")
            if (!genericBinary && format !in setOf("jpeg", "png", "webp", "gif", "avif"))
                throw ProviderCompatibilityException("IMAGE_CONTENT_TYPE", ProbeStage.PAGE_DOWNLOAD.name, imageFormat = format ?: "non_image", imageBytes = length)
            if (body.contentLength() > MAX_BYTES) throw ProviderCompatibilityException("IMAGE_SIZE_LIMIT", ProbeStage.PAGE_DOWNLOAD.name, imageFormat = format, imageBytes = length)
            val input = body.source()
            input.request(MAX_BYTES.toLong() + 1)
            if (input.buffer.size > MAX_BYTES) throw ProviderCompatibilityException("IMAGE_SIZE_LIMIT", ProbeStage.PAGE_DOWNLOAD.name, imageFormat = format, imageBytes = input.buffer.size)
            val bytes = input.readByteArray()
            if (bytes.isEmpty()) throw ProviderCompatibilityException("EMPTY_IMAGE", ProbeStage.PAGE_DOWNLOAD.name)
            // Some CDNs label WebP/AVIF/PNG as JPEG. Accept only a known image
            // signature, independent of the declared supported image MIME subtype.
            // HTML, unknown payloads, unsupported MIME and oversized bodies remain rejected.
            val detected = listOf("jpeg", "png", "webp", "gif", "avif").firstOrNull { matchesImageHeader(bytes, it) }
            if (detected == null) throw ProviderCompatibilityException("IMAGE_SIGNATURE_MISMATCH", ProbeStage.PAGE_DOWNLOAD.name,
                candidateHost = response.request.url.host, imageFormat = format, imageBytes = bytes.size.toLong())
            return bytes
        }
        // Header validation is not a substitute for full Android image decoding.
        internal fun matchesImageHeader(bytes: ByteArray, subtype: String): Boolean {
            fun at(offset: Int, vararg values: Int): Boolean =
                bytes.size >= offset + values.size && values.indices.all { (bytes[offset + it].toInt() and 255) == values[it] }
            fun ascii(offset: Int, value: String): Boolean = at(offset, *value.map { it.code }.toIntArray())
            return when (subtype) {
                "png" -> at(0, 137, 80, 78, 71, 13, 10, 26, 10)
                "jpeg" -> at(0, 255, 216, 255)
                "gif" -> ascii(0, "GIF87a") || ascii(0, "GIF89a")
                "webp" -> ascii(0, "RIFF") && ascii(8, "WEBP")
                "avif" -> {
                    // ISO BMFF may declare AVIF as a compatible rather than major brand.
                    if (!ascii(4, "ftyp") || bytes.size < 12) false else if (ascii(8, "avif") || ascii(8, "avis")) true else {
                        val size = (0..3).fold(0L) { acc, i -> (acc shl 8) or (bytes[i].toLong() and 255) }
                        if (size < 16 || size > bytes.size || size > 4096) false
                        else (16 until size.toInt() - 3 step 4).any { ascii(it, "avif") || ascii(it, "avis") }
                    }
                }
                else -> false
            }
        }
    }
}
