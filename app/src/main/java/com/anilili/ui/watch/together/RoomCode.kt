/*
 * Copyright (C) 2026 InterTune
 *
 * SPDX-License-Identifier: GPL-3.0
 * Adapted for AniLumos (isolated room namespace and invite parser).
 */

package com.anilili.ui.watch.together

import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec
import okio.ByteString.Companion.decodeBase64
import okio.ByteString.Companion.toByteString

/**
 * New rooms use an eight-character rendezvous code plus an independent random room key.
 * The former twelve-character code format remains readable for older live rooms.
 * The short code protects only discovery/approval frames, not the shared room traffic.
 */
class RoomCode private constructor(val raw: String) {

    val legacy: Boolean get() = raw.length == LEGACY_LENGTH
    private val namespace get() = if (legacy) "anilumos/watch-together/v1" else "anilumos/watch-together/v2"
    val pretty: String get() = raw.chunked(4).joinToString("-")

    /** What relays index the room's events by. */
    val tag: String by lazy { Secp256k1.sha256("$namespace/tag/$raw".toByteArray()).toHex().take(32) }

    private val key: SecretKeySpec by lazy {
        val spec = PBEKeySpec(raw.toCharArray(), "$namespace/key".toByteArray(), ITERATIONS, 256)
        SecretKeySpec(SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded, "AES")
    }

    /** [plain] sealed as base64(iv + ciphertext), bound to this room's tag. */
    fun seal(plain: String): String {
        val iv = ByteArray(12).also(random::nextBytes)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(128, iv))
        cipher.updateAAD(tag.toByteArray())
        return (iv + cipher.doFinal(plain.toByteArray())).toByteString().base64()
    }

    /** What [seal] sealed, or null when it is not this room's or was tampered with. */
    fun open(sealed: String): String? = runCatching {
        val data = sealed.decodeBase64()?.toByteArray() ?: return null
        if (data.size < 12 + 16) return null
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, data, 0, 12))
        cipher.updateAAD(tag.toByteArray())
        String(cipher.doFinal(data, 12, data.size - 12))
    }.getOrNull()

    override fun equals(other: Any?) = other is RoomCode && other.raw == raw
    override fun hashCode() = raw.hashCode()
    override fun toString() = pretty

    companion object {
        const val ALPHABET = "23456789ABCDEFGHJKLMNPQRSTUVWXYZ"
        const val LENGTH = 8
        const val LEGACY_LENGTH = 12
        private const val ITERATIONS = 40_000
        private val random = SecureRandom()

        fun generate() = RoomCode(String(CharArray(LENGTH) { ALPHABET[random.nextInt(ALPHABET.length)] }))

        fun parse(text: String?): RoomCode? = PartyInvitation.parse(text)?.code

        internal fun parseRaw(value: String): RoomCode? {
            val cleaned = value.trim().uppercase(java.util.Locale.ROOT).filterNot { it == '-' || it.isWhitespace() }
            return cleaned.takeIf { it.length in setOf(LENGTH, LEGACY_LENGTH) && it.all { c -> c in ALPHABET } }?.let(::RoomCode)
        }
    }
}

/** Never log the raw invitation, which may include a bearer room key. */
internal class PartyInvitation(val code: RoomCode, val roomKey: ByteArray? = null) {
    // Fragment is never included in an HTTPS request. It keeps room codes/keys off the static host.
    fun toUrl(): String = "$WEB_ADDRESS#${code.pretty}" +
        (roomKey?.let { "/${it.toByteString().base64Url().trimEnd('=')}" } ?: "")

    companion object {
        const val WEB_HOST = "anilumos.onrender.com"
        const val WEB_PATH = "/join.html"
        const val WEB_ADDRESS = "https://$WEB_HOST$WEB_PATH"
        private val prefixes = listOf(
            "$WEB_ADDRESS#",
            "http://$WEB_HOST$WEB_PATH#",
            "anilumos://party/",
            "anilife://party/",
        )

        fun parse(text: String?): PartyInvitation? {
            val input = text?.trim() ?: return null
            val prefix = prefixes.firstOrNull { input.startsWith(it, ignoreCase = true) }
            val segments = if (prefix != null) input.substring(prefix.length).split('/') else listOf(input)
            if (segments.size !in 1..2) return null
            val code = RoomCode.parseRaw(segments[0]) ?: return null
            if (segments.size == 1) return PartyInvitation(code)
            if (code.legacy || !segments[1].matches(Regex("[A-Za-z0-9_-]{43}"))) return null
            val key = segments[1].decodeBase64()?.toByteArray()?.takeIf { it.size == 32 } ?: return null
            return PartyInvitation(code, key)
        }
    }
}
