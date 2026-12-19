package com.anilili.ui.watch.together

import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.SecureRandom
import java.security.interfaces.ECPublicKey
import java.security.spec.ECGenParameterSpec
import java.security.spec.X509EncodedKeySpec
import javax.crypto.Cipher
import javax.crypto.KeyAgreement
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec
import okio.ByteString.Companion.decodeBase64
import okio.ByteString.Companion.toByteString

/** Independent high-entropy keys for v2 room data, and an ephemeral ECDH envelope for approved
 * short-code guests. All primitives come from Android/JCA; no custom curve or cipher math. */
internal object PartyCrypto {
    private val random = SecureRandom()
    fun roomKey(): ByteArray = ByteArray(32).also(random::nextBytes)
    fun exchangeKey(): KeyPair = KeyPairGenerator.getInstance("EC").apply {
        initialize(ECGenParameterSpec("secp256r1"))
    }.generateKeyPair()
    fun publicExchange(key: KeyPair): String = key.public.encoded.toByteString().base64Url().trimEnd('=')

    private fun wrappingKey(local: KeyPair, other: String, context: String): ByteArray {
        require(other.length in 80..180)
        val encoded = requireNotNull(other.decodeBase64()).toByteArray()
        val peer = KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(encoded))
        require(peer is ECPublicKey && peer.params.curve.field.fieldSize == 256)
        val shared = KeyAgreement.getInstance("ECDH").run {
            init(local.private)
            doPhase(peer, true)
            generateSecret()
        }
        // RFC 5869 extract-and-expand, one SHA-256 block; bind the key to this signed
        // guest/host exchange, invitation tag and unique request nonce.
        val salt = Secp256k1.sha256("anilumos/party/v2/wrap/$context".toByteArray())
        val prk = hmac(salt, shared)
        shared.fill(0)
        return try {
            hmac(prk, "anilumos/party/v2/room-key".toByteArray() + byteArrayOf(1))
        } finally { prk.fill(0) }
    }

    private fun hmac(key: ByteArray, bytes: ByteArray): ByteArray = Mac.getInstance("HmacSHA256").run {
        init(SecretKeySpec(key, "HmacSHA256"))
        doFinal(bytes)
    }

    fun wrap(local: KeyPair, peer: String, context: String, key: ByteArray): String? = runCatching {
        val derived = wrappingKey(local, peer, context)
        try { seal(derived, context, key) } finally { derived.fill(0) }
    }.getOrNull()

    fun unwrap(local: KeyPair, peer: String, context: String, payload: String): ByteArray? = runCatching {
        val derived = wrappingKey(local, peer, context)
        try { open(derived, context, payload)?.takeIf { it.size == 32 } } finally { derived.fill(0) }
    }.getOrNull()

    fun seal(key: ByteArray, context: String, data: ByteArray): String {
        val iv = ByteArray(12).also(random::nextBytes)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, iv))
        cipher.updateAAD(context.toByteArray())
        return (iv + cipher.doFinal(data)).toByteString().base64()
    }

    fun open(key: ByteArray, context: String, sealed: String): ByteArray? = runCatching {
        val bytes = sealed.decodeBase64()?.toByteArray() ?: return null
        if (bytes.size < 28 || bytes.size > 24_000) return null
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, bytes, 0, 12))
        cipher.updateAAD(context.toByteArray())
        cipher.doFinal(bytes, 12, bytes.size - 12)
    }.getOrNull()
}
