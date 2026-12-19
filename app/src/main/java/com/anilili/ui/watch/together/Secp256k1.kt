package com.anilili.ui.watch.together

import fr.acinq.secp256k1.Secp256k1 as NativeSecp
import java.security.MessageDigest
import java.security.SecureRandom
import okio.ByteString.Companion.decodeHex
import okio.ByteString.Companion.toByteString

/** Use AniLumos' existing audited native secp256k1 dependency, not bespoke curve math. */
internal object Secp256k1 {
    private val random = SecureRandom()
    fun sha256(data: ByteArray): ByteArray = MessageDigest.getInstance("SHA-256").digest(data)
    fun secret(): ByteArray {
        while (true) {
            val key = ByteArray(32).also(random::nextBytes)
            if (NativeSecp.secKeyVerify(key)) return key
        }
    }
    fun publicKey(secret: ByteArray): ByteArray =
        NativeSecp.pubkeyCreate(secret).copyOfRange(1, 33)
    fun sign(secret: ByteArray, hash: ByteArray): ByteArray =
        NativeSecp.signSchnorr(hash, secret, ByteArray(32).also(random::nextBytes))
    fun verify(pubkey: ByteArray, hash: ByteArray, sig: ByteArray): Boolean =
        NativeSecp.verifySchnorr(sig, hash, pubkey)
}
internal fun ByteArray.toHex(): String = toByteString().hex()
internal fun String.hexToBytes(): ByteArray = decodeHex().toByteArray()
