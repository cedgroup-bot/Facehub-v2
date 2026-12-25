package com.facehub.app

import java.io.File
import java.security.KeyFactory
import java.security.MessageDigest
import java.security.Signature
import java.security.interfaces.ECPublicKey
import java.security.spec.X509EncodedKeySpec

internal fun isValidSha256(value: String): Boolean =
    value.matches(Regex("^[a-fA-F0-9]{64}$"))

internal fun sha256Bytes(bytes: ByteArray): String =
    MessageDigest.getInstance("SHA-256").digest(bytes)
        .joinToString("") { byte -> "%02x".format(byte) }

internal fun sha256File(file: File): String {
    val digest = MessageDigest.getInstance("SHA-256")
    file.inputStream().buffered().use { input ->
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            digest.update(buffer, 0, count)
        }
    }
    return digest.digest().joinToString("") { byte -> "%02x".format(byte) }
}

internal fun verifyManifestSignature(
    manifestBytes: ByteArray,
    signatureHex: String,
    publicKeyHex: String
): Boolean = runCatching {
    val signatureBytes = decodeHex(signatureHex.trim())
    val publicKeyBytes = decodeHex(publicKeyHex.trim())
    require(signatureBytes.isNotEmpty() && publicKeyBytes.isNotEmpty())
    val publicKey = KeyFactory.getInstance("EC")
        .generatePublic(X509EncodedKeySpec(publicKeyBytes)) as? ECPublicKey
        ?: error("The pinned update key is not an EC public key")
    require(publicKey.params.curve.field.fieldSize == 256)
    Signature.getInstance("SHA256withECDSA").run {
        initVerify(publicKey)
        update(manifestBytes)
        verify(signatureBytes)
    }
}.getOrDefault(false)

private fun decodeHex(value: String): ByteArray {
    require(value.isNotEmpty() && value.length % 2 == 0 && value.matches(Regex("^[a-fA-F0-9]+$")))
    return ByteArray(value.length / 2) { index ->
        value.substring(index * 2, index * 2 + 2).toInt(16).toByte()
    }
}

internal fun isTrustedFacehubReleaseApkUrl(value: String): Boolean = runCatching {
    val uri = java.net.URI(value)
    uri.scheme.equals("https", ignoreCase = true) &&
        uri.host.equals("github.com", ignoreCase = true) &&
        uri.userInfo == null &&
        uri.port == -1 &&
        uri.rawQuery == null &&
        uri.rawFragment == null &&
        Regex("^/cedgroup-bot/Facehub-v2/releases/download/[A-Za-z0-9._-]+/[A-Za-z0-9._-]+\\\\.apk$", RegexOption.IGNORE_CASE)
            .matches(uri.rawPath ?: "")
}.getOrDefault(false)
